//! What a player's own game adds to the cars around it: engine and tyre sounds, the dashboard, the parts that fly off, and
//! how a sliding body leans (CarEngineSound, CarScreechSound, CarHud, CarGears and CarDebris of the Fabric version).
use crate::car::{self, KINDS};
use crate::car_mesh;
use crate::keys::{dice, particle};
use crate::math::{Mat, lerp, wrap};
use crate::sync::{CAR, CarState};
use mod_api::{
    ClientHost, DrawContext, EntityRef, Holder, LevelRef, LightCoords, LightLayer, ModelInstance, Overlay, ParticleOptions, RenderGuiPostEvent, RenderLevelStage, RenderLevelStageEvent, SoundAttenuation, SoundPlay,
    SoundRef, SoundSource, SoundState,
};
use std::collections::HashMap;
use std::sync::Mutex;

/// How far away an engine and squealing tyres start to be heard.
const ENGINE_HEARD: f64 = 48.0;
const TYRES_HEARD: f64 = 40.0;
/// From how much sideways sliding the tyres squeal, and from how much they do so at their loudest.
const SLIPS: f32 = 0.07;
const SLIDES: f32 = 0.35;

struct Engine {
    sound: SoundRef,
    inside: bool,
    /// 0 = idle, 1 = the red line.
    revs: f32,
    /// Below 0 while the starter cranks.
    age: i32,
    volume: f32,
    pitch: f32,
}

struct Screech {
    sound: SoundRef,
    inside: bool,
    volume: f32,
}

/// A car near the player, as it moved in the last tick.
#[derive(Default)]
struct Watched {
    at: [f64; 3],
    state: Option<CarState>,
    /// Forwards and sideways, in blocks per tick.
    speed: f32,
    slip: f32,
    gas: bool,
    lean: f32,
    /// Somebody drives it, and the player sits in it.
    driven: bool,
    mine: bool,
    driving: bool,
    engine: Option<Engine>,
    started: bool,
    screech: Option<Screech>,
}

#[derive(Default)]
struct All {
    cars: HashMap<u32, Watched>,
    debris: Vec<Piece>,
    ticks: u32,
}
static ALL: Mutex<Option<All>> = Mutex::new(None);

/// How far a car's body leans out of a slide, in degrees.
pub fn lean(car: u32) -> f32 {
    ALL.lock().unwrap().as_ref().and_then(|a| a.cars.get(&car)).map_or(0.0, |w| w.lean)
}

/// The gear the player's own car is in, if they drive one.
fn my_gear() -> Option<i32> {
    ALL.lock().unwrap().as_ref()?.cars.values().find(|w| w.driving)?.state.map(|c| c.gear)
}

/// The click of the lever, when there is a gear that way.
pub fn shifted(host: &dyn ClientHost, by: i32) {
    if let Some(gear) = my_gear().map(|g| g + by).filter(|g| (-1..=5).contains(g)) {
        let _ = host.play_local_sound(&SoundPlay::ui("minecraft:block.lever.click").with_volume(0.25).with_pitch(if gear > 0 { 1.4 } else { 1.1 }), 0);
    }
}

fn play(host: &dyn ClientHost, name: &str, at: [f64; 3], inside: bool, volume: f32, pitch: f32, after: u32) -> Option<SoundRef> {
    let mut sound = SoundPlay::at(name, SoundSource::Neutral, at).with_volume(volume).with_pitch(pitch).looping(0);
    if inside {
        (sound.relative, sound.attenuation, sound.position) = (true, SoundAttenuation::None, [0.0; 3]);
    }
    host.play_local_sound(&sound, after)
}

fn here(host: &dyn ClientHost) -> Option<LevelRef> {
    host.local_player()?.entity().level(host)
}

fn distance(a: [f64; 3], b: [f64; 3]) -> f64 {
    (0..3).map(|k| (a[k] - b[k]).powi(2)).sum::<f64>().sqrt()
}

