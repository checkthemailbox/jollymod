package dev.jolly.client.phone.web;

import com.google.common.net.InternetDomainName;
import com.google.gson.JsonPrimitive;
import dev.jolly.JollyMod;
import net.dimaskama.mcef.api.MCEFBrowser;
import net.fabricmc.loader.api.FabricLoader;
import org.cef.browser.CefBrowser;
import org.cef.browser.CefFrame;
import org.cef.handler.CefLoadHandlerAdapter;
import org.cef.handler.CefRequestHandlerAdapter;
import org.cef.handler.CefResourceRequestHandler;
import org.cef.handler.CefResourceRequestHandlerAdapter;
import org.cef.misc.BoolRef;
import org.cef.network.CefRequest;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Ad and tracker blocking on every page of the phone and TV browsers, with the filter lists uBlock Origin uses. The
 * extension itself can't run in an embedded Chromium, so this reads its lists: network filters cancel requests, and
 * cosmetic filters hide what is left on the page.
 * shortcut: no scriptlets, procedural cosmetic filters or regex filters; add them if sites get past this
 */
public final class AdBlock {
	private AdBlock() {}

	private static final String CDN = "https://ublockorigin.github.io/uAssetsCDN/";
	private static final String[] LISTS = {"filters/filters.min.txt", "filters/badware.min.txt", "filters/privacy.min.txt", "filters/unbreak.min.txt",
		"filters/quick-fixes.min.txt", "thirdparties/easylist.txt", "thirdparties/easyprivacy.txt"};
	private static final long MAX_AGE = Duration.ofDays(4).toMillis();

	private static final int SCRIPT = 1, IMAGE = 2, CSS = 4, XHR = 8, FRAME = 16, MEDIA = 32, FONT = 64, OBJECT = 128, PING = 256, OTHER = 512, ALL = 1023;
	private static final Map<String, Integer> TYPES = Map.ofEntries(Map.entry("script", SCRIPT), Map.entry("image", IMAGE), Map.entry("stylesheet", CSS),
		Map.entry("css", CSS), Map.entry("xmlhttprequest", XHR), Map.entry("xhr", XHR), Map.entry("subdocument", FRAME), Map.entry("frame", FRAME),
		Map.entry("media", MEDIA), Map.entry("font", FONT), Map.entry("object", OBJECT), Map.entry("ping", PING), Map.entry("beacon", PING), Map.entry("other", OTHER));
	private static final Pattern OPTIONS = Pattern.compile("~?[a-z0-9_-]+(=[^,]*)?(,~?[a-z0-9_-]+(=[^,]*)?)*");
	private static final Pattern UNSUPPORTED = Pattern.compile("\\+js\\(|:-abp-|:(has-text|matches-|upward|xpath|remove|style|nth-ancestor|min-text|watch-attr|others|if|if-not|shadow|contains)\\b");
	/** What holds for this browser in the lists' "!#if" lines. */
	private static final Set<String> TRUE = Set.of("env_chromium", "ext_ublock", "cap_user_stylesheet");

	private static final CefResourceRequestHandler CANCEL = new CefResourceRequestHandlerAdapter() {
		@Override
		public boolean onBeforeResourceLoad(CefBrowser browser, CefFrame frame, CefRequest request) {
			return true;
		}
	};

	private static volatile Filters filters = new Filters();
	private static boolean attached;

