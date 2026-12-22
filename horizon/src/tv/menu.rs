//! The TV's own menu (TvScreen of the Fabric version): a row of apps, a browser, and "Play on TV", which shows the page's
//! video on that TV for everyone.
use super::{on, send, tv, watch};
use crate::clock;
use crate::phone::browser::folder;
use crate::screen_texture::Texture;
use crate::ui::{self, WHITE, cut};
use crate::web::{self, Page as Web};
use mod_api::client::widgets::{Button, Outcome, TextField, WidgetId, Widgets};
use mod_api::{ClientHost, DrawContext, Text};

const APPS: [(&str, &str, u32); 5] = [
    ("YouTube", "https://www.youtube.com", 0xFFE6_2117),
    ("Twitch", "https://www.twitch.tv", 0xFF91_46FF),
    ("Vimeo", "https://vimeo.com", 0xFF1A_B7EA),
    ("Browser", "https://www.google.com", 0xFF42_85F4),
    ("Turn off", "", 0xFF3A_3A40),
];
const TILE: [f32; 2] = [110.0, 70.0];
const GAP: f32 = 14.0;
const BAR: f32 = 24.0;

struct Menu {
    pos: [i32; 3],
    selected: usize,
    /// Where the row is, on its way to the selected app.
    shown: f32,
    drawn: u64,
    web: Option<Web>,
    texture: Texture,
    widgets: Widgets,
    home: WidgetId,
    address: WidgetId,
    cast: WidgetId,
    /// Typing goes to the page.
    page_focus: bool,
    mouse: [f32; 2],
    pressed: bool,
    /// The size of the window, and how many real pixels one of the interface is.
    size: [f32; 2],
    scale: f32,
    /// To do in the next tick: open this app, close the page, play it on the TV.
    launch: Option<usize>,
    leave: bool,
    play: bool,
    now: String,
    status: Option<String>,
    ticks: u32,
    done: bool,
}

pub fn open(pos: [i32; 3]) {
    let mut widgets = Widgets::new();
    let home = widgets.add_button(Button::new([6.0, 4.0, 54.0, BAR - 8.0], Text::literal("‹ Home")));
    let address = widgets.add_text_field(TextField::new([0.0; 4], super::link::LONGEST));
    let cast = widgets.add_button(Button::new([0.0; 4], Text::literal("▶ Play on TV")));
    let menu = Menu {
        pos,
        selected: 0,
        shown: 0.0,
        drawn: 0,
        web: None,
        texture: Texture::new(),
        widgets,
        home,
        address,
        cast,
        page_focus: false,
        mouse: [-1.0; 2],
        pressed: false,
        size: [320.0, 240.0],
        scale: 1.0,
        launch: None,
        leave: false,
        play: false,
        now: String::new(),
        status: None,
        ticks: 0,
        done: false,
    };
    ui::open(Box::new(menu), false);
}

impl Menu {
    /// The page's place on the screen.
    fn place(&self) -> [f32; 4] {
        [6.0, BAR, self.size[0] - 12.0, self.size[1] - BAR - 6.0]
    }

    fn on_page(&self, at: [f32; 2]) -> Option<[f32; 2]> {
        let place = self.place();
        ui::inside(at, place).then(|| [(at[0] - place[0]) * self.scale, (at[1] - place[1]) * self.scale])
    }

    fn pixels(&self) -> [u32; 2] {
        let [_, _, w, h] = self.place();
        [w, h].map(|v| (v * self.scale).clamp(16.0, 4096.0) as u32)
    }

    fn typing(&self) -> bool {
        self.widgets.focused() == Some(self.address)
    }

    fn did(&mut self, what: Outcome) {
        match what {
            Outcome::Pressed(id) if id == self.home => self.leave = true,
            Outcome::Pressed(id) if id == self.cast => self.play = true,
            _ => {}
        }
    }

    fn value(&mut self) -> String {
        self.widgets.text_field_mut(self.address).map(|f| f.value().to_string()).unwrap_or_default()
    }
}

impl ui::Page for Menu {
    fn frame(&mut self, host: &mut dyn ClientHost) {
        if let Some(web) = &self.web {
            self.texture.update(host, web);
        }
    }