pub fn tick(host: &mut dyn ClientHost) {
    let mut lock = ALL.lock().unwrap();
    let all = lock.get_or_insert_default();
    let (Some(level), Some(me)) = (here(host), host.local_player().map(|p| p.entity())) else {
        *lock = None;
        return;
    };
    if host.is_paused() {
        return;
    }
    all.ticks = all.ticks.wrapping_add(1);
    let here = me.position(host).unwrap_or_default();
    let mut seen = Vec::new();
    for car in level.entities_in(host, here.map(|v| v - 64.0), here.map(|v| v + 64.0)).unwrap_or_default() {
        if !car.kind(host).is_some_and(|k| k.id(host) == car::ID) {
            continue;
        }
        let (Some(at), Some([yaw, _])) = (car.position(host), car.rotation(host)) else { continue };
        let Some(state) = CAR.get_existing(host, Holder::Entity(car.id())).ok().flatten().filter(|c| c.kind >= 0) else { continue };
        seen.push(car.id());
        let fresh = !all.cars.contains_key(&car.id());
        let w = all.cars.entry(car.id()).or_default();
        let was = w.state.replace(state);
        moved(host, w, car, at, yaw, me, fresh);
        for part in (0..car::PARTS).filter(|&p| car::gone(state.lost, p) && was.is_some_and(|b| !car::gone(b.lost, p))) {
            all.debris.extend(break_off(host, state.kind as usize, part, w, yaw));
        }
        engine(host, w, distance(at, here));
        screech(host, w, distance(at, here), all.ticks);
    }
    all.cars.retain(|id, w| {
        if seen.contains(id) {
            return true;
        }
        for sound in [w.engine.as_ref().map(|e| e.sound), w.screech.as_ref().map(|s| s.sound)].into_iter().flatten() {
            sound.fade(host, 0.0, 6);
        }
        false
    });
    all.debris.retain_mut(|p| p.tick(host, level));
}

fn moved(host: &dyn ClientHost, w: &mut Watched, car: EntityRef, at: [f64; 3], yaw: f32, me: EntityRef, fresh: bool) {
    let by: [f64; 3] = std::array::from_fn(|k| at[k] - w.at[k]);
    w.at = at;
    let (s, c) = (yaw as f64).to_radians().sin_cos();
    let jumped = fresh || distance(by, [0.0; 3]) > 5.0;
    let (speed, slip) = if jumped { (0.0, 0.0) } else { ((by[2] * c - by[0] * s) as f32, (by[0] * c + by[2] * s) as f32) };
    let riders = car.passengers(host).unwrap_or_default();
    (w.mine, w.driving, w.driven) = (riders.contains(&me), riders.first() == Some(&me), !riders.is_empty());
    let held = host.mapping_physical_down("key.forward").ok().flatten() == Some(true);
    w.gas = if w.driving { held } else { speed.abs() > w.speed.abs() + 0.002 };
    w.speed = speed;
    w.slip = if car.on_ground(host) == Some(false) { 0.0 } else { slip };
    w.lean += ((slip * 12.0).clamp(-6.0, 6.0) - w.lean) * 0.3;
}

/// Where the revs of an engine go to.
fn revs(gear: i32, top: f32, speed: f32, gas: bool, slides: bool) -> f32 {
    let mut target = if gear == 0 {
        if gas { 0.85 } else { 0.1 } // it revs freely
    } else if gas && speed < 0.03 {
        0.35 // pulling away, or gas against a wall
    } else {
        // how far through this gear's speeds it is: shifting up drops the revs, shifting down raises them
        (0.1 + 0.85 * (speed / top).min(1.1)) * if gas { 1.0 } else { 0.85 }
    };
    if slides {
        target = (target + 0.25).min(1.0);
    }
    target
}

