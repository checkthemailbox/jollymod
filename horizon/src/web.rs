//! Real web pages in the game: a Chromium the player has installed (Chrome, Edge, Brave...) runs without a window, and is
//! told what to do, and sends its pictures, over its DevTools protocol. It keeps a profile of its own beside the game.
use crate::adblock::{self, Filters};
use image::ImageFormat;
use serde_json::{Value, json};
use std::collections::HashMap;
use std::io::{BufRead, BufReader, Read, Write};
use std::net::{Shutdown, TcpStream};
use std::path::{Path, PathBuf};
use std::process::{Child, Command, Stdio};
use std::sync::atomic::{AtomicU32, Ordering::Relaxed};
use std::sync::{Arc, LazyLock, Mutex, MutexGuard, RwLock, mpsc};
use std::time::{Duration, Instant};

static FILTERS: LazyLock<RwLock<Filters>> = LazyLock::new(Default::default);

fn lock<T>(m: &Mutex<T>) -> MutexGuard<'_, T> {
    m.lock().unwrap_or_else(|e| e.into_inner())
}

// ---- the browser

#[derive(Default)]
enum Engine {
    #[default]
    Off,
    Starting,
    On(Arc<Link>),
    /// It could not be started, and why.
    Failed(String),
}

static ENGINE: Mutex<Engine> = Mutex::new(Engine::Off);
/// When a page was last open.
static USED: Mutex<Option<Instant>> = Mutex::new(None);

/// The browsers that can do it, by the names their programs have here.
fn installed() -> Option<(&'static str, Command, Option<PathBuf>)> {
    let env = |name: &str| std::env::var_os(name).map(PathBuf::from);
    if cfg!(windows) {
        let all = [("Microsoft Edge", "Microsoft\\Edge\\Application\\msedge.exe"), ("Google Chrome", "Google\\Chrome\\Application\\chrome.exe"), ("Brave", "BraveSoftware\\Brave-Browser\\Application\\brave.exe")];
        let folders: Vec<_> = ["ProgramFiles(x86)", "ProgramFiles", "LocalAppData"].iter().filter_map(|f| env(f)).collect();
        return all.iter().flat_map(|(name, path)| folders.iter().map(move |f| (*name, f.join(path)))).find(|p| p.1.is_file()).map(|(name, path)| (name, Command::new(path), None));
    }
    if cfg!(target_os = "macos") {
        let all = ["Google Chrome", "Microsoft Edge", "Brave Browser", "Chromium"].map(|n| (n, PathBuf::from(format!("/Applications/{n}.app/Contents/MacOS/{n}"))));
        return all.into_iter().find(|p| p.1.is_file()).map(|(name, path)| (name, Command::new(path), None));
    }
    let all = [
        ("Google Chrome", "google-chrome-stable"),
        ("Google Chrome", "google-chrome"),
        ("Chromium", "chromium"),
        ("Chromium", "chromium-browser"),
        ("Brave", "brave-browser"),
        ("Brave", "brave"),
        ("Microsoft Edge", "microsoft-edge-stable"),
        ("Microsoft Edge", "microsoft-edge"),
        ("Vivaldi", "vivaldi-stable"),
    ];
    let folders: Vec<PathBuf> = std::env::var_os("PATH").map(|p| std::env::split_paths(&p).collect()).unwrap_or_default();
    if let Some((name, path)) = all.iter().flat_map(|(name, file)| folders.iter().map(move |f| (*name, f.join(file)))).find(|p| p.1.is_file()) {
        return Some((name, Command::new(path), None));
    }
    // an app from Flatpak may write only to a folder of its own
    let home = env("HOME")?;
    let apps = [("Google Chrome", "com.google.Chrome"), ("Chromium", "org.chromium.Chromium"), ("Brave", "com.brave.Browser"), ("Microsoft Edge", "com.microsoft.Edge")];
    let (name, id) = apps.into_iter().find(|(_, id)| Path::new("/var/lib/flatpak/app").join(id).exists() || home.join(".local/share/flatpak/app").join(id).exists())?;
    let mut run = Command::new("flatpak");
    run.args(["run", id]);
    Some((name, run, Some(home.join(".var/app").join(id).join("data/jollymod"))))
}

/// What the browser is called, for the phone's settings.
pub fn name() -> String {
    installed().map_or_else(|| "None installed".into(), |b| b.0.into())
}

/// Starts the browser if it does not run. None once it is ready, or what to tell the player until then. The folder is the
/// one for its profile and the ad filters.
pub fn status(folder: &Path) -> Option<String> {
    let mut engine = lock(&ENGINE);
    match &*engine {
        Engine::On(_) => None,
        Engine::Starting => Some("Starting the browser...".into()),
        Engine::Failed(why) => Some(why.clone()),
        Engine::Off => {
            *engine = Engine::Starting;
            *lock(&USED) = Some(Instant::now());
            let folder = folder.to_path_buf();
            std::thread::spawn(move || {
                let end = match run(&folder) {
                    Ok(()) => Engine::Off,
                    Err(why) => Engine::Failed(why),
                };
                *lock(&ENGINE) = end;
            });
            Some("Starting the browser...".into())
        }
    }
}

