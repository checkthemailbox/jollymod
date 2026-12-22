//! Which links are videos.
use std::io::{BufRead, BufReader, Read};
use std::net::{IpAddr, ToSocketAddrs};
use std::process::{Command, Stdio};

pub const LONGEST: usize = 512;
/// Stands before a link that is a video file and not a page, so that the players' games put it in a page of their own.
pub const MEDIA: &str = "media:";
const PAGE: u64 = 2 << 20;
const FAILED: &str = "Couldn't open that link.";
const FILES: [&str; 6] = ["mp4", "webm", "m3u8", "mpd", "mov", "ogv"];

#[derive(Debug, PartialEq)]
pub struct Video {
    pub what: String,
    /// False where the server had no means to look.
    pub checked: bool,
}

/// An id at the start of a text.
fn id(text: &str) -> Option<&str> {
    text.get(..11).filter(|id| id.bytes().all(|b| b.is_ascii_alphanumeric() || b == b'_' || b == b'-'))
}

/// The id of the YouTube video that a link leads to, or that was given itself.
pub fn youtube(link: &str) -> Option<&str> {
    if link.len() == 11 && id(link).is_some() {
        return Some(link);
    }
    let long = after(link, "youtube.com/").find_map(|rest| match rest.strip_prefix("watch?") {
        Some(rest) => rest.split('#').next()?.split('&').filter_map(|p| p.strip_prefix("v=")).find_map(id),
        None => ["shorts/", "embed/", "live/"].iter().find_map(|kind| rest.strip_prefix(kind)).and_then(id),
    });
    long.or_else(|| after(link, "youtu.be/").find_map(id))
}

/// What follows each place where a word is.
fn after<'a>(text: &'a str, word: &'a str) -> impl Iterator<Item = &'a str> {
    text.match_indices(word).map(|(i, word)| &text[i + word.len()..])
}

/// The host and the port of a web link, if it is one that may be opened.
pub fn parse(link: &str) -> Option<(&str, u16)> {
    if link.len() > LONGEST || link.chars().any(|c| c <= ' ' || c.is_control() || "\"<>\\^`{|}".contains(c)) {
        return None;
    }
    let (scheme, rest) = link.split_once("://")?;
    let usual = if scheme.eq_ignore_ascii_case("https") { 443 } else if scheme.eq_ignore_ascii_case("http") { 80 } else { return None };
    let place = rest.split(['/', '?', '#']).next()?;
    let (host, port) = match place.strip_prefix('[') {
        Some(six) => {
            let (host, port) = six.split_once(']')?;
            host.parse::<std::net::Ipv6Addr>().ok()?;
            (host, port.strip_prefix(':').or(port.is_empty().then_some(""))?)
        }
        None => {
            let (host, port) = place.split_once(':').unwrap_or((place, ""));
            let last = host.rsplit('.').next()?;
            // 0x7f.1 and the like are addresses too, which not every program reads alike
            let number = last.bytes().all(|b| b.is_ascii_digit()) || last.starts_with("0x") || last.starts_with("0X");
            if !host.bytes().all(|b| b.is_ascii_alphanumeric() || b"-._".contains(&b)) || number && host.parse::<IpAddr>().is_err() {
                return None;
            }
            (host, port)
        }
    };
    Some((host, if port.is_empty() { usual } else { port.parse().ok()? }))
}

/// Players must not be able to make the server look around in its own network.
fn private(ip: IpAddr) -> bool {
    match ip.to_canonical() {
        IpAddr::V4(ip) => ip.is_loopback() || ip.is_private() || ip.is_link_local() || ip.is_unspecified() || ip.is_multicast(),
        IpAddr::V6(ip) => ip.is_loopback() || ip.is_unspecified() || ip.is_multicast() || matches!(ip.segments()[0] & 0xFFC0, 0xFE80 | 0xFEC0) || ip.segments()[0] & 0xFE00 == 0xFC00,
    }
}

/// Where a page sends you, from its own address.
fn towards(from: &str, to: &str) -> String {
    let start = from.find("://").map_or(0, |i| i + 3);
    let end = |marks: &[char]| from[start..].find(marks).map_or(from.len(), |i| start + i);
    let path = end(&['/', '?', '#']);
    if to.split(['/', '?', '#']).next().is_some_and(|s| s.contains(':')) {
        to.into()
    } else if to.starts_with("//") {
        format!("{}{to}", &from[..start.saturating_sub(2)])
    } else if to.starts_with('/') {
        format!("{}{to}", &from[..path])
    } else if to.starts_with('?') {
        format!("{}{to}", &from[..end(&['?', '#'])])
    } else {
        let folder = from[path..end(&['?', '#'])].rfind('/').map_or("", |i| &from[path..path + i]);
        format!("{}{folder}/{to}", &from[..path])
    }
}

fn is_media(kind: &str) -> bool {
    kind.starts_with("video/") || kind.contains("mpegurl") || kind.contains("dash+xml")
}