fn engine(host: &dyn ClientHost, w: &mut Watched, away: f64) {
    let Some(c) = w.state else { return };
    let kind = &KINDS[c.kind as usize % KINDS.len()];
    let runs = w.driven && c.fuel > 0.0 && !c.wrecked();
    let at = [w.at[0], w.at[1] + 0.6, w.at[2]];
    if !runs {
        // it dies away
        if let Some(e) = &mut w.engine {
            (e.volume, e.pitch) = (e.volume - 0.12, (e.pitch - 0.02).max(0.5));
            e.sound.set_pitch(host, e.pitch);
            e.sound.fade(host, e.volume.max(0.0), 1);
            if e.volume <= 0.05 {
                e.sound.stop(host);
                w.engine = None;
            }
        }
        w.started &= w.engine.is_some();
        return;
    }
    let over = w.engine.as_ref().is_none_or(|e| e.inside != w.mine || e.age >= 10 && matches!(e.sound.state(host), None | Some(SoundState::Stopped)));
    if over {
        if away > ENGINE_HEARD {
            return;
        }
        let before = w.engine.take();
        if let Some(e) = &before {
            e.sound.stop(host);
        }
        // the starter cranks for a while before the engine catches
        let cranks = !w.started && kind.sound != "electric" && !c.traffic;
        if cranks {
            let _ = host.play_local_sound(&SoundPlay::at("jollymod:car.engine_start", SoundSource::Neutral, at).with_volume(0.9), 0);
        }
        w.started = true;
        let (revs, wait) = (before.map_or(0.12, |e| e.revs), if cranks { 16 } else { 0 });
        let Some(sound) = play(host, &format!("jollymod:car.engine_{}", kind.sound), at, w.mine, 0.1, 0.6 + revs * 0.72, wait) else { return };
        w.engine = Some(Engine { sound, inside: w.mine, revs, age: -(wait as i32), volume: 0.1, pitch: 0.7 });
    }
    let Some(e) = &mut w.engine else { return };
    e.age += 1;
    if e.age < 0 {
        return;
    }
    let target = revs(c.gear, kind.gear_top(c.gear) as f32, w.speed.abs(), w.gas, w.slip.abs() > 0.12);
    e.revs += (target - e.revs) * if target < e.revs { 0.35 } else { 0.18 };
    e.pitch = 0.6 + e.revs * 0.72; // a deep idle, up to a little over the recording's own pitch at the red line
    e.volume = (0.35 + if w.gas { 0.15 } else { 0.0 } + e.revs * 0.2).min(0.75) * (e.age as f32 / 8.0).min(1.0);
    e.sound.set_pitch(host, e.pitch);
    e.sound.fade(host, e.volume.max(0.01), 1);
    if !e.inside {
        e.sound.set_position(host, at);
    }
}

fn screech(host: &dyn ClientHost, w: &mut Watched, away: f64, ticks: u32) {
    let slip = w.slip.abs();
    let at = [w.at[0], w.at[1] + 0.2, w.at[2]];
    if slip >= SLIPS && away <= TYRES_HEARD && w.screech.as_ref().is_none_or(|s| s.inside != w.mine) {
        if let Some(old) = w.screech.take() {
            old.sound.stop(host);
        }
        w.screech = play(host, "jollymod:car.tire_screech", at, w.mine, 0.01, 0.85, 0).map(|sound| Screech { sound, inside: w.mine, volume: 0.01 });
    }
    let Some(s) = &mut w.screech else { return };
    let hard = ((slip - SLIPS) / (SLIDES - SLIPS)).clamp(0.0, 1.0);
    let target = if slip < SLIPS { 0.0 } else { 0.35 + 0.75 * hard };
    s.volume += (target - s.volume) * if target < s.volume { 0.3 } else { 0.5 };
    if target == 0.0 && s.volume < 0.03 {
        s.sound.stop(host);
        w.screech = None;
        return;
    }
    s.sound.set_pitch(host, 0.85 + 0.35 * hard + 0.05 * (ticks as f32 * 0.7).sin()); // it wavers as the tyres skip
    s.sound.fade(host, s.volume, 1);
    if !s.inside {
        s.sound.set_position(host, at);
    }
}