    fn draw(&mut self, host: &dyn ClientHost, g: &mut dyn DrawContext, mouse: [f32; 2]) {
        self.size = g.size();
        self.scale = host.gui_scale().unwrap_or(1).max(1) as f32;
        let [w, h] = self.size;
        g.fill([0.0, 0.0, w, h], 0xFF0B_0D14);
        let centred = |g: &mut dyn DrawContext, text: &str, x: f32, y: f32, colour: u32| {
            let wide = g.text_width(text);
            g.text(text, [(x - wide / 2.0).round(), y], colour, true);
        };
        if let Some(web) = &self.web {
            g.fill([0.0, 0.0, w, BAR], 0xFF1A_1C24);
            if !self.texture.draw(g, self.place()) {
                centred(g, "Loading…", w / 2.0, h / 2.0, 0xFFB0_B0B8);
            }
            if let Some(at) = self.on_page(mouse).filter(|_| mouse != self.mouse) {
                web.mouse_move(at, self.pressed);
            }
            self.mouse = mouse;
            self.widgets.text_field_mut(self.address).unwrap().rect = [64.0, 4.0, w - 168.0, BAR - 8.0];
            self.widgets.button_mut(self.cast).unwrap().rect = [w - 98.0, 4.0, 92.0, BAR - 8.0];
            let _ = self.widgets.draw(g, host, mouse);
            return;
        }
        g.text("❄ Jolly TV", [16.0, 14.0], WHITE, true);
        let time = clock::now().time(true);
        g.text(&time, [w - 16.0 - g.text_width(&time), 14.0], 0xFFB0_B0B8, true);
        g.text(&cut(g, &self.now, w - 32.0).to_string(), [16.0, 30.0], 0xFF8A_8F9C, true);

        let now = clock::millis();
        self.shown += (self.selected as f32 - self.shown) * (now.saturating_sub(self.drawn) as f32 / 100.0).min(1.0);
        self.drawn = now;
        let top = (h / 2.0 - TILE[1] / 2.0).round();
        for (i, (name, _, colour)) in APPS.into_iter().enumerate() {
            let x = (w / 2.0 - TILE[0] / 2.0 + (i as f32 - self.shown) * (TILE[0] + GAP)).round();
            let mut grow = 0.0;
            if i == self.selected {
                g.fill([x - 6.0, top - 6.0, TILE[0] + 12.0, TILE[1] + 12.0], WHITE);
                grow = 4.0;
            }
            g.fill([x - grow, top - grow, TILE[0] + 2.0 * grow, TILE[1] + 2.0 * grow], colour);
            centred(g, name, x + TILE[0] / 2.0, top + TILE[1] / 2.0 - 4.0, WHITE);
        }
        if let Some(status) = &self.status {
            for (i, line) in ui::wrap(g, status, w - 40.0).iter().enumerate() {
                centred(g, line, w / 2.0, top + TILE[1] + 22.0 + i as f32 * 10.0, 0xFFFF_D27A);
            }
        }
        centred(g, "Scroll or ← → to choose  •  click or Enter to open  •  Esc to close", w / 2.0, h - 20.0, 0xFF6C_7180);
    }

    fn press(&mut self, host: &dyn ClientHost, at: [f32; 2], button: i32, modifiers: u32) {
        let Some(web) = &self.web else {
            let top = self.size[1] / 2.0 - TILE[1] / 2.0;
            let i = ((at[0] - self.size[0] / 2.0) / (TILE[0] + GAP) + self.shown).round();
            if (top..=top + TILE[1]).contains(&at[1]) && i >= 0.0 && (i as usize) < APPS.len() {
                if i as usize == self.selected {
                    self.launch = Some(self.selected);
                }
                self.selected = i as usize;
            }
            return;
        };
        if let Some(on) = self.on_page(at) {
            web.mouse_button(on, button, true);
            self.pressed = button == 0;
            self.page_focus = true;
            self.widgets.set_focus(host, None);
            return;
        }
        self.page_focus = false;
        let what = self.widgets.mouse_pressed(host, at, button, modifiers);
        self.did(what);
    }

    fn release(&mut self, _host: &dyn ClientHost, at: [f32; 2], button: i32) {
        let on = self.on_page(at);
        // also outside the page, or it would go on dragging
        if let Some(web) = self.web.as_ref().filter(|_| self.pressed || on.is_some()) {
            web.mouse_button(on.unwrap_or_default(), button, false);
        }
        self.pressed = false;
    }

