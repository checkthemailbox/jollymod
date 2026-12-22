//! One hidden browser page for each TV that is near and on screen (TvVideos and TvRenderer of the Fabric version). A page
//! closes a moment after its TV was last seen, and only a few play at once, so that a wall of TVs cannot eat the frame rate.
use super::{link, on, tv};
use crate::phone::browser::folder;
use crate::screen_texture::Texture;
use crate::web::{self, Page};
use crate::clock;
use mod_api::{BlockEntitySubmitEvent, ClientHost, HostBlockStates, RenderTypeRef};
use std::collections::HashMap;
use std::sync::{LazyLock, Mutex};

const MOST: usize = 4;
const HEARD: f64 = 24.0;
/// The screen of a TV that looks north, 44 x 24.75 px, just in front of the black box.
const X: [f32; 2] = [(8.0 - 22.0) / 16.0, (8.0 + 22.0) / 16.0];
const Y: [f32; 2] = [(18.5 - 12.375) / 16.0, (18.5 + 12.375) / 16.0];
const Z: f32 = 7.68 / 16.0;

struct Video {
    what: String,
    started: u64,
    page: Option<Page>,
    texture: Texture,
    skin: Option<RenderTypeRef>,
    seen: u64,
    age: u32,
}

static VIDEOS: LazyLock<Mutex<HashMap<[i32; 3], Video>>> = LazyLock::new(Default::default);

/// Each picture of the game that shows a TV.
pub fn draw(host: &dyn ClientHost, event: &mut BlockEntitySubmitEvent<'_>) {
    let mut all = VIDEOS.lock().unwrap();
    let Some((what, started)) = on(&event.entity.nbt) else { return };
    if !all.contains_key(&event.pos) && all.len() >= MOST {
        return;
    }
    let video = all.entry(event.pos).or_insert_with(|| Video { what: String::new(), started, page: None, texture: Texture::new(), skin: None, seen: 0, age: 0 });
    video.seen = clock::millis();
    if video.what != what || video.started != started {
        (video.what, video.started, video.age, video.page) = (what.into_owned(), started, 0, None);
    }
    let Some(skin) = video.skin else { return };
    let turn = match event.state.property(&host.block_states(), "facing").ok().flatten() {
        Some("east") => -90.0,
        Some("south") => 180.0,
        Some("west") => 90.0,
        _ => 0.0,
    };
    let g = &mut *event.draw;
    g.push();
    g.rotate_about([0.0, 1.0, 0.0], turn, [0.5; 3]);
    g.unlit(true);
    g.textured_quad(skin, [[X[1], Y[1], Z], [X[1], Y[0], Z], [X[0], Y[0], Z], [X[0], Y[1], Z]], [[0.0, 0.0], [0.0, 1.0], [1.0, 1.0], [1.0, 0.0]], 0xFF_FFFF);
    g.unlit(false);
    g.pop();
}

/// Before each picture of the game.
pub fn frame(host: &mut dyn ClientHost) {
    for v in VIDEOS.lock().unwrap().values_mut() {
        let Some(page) = &v.page else { continue };
        v.texture.update(host, page);
        if v.skin.is_none() {
            v.skin = v.texture.id().map(|id| host.render_assets().entity_solid(id));
        }
    }
}

