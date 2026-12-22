//! Pictures: those the camera takes, those that are sent, and the camera's shutter (CameraFeed and PhoneImages of the Fabric
//! version).
use super::net::MAX_PHOTO;
use super::state;
use crate::clock;
use image::{DynamicImage, ExtendedColorType, ImageEncoder, ImageReader, Limits, RgbaImage, imageops::FilterType};
use mod_api::{ClientHost, ConfigPath, Flow, ScreenshotEvent};
use std::collections::HashMap;
use std::io::Cursor;
use std::sync::{Arc, LazyLock, Mutex};
use tiny_skia::{IntSize, Pixmap};

const FOLDER: &str = "photos";
/// The longer side of a photo that is sent.
const SIDE: u32 = 512;

/// Reads a picture file, but not one made to fill the memory.
pub fn read(file: &[u8]) -> Option<DynamicImage> {
    let mut reader = ImageReader::new(Cursor::new(file)).with_guessed_format().ok()?;
    let mut limits = Limits::default();
    (limits.max_image_width, limits.max_image_height, limits.max_alloc) = (Some(16384), Some(16384), Some(512 << 20));
    reader.limits(limits);
    reader.decode().ok()
}

pub fn pixmap(img: RgbaImage) -> Option<Pixmap> {
    let size = IntSize::from_wh(img.width(), img.height())?;
    let mut data = img.into_raw();
    for p in data.chunks_exact_mut(4).filter(|p| p[3] < 255) {
        let a = p[3] as u32;
        p[..3].iter_mut().for_each(|v| *v = (*v as u32 * a / 255) as u8);
    }
    Pixmap::from_vec(data, size)
}

/// A photo somebody sent. One larger than a phone sends is refused before it is read.
pub fn received(jpeg: &[u8]) -> Option<Pixmap> {
    let (w, h) = ImageReader::with_format(Cursor::new(jpeg), image::ImageFormat::Jpeg).into_dimensions().ok()?;
    if w > SIDE || h > SIDE {
        return None;
    }
    pixmap(ImageReader::with_format(Cursor::new(jpeg), image::ImageFormat::Jpeg).decode().ok()?.to_rgba8())
}

/// A picture file made small enough to send.
pub fn to_send(file: &[u8]) -> Option<Vec<u8>> {
    let mut img = read(file)?;
    if img.width().max(img.height()) > SIDE {
        img = img.resize(SIDE, SIDE, FilterType::Triangle);
    }
    // what is see-through gets a white ground
    let rgba = img.to_rgba8();
    let rgb: Vec<u8> = rgba.pixels().flat_map(|p| [0, 1, 2].map(|k| ((p[k] as u32 * p[3] as u32 + 255 * (255 - p[3] as u32)) / 255) as u8)).collect();
    [85, 70, 55, 40].into_iter().find_map(|quality| {
        let mut out = Vec::new();
        image::codecs::jpeg::JpegEncoder::new_with_quality(&mut out, quality).write_image(&rgb, rgba.width(), rgba.height(), ExtendedColorType::Rgb8).ok()?;
        Some(out).filter(|o| o.len() <= MAX_PHOTO)
    })
}

/// The photos taken with the phone, newest first.
pub fn list(host: &dyn ClientHost) -> Vec<String> {
    let Ok(folder) = ConfigPath::new(FOLDER) else { return Vec::new() };
    let mut all: Vec<String> = Vec::new();
    loop {
        let page = host.data_files().list(&folder, all.last().map(String::as_str), 64).unwrap_or_default();
        if page.is_empty() {
            break;
        }
        all.extend(page.into_iter().map(|e| e.name));
    }
    all.retain(|n| n.ends_with(".png"));
    all.reverse();
    all
}

pub fn file(host: &dyn ClientHost, name: &str) -> Option<Vec<u8>> {
    host.data_files().read(&ConfigPath::new(&format!("{FOLDER}/{name}")).ok()?).ok()
}

