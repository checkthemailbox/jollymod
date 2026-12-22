//! Ad and tracker blocking on every page of the phone and TV browsers, with the filter lists uBlock Origin uses (AdBlock of
//! the Fabric version): network filters stop requests, and cosmetic filters hide what is left on the page.
//! shortcut: no scriptlets, procedural cosmetic filters or regex filters; add them if sites get past this
use std::collections::{HashMap, HashSet};

pub const CDN: &str = "https://ublockorigin.github.io/uAssetsCDN/";
pub const LISTS: [&str; 7] = [
    "filters/filters.min.txt",
    "filters/badware.min.txt",
    "filters/privacy.min.txt",
    "filters/unbreak.min.txt",
    "filters/quick-fixes.min.txt",
    "thirdparties/easylist.txt",
    "thirdparties/easyprivacy.txt",
];

const SCRIPT: u16 = 1;
const IMAGE: u16 = 2;
const CSS: u16 = 4;
const XHR: u16 = 8;
const FRAME: u16 = 16;
const MEDIA: u16 = 32;
const FONT: u16 = 64;
const OBJECT: u16 = 128;
const PING: u16 = 256;
const OTHER: u16 = 512;
const ALL: u16 = 1023;

/// The type of a request as the lists name it.
fn listed(name: &str) -> Option<u16> {
    Some(match name {
        "script" => SCRIPT,
        "image" => IMAGE,
        "stylesheet" | "css" => CSS,
        "xmlhttprequest" | "xhr" => XHR,
        "subdocument" | "frame" => FRAME,
        "media" => MEDIA,
        "font" => FONT,
        "object" => OBJECT,
        "ping" | "beacon" => PING,
        "other" => OTHER,
        _ => return None,
    })
}

/// The type of a request as Chromium names it.
fn asked(name: &str) -> u16 {
    match name {
        "Document" => FRAME,
        "Stylesheet" => CSS,
        "Image" => IMAGE,
        "Media" => MEDIA,
        "Font" => FONT,
        "Script" => SCRIPT,
        "XHR" | "Fetch" => XHR,
        "Ping" | "CSPViolationReport" => PING,
        _ => OTHER,
    }
}

/// The host of an http(s) address, or nothing.
pub fn host(url: &str) -> String {
    let Some((_, rest)) = url.split_once("://").filter(|(s, _)| s.eq_ignore_ascii_case("http") || s.eq_ignore_ascii_case("https")) else { return String::new() };
    let host = rest.split(['/', '?', '#']).next().unwrap_or_default();
    let host = host.rsplit('@').next().unwrap_or_default();
    let host = if host.ends_with(']') { host } else { host.rsplit_once(':').map_or(host, |h| h.0) };
    host.to_ascii_lowercase()
}

/// The part of a host nobody owns: "co.uk" of "a.b.co.uk".
/// shortcut: a guess from the shape of the name, not the public list of such endings
fn ending(host: &str) -> Option<&str> {
    let mut dots = host.rmatch_indices('.').map(|d| d.0);
    let last = dots.next()?;
    if host[last + 1..].bytes().all(|b| b.is_ascii_digit()) {
        return None; // an address of numbers
    }
    let second = dots.next().map_or(0, |d| d + 1);
    let known = ["co", "com", "org", "net", "gov", "ac", "edu", "or", "ne", "go"].contains(&&host[second..last]);
    Some(if host.len() - last == 3 && known && second > 0 { &host[second..] } else { &host[last + 1..] })
}

/// The part of a host that somebody owns: "b.co.uk" of "a.b.co.uk".
fn site(host: &str) -> &str {
    let Some(end) = ending(host) else { return host };
    let before = host.len() - end.len();
    host[..before.saturating_sub(1)].rfind('.').map_or(host, |d| &host[d + 1..])
}

/// How a filter may name a host: itself, every parent domain, and each with any ending ("google.*").
fn names(host: &str) -> Vec<String> {
    let mut names = Vec::new();
    let end = ending(host).map(|e| format!(".{e}"));
    let mut h = host;
    loop {
        names.push(h.to_string());
        if let Some(start) = end.as_ref().and_then(|e| h.strip_suffix(e.as_str())) {
            names.push(format!("{start}.*"));
        }
        let Some((_, rest)) = h.split_once('.') else { return names };
        h = rest;
    }
}