/// Closes the pages nobody sees, and keeps each video filling its page and playing, as loud as it is near.
pub fn tick(host: &mut dyn ClientHost) {
    let mut all = VIDEOS.lock().unwrap();
    if all.is_empty() {
        return;
    }
    let now = clock::millis();
    let me = host.local_player().map(|p| p.entity());
    let place = me.and_then(|me| Some((me.level(host)?, me.position(host)?)));
    let gone: Vec<_> = all
        .iter()
        .filter(|(at, v)| {
            let playing = place.is_some_and(|(level, _)| tv(host, level, **at).and_then(|tv| tv.data(host)).is_some_and(|d| on(&d).is_some_and(|(what, _)| what == v.what)));
            !playing || now - v.seen > 1500
        })
        .map(|(at, _)| *at)
        .collect();
    for at in gone {
        if let Some(mut v) = all.remove(&at) {
            v.texture.free(host);
        }
    }
    let ready = web::status(&folder(host)).is_none();
    for (at, v) in all.iter_mut() {
        if v.page.as_ref().is_some_and(Page::closed) {
            v.page = None;
        }
        if v.page.is_none() && ready {
            // shortcut: 1080p, 4K would be 33 MB a picture for each TV; raise it once pictures come cheaper
            v.page = url(&v.what, v.started).and_then(|url| Page::open(&url, [1920, 1080], 1.0, false));
        }
        let (Some(page), Some((_, me))) = (&v.page, place) else { continue };
        if v.age % 10 == 0 {
            let far = (0..3).map(|i| (at[i] as f64 + 0.5 - me[i]).powi(2)).sum::<f64>().sqrt();
            page.run(&script((1.0 - far / HEARD).clamp(0.0, 1.0) as f32 * loudness(host), elapsed(v.started)));
        }
        v.age += 1;
    }
}

pub fn left(host: &mut dyn ClientHost) {
    for (_, mut v) in VIDEOS.lock().unwrap().drain() {
        v.texture.free(host);
    }
}

/// The volume of the jukebox slider, which a mod can read only where the game saves it.
fn loudness(host: &dyn ClientHost) -> f32 {
    let saved = std::fs::read_to_string(host.instance_dir().join("options.txt")).unwrap_or_default();
    let records = saved.lines().find_map(|l| l.strip_prefix("soundCategory_record:")?.trim().parse::<f32>().ok()).unwrap_or(1.0);
    (records * host.audio_options().master_volume).clamp(0.0, 1.0)
}

fn elapsed(started: u64) -> u64 {
    clock::millis().saturating_sub(started) / 1000
}

/// The page for what a TV plays. Anything but a YouTube id or a web link (from a bad server) is not opened.
fn url(what: &str, started: u64) -> Option<String> {
    if what.len() == 11 && link::youtube(what).is_some() {
        return Some(format!("https://www.youtube.com/watch?v={what}&t={}s", elapsed(started)));
    }
    let file = what.strip_prefix(link::MEDIA);
    let link = file.unwrap_or(what);
    link::parse(link)?;
    if file.is_none() {
        return Some(link.into());
    }
    // the browser's own page for a bare video file ignores scripts, so it gets a plain one of ours
    let link = link.replace('&', "&amp;");
    Some(format!("data:text/html;charset=utf-8,{}", web::encode(&format!("<!doctype html><body style=\"margin:0;background:#000\"><video autoplay playsinline src=\"{link}\"></video></body>"))))
}

/// For a browser that people click around in: declines cookie prompts, and skips or hurries the ads of YouTube.
pub const AD_SKIP: &str = r#"(function(){
var r=document.querySelector('form[action*="consent"] button, button[aria-label^="Reject"]');if(r)r.click();
if(!/(^|\.)youtube\.com$/.test(location.hostname))return;
document.querySelectorAll('.ytp-ad-skip-button,.ytp-ad-skip-button-modern,.ytp-skip-ad-button,.ytp-ad-overlay-close-button').forEach(function(b){b.click();});
document.querySelectorAll('ytd-ad-slot-renderer,ytd-in-feed-ad-layout-renderer,ytd-banner-promo-renderer,#masthead-ad,ytd-promoted-sparkles-web-renderer')
.forEach(function(e){e.style.setProperty('display','none','important');});
var v=document.querySelector('.ad-showing video');
if(v){v.muted=true;if(isFinite(v.duration)&&v.duration>0)v.currentTime=v.duration;v.playbackRate=16;}
})();"#;

/// Runs in a TV's page every half second. Declines cookie prompts, skips YouTube's ads, finds the page's main video (or
/// opens the player that it is in), makes it fill the page, and keeps it playing. Videos of other sites are moved once to
/// where the TV is, so that all who watch see the same.
fn script(volume: f32, elapsed: u64) -> String {
    SCRIPT.replace("VOLUME", &format!("{volume:.3}")).replace("ELAPSED", &elapsed.to_string())
}