/// The dashboard at the bottom right, for everybody in the car.
pub fn hud(event: &mut RenderGuiPostEvent<'_>) {
    let lock = ALL.lock().unwrap();
    let Some(all) = lock.as_ref() else { return };
    let Some((w, c)) = all.cars.values().find(|w| w.mine).and_then(|w| Some((w, w.state?))) else { return };
    const W: f32 = 124.0;
    const H: f32 = 52.0;
    const GREY: u32 = 0xFFB0_B0B8;
    let g: &mut dyn DrawContext = &mut *event.draw;
    let [x, y] = [g.size()[0] - W - 6.0, g.size()[1] - H - 32.0];
    g.fill([x, y, W, H], 0xB010_1014);
    g.fill([x, y, W, 1.0], 0x60FF_FFFF);
    let speed = format!("{:.0}", w.speed.abs() * 72.0);
    g.text_scaled(&speed, [x + 6.0, y + 5.0], 0xFFFF_FFFF, true, 1.6);
    g.text_scaled("km/h", [x + 8.0 + g.text_width(&speed) * 1.6, y + 10.0], 0xFFA0_A0A8, false, 0.7);
    for (gear, name) in (-1..=5).zip(["R", "N", "1", "2", "3", "4", "5"]) {
        let gx = x + 58.0 + (gear + 1) as f32 * 9.0;
        let lit = match gear {
            -1 => 0xFFE0_453A,
            0 => 0xFFF2_C230,
            _ => 0xFF34_C759,
        };
        let on = gear == c.gear;
        g.fill([gx, y + 5.0, 8.0, 11.0], if on { lit } else { 0x40FF_FFFF });
        g.text(name, [gx + 4.0 - g.text_width(name) / 2.0, y + 7.0], if on { 0xFF00_0000 } else { GREY }, false);
    }
    if w.driving {
        g.text_scaled("scroll to shift", [x + 64.0, y + 18.0], 0xFF8E_8E93, false, 0.6);
    }
    let blink = all.ticks / 8 % 2 == 0;
    let fuel = match c.fuel {
        ..0.15 => if blink { 0xFFE0_453A } else { 0xFF8A_2A24 },
        ..0.35 => 0xFFF2_C230,
        _ => 0xFF34_C759,
    };
    let health = 1.0 - c.wear;
    let body = if c.wrecked() { 0xFFE0_453A } else if health < 0.4 { 0xFFFF_8A1F } else { 0xFF3A_A0FF };
    let mut bar = |label: &str, at: f32, part: f32, colour: u32, says: String| {
        let (bx, bw) = (x + 30.0, W - 66.0);
        g.text_scaled(label, [x + 6.0, at + 1.0], GREY, false, 0.7);
        g.fill([bx, at, bw, 7.0], 0xFF2A_2A30);
        g.fill([bx, at, (bw * part.clamp(0.0, 1.0)).round(), 7.0], colour);
        g.text_scaled(&says, [bx + bw + 4.0, at + 1.0], colour, false, 0.7);
    };
    bar("FUEL", y + 27.0, c.fuel, fuel, format!("{:.0}%", c.fuel * 100.0));
    bar("CAR", y + 39.0, health, body, if c.wrecked() { "WRECK".into() } else { format!("{:.0}%", health * 100.0) });
    let words = if c.wrecked() { "Take it to a mechanic to fix it" } else if c.fuel <= 0.0 { "OUT OF FUEL: right-click it with coal" } else { return };
    g.text_scaled(words, [x + W - g.text_width(words) * 0.7, y - 8.0], 0xFFFF_6B60, true, 0.7);
}

/// A part that broke off, on its way or lying about.
struct Piece {
    /// The car and the part, and whether it is that car's simple mesh from afar.
    kind: usize,
    part: usize,
    yaw: f32,
    at: [f64; 3],
    before: [f64; 3],
    velocity: [f64; 3],
    /// Degrees about x or z (see `on_side`), and about y: now, a tick ago, and per tick.
    turn: [f32; 2],
    turned: [f32; 2],
    spin: [f32; 2],
    age: u32,
}

/// How long the parts lie there, in ticks.
const LIES: u32 = 600;