/// A network filter. The pattern still has its "*" and "^"; `domain` means it began with "||".
struct Rule {
    pattern: Box<[u8]>,
    domain: bool,
    start: bool,
    end: bool,
    important: bool,
    types: u16,
    /// 1 for the site's own requests only, 3 for those of others.
    party: u8,
    on: Box<[Box<str>]>,
    off: Box<[Box<str>]>,
}

/// A request, taken apart once for all filters.
struct Request<'a> {
    url: &'a [u8],
    host: std::ops::Range<usize>,
    page: Vec<String>,
    third: bool,
    kind: u16,
}

impl Rule {
    fn matches(&self, r: &Request) -> bool {
        let any = |domains: &[Box<str>]| domains.iter().any(|d| r.page.iter().any(|n| **n == **d));
        if self.types & r.kind == 0 || self.party != 0 && r.third != (self.party == 3) || !self.on.is_empty() && !any(&self.on) || any(&self.off) {
            return false;
        }
        if self.start {
            self.glob(0, r.url, 0)
        } else if self.domain {
            r.host.clone().any(|i| (i == r.host.start || r.url[i - 1] == b'.') && self.glob(0, r.url, i))
        } else {
            (0..=r.url.len()).any(|i| self.glob(0, r.url, i))
        }
    }

    fn glob(&self, from: usize, url: &[u8], mut u: usize) -> bool {
        for p in from..self.pattern.len() {
            let c = self.pattern[p];
            if c == b'*' {
                return (u..=url.len()).any(|i| self.glob(p + 1, url, i));
            }
            let Some(&at) = url.get(u) else { return c == b'^' && p + 1 == self.pattern.len() };
            if if c == b'^' { at.is_ascii_alphanumeric() || b"_-.%".contains(&at) } else { c != at } {
                return false;
            }
            u += 1;
        }
        !self.end || u == url.len()
    }

    /// The longest word that every address the filter matches must contain; empty if there is none.
    fn word(&self) -> &str {
        let (p, mut best, mut i) = (&self.pattern, 0..0, 0);
        while i < p.len() {
            let from = i;
            while i < p.len() && letter(p[i]) {
                i += 1;
            }
            let whole = if from > 0 { p[from - 1] != b'*' } else { self.domain || self.start } && if i < p.len() { p[i] != b'*' } else { self.end };
            if whole && i - from > best.len() {
                best = from..i;
            }
            i += 1;
        }
        std::str::from_utf8(&p[best]).unwrap_or_default()
    }
}

fn letter(c: u8) -> bool {
    c.is_ascii_lowercase() || c.is_ascii_digit()
}

/// Network filters by such a word, so that a request is compared with few of them.
#[derive(Default)]
struct Index(HashMap<Box<str>, Vec<Rule>>);

impl Index {
    fn add(&mut self, rule: Rule) {
        self.0.entry(rule.word().into()).or_default().push(rule);
    }

    fn find(&self, words: &HashSet<&str>, r: &Request, important: bool) -> Option<&Rule> {
        words.iter().filter_map(|w| self.0.get(*w)).flatten().find(|rule| (!important || rule.important) && rule.matches(r))
    }
}

#[derive(Default)]
pub struct Filters {
    block: Index,
    allow: Index,
    generic: HashSet<Box<str>>,
    hide: HashMap<Box<str>, Vec<Box<str>>>,
    show: HashMap<Box<str>, Vec<Box<str>>>,
    /// Sites where generic cosmetic filters, or all of them, are off.
    no_generic: HashSet<Box<str>>,
    no_hiding: HashSet<Box<str>>,
}

const UNSUPPORTED: [&str; 17] = [
    "+js(", ":-abp-", ":has-text", ":matches-", ":upward", ":xpath", ":remove", ":style", ":nth-ancestor", ":min-text", ":watch-attr", ":others", ":if(", ":if-not", ":shadow", ":contains",
    ":trusted-",
];

impl Filters {
    /// Whether a page's request is to be stopped. `kind` is Chromium's name for what it is for.
    pub fn blocks(&self, address: &str, page: &str, kind: &str) -> bool {
        let host = host(address);
        let url = address.to_ascii_lowercase();
        let Some(at) = url.find("//").and_then(|s| Some(s + 2 + url[s + 2..].find(&host)?)).filter(|_| !host.is_empty()) else { return false };
        let words: HashSet<&str> = url.split(|c: char| !(c.is_ascii_lowercase() || c.is_ascii_digit())).chain([""]).collect();
        let third = page.is_empty() || site(&host) != site(page);
        let request = Request { url: url.as_bytes(), host: at..at + host.len(), page: if page.is_empty() { Vec::new() } else { names(page) }, third, kind: asked(kind) };
        let Some(rule) = self.block.find(&words, &request, false) else { return false };
        rule.important || self.allow.find(&words, &request, false).is_none() || self.block.find(&words, &request, true).is_some()
    }