/// Forgets why the browser did not start, so that it is tried again.
pub fn retry() {
    let mut engine = lock(&ENGINE);
    if matches!(*engine, Engine::Failed(_)) {
        *engine = Engine::Off;
    }
}

pub fn failed() -> bool {
    matches!(*lock(&ENGINE), Engine::Failed(_))
}

fn link() -> Option<Arc<Link>> {
    if let Engine::On(link) = &*lock(&ENGINE) { Some(link.clone()) } else { None }
}

/// Closes the browser a minute after its last page.
pub fn tick() {
    let Some(link) = link() else { return };
    let mut used = lock(&USED);
    if !lock(&link.pages).is_empty() || used.is_none() {
        *used = Some(Instant::now());
    } else if used.is_some_and(|u| u.elapsed() > Duration::from_secs(60)) {
        link.send(None, "Browser.close", json!({}), None);
    }
}

pub fn stop() {
    if let Some(link) = link() {
        link.send(None, "Browser.close", json!({}), None);
    }
}

/// Starts the browser and listens to it until it ends.
fn run(folder: &Path) -> Result<(), String> {
    let (_, mut command, own) = installed().ok_or("Install Google Chrome, Microsoft Edge, Brave or Chromium.")?;
    let profile = own.unwrap_or_else(|| folder.join("browser"));
    std::fs::create_dir_all(&profile).map_err(|e| format!("No folder for the browser: {e}"))?;
    // one that outlived a game that crashed holds the profile
    let before = profile.join("DevToolsActivePort");
    if let Ok(old) = std::fs::read_to_string(&before) {
        if let Some((mut old, _)) = old.split_once('\n').and_then(|(port, path)| connect(&format!("127.0.0.1:{port}"), path.trim()).ok()) {
            let _ = old.write_all(&frame(1, json!({"id": 1, "method": "Browser.close"}).to_string().as_bytes()));
            let _ = old.set_read_timeout(Some(Duration::from_secs(3)));
            let _ = std::io::copy(&mut old, &mut std::io::sink());
        }
        let _ = std::fs::remove_file(&before);
    }
    command.args([
        "--headless=new",
        "--remote-debugging-port=0",
        "--no-first-run",
        "--no-default-browser-check",
        "--autoplay-policy=no-user-gesture-required",
        "--disable-background-timer-throttling",
        "--disable-backgrounding-occluded-windows",
        "--disable-renderer-backgrounding",
        "--disable-features=Translate",
        "--hide-scrollbars",
        // pictures come at this times a page's own size, whatever density it is told
        "--force-device-scale-factor=2",
    ]);
    let mut dir = std::ffi::OsString::from("--user-data-dir=");
    dir.push(&profile);
    command.arg(dir);
    if cfg!(test) {
        command.arg("--mute-audio");
    }
    let mut child = command.stdin(Stdio::null()).stdout(Stdio::null()).stderr(Stdio::piped()).spawn().map_err(|e| format!("The browser did not start: {e}"))?;
    let end = listen(&mut child, folder);
    // it closes by itself when it is told to
    for _ in 0..30 {
        if child.try_wait().is_ok_and(|s| s.is_some()) {
            return end;
        }
        std::thread::sleep(Duration::from_millis(100));
    }
    let _ = child.kill();
    let _ = child.wait();
    end
}

fn listen(child: &mut Child, folder: &Path) -> Result<(), String> {
    let mut told = BufReader::new(child.stderr.take().unwrap());
    let mut line = String::new();
    let address = loop {
        line.clear();
        if told.read_line(&mut line).unwrap_or(0) == 0 {
            return Err("The browser closed at once.".into());
        }
        if let Some((_, address)) = line.split_once("DevTools listening on ws://") {
            break address.trim().to_string();
        }
    };
    std::thread::spawn(move || std::io::copy(&mut told, &mut std::io::sink()));
    let (server, path) = address.split_once('/').ok_or("The browser gave no address.")?;
    let (stream, rest) = connect(server, &format!("/{path}")).map_err(|e| format!("The browser does not answer: {e}"))?;
    let link = Arc::new(Link { out: Mutex::new(stream.try_clone().map_err(|e| e.to_string())?), next: AtomicU32::new(1), waiting: Default::default(), pages: Default::default(), agent: Default::default() });
    link.send(None, "Browser.setDownloadBehavior", json!({"behavior": "deny"}), None);
    link.send(None, "Browser.getVersion", json!({}), Some(Waiting::Version));
    let mut stream = rest.chain(stream);
    while let Some(message) = read(&mut stream) {
        let Ok(message) = serde_json::from_slice::<Value>(&message) else { continue };
        link.hear(message);
        if link.agent.get().is_some() && matches!(*lock(&ENGINE), Engine::Starting) {
            *lock(&ENGINE) = Engine::On(link.clone());
            let (link, folder) = (link.clone(), folder.join("adblock"));
            std::thread::spawn(move || filters(&link, &folder));
        }
    }
    let _ = lock(&link.out).shutdown(Shutdown::Both);
    for page in lock(&link.pages).drain() {
        lock(&page.1.0).closed = true;
    }
    Ok(())
}