/// A photo no larger than so many pixels, from the last ones that were looked at.
pub fn load(host: &dyn ClientHost, name: &str, side: u32) -> Option<Arc<Pixmap>> {
    type Kept = HashMap<(String, u32), Option<Arc<Pixmap>>>;
    static KEPT: LazyLock<Mutex<Kept>> = LazyLock::new(Default::default);
    let mut kept = KEPT.lock().unwrap_or_else(|e| e.into_inner());
    if kept.len() > 64 {
        kept.clear();
    }
    let read = || {
        let img = read(&file(host, name)?)?;
        let small = if img.width().max(img.height()) > side { img.thumbnail(side, side) } else { img };
        pixmap(small.to_rgba8()).map(Arc::new)
    };
    kept.entry((name.into(), side)).or_insert_with(read).clone()
}

/// The camera's shutter. The phone and the rest of the interface are away for the moment of the photo.
#[derive(Default)]
struct Shutter {
    /// The part of the window to keep, in pixels: left, top, width, height.
    part: Option<[u32; 4]>,
    /// Ticks since it was pressed.
    waited: u32,
}

static SHUTTER: Mutex<Shutter> = Mutex::new(Shutter { part: None, waited: 0 });

pub fn shoot(part: [u32; 4]) {
    *SHUTTER.lock().unwrap() = Shutter { part: Some(part), waited: 0 };
}

/// Nothing but the world is to be drawn.
pub fn shooting() -> bool {
    SHUTTER.lock().unwrap().part.is_some()
}

pub fn tick(host: &mut dyn ClientHost) {
    let mut shutter = SHUTTER.lock().unwrap();
    if shutter.part.is_none() {
        return;
    }
    shutter.waited += 1;
    // a tick later, when a frame without the phone has been drawn
    if shutter.waited == 2 && host.request_screenshot().is_err() || shutter.waited > 40 {
        shutter.part = None;
    }
}

/// The game took a picture of its window. True, if it was for the phone.
pub fn taken(host: &mut dyn ClientHost, event: &mut ScreenshotEvent<'_>) -> Flow {
    let Some([x, y, w, h]) = SHUTTER.lock().unwrap().part.take() else { return Flow::Continue };
    let (wide, high) = (event.image.width, event.image.height);
    let (w, h) = (w.min(wide.saturating_sub(x)), h.min(high.saturating_sub(y)));
    let whole = RgbaImage::from_raw(wide, high, std::mem::take(&mut event.image.rgba));
    let t = clock::now();
    let name = format!("IMG_{:04}{:02}{:02}_{:02}{:02}{:02}_{:03}.png", t.year, t.month, t.day, t.hour, t.minute, t.second, clock::millis() % 1000);
    let saved = whole.filter(|_| w > 0 && h > 0).and_then(|whole| {
        let part = DynamicImage::ImageRgba8(image::imageops::crop_imm(&whole, x, y, w, h).to_image()).to_rgb8();
        let mut png = Cursor::new(Vec::new());
        part.write_to(&mut png, image::ImageFormat::Png).ok()?;
        host.data_files().write(&ConfigPath::new(&format!("{FOLDER}/{name}")).ok()?, png.get_ref()).ok()
    });
    // without a text of its own the game would say that the screenshot was canceled
    *event.message = Some(mod_api::Text::literal(if saved.is_some() { "Photo saved" } else { "Photo not saved" }));
    state::with(|s| match saved {
        Some(()) => s.notify("Photos", "Photo saved", &name),
        None => s.notify("Photos", "Not saved", "There is no room for the photo."),
    });
    Flow::Cancel
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn photos_are_made_small_and_large_ones_refused() {
        let mut png = Cursor::new(Vec::new());
        RgbaImage::from_fn(1000, 600, |x, y| image::Rgba([x as u8, y as u8, 9, 255])).write_to(&mut png, image::ImageFormat::Png).unwrap();
        let jpeg = to_send(png.get_ref()).unwrap();
        let back = received(&jpeg).unwrap();
        assert!(jpeg.starts_with(&[0xFF, 0xD8, 0xFF]) && jpeg.len() <= MAX_PHOTO);
        assert_eq!((back.width(), back.height()), (512, 307));
        let mut large = Vec::new();
        image::codecs::jpeg::JpegEncoder::new(&mut large).write_image(&vec![0; 600 * 600 * 3], 600, 600, ExtendedColorType::Rgb8).unwrap();
        assert!(received(&large).is_none() && received(b"no picture").is_none() && to_send(b"no picture").is_none());
    }
}