    /// The style that hides ads on a site.
    pub fn css(&self, host: &str, main: bool) -> String {
        let names = names(host);
        let named = |set: &HashSet<Box<str>>| names.iter().any(|n| set.contains(n.as_str()));
        if host.is_empty() || named(&self.no_hiding) {
            return String::new();
        }
        let of = |map: &HashMap<Box<str>, Vec<Box<str>>>| names.iter().filter_map(|n| map.get(n.as_str())).flatten().cloned().collect::<HashSet<_>>();
        let (shown, mut hidden) = (of(&self.show), of(&self.hide));
        if main && !named(&self.no_generic) {
            hidden.extend(self.generic.iter().cloned());
        }
        // one rule each: a selector this Chromium doesn't know must not take others down with it
        hidden.iter().filter(|s| !shown.contains(*s)).map(|s| format!("{s}{{display:none!important}}\n")).collect()
    }

    pub fn read(&mut self, list: &str) {
        let mut skipping: Vec<bool> = Vec::new();
        let holds = |what: &str| ["env_chromium", "ext_ublock", "cap_user_stylesheet"].contains(&what);
        for line in list.lines().map(str::trim) {
            if let Some(what) = line.strip_prefix("!#if ") {
                let what = what.trim();
                skipping.push(what.strip_prefix('!').map_or_else(|| !holds(what), holds));
            } else if line.starts_with("!#else") {
                if let Some(last) = skipping.last_mut() {
                    *last = !*last;
                }
            } else if line.starts_with("!#endif") {
                skipping.pop();
            } else if !line.is_empty() && !line.starts_with(['!', '[']) && !skipping.contains(&true) {
                match line.find('#').map(|mark| line.split_at(mark)) {
                    Some((sites, rest)) if rest.starts_with("#@#") => self.cosmetic(sites, &rest[3..], true),
                    Some((sites, rest)) if rest.starts_with("##") => self.cosmetic(sites, &rest[2..], false),
                    Some((sites, rest)) if rest.starts_with("#?#") => self.cosmetic(sites, &rest[3..], false),
                    Some((_, rest)) if rest.starts_with("#$") || rest.starts_with("#%") || rest.starts_with("#@") => {}
                    _ => _ = self.network(line),
                }
            }
        }
    }

    fn cosmetic(&mut self, sites: &str, selector: &str, exception: bool) {
        if selector.is_empty() || selector.starts_with('^') || selector.contains('{') || UNSUPPORTED.iter().any(|u| selector.contains(u)) {
            return;
        }
        let mut somewhere = false;
        for d in sites.split(',').filter(|d| !d.is_empty()) {
            let (not, name) = d.strip_prefix('~').map_or((false, d), |d| (true, d));
            somewhere |= !not;
            let map = if not != exception { &mut self.show } else { &mut self.hide };
            map.entry(name.into()).or_default().push(selector.into());
        }
        if exception {
            if sites.is_empty() {
                self.generic.remove(selector);
            }
        } else if !somewhere {
            self.generic.insert(selector.into());
        }
    }