/// Loads the ad filters, and downloads them again when they are older than four days.
fn filters(link: &Arc<Link>, folder: &Path) {
    let _ = std::fs::create_dir_all(folder);
    let mut all = Filters::default();
    let mut page = None;
    for list in adblock::LISTS {
        let file = folder.join(list.rsplit('/').next().unwrap());
        let age = std::fs::metadata(&file).and_then(|m| m.modified()).ok().and_then(|t| t.elapsed().ok());
        if age.is_none_or(|a| a > Duration::from_secs(4 * 86400)) {
            // the browser itself downloads them: the game's own way is for small files only
            let page = page.get_or_insert_with(|| Page::open_on(link.clone(), "about:blank", View { size: [64, 64], ..View::default() }));
            let (done, answer) = mpsc::channel();
            let ask = format!("fetch({}).then(r=>r.ok?r.text():'')", Value::from(format!("{}{list}", adblock::CDN)));
            page.call_for("Runtime.evaluate", json!({"expression": ask, "awaitPromise": true, "returnByValue": true}), Waiting::Value(done));
            // a broken download is not a list
            if let Some(text) = answer.recv_timeout(Duration::from_secs(90)).ok().filter(|t| t.len() > 1000) {
                let part = file.with_extension("part");
                if std::fs::write(&part, text).is_ok() {
                    let _ = std::fs::rename(part, &file);
                }
            }
        }
        if let Ok(text) = std::fs::read_to_string(&file) {
            all.read(&text);
        }
    }
    *FILTERS.write().unwrap_or_else(|e| e.into_inner()) = all;
}

// ---- its messages

/// What to do with an answer.
enum Waiting {
    Version,
    Created(Arc<Shared>),
    Attached(Arc<Shared>),
    History(Arc<Shared>),
    Value(mpsc::Sender<String>),
    /// The selected text, for the player's clipboard.
    Copied(Arc<Shared>),
}

struct Link {
    out: Mutex<TcpStream>,
    next: AtomicU32,
    waiting: Mutex<HashMap<u32, Waiting>>,
    /// The pages by session; a frame from another site has one of its own.
    pages: Mutex<HashMap<String, Arc<Shared>>>,
    /// The name it gives itself to sites.
    agent: std::sync::OnceLock<String>,
}

/// What a page looks like, shared with the thread that listens.
struct Shared(Mutex<View>);