/// Wheels and doors stand upright on the car: they tumble sideways, until they lie down.
fn on_side(part: usize) -> bool {
    car::is_wheel(part) || part == car::DOOR_L || part == car::DOOR_R
}

fn about(spread: f64) -> f64 {
    (dice() + dice() + dice() + dice() - 2.0) * 1.7 * spread
}

fn break_off(host: &mut dyn ClientHost, kind: usize, part: usize, w: &Watched, yaw: f32) -> Option<Piece> {
    if part == car::GLASS {
        // the glass shatters rather than flying off whole
        let bits = ParticleOptions::block(particle("block").ty, "minecraft:block/glass".into(), 0xFFFFFF);
        for _ in 0..30 {
            let at = [w.at[0] + about(0.6), w.at[1] + 1.0 + dice() * 0.4, w.at[2] + about(0.6)];
            host.add_particle(&bits, at, [about(0.1), 0.15, about(0.1)]);
        }
    }
    let [cx, cy, cz] = car_mesh::car(KINDS[kind % KINDS.len()].id)?.centres[part];
    if [cx, cy, cz] == [0.0; 3] {
        return None; // this car has no such part
    }
    let off = Mat::ONE.y(-yaw.to_radians()).point([-cx, cy, -cz]).map(f64::from);
    let far = off[0].hypot(off[2]).max(0.1);
    let (s, c) = (yaw as f64).to_radians().sin_cos();
    let speed = w.speed as f64;
    let out = 0.15 + dice() * 0.2 + speed.abs() * 0.2;
    let heave = if part == car::GLASS { 0.1 } else { 0.25 + dice() * 0.25 + speed.abs() * 0.3 };
    let at = std::array::from_fn(|k| w.at[k] + off[k]);
    let roll = (dice() - 0.5) as f32 * if car::is_wheel(part) { 15.0 } else { 50.0 };
    Some(Piece {
        kind: kind % KINDS.len(),
        part,
        yaw,
        at,
        before: at,
        velocity: [-s * speed * 0.6 + off[0] / far * out + about(0.05), heave, c * speed * 0.6 + off[2] / far * out + about(0.05)],
        turn: [0.0; 2],
        turned: [0.0; 2],
        spin: [roll, (dice() - 0.5) as f32 * 40.0],
        age: 0,
    })
}

impl Piece {
    fn tick(&mut self, host: &mut dyn ClientHost, level: LevelRef) -> bool {
        self.age += 1;
        if self.age < 40 && self.age % 4 == 0 {
            host.add_particle(&particle("smoke"), [self.at[0], self.at[1] + 0.1, self.at[2]], [0.0, 0.02, 0.0]);
        }
        let host = &*host;
        self.step(|b| level.has_collisions(host, b).unwrap_or(true));
        self.age <= LIES
    }

    /// One tick of falling and tumbling; `solid` tells whether a box has something in it.
    fn step(&mut self, solid: impl Fn([f64; 6]) -> bool) {
        (self.before, self.turned) = (self.at, self.turn);
        self.velocity[1] -= 0.05;
        let mut hit = [false; 3];
        for k in [1, 0, 2] {
            // in small steps, so that it does not go through anything
            let steps = (self.velocity[k].abs() / 0.2).ceil().max(1.0);
            for _ in 0..steps as u32 {
                let mut to = self.at;
                to[k] += self.velocity[k] / steps;
                if solid([to[0] - 0.2, to[1], to[2] - 0.2, to[0] + 0.2, to[1] + 0.2, to[2] + 0.2]) {
                    hit[k] = true;
                    break;
                }
                self.at = to;
            }
        }
        if hit[1] {
            let falls = self.velocity[1] < 0.0;
            self.velocity = [self.velocity[0] * 0.6, if self.velocity[1].abs() > 0.15 { -self.velocity[1] * 0.35 } else { 0.0 }, self.velocity[2] * 0.6];
            if falls {
                self.spin = self.spin.map(|s| s * 0.5);
                // it comes to rest lying flat (or on its side, for a wheel or a door)
                let rest = if on_side(self.part) { 90.0 } else { 0.0 };
                if self.spin[0].abs() < 2.0 {
                    self.turn[0] += (((self.turn[0] - rest) / 180.0).round() * 180.0 + rest - self.turn[0]) * 0.3;
                }
            }
        }
        if hit[0] || hit[2] {
            (self.velocity[0], self.velocity[2]) = (self.velocity[0] * -0.3, self.velocity[2] * -0.3);
        }
        for k in 0..2 {
            self.turn[k] += self.spin[k];
        }
    }
}