    fn scroll(&mut self, _host: &dyn ClientHost, at: [f32; 2], by: f32) {
        match (&self.web, self.on_page(at)) {
            (None, _) => self.selected = (self.selected + if by > 0.0 { APPS.len() - 1 } else { 1 }) % APPS.len(),
            (Some(web), Some(on)) => web.scroll(on, by),
            _ => {}
        }
    }

    fn key(&mut self, host: &dyn ClientHost, key: &str, modifiers: u32) -> bool {
        let enter = matches!(key, "key.keyboard.enter" | "key.keyboard.keypad.enter");
        if self.web.is_none() {
            match key {
                "key.keyboard.left" => self.selected = (self.selected + APPS.len() - 1) % APPS.len(),
                "key.keyboard.right" => self.selected = (self.selected + 1) % APPS.len(),
                "key.keyboard.space" => self.launch = Some(self.selected),
                _ if enter => self.launch = Some(self.selected),
                _ => return false,
            }
            return true;
        }
        if key == "key.keyboard.escape" {
            self.leave = true; // the browser first, then the TV's menu
            return true;
        }
        if self.typing() {
            if enter {
                let to = web::address(&self.value(), "https://www.google.com");
                self.web.as_ref().unwrap().load(&to);
                self.widgets.set_focus(host, None);
                self.page_focus = true;
            } else {
                let what = self.widgets.key_pressed(host, key, modifiers);
                self.did(what);
            }
        } else if self.page_focus {
            self.web.as_ref().unwrap().key(key, modifiers, true, || host.clipboard_text());
        }
        true
    }

    fn key_up(&mut self, _host: &dyn ClientHost, key: &str, modifiers: u32) {
        if let Some(web) = self.web.as_ref().filter(|_| self.page_focus && !self.typing()) {
            web.key(key, modifiers, false, || None);
        }
    }

    fn typed(&mut self, host: &dyn ClientHost, c: char) {
        if self.typing() {
            let _ = self.widgets.char_typed(host, c);
        } else if let Some(web) = self.web.as_ref().filter(|_| self.page_focus) {
            web.typed(c);
        }
    }

    fn tick(&mut self, host: &mut dyn ClientHost) -> bool {
        self.ticks += 1;
        // asked from the start, so that the browser is ready once an app is picked
        self.status = web::status(&folder(host));
        if std::mem::take(&mut self.leave) || self.web.as_ref().is_some_and(Web::closed) {
            self.web = None;
            self.texture.free(host);
        }
        if let Some(i) = self.launch {
            let (_, url, _) = APPS[i];
            if url.is_empty() {
                send(host, self.pos, String::new());
                return false;
            }
            if self.status.is_none() {
                self.launch = None;
                self.web = Web::open(url, self.pixels(), 1.0, false);
                self.page_focus = true;
                self.widgets.set_focus(host, None);
                if self.web.is_none() {
                    self.status = Some("The TV's browser could not start. Try again in a moment.".into());
                }
            } else if web::failed() {
                self.launch = None;
                web::retry();
            }
        }
        if let Some(web) = &self.web {
            web.resize(self.pixels(), 1.0);
            let url = web.url();
            if std::mem::take(&mut self.play) && !url.is_empty() {
                send(host, self.pos, url.clone());
            }
            if self.ticks % 10 == 0 {
                web.run(watch::AD_SKIP);
            }
            if let Some(text) = web.copied() {
                host.set_clipboard_text(&text);
            }
            if !self.typing() && self.value() != url {
                self.widgets.text_field_mut(self.address).unwrap().set_value(&url);
            }
        }
        let playing = host.local_player().and_then(|p| p.entity().level(host)).and_then(|l| tv(host, l, self.pos)).and_then(|t| t.data(host));
        self.now = match playing.as_ref().and_then(on) {
            Some((what, _)) if what.len() == 11 => format!("Now playing: YouTube video {what}"),
            Some((what, _)) => format!("Now playing: {}", what.strip_prefix(super::link::MEDIA).unwrap_or(&what)),
            None => "Nothing playing".into(),
        };
        !self.done
    }

    fn closed(&mut self, host: &mut dyn ClientHost) {
        self.web = None;
        self.texture.free(host);
    }
}