#[derive(Default)]
struct View {
    session: Option<String>,
    target: String,
    /// What to tell it once it is there.
    queue: Vec<(&'static str, Value, Option<Waiting>)>,
    url: String,
    loading: bool,
    /// Where the page is in its history, and the entries.
    history: (usize, Vec<i64>),
    picture: Option<Arc<Picture>>,
    size: [u32; 2],
    scale: f32,
    mobile: bool,
    copied: Option<String>,
    closed: bool,
}

pub struct Picture {
    pub size: [usize; 2],
    pub rgba: Vec<u8>,
}

/// The time a browser may take over a message before the game goes on without it.
const PATIENCE: Duration = Duration::from_secs(5);

fn connect(server: &str, path: &str) -> std::io::Result<(TcpStream, std::io::Cursor<Vec<u8>>)> {
    let mut stream = TcpStream::connect(server)?;
    stream.set_nodelay(true)?;
    stream.set_write_timeout(Some(PATIENCE))?;
    write!(stream, "GET {path} HTTP/1.1\r\nHost: {server}\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Key: am9sbHlqb2xseWpvbGx5IQ==\r\nSec-WebSocket-Version: 13\r\n\r\n")?;
    stream.set_read_timeout(Some(PATIENCE))?;
    let mut head = Vec::new();
    let mut byte = [0];
    while !head.ends_with(b"\r\n\r\n") && head.len() < 8192 {
        stream.read_exact(&mut byte)?;
        head.push(byte[0]);
    }
    stream.set_read_timeout(None)?;
    if head.starts_with(b"HTTP/1.1 101") { Ok((stream, Default::default())) } else { Err(std::io::ErrorKind::ConnectionRefused.into()) }
}

/// A WebSocket frame. What a client sends has to be masked; a mask of zeros leaves it as it is.
fn frame(kind: u8, data: &[u8]) -> Vec<u8> {
    let mut out = vec![0x80 | kind];
    match data.len() {
        n @ 0..126 => out.push(0x80 | n as u8),
        n @ 126..65536 => {
            out.push(0x80 | 126);
            out.extend((n as u16).to_be_bytes());
        }
        n => {
            out.push(0x80 | 127);
            out.extend((n as u64).to_be_bytes());
        }
    }
    out.extend([0; 4]);
    out.extend(data);
    out
}

/// The next message, of one or more frames; None at the end.
fn read(from: &mut impl Read) -> Option<Vec<u8>> {
    let mut message = Vec::new();
    loop {
        let mut head = [0; 2];
        from.read_exact(&mut head).ok()?;
        let long = match head[1] & 127 {
            126 => {
                let mut n = [0; 2];
                from.read_exact(&mut n).ok()?;
                u16::from_be_bytes(n) as u64
            }
            127 => {
                let mut n = [0; 8];
                from.read_exact(&mut n).ok()?;
                u64::from_be_bytes(n)
            }
            n => n as u64,
        };
        let kind = head[0] & 15;
        let before = message.len();
        if long > 256 << 20 || from.by_ref().take(long).read_to_end(&mut message).ok()? as u64 != long {
            return None;
        }
        match kind {
            8 => return None,
            9 | 10 => message.truncate(before), // Chromium sends no pings; one would only be to see that we live
            _ if head[0] & 0x80 != 0 => return Some(message),
            _ => {}
        }
    }
}

fn unbase64(text: &str) -> Vec<u8> {
    let (mut out, mut bits, mut n) = (Vec::with_capacity(text.len() / 4 * 3), 0u32, 0);
    for c in text.bytes() {
        let v = match c {
            b'A'..=b'Z' => c - b'A',
            b'a'..=b'z' => c - b'a' + 26,
            b'0'..=b'9' => c - b'0' + 52,
            b'+' => 62,
            b'/' => 63,
            _ => continue,
        };
        bits = bits << 6 | v as u32;
        n += 6;
        if n >= 8 {
            n -= 8;
            out.push((bits >> n) as u8);
        }
    }
    out
}

/// Links that would open a window of their own open in the page.
const SAME_WINDOW: &str = "window.open=function(u){if(u)location.href=u;return window;};\
document.addEventListener('click',function(e){var a=e.target.closest&&e.target.closest('a[target]');if(a)a.target='_self';},true);";

impl Link {
    fn send(&self, session: Option<&str>, method: &str, params: Value, then: Option<Waiting>) {
        let id = self.next.fetch_add(1, Relaxed);
        if let Some(then) = then {
            lock(&self.waiting).insert(id, then);
        }
        let mut message = json!({"id": id, "method": method, "params": params});
        if let Some(session) = session {
            message["sessionId"] = session.into();
        }
        // should it be gone, the listener notices
        let _ = lock(&self.out).write_all(&frame(1, message.to_string().as_bytes()));
    }

    fn hear(&self, mut m: Value) {
        if let Some(id) = m["id"].as_u64() {
            // let go of before the answer sends anything that waits too
            let then = lock(&self.waiting).remove(&(id as u32));
            if let Some(then) = then {
                self.answered(then, &m["result"]);
            }
            return;
        }
        let session = m["sessionId"].as_str().unwrap_or_default().to_string();
        let Some(page) = lock(&self.pages).get(&session).cloned() else { return };
        let mut p = m["params"].take();
        let say = |method: &str, params: Value| self.send(Some(&session), method, params, None);
        // a frame's session has only its requests and its own document here
        let main = lock(&page.0).session.as_ref() == Some(&session);
        match m["method"].as_str().unwrap_or_default() {
            "Page.screencastFrame" => {
                let Value::String(data) = p["data"].take() else { return };
                if let Ok(img) = image::load_from_memory_with_format(&unbase64(&data), ImageFormat::Jpeg) {
                    let img = img.into_rgba8();
                    let picture = Picture { size: [img.width() as usize, img.height() as usize], rgba: img.into_raw() };
                    lock(&page.0).picture = Some(Arc::new(picture));
                }
                // only now, so that no more come than can be shown
                say("Page.screencastFrameAck", json!({"sessionId": p["sessionId"]}));
            }
            "Fetch.requestPaused" => {
                let (top, target) = {
                    let v = lock(&page.0);
                    (adblock::host(&v.url), p["frameId"] == v.target.as_str())
                };
                let kind = p["resourceType"].as_str().unwrap_or_default();
                let url = p["request"]["url"].as_str().unwrap_or_default();
                let bad = !(kind == "Document" && target) && FILTERS.read().unwrap_or_else(|e| e.into_inner()).blocks(url, &top, kind);
                let id = &p["requestId"];
                if bad { say("Fetch.failRequest", json!({"requestId": id, "errorReason": "BlockedByClient"})) } else { say("Fetch.continueRequest", json!({"requestId": id})) }
            }
            "Page.frameNavigated" if main && p["frame"]["parentId"].is_null() => {
                let url = p["frame"]["url"].as_str().unwrap_or_default().to_string();
                self.hide_ads(&session, &url, true);
                lock(&page.0).url = url;
                self.send(Some(&session), "Page.getNavigationHistory", json!({}), Some(Waiting::History(page)));
            }
            "Page.navigatedWithinDocument" if main => {
                let mut v = lock(&page.0);
                if p["frameId"] == v.target.as_str() {
                    v.url = p["url"].as_str().unwrap_or_default().into();
                    drop(v);
                    self.send(Some(&session), "Page.getNavigationHistory", json!({}), Some(Waiting::History(page)));
                }
            }
            what @ ("Page.frameStartedLoading" | "Page.frameStoppedLoading") if main => {
                let mut v = lock(&page.0);
                if p["frameId"] == v.target.as_str() {
                    v.loading = what.contains("Started");
                }
            }
            "Page.javascriptDialogOpening" => say("Page.handleJavaScriptDialog", json!({"accept": true})),
            "Target.attachedToTarget" => {
                let Some(child) = p["sessionId"].as_str() else { return };
                if p["targetInfo"]["type"] == "iframe" {
                    lock(&self.pages).insert(child.into(), page);
                    self.send(Some(child), "Fetch.enable", json!({}), None);
                    self.send(Some(child), "Target.setAutoAttach", json!({"autoAttach": true, "waitForDebuggerOnStart": false, "flatten": true}), None);
                    self.hide_ads(child, p["targetInfo"]["url"].as_str().unwrap_or_default(), false);
                }
            }
            "Target.detachedFromTarget" => _ = p["sessionId"].as_str().map(|child| lock(&self.pages).remove(child)),
            _ => {}
        }
    }