/// Whether a page has a video, a player or a stream in it.
fn page_has_video(page: &str) -> bool {
    let page = &page.to_ascii_lowercase();
    let quoted = |s: &str| s.starts_with(['"', '\'']);
    let tag = |rest: &'_ str| rest.split('>').next().unwrap_or_default().to_string();
    let source = |rest| {
        let tag = tag(rest);
        after(&tag, "type=").any(|kind| {
            let kind = kind.strip_prefix(['"', '\'']).unwrap_or(kind);
            ["video/", "application/x-mpegurl", "application/vnd.apple.mpegurl", "application/dash+xml"].iter().any(|k| kind.starts_with(k))
        })
    };
    let player = |rest| {
        let tag = tag(rest);
        after(&tag, "src=").any(|s| quoted(s) && s[1..].split(['"', '\'']).next().is_some_and(|s| ["player", "embed", "video"].iter().any(|w| s.contains(w))))
    };
    after(page, "<video").any(|r| r.starts_with(|c: char| c == '>' || c.is_ascii_whitespace()))
        || after(page, "<source").any(source)
        || after(page, "property=").any(|r| quoted(r) && r[1..].starts_with("og:video"))
        || after(page, "name=").any(|r| quoted(r) && r[1..].strip_prefix("twitter:player").is_some_and(quoted))
        || after(page, "<iframe").any(player)
        || after(page, ".").any(|r| FILES.iter().filter_map(|f| r.strip_prefix(f)).any(|r| r.is_empty() || r.starts_with(|c: char| "?\"'".contains(c) || c.is_ascii_whitespace())))
}

/// Why there is no video in an answer. None if there is one.
fn no_video(kind: &str, page: &str) -> Option<String> {
    let kind = kind.to_ascii_lowercase();
    if is_media(&kind) {
        None
    } else if kind.starts_with("image/") {
        Some("That link is a picture, not a video.".into())
    } else if kind.starts_with("audio/") {
        Some("That link is audio only, not a video.".into())
    } else if !kind.starts_with("text/html") && !kind.starts_with("application/xhtml") {
        Some(format!("That link isn't a video (it's {kind})."))
    } else {
        (!page_has_video(page)).then(|| "No video found on that page.".into())
    }
}

#[derive(Default)]
struct Answer {
    status: u16,
    kind: String,
    to: String,
    page: String,
}

/// None if there is no curl.
/// shortcut: curl does it, since the game lets a server's mods reach the web only with a permission the owner must grant;
/// use the game's own http_get once it needs none
fn fetch(link: &str, (host, port): (&str, u16), ips: &[IpAddr]) -> Option<Result<Answer, ()>> {
    let mut curl = Command::new("curl");
    // -q first: no settings file of the server's owner, and no proxy, may lead it anywhere but to the checked address
    curl.args(["-q", "--silent", "--globoff", "--include", "--no-buffer", "--noproxy", "*", "--proto", "=http,https", "--connect-timeout", "5", "--max-time", "8"]);
    curl.args(["--user-agent", "Mozilla/5.0 (X11; Linux x86_64) JollyModTV"]);
    if host.parse::<IpAddr>().is_err() {
        let ips: Vec<String> = ips.iter().map(|ip| if ip.is_ipv6() { format!("[{ip}]") } else { ip.to_string() }).collect();
        curl.args(["--resolve", &format!("{host}:{port}:{}", ips.join(","))]);
    }
    #[cfg(windows)]
    std::os::windows::process::CommandExt::creation_flags(&mut curl, 0x0800_0000); // no console window
    let mut child = curl.args(["--url", link]).stdin(Stdio::null()).stdout(Stdio::piped()).stderr(Stdio::null()).spawn().ok()?;
    let answer = child.stdout.take().ok_or(()).and_then(|out| read(&mut BufReader::new(out)));
    // a video would come whole
    let _ = child.kill();
    let _ = child.wait();
    Some(answer)
}

fn read(out: &mut impl BufRead) -> Result<Answer, ()> {
    let mut answer = Answer::default();
    let mut heads = out.by_ref().take(256 << 10);
    loop {
        let mut line = Vec::new();
        if heads.read_until(b'\n', &mut line).map_err(drop)? == 0 {
            return Err(());
        }
        let line = String::from_utf8_lossy(&line);
        let line = line.trim();
        if let Some(status) = line.strip_prefix("HTTP/") {
            answer = Answer { status: status.split(' ').nth(1).and_then(|s| s.parse().ok()).ok_or(())?, ..Answer::default() };
        } else if let Some((name, value)) = line.split_once(':') {
            let kept = if name.eq_ignore_ascii_case("content-type") { &mut answer.kind } else if name.eq_ignore_ascii_case("location") { &mut answer.to } else { continue };
            if kept.is_empty() {
                *kept = value.trim().into();
            }
        } else if line.is_empty() && answer.status >= 200 {
            break; // the ones before it only say that the answer is on its way
        }
    }
    if answer.status < 300 && answer.kind.to_ascii_lowercase().contains("html") {
        let mut page = Vec::new();
        out.take(PAGE).read_to_end(&mut page).map_err(drop)?;
        answer.page = String::from_utf8_lossy(&page).into_owned();
    }
    Ok(answer)
}

