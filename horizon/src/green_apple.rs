//! You said "Green Apple" in chat: the whole video, full screen, in its original file. Enter skips it.
use crate::phone::browser::folder;
use crate::screen_texture::Texture;
use crate::ui;
use crate::web::{self, Page};
use mod_api::{ClientHost, DrawContext};
use std::sync::atomic::{AtomicBool, Ordering::Relaxed};

const VIDEO: &[u8] = include_bytes!("../assets/jollymod/videos/green_apple.webm");
const SIZE: [u32; 2] = [1080, 1440];

static WANTED: AtomicBool = AtomicBool::new(false);

/// What this player sends to the chat.
pub fn said(message: &str) {
    if message.to_lowercase().contains("green apple") {
        WANTED.store(true, Relaxed);
    }
}

/// Starts the video once no menu is open, so that it never throws anyone out of a chest or a half-typed message.
pub fn tick(host: &mut dyn ClientHost) {
    if host.local_player().is_none() {
        WANTED.store(false, Relaxed);
    } else if host.current_screen().is_none() && WANTED.swap(false, Relaxed) {
        ui::open(Box::new(Show { page: None, texture: Texture::new(), ticks: 0, skip: false, status: None }), false);
    }
}

struct Show {
    page: Option<Page>,
    texture: Texture,
    ticks: u32,
    skip: bool,
    status: Option<String>,
}

/// The browser reads files, so the video is copied out once, next to a page that plays it.
fn page(host: &dyn ClientHost) -> std::io::Result<String> {
    let dir = folder(host).join("videos");
    std::fs::create_dir_all(&dir)?;
    let video = dir.join("green_apple.webm");
    if std::fs::metadata(&video).map_or(true, |m| m.len() != VIDEO.len() as u64) {
        let part = dir.join("green_apple.webm.part");
        std::fs::write(&part, VIDEO)?;
        std::fs::rename(&part, &video)?;
    }
    let html = dir.join("green_apple.html");
    // the page reports back through its address: #done when the video ends, #error and the reason when it can't play
    std::fs::write(
        &html,
        "<!doctype html><body style=\"margin:0;background:#000;overflow:hidden\"><video style=\"width:100vw;height:100vh;object-fit:contain\" src=\"green_apple.webm\"></video>\
         <script>var v=document.querySelector('video');v.volume=parseFloat(location.search.slice(1));v.onended=function(){location.hash='done'};v.onerror=function(){location.hash='error='+v.error.code+' '+v.error.message};v.play()</script></body>",
    )?;
    let path = html.to_string_lossy().replace('\\', "/");
    let path: Vec<String> = path.trim_start_matches('/').split('/').map(|p| if p.ends_with(':') { p.into() } else { web::encode(p) }).collect();
    Ok(format!("file:///{}?{:.3}", path.join("/"), host.audio_options().master_volume))
}

impl ui::Page for Show {
    fn frame(&mut self, host: &mut dyn ClientHost) {
        if let Some(page) = &self.page {
            self.texture.update(host, page);
        }
    }

    fn draw(&mut self, _host: &dyn ClientHost, g: &mut dyn DrawContext, _mouse: [f32; 2]) {
        let [w, h] = g.size();
        g.fill([0.0, 0.0, w, h], 0xFF00_0000);
        let k = (w / SIZE[0] as f32).min(h / SIZE[1] as f32);
        let [vw, vh] = SIZE.map(|v| v as f32 * k);
        if !self.texture.draw(g, [(w - vw) / 2.0, (h - vh) / 2.0, vw, vh]) {
            let text = self.status.as_deref().unwrap_or("Loading…");
            g.text(text, [((w - g.text_width(text)) / 2.0).round(), h / 2.0], 0xFFB0_B0B8, true);
        }
        let skip = "Press Enter to skip";
        g.text(skip, [w - g.text_width(skip) - 8.0, h - 14.0], 0xA0FF_FFFF, true);
    }

    fn key(&mut self, _host: &dyn ClientHost, key: &str, _modifiers: u32) -> bool {
        // not in the first half second: the Enter that sent the message may still be held down
        self.skip |= crate::phone::look::enter(key) && self.ticks > 10;
        false
    }

    fn tick(&mut self, host: &mut dyn ClientHost) -> bool {
        self.ticks += 1;
        self.status = web::status(&folder(host));
        let Some(open) = &self.page else {
            if self.status.is_none() {
                self.page = page(host).ok().and_then(|url| Page::open(&url, SIZE, 1.0, false));
                return self.page.is_some() && !self.skip;
            }
            return !self.skip && !web::failed();
        };
        let url = open.url();
        !(self.skip || open.closed() || url.ends_with("#done") || url.contains("#error="))
    }

    fn closed(&mut self, host: &mut dyn ClientHost) {
        self.page = None;
        self.texture.free(host);
    }
}