    fn hide_ads(&self, session: &str, url: &str, main: bool) {
        let css = FILTERS.read().unwrap_or_else(|e| e.into_inner()).css(&adblock::host(url), main);
        if !css.is_empty() {
            // a constructed stylesheet, because a page's security policy may forbid <style>
            let js = format!("(function(){{try{{var s=new CSSStyleSheet();s.replaceSync({});document.adoptedStyleSheets=[...document.adoptedStyleSheets,s];}}catch(e){{}}}})();", Value::from(css));
            self.send(Some(session), "Runtime.evaluate", json!({"expression": js}), None);
        }
    }

    fn answered(&self, then: Waiting, r: &Value) {
        match then {
            Waiting::Version => _ = self.agent.set(r["userAgent"].as_str().unwrap_or_default().replace("Headless", "")),
            Waiting::Value(to) => _ = to.send(r["result"]["value"].as_str().unwrap_or_default().into()),
            Waiting::Copied(page) => lock(&page.0).copied = r["result"]["value"].as_str().filter(|t| !t.is_empty()).map(String::from),
            Waiting::History(page) => {
                let entries = r["entries"].as_array().into_iter().flatten().filter_map(|e| e["id"].as_i64()).collect();
                lock(&page.0).history = (r["currentIndex"].as_u64().unwrap_or(0) as usize, entries);
            }
            Waiting::Created(page) => {
                let Some(target) = r["targetId"].as_str() else { return lock(&page.0).closed = true };
                lock(&page.0).target = target.into();
                self.send(None, "Target.attachToTarget", json!({"targetId": target, "flatten": true}), Some(Waiting::Attached(page)));
            }
            Waiting::Attached(page) => {
                let Some(session) = r["sessionId"].as_str() else { return lock(&page.0).closed = true };
                let mut v = lock(&page.0);
                if v.closed {
                    return self.send(None, "Target.closeTarget", json!({"targetId": v.target}), None);
                }
                lock(&self.pages).insert(session.into(), page.clone());
                let say = |method: &str, params: Value| self.send(Some(session), method, params, None);
                let agent = self.agent.get().cloned().unwrap_or_default();
                let agent = if v.mobile {
                    let version = agent.split_once("Chrome/").map_or("140", |a| a.1.split('.').next().unwrap_or("140"));
                    format!("Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/{version}.0.0.0 Mobile Safari/537.36")
                } else {
                    agent
                };
                say("Page.enable", json!({}));
                say("Emulation.setUserAgentOverride", json!({"userAgent": agent}));
                say("Emulation.setFocusEmulationEnabled", json!({"enabled": true}));
                say("Page.addScriptToEvaluateOnNewDocument", json!({"source": SAME_WINDOW}));
                say("Fetch.enable", json!({}));
                say("Target.setAutoAttach", json!({"autoAttach": true, "waitForDebuggerOnStart": false, "flatten": true}));
                for (method, params) in v.sized() {
                    say(method, params);
                }
                for (method, params, then) in std::mem::take(&mut v.queue) {
                    self.send(Some(session), method, params, then);
                }
                v.session = Some(session.into());
            }
        }
    }
}

impl View {
    /// The messages that make the page as large as it is to be, and send its pictures.
    fn sized(&self) -> [(&'static str, Value); 3] {
        let ([w, h], k) = (self.size, self.scale.max(0.1));
        let css = [w, h].map(|v| (v as f32 / k).round().max(1.0) as u32);
        [
            ("Emulation.setDeviceMetricsOverride", json!({"width": css[0], "height": css[1], "deviceScaleFactor": k, "mobile": self.mobile})),
            // one that runs would keep its old size
            ("Page.stopScreencast", json!({})),
            ("Page.startScreencast", json!({"format": "jpeg", "quality": 85, "maxWidth": w, "maxHeight": h})),
        ]
    }
}

// ---- a page

pub struct Page {
    link: Arc<Link>,
    view: Arc<Shared>,
}

impl Page {
    /// Opens a page of so many pixels, `scale` (up to 2) of them to one of the site's. None while the browser is not ready.
    pub fn open(url: &str, size: [u32; 2], scale: f32, mobile: bool) -> Option<Page> {
        Some(Self::open_on(link()?, url, View { size, scale, mobile, url: url.into(), loading: true, ..View::default() }))
    }

