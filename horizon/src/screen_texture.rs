//! A browser page as a picture of the game, for the TVs and the screens that fill the window.
use crate::web::{Page, Picture};
use mod_api::{ClientHost, DrawContext, Identifier};
use std::sync::Arc;
use std::sync::atomic::{AtomicU32, Ordering::Relaxed};

pub struct Texture {
    id: Identifier,
    shown: Option<Arc<Picture>>,
}

impl Texture {
    /// Never the same name twice: the game goes on drawing with a freed texture if a new one takes its name.
    pub fn new() -> Texture {
        static MADE: AtomicU32 = AtomicU32::new(0);
        Texture { id: Identifier::parse(&format!("jollymod:screen/{}", MADE.fetch_add(1, Relaxed))).expect("a valid name"), shown: None }
    }

    pub fn id(&self) -> Option<&Identifier> {
        self.shown.is_some().then_some(&self.id)
    }

    /// Takes over the page's newest picture. Before each picture of the game.
    pub fn update(&mut self, host: &mut dyn ClientHost, page: &Page) {
        let Some(new) = page.picture().filter(|p| self.shown.as_ref().is_none_or(|s| !Arc::ptr_eq(s, p))) else { return };
        let [w, h] = new.size.map(|v| v as u32);
        let done = if self.shown.is_none() { host.create_dynamic_texture(&self.id, w, h, &new.rgba) } else { host.update_dynamic_texture(&self.id, w, h, &new.rgba) };
        if done.is_ok() {
            self.shown = Some(new);
        }
    }

    /// False if there is no picture yet.
    pub fn draw(&self, g: &mut dyn DrawContext, at: [f32; 4]) -> bool {
        self.shown.as_ref().is_some_and(|p| g.sprite(&self.id.to_string(), [0.0, 0.0, p.size[0] as f32, p.size[1] as f32], at, None))
    }

    pub fn free(&mut self, host: &mut dyn ClientHost) {
        if self.shown.take().is_some() {
            let _ = host.free_dynamic_texture(&self.id);
        }
    }
}
