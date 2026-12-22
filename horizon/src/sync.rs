//! What the server tells the clients about an entity, as synced attachments.
use mod_api::{AttachmentCodec, AttachmentError, AttachmentType, Compound, Tag};

/// What a monster is doing with its whole body (`pose::Move`), and a number that changes each time it starts something.
#[derive(Clone, Copy, Default, PartialEq, Debug)]
pub struct Act {
    pub what: i32,
    pub count: i32,
}

pub static ACT: AttachmentType<Act> = AttachmentType {
    namespace: "jollymod",
    name: "act",
    default: Act::default,
    codec: Some(AttachmentCodec {
        encode: |a| Ok([("what".into(), Tag::Int(a.what)), ("count".into(), Tag::Int(a.count))].into()),
        decode: |c| Ok(Act { what: int(c, "what")?, count: int(c, "count")? }),
    }),
    copy_on_death: false,
    sync: true,
};

/// A car, as everybody sees it.
#[derive(Clone, Copy, PartialEq, Debug)]
pub struct CarState {
    /// Which car: an index into `car::KINDS`, or -1 for one that has not been given a kind yet.
    pub kind: i32,
    /// -1 = R, 0 = N, 1 to 5.
    pub gear: i32,
    /// 0 to 1.
    pub fuel: f32,
    /// 0 = like new, 1 = wrecked.
    pub wear: f32,
    /// Bits of the parts that broke off, and shifted by 14 those that are bent and loose.
    pub lost: i32,
    /// 1 a police car, 2 with its lights on.
    pub police: i32,
    /// One of the cars that come and go on the roads: nobody's yet.
    pub traffic: bool,
    pub tumbling: bool,
    /// How far it leans to its right and lifts its nose (degrees), and how far the body is above the entity.
    pub flip: f32,
    pub nose: f32,
    pub ride: f32,
    /// How far the front wheels are turned, in degrees.
    pub steer: f32,
}

impl CarState {
    pub const NEW: CarState = CarState {
        kind: -1, gear: 1, fuel: 1.0, wear: 0.0, lost: 0, police: 0, traffic: false, tumbling: false, flip: 0.0, nose: 0.0, ride: 0.0, steer: 0.0,
    };
}

pub static CAR: AttachmentType<CarState> = AttachmentType {
    namespace: "jollymod",
    name: "car",
    default: || CarState::NEW,
    codec: Some(AttachmentCodec {
        encode: |c| {
            let whole = [("kind", c.kind), ("gear", c.gear), ("lost", c.lost), ("police", c.police), ("traffic", c.traffic as i32), ("tumbling", c.tumbling as i32)];
            let real = [("fuel", c.fuel), ("wear", c.wear), ("flip", c.flip), ("nose", c.nose), ("ride", c.ride), ("steer", c.steer)];
            Ok(whole.iter().map(|&(k, v)| (k.into(), Tag::Int(v))).chain(real.iter().map(|&(k, v)| (k.into(), Tag::Float(v.to_bits())))).collect())
        },
        decode: |c| {
            Ok(CarState {
                kind: int(c, "kind")?,
                gear: int(c, "gear")?.clamp(-1, 5),
                fuel: real(c, "fuel")?.clamp(0.0, 1.0),
                wear: real(c, "wear")?.clamp(0.0, 1.0),
                lost: int(c, "lost")?,
                police: int(c, "police")?,
                traffic: int(c, "traffic")? != 0,
                tumbling: int(c, "tumbling")? != 0,
                flip: real(c, "flip")?,
                nose: real(c, "nose")?,
                ride: real(c, "ride")?,
                steer: real(c, "steer")?,
            })
        },
    }),
    copy_on_death: false,
    sync: true,
};

fn int(c: &Compound, key: &str) -> Result<i32, AttachmentError> {
    match c.get(&key.into()) {
        Some(Tag::Int(v)) => Ok(*v),
        _ => Err(AttachmentError::Decode),
    }
}

fn real(c: &Compound, key: &str) -> Result<f32, AttachmentError> {
    match c.get(&key.into()) {
        Some(&Tag::Float(v)) if f32::from_bits(v).is_finite() => Ok(f32::from_bits(v)),
        _ => Err(AttachmentError::Decode),
    }
}

/// Which villager drives: 0 to 2 an outfit, 3 the police, 4 a road rager.
pub static LOOK: AttachmentType<i32> = AttachmentType {
    namespace: "jollymod",
    name: "look",
    default: || 0,
    codec: Some(AttachmentCodec { encode: |l| Ok([("look".into(), Tag::Int(*l))].into()), decode: |c| int(c, "look") }),
    copy_on_death: false,
    sync: true,
};