    /// None if the filter is not for single requests, or of a kind that is not known here.
    fn network(&mut self, line: &str) -> Option<()> {
        let line = line.to_ascii_lowercase();
        let (exception, mut pattern) = line.strip_prefix("@@").map_or((false, line.as_str()), |p| (true, p));
        let (mut types, mut not_types, mut party, mut important) = (0, 0, 0, false);
        let (mut on, mut off): (Vec<Box<str>>, Vec<Box<str>>) = Default::default();
        let mut unhide = None;
        let option = |o: &str| {
            let name = o.strip_prefix('~').unwrap_or(o).split('=').next().unwrap_or_default();
            !name.is_empty() && name.bytes().all(|b| letter(b) || b == b'_' || b == b'-')
        };
        if let Some((before, options)) = pattern.rsplit_once('$').filter(|(_, o)| o.split(',').all(option)) {
            pattern = before;
            for o in options.split(',') {
                let (not, name) = o.strip_prefix('~').map_or((false, o), |o| (true, o));
                if let Some(kind) = listed(name) {
                    *if not { &mut not_types } else { &mut types } |= kind;
                    continue;
                }
                match name {
                    "third-party" | "3p" => party = if not { 1 } else { 3 },
                    "first-party" | "1p" => party = if not { 3 } else { 1 },
                    "important" => important = true,
                    "all" => types = ALL,
                    "generichide" | "ghide" if exception => unhide = Some(false),
                    "elemhide" | "ehide" if exception => unhide = Some(true),
                    "match-case" => {}
                    _ if name.starts_with("redirect=") || name.starts_with('_') => {}
                    _ => {
                        let sites = name.strip_prefix("domain=").or(name.strip_prefix("from="))?;
                        for d in sites.split('|') {
                            match d.strip_prefix('~') {
                                _ if d.starts_with('/') => return None,
                                Some(d) => off.push(d.into()),
                                None => on.push(d.into()),
                            }
                        }
                    }
                }
            }
        }
        if let Some(all) = unhide {
            let site = pattern.strip_prefix("||")?.trim_end_matches(['^', '|', '/']);
            if site.bytes().all(|b| letter(b) || b".*-".contains(&b)) {
                if all { &mut self.no_hiding } else { &mut self.no_generic }.insert(site.into());
            }
            return Some(());
        }
        if pattern.len() > 1 && pattern.starts_with('/') && pattern.ends_with('/') && pattern.contains(['\\', '[', '(', '|', '+', '$', '?', '{']) {
            return None; // a regular expression
        }
        let domain = pattern.starts_with("||");
        let start = !domain && pattern.starts_with('|');
        let end = pattern.len() > 2 && pattern.ends_with('|');
        pattern = &pattern[if domain { 2 } else { start as usize }..pattern.len() - end as usize];
        if !end {
            pattern = pattern.trim_end_matches('*');
        }
        if !domain && !start {
            pattern = pattern.trim_start_matches('*');
        }
        if pattern.is_empty() && on.is_empty() {
            return None; // would block everything everywhere
        }
        if types == 0 {
            types = ALL & !not_types;
        }
        let rule = Rule { pattern: pattern.as_bytes().into(), domain, start, end, important, types, party, on: on.into(), off: off.into() };
        if exception { &mut self.allow } else { &mut self.block }.add(rule);
        Some(())
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn filters_do_as_ublock_says() {
        let mut f = Filters::default();
        f.read(
            "! a comment\n||ads.example^$third-party\n/banner/*/img^\n@@||ads.example/ok.js$script\n||tracker.test^$image,domain=news.site|~a.news.site\n\
             !#if env_firefox\n||good.test^\n!#endif\n||evil.test^$important\n@@||evil.test^\n##.ad-box\nnews.site##.promo\nnews.site#@#.ad-box\n@@||plain.site^$generichide\n\
             news.*##.wide\nx.com##div:has-text(ad)\n|https://exact.test/a|\n/^bad[0-9]+/$script\n",
        );
        assert!(f.blocks("https://cdn.ads.example/x.js", "news.site", "Script"));
        assert!(!f.blocks("https://cdn.ads.example/x.js", "ads.example", "Script"));
        assert!(!f.blocks("https://notads.example/x.js", "news.site", "Script"));
        assert!(!f.blocks("https://ads.example/ok.js", "news.site", "Script"));
        assert!(f.blocks("https://a.b/banner/12/img?x", "a.b", "Image"));
        assert!(f.blocks("https://tracker.test/p.gif", "www.news.site", "Image") && !f.blocks("https://tracker.test/p.gif", "a.news.site", "Image"));
        assert!(!f.blocks("https://good.test/", "x.com", "Script"));
        assert!(f.blocks("https://evil.test/", "x.com", "XHR"));
        assert!(f.blocks("https://exact.test/a", "x.com", "Image") && !f.blocks("https://exact.test/ab", "x.com", "Image"));
        assert_eq!(f.css("x.com", true), ".ad-box{display:none!important}\n");
        let news = f.css("www.news.site", true);
        assert!(news.contains(".promo") && news.contains(".wide") && !news.contains(".ad-box"));
        assert_eq!(f.css("plain.site", true), "");
        assert_eq!((site("a.b.co.uk"), site("www.google.com"), site("10.0.0.1")), ("b.co.uk", "google.com", "10.0.0.1"));
        assert_eq!(host("https://user@Example.com:8080/x"), "example.com");
    }
}