    fn open_on(link: Arc<Link>, url: &str, view: View) -> Page {
        let page = Page { view: Arc::new(Shared(Mutex::new(view))), link };
        // a window each, or those behind another would stand still
        page.link.send(None, "Target.createTarget", json!({"url": "about:blank", "newWindow": true}), Some(Waiting::Created(page.view.clone())));
        page.load(url);
        page
    }

    fn call_with(&self, method: &'static str, params: Value, then: Option<Waiting>) {
        let mut v = lock(&self.view.0);
        match v.session.clone() {
            Some(session) => {
                drop(v);
                self.link.send(Some(&session), method, params, then);
            }
            None => v.queue.push((method, params, then)),
        }
    }

    fn call(&self, method: &'static str, params: Value) {
        self.call_with(method, params, None);
    }

    fn call_for(&self, method: &'static str, params: Value, then: Waiting) {
        self.call_with(method, params, Some(then));
    }

    pub fn load(&self, url: &str) {
        self.call("Page.navigate", json!({"url": url}));
    }

    pub fn resize(&self, size: [u32; 2], scale: f32) {
        let sized = {
            let mut v = lock(&self.view.0);
            if (v.size, v.scale) == (size, scale) {
                return;
            }
            (v.size, v.scale) = (size, scale);
            if v.session.is_none() {
                return;
            }
            v.sized()
        };
        sized.into_iter().for_each(|(method, params)| self.call(method, params));
    }

    /// Runs a script in the page.
    pub fn run(&self, js: &str) {
        self.call("Runtime.evaluate", json!({"expression": js}));
    }

    pub fn picture(&self) -> Option<Arc<Picture>> {
        lock(&self.view.0).picture.clone()
    }

    pub fn url(&self) -> String {
        lock(&self.view.0).url.clone()
    }

    pub fn loading(&self) -> bool {
        lock(&self.view.0).loading
    }

    /// The browser ended, or closed the page.
    pub fn closed(&self) -> bool {
        lock(&self.view.0).closed
    }

    pub fn can_go(&self, by: i64) -> bool {
        let v = lock(&self.view.0);
        (v.history.0 as i64 + by) >= 0 && v.history.0 as i64 + by < v.history.1.len() as i64
    }

    pub fn go(&self, by: i64) {
        if self.can_go(by) {
            let v = lock(&self.view.0);
            let entry = v.history.1[(v.history.0 as i64 + by) as usize];
            drop(v);
            self.call("Page.navigateToHistoryEntry", json!({"entryId": entry}));
        }
    }

    pub fn reload(&self) {
        self.call("Page.reload", json!({}));
    }

    /// The text that was copied in the page, once.
    pub fn copied(&self) -> Option<String> {
        lock(&self.view.0).copied.take()
    }

    fn mouse(&self, kind: &str, at: [f32; 2], mut more: Value) {
        let k = lock(&self.view.0).scale;
        (more["type"], more["x"], more["y"]) = (kind.into(), (at[0] / k).into(), (at[1] / k).into());
        self.call("Input.dispatchMouseEvent", more);
    }

    /// Places are in pixels of the page's picture.
    pub fn mouse_move(&self, at: [f32; 2], pressed: bool) {
        self.mouse("mouseMoved", at, json!({"button": if pressed { "left" } else { "none" }, "buttons": pressed as u8}));
    }

    pub fn mouse_button(&self, at: [f32; 2], button: i32, down: bool) {
        let (name, bit) = match button {
            1 => ("right", 2),
            2 => ("middle", 4),
            _ => ("left", 1),
        };
        self.mouse(if down { "mousePressed" } else { "mouseReleased" }, at, json!({"button": name, "buttons": if down { bit } else { 0 }, "clickCount": 1}));
    }