	/** Loads the lists in the background, and downloads them again when they are older than four days. */
	public static void init() {
		Thread.ofPlatform().daemon().name("Jolly ad blocker").start(() -> {
			Path dir = FabricLoader.getInstance().getConfigDir().resolve("jollymod-adblock");
			Filters loaded = new Filters();
			try (HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(15)).build()) {
				Files.createDirectories(dir);
				for (String list : LISTS) {
					Path file = dir.resolve(list.substring(list.indexOf('/') + 1));
					try {
						if (!Files.exists(file) || System.currentTimeMillis() - Files.getLastModifiedTime(file).toMillis() > MAX_AGE) download(http, list, file);
					} catch (Exception e) {
						JollyMod.LOG.warn("Could not download ad filters {}: {}", list, e.toString()); // the old copy still works
					}
					if (Files.exists(file)) loaded.read(Files.readAllLines(file));
				}
			} catch (Exception e) {
				JollyMod.LOG.warn("Ad filters failed to load", e);
			}
			filters = loaded;
		});
	}

	private static void download(HttpClient http, String list, Path file) throws Exception {
		Path part = file.resolveSibling(file.getFileName() + ".part");
		var response = http.send(HttpRequest.newBuilder(URI.create(CDN + list)).timeout(Duration.ofMinutes(2)).build(), HttpResponse.BodyHandlers.ofFile(part));
		if (response.statusCode() != 200) throw new java.io.IOException("HTTP " + response.statusCode());
		Files.move(part, file, StandardCopyOption.REPLACE_EXISTING);
	}

	/** MCEF shares one client between all its browsers, so this is needed only for the first one. */
	public static synchronized void attach(MCEFBrowser browser) {
		if (attached) return;
		attached = true;
		var client = browser.getCefBrowser().getClient();
		client.addRequestHandler(new CefRequestHandlerAdapter() {
			@Override
			public CefResourceRequestHandler getResourceRequestHandler(CefBrowser b, CefFrame frame, CefRequest request, boolean navigation, boolean download, String initiator, BoolRef disableDefault) {
				try {
					int type = type(request.getResourceType());
					if (type == 0) return null;
					String page = host(initiator);
					if (page.isEmpty()) page = host(request.getReferrerURL());
					if (page.isEmpty()) page = host(b.getURL());
					return filters.blocks(request.getURL(), page, type) ? CANCEL : null;
				} catch (RuntimeException e) {
					return null; // never break a page over a filter
				}
			}
		});
		client.addLoadHandler(new CefLoadHandlerAdapter() {
			@Override
			public void onLoadStart(CefBrowser b, CefFrame frame, CefRequest.TransitionType transition) {
				String host = host(frame.getURL());
				if (host.isEmpty()) return;
				String css = filters.css(host, frame.isMain());
				if (css.isEmpty()) return;
				// a constructed stylesheet, because a page's security policy may forbid <style>
				frame.executeJavaScript("(function(){try{var s=new CSSStyleSheet();s.replaceSync(" + new JsonPrimitive(css)
					+ ");document.adoptedStyleSheets=[...document.adoptedStyleSheets,s];}catch(e){}})();", "", 0);
			}
		});
	}

	private static int type(CefRequest.ResourceType type) {
		return switch (type) {
			case RT_MAIN_FRAME, RT_NAVIGATION_PRELOAD_MAIN_FRAME -> 0;
			case RT_SUB_FRAME, RT_NAVIGATION_PRELOAD_SUB_FRAME -> FRAME;
			case RT_STYLESHEET -> CSS;
			case RT_SCRIPT, RT_WORKER, RT_SHARED_WORKER, RT_SERVICE_WORKER -> SCRIPT;
			case RT_IMAGE, RT_FAVICON -> IMAGE;
			case RT_FONT_RESOURCE -> FONT;
			case RT_OBJECT, RT_PLUGIN_RESOURCE -> OBJECT;
			case RT_MEDIA -> MEDIA;
			case RT_XHR -> XHR;
			case RT_PING, RT_CSP_REPORT -> PING;
			default -> OTHER;
		};
	}

	/** The host of an http(s) address, or "". */
	private static String host(String url) {
		if (url == null || !url.startsWith("http://") && !url.startsWith("https://")) return "";
		int start = url.indexOf("//") + 2, end = start;
		while (end < url.length() && "/?#".indexOf(url.charAt(end)) < 0) end++;
		String host = url.substring(url.lastIndexOf('@', end) >= start ? url.lastIndexOf('@', end) + 1 : start, end);
		int port = host.lastIndexOf(':');
		return (port > 0 && !host.endsWith("]") ? host.substring(0, port) : host).toLowerCase(Locale.ROOT);
	}

	/** How a filter may name a host: itself, every parent domain, and each with any ending ("google.*"). */
	private static List<String> names(String host) {
		List<String> names = new ArrayList<>();
		String suffix = null;
		try {
			InternetDomainName end = InternetDomainName.from(host).publicSuffix();
			if (end != null) suffix = "." + end;
		} catch (IllegalArgumentException | IllegalStateException ignored) {} // an IP address
		for (String h = host; ; h = h.substring(h.indexOf('.') + 1)) {
			names.add(h);
			if (suffix != null && h.endsWith(suffix)) names.add(h.substring(0, h.length() - suffix.length()) + ".*");
			if (h.indexOf('.') < 0) return names;
		}
	}

	/** The part of a host that somebody owns: "a.b.co.uk" is "b.co.uk". */
	private static String site(String host) {
		try {
			return InternetDomainName.from(host).topPrivateDomain().toString();
		} catch (IllegalArgumentException | IllegalStateException e) {
			return host;
		}
	}

	/** A network filter. The pattern still has its "*" and "^"; domain means it began with "||". */
	private record Rule(String pattern, boolean domain, boolean start, boolean end, int types, int party, String[] on, String[] off, boolean important) {
		boolean matches(String url, int hostStart, int hostEnd, List<String> page, boolean third, int type) {
			if ((types & type) == 0 || party != 0 && third != (party == 3)) return false;
			if (on.length > 0 && !any(on, page) || off.length > 0 && any(off, page)) return false;
			if (start) return glob(0, url, 0);
			if (!domain) {
				for (int i = 0; i <= url.length(); i++) if (glob(0, url, i)) return true;
				return false;
			}
			for (int i = hostStart; i < hostEnd; i++) if ((i == hostStart || url.charAt(i - 1) == '.') && glob(0, url, i)) return true;
			return false;
		}

		private static boolean any(String[] domains, List<String> names) {
			for (String d : domains) if (names.contains(d)) return true;
			return false;
		}

		private boolean glob(int p, String url, int u) {
			for (; p < pattern.length(); p++, u++) {
				char c = pattern.charAt(p);
				if (c == '*') {
					for (int i = u; i <= url.length(); i++) if (glob(p + 1, url, i)) return true;
					return false;
				}
				if (u == url.length()) return c == '^' && p == pattern.length() - 1;
				char at = url.charAt(u);
				if (c == '^' ? Character.isLetterOrDigit(at) || "_-.%".indexOf(at) >= 0 : c != at) return false;
			}
			return !end || u == url.length();
		}
	}

	/** Network filters by a word that every address they match must contain, so that a request is compared with few of them. */
	private static final class Index {
		final Map<String, List<Rule>> byWord = new HashMap<>();

		void add(Rule rule) {
			byWord.computeIfAbsent(word(rule), w -> new ArrayList<>(1)).add(rule);
		}

		private static String word(Rule rule) {
			String p = rule.pattern, best = "";
			for (int i = 0; i < p.length(); i++) {
				int from = i;
				while (i < p.length() && letter(p.charAt(i))) i++;
				boolean whole = (from > 0 ? p.charAt(from - 1) != '*' : rule.domain || rule.start) && (i < p.length() ? p.charAt(i) != '*' : rule.end);
				if (whole && i - from > best.length()) best = p.substring(from, i);
			}
			return best; // "" when there is none: these are compared with every request
		}

		@org.jetbrains.annotations.Nullable Rule find(Collection<String> words, String url, int hostStart, int hostEnd, List<String> page, boolean third, int type, boolean importantOnly) {
			for (String word : words)
				for (Rule rule : byWord.getOrDefault(word, List.of()))
					if ((!importantOnly || rule.important) && rule.matches(url, hostStart, hostEnd, page, third, type)) return rule;
			return null;
		}
	}

	private static boolean letter(char c) {
		return c >= 'a' && c <= 'z' || c >= '0' && c <= '9';
	}

	private static final class Filters {
		private final Index block = new Index(), allow = new Index();
		private final Set<String> generic = new HashSet<>();
		private final Map<String, List<String>> hide = new HashMap<>(), show = new HashMap<>();
		/** Sites where generic cosmetic filters, or all of them, are off. */
		private final Set<String> noGeneric = new HashSet<>(), noHiding = new HashSet<>();

		boolean blocks(String address, String pageHost, int type) {
			String host = host(address);
			if (host.isEmpty()) return false;
			String url = address.toLowerCase(Locale.ROOT);
			int hostStart = url.indexOf(host, url.indexOf("//") + 2), hostEnd = hostStart + host.length();
			Set<String> words = new HashSet<>();
			words.add("");
			for (int i = 0; i < url.length(); i++) {
				int from = i;
				while (i < url.length() && letter(url.charAt(i))) i++;
				if (i > from) words.add(url.substring(from, i));
			}
			List<String> page = pageHost.isEmpty() ? List.of() : names(pageHost);
			boolean third = !site(host).equals(site(pageHost));
			Rule rule = block.find(words, url, hostStart, hostEnd, page, third, type, false);
			if (rule == null) return false;
			return rule.important || allow.find(words, url, hostStart, hostEnd, page, third, type, false) == null
				|| block.find(words, url, hostStart, hostEnd, page, third, type, true) != null;
		}

		String css(String host, boolean main) {
			List<String> names = names(host);
			if (names.stream().anyMatch(noHiding::contains)) return "";
			Set<String> shown = new HashSet<>(), selectors = new HashSet<>();
			for (String name : names) {
				shown.addAll(show.getOrDefault(name, List.of()));
				selectors.addAll(hide.getOrDefault(name, List.of()));
			}
			if (main && names.stream().noneMatch(noGeneric::contains)) selectors.addAll(generic);
			StringBuilder css = new StringBuilder();
			// one rule each: a selector this Chromium doesn't know must not take others down with it
			for (String s : selectors) if (!shown.contains(s)) css.append(s).append("{display:none!important}\n");
			return css.toString();
		}

		void read(List<String> lines) {
			var skipping = new ArrayDeque<Boolean>();
			for (String raw : lines) {
				String line = raw.strip();
				if (line.startsWith("!#if ")) {
					String what = line.substring(5).strip();
					skipping.push(what.startsWith("!") ? TRUE.contains(what.substring(1)) : !TRUE.contains(what));
				} else if (line.startsWith("!#else")) {
					if (!skipping.isEmpty()) skipping.push(!skipping.pop());
				} else if (line.startsWith("!#endif")) skipping.poll();
				else if (!line.isEmpty() && line.charAt(0) != '!' && line.charAt(0) != '[' && !skipping.contains(true)) {
					int mark = line.indexOf('#');
					if (mark >= 0 && line.startsWith("#@#", mark)) cosmetic(line.substring(0, mark), line.substring(mark + 3), true);
					else if (mark >= 0 && line.startsWith("##", mark)) cosmetic(line.substring(0, mark), line.substring(mark + 2), false);
					else if (mark >= 0 && line.startsWith("#?#", mark)) cosmetic(line.substring(0, mark), line.substring(mark + 3), false);
					else if (mark < 0 || !line.startsWith("#$", mark) && !line.startsWith("#%", mark) && !line.startsWith("#@", mark)) network(line);
				}
			}
		}

		private void cosmetic(String domains, String selector, boolean exception) {
			if (selector.isEmpty() || selector.charAt(0) == '^' || selector.indexOf('{') >= 0 || UNSUPPORTED.matcher(selector).find()) return;
			boolean somewhere = false;
			for (String d : domains.isEmpty() ? new String[0] : domains.split(",")) {
				boolean not = d.startsWith("~");
				somewhere |= !not;
				(not != exception ? show : hide).computeIfAbsent(not ? d.substring(1) : d, k -> new ArrayList<>(1)).add(selector);
			}
			if (exception) {
				if (domains.isEmpty()) generic.remove(selector);
			} else if (!somewhere) generic.add(selector);
		}

		private void network(String line) {
			boolean exception = line.startsWith("@@");
			String pattern = (exception ? line.substring(2) : line).toLowerCase(Locale.ROOT);
			int types = 0, notTypes = 0, party = 0;
			boolean important = false;
			List<String> on = new ArrayList<>(), off = new ArrayList<>();
			Set<String> unhide = null;
			int dollar = pattern.lastIndexOf('$');
			if (dollar >= 0 && OPTIONS.matcher(pattern.substring(dollar + 1)).matches()) {
				String options = pattern.substring(dollar + 1);
				pattern = pattern.substring(0, dollar);
				for (String option : options.split(",")) {
					boolean not = option.startsWith("~");
					String name = not ? option.substring(1) : option;
					Integer type = TYPES.get(name);
					if (type != null) {
						if (not) notTypes |= type;
						else types |= type;
					} else if (name.equals("third-party") || name.equals("3p")) party = not ? 1 : 3;
					else if (name.equals("first-party") || name.equals("1p")) party = not ? 3 : 1;
					else if (name.equals("important")) important = true;
					else if (name.equals("all")) types = ALL;
					else if (name.startsWith("domain=") || name.startsWith("from=")) {
						for (String d : name.substring(name.indexOf('=') + 1).split("\\|")) {
							if (d.startsWith("/")) return;
							if (d.startsWith("~")) off.add(d.substring(1));
							else on.add(d);
						}
					} else if (exception && (name.equals("generichide") || name.equals("ghide"))) unhide = noGeneric;
					else if (exception && (name.equals("elemhide") || name.equals("ehide"))) unhide = noHiding;
					else if (!name.startsWith("redirect=") && !name.equals("match-case") && !name.startsWith("_")) return; // not for single requests, or unknown
				}
			}
			if (unhide != null) {
				String site = pattern.replaceAll("^\\|\\||[\\^|/]+$", "");
				if (pattern.startsWith("||") && site.matches("[a-z0-9.*-]+")) unhide.add(site);
				return;
			}
			if (pattern.length() > 1 && pattern.startsWith("/") && pattern.endsWith("/") && pattern.matches(".*[\\\\\\[(|+$?{].*")) return; // a regular expression
			boolean domain = pattern.startsWith("||"), start = !domain && pattern.startsWith("|"), end = pattern.length() > 2 && pattern.endsWith("|");
			pattern = pattern.substring(domain ? 2 : start ? 1 : 0, pattern.length() - (end ? 1 : 0));
			if (!end) pattern = pattern.replaceAll("\\*+$", "");
			if (!domain && !start) pattern = pattern.replaceAll("^\\*+", "");
			if (pattern.isEmpty() && on.isEmpty()) return; // would block everything everywhere
			if (types == 0) types = ALL & ~notTypes;
			(exception ? allow : block).add(new Rule(pattern, domain, start, end, types, party, on.toArray(String[]::new), off.toArray(String[]::new), important));
		}
	}
}