const SCRIPT: &str = r#"(function(){
var r=document.querySelector('form[action*="consent"] button, button[aria-label^="Reject"]');if(r){r.click();return;}
// YouTube ads: press skip, else mute and run the ad to its end
var yt=/(^|\.)youtube\.com$/.test(location.hostname);
var ad=yt&&document.querySelector('.ad-showing,.ad-interrupting');
document.querySelectorAll('.ytp-ad-skip-button,.ytp-ad-skip-button-modern,.ytp-skip-ad-button,.ytp-ad-overlay-close-button').forEach(function(b){b.click();});
// the main video: the one picked before, else the biggest one anywhere (shadow DOM and readable iframes included)
function deep(sel,root,out){root.querySelectorAll(sel).forEach(function(x){out.push(x);});
root.querySelectorAll('*').forEach(function(e){if(e.shadowRoot)deep(sel,e.shadowRoot,out);
if(e.tagName==='IFRAME'){try{if(e.contentDocument)deep(sel,e.contentDocument,out);}catch(x){}}});return out;}
function size(x){return (x.videoWidth*x.videoHeight)||(x.clientWidth*x.clientHeight);}
var v=window.__jollyV;if(!v||!v.isConnected){v=null;var best=-1;
deep('video',document,[]).forEach(function(x){if(size(x)>best){best=size(x);v=x;}});window.__jollyV=v;}
// no reachable video: open the biggest player iframe on its own
if(!v){if(!window.__jollyNav){var f=null,fa=-1;
deep('iframe[src]',document,[]).forEach(function(x){var a=x.clientWidth*x.clientHeight;if(/^https?:/.test(x.src)&&a>fa){fa=a;f=x;}});
if(f){window.__jollyNav=1;location.href=f.src;}}return;}
// formats this browser can't decode get a message instead of a grey screen
window.__jollyWait=v.readyState>0?0:(window.__jollyWait||0)+1;
if(!yt&&(v.error||window.__jollyWait>20)){document.documentElement.innerHTML='<body style="margin:0;background:#000;color:#fff;font:6vh sans-serif;display:flex;min-height:100vh;align-items:center;justify-content:center;text-align:center">This video format can\'t be played here.<br>Try a YouTube or WebM link.</body>';window.__jollyV=null;return;}
if(ad){v.muted=true;if(isFinite(v.duration)&&v.duration>0)v.currentTime=v.duration;v.playbackRate=16;return;}
if(v.playbackRate!==1)v.playbackRate=1;
if(!yt&&!v.dataset.jollySeek&&isFinite(v.duration)&&v.duration>0){v.dataset.jollySeek=1;v.currentTime=ELAPSED%v.duration;}
// YouTube's layout traps a fixed-position video inside its player box, so lift the video out of the page
if(v.parentNode!==document.body)document.body.appendChild(v);
for(var c of document.body.children)if(c!==v&&c.tagName!=='STYLE'&&c.tagName!=='SCRIPT')c.style.setProperty('visibility','hidden','important');
if(!document.getElementById('jollytv')){var s=document.createElement('style');s.id='jollytv';
s.textContent='html,body{overflow:hidden!important;background:#000!important}video{position:fixed!important;left:0!important;top:0!important;width:100vw!important;height:100vh!important;z-index:2147483647!important;object-fit:contain!important;background:#000!important}';
document.head.appendChild(s);}
v.loop=!yt;v.muted=false;v.volume=VOLUME;if(v.paused&&!v.ended)v.play();
})();"#;

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn pages() {
        let now = clock::millis();
        assert_eq!(url("dQw4w9WgXcQ", now + 5000).as_deref(), Some("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=0s"));
        assert_eq!(url("https://a.example/x", now).as_deref(), Some("https://a.example/x"));
        assert!(url("media:https://a.example/x.webm?a&b", now).is_some_and(|u| u.starts_with("data:text/html") && u.contains("%26amp%3Bb")));
        for bad in ["javascript:alert(1)", "media:https://a.example/\"onerror=", "file:///etc/passwd", "x"] {
            assert_eq!(url(bad, now), None);
        }
        assert!(script(0.5, 7).contains("v.volume=0.500") && !script(0.5, 7).contains("ELAPSED"));
    }
}