    pub fn scroll(&self, at: [f32; 2], by: f32) {
        self.mouse("mouseWheel", at, json!({"deltaX": 0, "deltaY": -by * 100.0}));
    }

    /// A key by the game's name for it. The letters it types come separately. `clipboard` is what to paste.
    pub fn key(&self, name: &str, modifiers: u32, down: bool, clipboard: impl FnOnce() -> Option<String>) {
        let control = modifiers & (2 | 8) != 0;
        if control && down {
            match name {
                "key.keyboard.v" => return self.call("Input.insertText", json!({"text": clipboard().unwrap_or_default()})),
                "key.keyboard.c" | "key.keyboard.x" => {
                    let js = "(function(){var a=document.activeElement;return a&&a.selectionStart!=null&&a.type!='password'?a.value.substring(a.selectionStart,a.selectionEnd):String(getSelection());})()";
                    self.call_for("Runtime.evaluate", json!({"expression": js, "returnByValue": true}), Waiting::Copied(self.view.clone()));
                }
                _ => {}
            }
        }
        let Some((key, code, number)) = named(name) else { return };
        let shift = modifiers & 1 != 0;
        let key = if shift && key.len() == 1 { key.to_uppercase() } else { key };
        let theirs = (modifiers >> 2 & 1) | (modifiers & 2) | (modifiers >> 3 & 1) << 2 | (modifiers & 1) << 3;
        let mut event = json!({"type": if down { "rawKeyDown" } else { "keyUp" }, "key": key, "code": code, "windowsVirtualKeyCode": number, "modifiers": theirs});
        if control && down {
            let command = [("a", "selectAll"), ("z", "undo"), ("x", "cut"), ("y", "redo")].iter().find(|c| key.eq_ignore_ascii_case(c.0));
            event["commands"] = command.map(|c| c.1).into_iter().collect::<Vec<_>>().into();
        }
        self.call("Input.dispatchKeyEvent", event);
        if down && key == "Enter" {
            self.typed('\r');
        }
    }