/// Draws the parts that broke off.
pub fn draw(host: &dyn ClientHost, event: &mut RenderLevelStageEvent<'_>) {
    if event.stage != RenderLevelStage::AfterOpaqueBlocks {
        return;
    }
    let (lock, partial) = (ALL.lock().unwrap(), event.view.partial_tick);
    let (Some(all), Some(level)) = (lock.as_ref(), here(host)) else { return };
    for p in &all.debris {
        let at: [f64; 3] = std::array::from_fn(|k| p.before[k] + (p.at[k] - p.before[k]) * partial as f64);
        let away = distance(at, event.view.camera);
        let name = KINDS[p.kind].id.to_string() + if away > 8.0 { "_far" } else { "" };
        let Some(mesh) = car_mesh::car(&name).filter(|_| away < 96.0) else { continue };
        let [tumble, turn] = [0, 1].map(|k| lerp(partial, p.turned[k], p.turn[k]).to_radians());
        let [x, y, z] = mesh.centres[p.part];
        let m = Mat::ONE.translate(0.0, if car::is_wheel(p.part) { 0.16 } else { 0.08 }, 0.0).y(turn - wrap(p.yaw).to_radians());
        let m = if on_side(p.part) { m.z(tumble) } else { m.x(tumble) }.y(std::f32::consts::PI).translate(-x, -y, -z);
        let place: [f32; 12] = std::array::from_fn(|i| m.0[i / 4][i % 4]);
        let spot = [at[0], at[1] + 0.3, at[2]].map(|v| v.floor() as i32);
        let light = |layer| level.brightness(host, layer, spot).unwrap_or(15).clamp(0, 15) as u8;
        let Some(light) = LightCoords::new(light(LightLayer::Block), light(LightLayer::Sky)) else { continue };
        for glow in ["", "g"] {
            let bent = car_mesh::baked(&format!("{name}/{}{glow}d", p.part)).or_else(|| car_mesh::baked(&format!("{name}/{}{glow}", p.part)));
            if let Some(model) = bent {
                // more parts than one view takes: the rest stay unseen
                let _ = event.draw.draw_model_instances(model, &[ModelInstance::new(at, place, 0xFFFF_FFFF, light, Overlay::NONE)]);
            }
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_wheel_bounces_and_comes_to_rest_on_its_side() {
        let mut p = Piece {
            kind: 0, part: car::WHEEL_FL, yaw: 0.0, at: [0.5, 1.0, 0.5], before: [0.0; 3], velocity: [0.3, 0.4, 0.0], turn: [0.0; 2], turned: [0.0; 2], spin: [7.0, 15.0], age: 0,
        };
        for _ in 0..200 {
            p.step(|b| b[1] < 0.0 || b[3] > 2.0); // the ground at 0, a wall at x = 2
        }
        assert!(p.at[1] >= 0.0 && p.at[1] < 0.25 && p.at[0] < 1.8 && p.velocity[0].abs() < 0.01, "{:?}", p.at);
        assert!((wrap(p.turn[0]).abs() - 90.0).abs() < 2.0, "{:?}", p.turn);
    }

    #[test]
    fn shifting_up_drops_the_revs() {
        assert!(revs(2, 0.8, 0.4, true, false) < revs(1, 0.4, 0.4, true, false));
        assert!(revs(0, 0.0, 0.0, false, false) < 0.2 && revs(1, 0.4, 0.4, true, true) <= 1.0);
    }
}
