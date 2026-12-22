//! The time on the player's own clock, which the standard library does not tell.
use std::time::{SystemTime, UNIX_EPOCH};

#[derive(Clone, Copy, Default, Debug, PartialEq)]
pub struct Local {
    pub year: i64,
    /// 1 to 12.
    pub month: u32,
    pub day: u32,
    /// 0 is Sunday.
    pub weekday: u32,
    pub hour: u32,
    pub minute: u32,
    pub second: u32,
}

pub const DAYS: [&str; 7] = ["Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"];
pub const MONTHS: [&str; 12] = ["January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"];

/// Milliseconds since 1970.
pub fn millis() -> u64 {
    SystemTime::now().duration_since(UNIX_EPOCH).map_or(0, |d| d.as_millis() as u64)
}

/// How far the player's clock is ahead of UTC, in seconds, at a moment in seconds since 1970.
#[cfg(unix)]
fn ahead(at: i64) -> i64 {
    /// `struct tm`, whose first nine fields are the same everywhere; what follows them is for the C library alone.
    #[repr(C)]
    struct Tm {
        fields: [i32; 9],
        rest: [u64; 8],
    }
    unsafe extern "C" {
        fn localtime_r(time: *const i64, out: *mut Tm) -> *mut Tm;
    }
    let mut tm = Tm { fields: [0; 9], rest: [0; 8] };
    // SAFETY: both pointers are to values that live through the call, and Tm is larger than every `struct tm`.
    if unsafe { localtime_r(&at, &mut tm) }.is_null() {
        return 0;
    }
    let [second, minute, hour, day, month, year, ..] = tm.fields.map(i64::from);
    days(year + 1900, month + 1, day) * 86400 + hour * 3600 + minute * 60 + second - at
}

#[cfg(windows)]
fn ahead(_: i64) -> i64 {
    #[link(name = "kernel32")]
    unsafe extern "system" {
        fn GetLocalTime(out: *mut [u16; 8]);
        fn GetSystemTime(out: *mut [u16; 8]);
    }
    let (mut here, mut utc) = ([0u16; 8], [0u16; 8]);
    // SAFETY: SYSTEMTIME is eight 16-bit numbers.
    unsafe {
        GetLocalTime(&mut here);
        GetSystemTime(&mut utc);
    }
    let seconds = |t: [u16; 8]| {
        let t = t.map(i64::from);
        days(t[0], t[1], t[3]) * 86400 + t[4] * 3600 + t[5] * 60 + t[6]
    };
    // the two are read a moment apart: whole quarters of an hour
    ((seconds(here) - seconds(utc)) as f64 / 900.0).round() as i64 * 900
}

/// Days from 1970 to a date (Howard Hinnant's days_from_civil).
pub fn days(year: i64, month: i64, day: i64) -> i64 {
    let y = if month <= 2 { year - 1 } else { year };
    let era = y.div_euclid(400);
    let of_era = y - era * 400;
    let of_year = (153 * (month + if month > 2 { -3 } else { 9 }) + 2) / 5 + day - 1;
    era * 146097 + of_era * 365 + of_era / 4 - of_era / 100 + of_year - 719468
}

pub fn at(millis: u64) -> Local {
    let utc = (millis / 1000) as i64;
    let here = utc + ahead(utc);
    civil(here)
}

fn civil(seconds: i64) -> Local {
    let (day, rest) = (seconds.div_euclid(86400), seconds.rem_euclid(86400) as u32);
    let z = day + 719468;
    let era = z.div_euclid(146097);
    let of_era = z - era * 146097;
    let year_of_era = (of_era - of_era / 1460 + of_era / 36524 - of_era / 146096) / 365;
    let of_year = of_era - (365 * year_of_era + year_of_era / 4 - year_of_era / 100);
    let m = (5 * of_year + 2) / 153;
    let month = if m < 10 { m + 3 } else { m - 9 };
    Local {
        year: year_of_era + era * 400 + (month <= 2) as i64,
        month: month as u32,
        day: (of_year - (153 * m + 2) / 5 + 1) as u32,
        weekday: (day + 4).rem_euclid(7) as u32,
        hour: rest / 3600,
        minute: rest / 60 % 60,
        second: rest % 60,
    }
}

pub fn now() -> Local {
    at(millis())
}

impl Local {
    pub fn days(&self) -> i64 {
        days(self.year, self.month as i64, self.day as i64)
    }

    /// `14:05`, or `2:05` on a clock of twelve hours.
    pub fn time(&self, whole_day: bool) -> String {
        if whole_day { format!("{:02}:{:02}", self.hour, self.minute) } else { format!("{}:{:02}", (self.hour + 11) % 12 + 1, self.minute) }
    }

    /// Seconds until the next Christmas; less than nothing on the day itself.
    pub fn to_christmas(&self) -> i64 {
        let now = self.days() * 86400 + (self.hour * 3600 + self.minute * 60 + self.second) as i64;
        let day = |year| days(year, 12, 25) * 86400;
        if now >= day(self.year) + 86400 { day(self.year + 1) - now } else { day(self.year) - now }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn dates_come_out_right() {
        let t = civil(days(2026, 12, 21) * 86400 + 3600 * 13 + 65);
        assert_eq!(t, Local { year: 2026, month: 12, day: 21, weekday: 1, hour: 13, minute: 1, second: 5 });
        assert_eq!((t.time(true), t.time(false)), ("13:01".into(), "1:01".into()));
        assert_eq!(t.to_christmas(), 4 * 86400 - 3600 * 13 - 65);
        assert_eq!(civil(days(2024, 2, 29) * 86400).day, 29);
        assert!(ahead(millis() as i64 / 1000).abs() <= 14 * 3600);
    }
}