    pub fn typed(&self, letter: char) {
        self.call("Input.dispatchKeyEvent", json!({"type": "char", "text": letter.to_string()}));
    }
}

impl Drop for Page {
    fn drop(&mut self) {
        // silence first: the page may take a moment to close
        self.run("document.querySelectorAll('video,audio').forEach(function(m){m.muted=true;m.pause();});");
        let mut v = lock(&self.view.0);
        v.closed = true;
        let target = v.target.clone();
        let open = v.session.is_some();
        drop(v);
        lock(&self.link.pages).retain(|_, p| !Arc::ptr_eq(p, &self.view));
        if open {
            self.link.send(None, "Target.closeTarget", json!({"targetId": target}), None);
        }
    }
}

/// The browser's names for a key: what it does, which one it is, and its number on Windows.
fn named(name: &str) -> Option<(String, String, u32)> {
    let name = name.strip_prefix("key.keyboard.")?;
    let one = name.chars().next().filter(|_| name.len() == 1);
    if let Some(c) = one {
        return Some(match c {
            'a'..='z' => (name.into(), format!("Key{}", c.to_ascii_uppercase()), c.to_ascii_uppercase() as u32),
            '0'..='9' => (name.into(), format!("Digit{c}"), c as u32),
            _ => return None,
        });
    }
    if let Some(n) = name.strip_prefix('f').and_then(|n| n.parse::<u32>().ok()) {
        return Some((format!("F{n}"), format!("F{n}"), 111 + n));
    }
    if let Some(n) = name.strip_prefix("keypad.").and_then(|n| n.parse::<u32>().ok()) {
        return Some((n.to_string(), format!("Numpad{n}"), 96 + n));
    }
    let (key, code, number) = match name {
        "enter" => ("Enter", "Enter", 13),
        "keypad.enter" => ("Enter", "NumpadEnter", 13),
        "backspace" => ("Backspace", "Backspace", 8),
        "tab" => ("Tab", "Tab", 9),
        "escape" => ("Escape", "Escape", 27),
        "space" => (" ", "Space", 32),
        "page.up" => ("PageUp", "PageUp", 33),
        "page.down" => ("PageDown", "PageDown", 34),
        "end" => ("End", "End", 35),
        "home" => ("Home", "Home", 36),
        "left" => ("ArrowLeft", "ArrowLeft", 37),
        "up" => ("ArrowUp", "ArrowUp", 38),
        "right" => ("ArrowRight", "ArrowRight", 39),
        "down" => ("ArrowDown", "ArrowDown", 40),
        "insert" => ("Insert", "Insert", 45),
        "delete" => ("Delete", "Delete", 46),
        "left.shift" => ("Shift", "ShiftLeft", 16),
        "right.shift" => ("Shift", "ShiftRight", 16),
        "left.control" => ("Control", "ControlLeft", 17),
        "right.control" => ("Control", "ControlRight", 17),
        "left.alt" => ("Alt", "AltLeft", 18),
        "right.alt" => ("Alt", "AltRight", 18),
        "semicolon" => (";", "Semicolon", 186),
        "equal" => ("=", "Equal", 187),
        "comma" => (",", "Comma", 188),
        "minus" => ("-", "Minus", 189),
        "period" => (".", "Period", 190),
        "slash" => ("/", "Slash", 191),
        "grave.accent" => ("`", "Backquote", 192),
        "left.bracket" => ("[", "BracketLeft", 219),
        "backslash" => ("\\", "Backslash", 220),
        "right.bracket" => ("]", "BracketRight", 221),
        "apostrophe" => ("'", "Quote", 222),
        _ => return None,
    };
    Some((key.into(), code.into(), number))
}

/// The address for what was typed: a search, unless it looks like an address.
pub fn address(input: &str, home: &str) -> String {
    let s = input.trim();
    if s.is_empty() {
        return home.into();
    }
    if s.split_once("://").is_some_and(|(scheme, _)| !scheme.is_empty() && scheme.bytes().all(|b| b.is_ascii_alphabetic())) {
        return s.into();
    }
    if !s.contains(' ') && s.contains('.') && !s.ends_with('.') {
        return format!("https://{s}");
    }
    format!("https://www.google.com/search?q={}", encode(s))
}

pub fn encode(text: &str) -> String {
    text.bytes().map(|b| if b.is_ascii_alphanumeric() || b"-_.~".contains(&b) { (b as char).to_string() } else { format!("%{b:02X}") }).collect()
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn frames_and_texts_survive() {
        for n in [0, 125, 126, 70_000] {
            let data = vec![7; n];
            let mut sent = frame(1, &data);
            // as the browser sends it: without a mask
            let at = sent.len() - n - 4;
            sent.drain(at..at + 4);
            sent[1] &= 127;
            assert_eq!(read(&mut &sent[..]), Some(data));
        }
        assert_eq!(unbase64("aGVsbG8gd29ybGQ="), b"hello world");
        assert_eq!(address("minecraft.wiki", ""), "https://minecraft.wiki");
        assert_eq!(address("how to é", ""), "https://www.google.com/search?q=how%20to%20%C3%A9");
        assert_eq!(address("http://a.b/c", ""), "http://a.b/c");
        assert_eq!(named("key.keyboard.a"), Some(("a".into(), "KeyA".into(), 65)));
    }

    /// With the browser of this computer: `cargo test -- --ignored browser`.
    #[test]
    #[ignore]
    fn a_browser_shows_a_page() {
        let folder = std::env::temp_dir().join("jollymod-web-test");
        let begun = Instant::now();
        let until = |what: &str, done: &mut dyn FnMut() -> bool| {
            while !done() {
                assert!(begun.elapsed() < Duration::from_secs(12), "{what}: {:?}", status(&folder));
                std::thread::sleep(Duration::from_millis(20));
            }
            println!("{what} after {:?}", begun.elapsed());
        };
        until("ready", &mut || status(&folder).is_none());
        let html = "<meta name=viewport content='width=device-width'><body style='margin:0;background:#ff0000'><input id=i autofocus style='position:absolute;left:0;top:100px;width:100px;height:50px'>\
                    <button onclick='document.body.style.background=\"#00ff00\";history.pushState(1,\"\",\"#\"+i.value)' style='position:absolute;left:0;top:0;width:50px;height:50px'>x</button>";
        let page = Page::open(&format!("data:text/html,{}", encode(html)), [400, 600], 2.0, true).unwrap();
        let color = |p: &Page| p.picture().filter(|p| p.size == [400, 600]).map(|p| [0, 1, 2].map(|i| p.rgba[(599 * 400 + 399) * 4 + i] / 64));
        until("red page", &mut || color(&page) == Some([3, 0, 0]));
        page.mouse_button([60.0, 240.0], 0, true);
        page.mouse_button([60.0, 240.0], 0, false);
        "hi".chars().for_each(|c| page.typed(c));
        page.key("key.keyboard.v", 2, true, || Some(" you".into()));
        page.key("key.keyboard.backspace", 0, true, || None);
        page.mouse_button([40.0, 40.0], 0, true);
        page.mouse_button([40.0, 40.0], 0, false);
        until("green after a click", &mut || color(&page) == Some([0, 3, 0]));
        until("its address", &mut || page.url().ends_with("#hi%20yo"));
        until("its history", &mut || page.can_go(-1));
        page.resize([300, 500], 1.0);
        until("another size", &mut || page.picture().is_some_and(|p| p.size == [300, 500]));
        until("ad filters", &mut || FILTERS.read().unwrap().blocks("https://securepubads.g.doubleclick.net/tag/js/gpt.js", "example.com", "Script"));
        assert!(!FILTERS.read().unwrap().css("example.com", true).is_empty());
        drop(page);
        stop();
        until("the end", &mut || matches!(*lock(&ENGINE), Engine::Off));
    }
}