/// Opens a link, which takes a while, and says what the TV is to play, or why it cannot.
pub fn check(mut link: String) -> Result<Video, String> {
    for _ in 0..=4 {
        let place = parse(&link).ok_or(FAILED)?;
        let ips: Vec<IpAddr> = place.to_socket_addrs().map_err(|_| FAILED)?.map(|a| a.ip()).collect();
        if ips.iter().any(|&ip| private(ip)) {
            return Err("That link points to a private address.".into());
        }
        let Some(answer) = fetch(&link, place, &ips) else {
            let path = link.split(['?', '#']).next().unwrap_or_default().to_ascii_lowercase();
            let file = path.rsplit_once('.').is_some_and(|(_, end)| FILES.contains(&end));
            return Ok(Video { what: format!("{}{link}", if file { MEDIA } else { "" }), checked: false });
        };
        let answer = answer.map_err(|()| FAILED)?;
        match answer.status {
            300..400 => {
                let next = towards(&link, &answer.to);
                if answer.to.is_empty() || parse(&next).is_none() {
                    return Err("That link redirects somewhere that isn't a web page.".into());
                }
                link = next;
            }
            400.. => return Err(format!("That link answered with error {}.", answer.status)),
            _ => {
                return match no_video(&answer.kind, &answer.page) {
                    Some(why) => Err(why),
                    None => Ok(Video { what: format!("{}{link}", if is_media(&answer.kind.to_ascii_lowercase()) { MEDIA } else { "" }), checked: true }),
                };
            }
        }
    }
    Err("That link redirects too many times.".into())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn links() {
        const ID: Option<&str> = Some("dQw4w9WgXcQ");
        assert_eq!(youtube("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=10s"), ID);
        assert_eq!(youtube("https://www.youtube.com/watch?list=a&v=dQw4w9WgXcQ"), ID);
        assert_eq!(youtube("https://youtu.be/dQw4w9WgXcQ?si=abc"), ID);
        assert_eq!(youtube("https://www.youtube.com/shorts/dQw4w9WgXcQ"), ID);
        assert_eq!(youtube("dQw4w9WgXcQ"), ID);
        assert_eq!(youtube("https://evil.example/dQw4w9WgXcQ"), None);
        assert_eq!(youtube("https://www.youtube.com/watch?x=ééééé"), None);

        assert_eq!(parse("https://a.example/x?y"), Some(("a.example", 443)));
        assert_eq!(parse("http://[::1]:81/"), Some(("::1", 81)));
        for bad in ["ftp://a.example", "https://me@a.example", "https://a.example\\@b", "https://", "a b", "http://0x7f.1/", "http://2130706433/", "http://a.example./", "file:///etc/passwd"] {
            assert_eq!(parse(bad), None, "{bad}");
        }
        for ip in ["127.0.0.1", "10.1.2.3", "192.168.0.1", "169.254.1.1", "0.0.0.0", "224.0.0.1", "::1", "fd00::1", "fe80::1", "::ffff:127.0.0.1"] {
            assert!(private(ip.parse().unwrap()), "{ip}");
        }
        assert!(!private("93.184.216.34".parse().unwrap()) && !private("2606:4700::1".parse().unwrap()));

        let from = "https://a.example/b/c?d#e";
        for (to, end) in [("http://x.example/", "http://x.example/"), ("//x.example/y", "https://x.example/y"), ("/z", "https://a.example/z"), ("z:1/..", "z:1/.."), ("?q", "https://a.example/b/c?q"), ("z?u=h://i", "https://a.example/b/z?u=h://i")] {
            assert_eq!(towards(from, to), end);
        }
        assert_eq!(towards("https://a.example", "z"), "https://a.example/z");
    }

    #[test]
    fn videos() {
        assert_eq!(no_video("video/mp4", ""), None);
        for page in [
            "<meta property=\"og:video\" content=x>", "<VIDEO src=x>", "<source src=a type='video/webm'>", "<iframe width=1 src=\"https://a.example/embed/1\">", "x = 'a.m3u8'", "<meta name='twitter:player' content=x>",
        ] {
            assert_eq!(no_video("text/html; charset=utf-8", page), None, "{page}");
        }
        for (kind, page) in [("text/html", "<p>hello</p>"), ("text/html", "<videos> a.mp4x <source type=audio/ogg> <iframe src='https://a.example/'>é"), ("image/png", ""), ("audio/ogg", ""), ("application/pdf", ""), ("", "")] {
            assert!(no_video(kind, page).is_some(), "{kind} {page}");
        }
    }

    #[test]
    fn answers() {
        let answer = read(&mut &b"HTTP/1.1 103 Early Hints\r\nLink: x\r\n\r\nHTTP/2 200 \r\nContent-Type: text/html\r\n\r\n<video>"[..]).ok().unwrap();
        assert_eq!((answer.status, answer.kind.as_str(), answer.page.as_str()), (200, "text/html", "<video>"));
        assert!(read(&mut &b"HTTP/1.1 200 OK\r\n"[..]).is_err());
        assert_eq!(check("http://127.0.0.1:1/a.mp4".into()), Err("That link points to a private address.".into()));
        assert_eq!(check("http://localhost/".into()), Err("That link points to a private address.".into()));
    }
}
