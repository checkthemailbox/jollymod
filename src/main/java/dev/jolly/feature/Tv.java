package dev.jolly.feature;

import com.mojang.brigadier.arguments.StringArgumentType;
import dev.jolly.JollyMod;
import dev.jolly.block.TvBlockEntity;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.io.InputStream;
import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/**
 * /tv play <link> and /tv stop, for the TV you are looking at.
 * YouTube links are reduced to the video id. Any other https link is fetched once by the server first,
 * and only accepted if it is a video file or a page with a video, video tag, player iframe or stream in it.
 */
public final class Tv {
	private Tv() {}

	// only the 11-character video id is kept: clients build the URL themselves
	private static final Pattern LINK = Pattern.compile("(?:youtube\\.com/(?:watch\\?(?:[^#]*&)?v=|shorts/|embed/|live/)|youtu\\.be/)([A-Za-z0-9_-]{11})");
	private static final Pattern BARE_ID = Pattern.compile("[A-Za-z0-9_-]{11}");
	// what a page with a playable video contains
	private static final Pattern PAGE_VIDEO = Pattern.compile(
		"<video[\\s>]|<source[^>]+type=[\"']?(?:video/|application/(?:x-mpegurl|vnd\\.apple\\.mpegurl|dash\\+xml))"
			+ "|property=[\"']og:video|name=[\"']twitter:player[\"']|<iframe[^>]+src=[\"'][^\"']*(?:player|embed|video)"
			+ "|\\.(?:mp4|webm|m3u8|mpd|mov|ogv)(?:[?\"'\\s]|$)", Pattern.CASE_INSENSITIVE);
	private static final int MAX_LINK = 512, MAX_PAGE = 2 << 20, MAX_REDIRECTS = 4;
	private static final HttpClient HTTP = HttpClient.newBuilder()
		.followRedirects(HttpClient.Redirect.NEVER) // each hop is checked by hand, see check()
		.connectTimeout(Duration.ofSeconds(5)).build();

	public static @Nullable String youtubeId(String link) {
		link = link.trim();
		if (BARE_ID.matcher(link).matches()) return link;
		Matcher m = LINK.matcher(link);
		return m.find() ? m.group(1) : null;
	}

	/** Stored in front of a link that is a video file itself (not a page), so clients wrap it in their own player page. */
	public static final String MEDIA = "media:";

	private record Check(@Nullable String problem, boolean media, URI uri) {
		Check(String problem) {
			this(problem, false, null);
		}
	}

	private static boolean isMedia(String contentType) {
		String type = contentType.toLowerCase(Locale.ROOT);
		return type.startsWith("video/") || type.contains("mpegurl") || type.contains("dash+xml");
	}

	/** Why a fetched response has no video, or null if it has one. */
	static @Nullable String noVideo(String contentType, String body) {
		String type = contentType.toLowerCase(Locale.ROOT);
		if (isMedia(type)) return null;
		if (type.startsWith("image/")) return "That link is a picture, not a video.";
		if (type.startsWith("audio/")) return "That link is audio only, not a video.";
		if (!type.startsWith("text/html") && !type.startsWith("application/xhtml")) return "That link isn't a video (it's " + type + ").";
		return PAGE_VIDEO.matcher(body).find() ? null : "No video found on that page.";
	}

	public static void init() {
		assert "dQw4w9WgXcQ".equals(youtubeId("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=10s"));
		assert "dQw4w9WgXcQ".equals(youtubeId("https://youtu.be/dQw4w9WgXcQ?si=abc"));
		assert youtubeId("https://evil.example/dQw4w9WgXcQ") == null;
		assert noVideo("video/mp4", "") == null;
		assert noVideo("text/html; charset=utf-8", "<meta property=\"og:video\" content=x>") == null;
		assert noVideo("text/html", "<p>hello</p>") != null;
		assert noVideo("image/png", "") != null;
		net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.registerGlobalReceiver(dev.jolly.net.Net.TvRemoteC2S.TYPE,
			(pkt, ctx) -> remote(ctx.player(), pkt.pos(), pkt.link().trim()));
		net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> lastRemote.remove(h.player.getUUID()));
		CommandRegistrationCallback.EVENT.register((d, ctx, env) -> d.register(literal("tv")
			.then(literal("play").then(argument("link", StringArgumentType.greedyString()).executes(c -> {
				CommandSourceStack src = c.getSource();
				TvBlockEntity tv = lookedAt(src.getPlayerOrException());
				if (tv == null) return fail(src, "Look at a TV (within 8 blocks) first.");
				return request(src, tv, StringArgumentType.getString(c, "link").trim());
			})))
			.then(literal("stop").executes(c -> {
				TvBlockEntity tv = lookedAt(c.getSource().getPlayerOrException());
				if (tv == null) return fail(c.getSource(), "Look at a TV (within 8 blocks) first.");
				tv.play("");
				c.getSource().sendSuccess(() -> Component.literal("📺 TV turned off."), false);
				return 1;
			}))));
	}

	/** Plays a link on the TV for everyone: YouTube straight away, other links once a video is found on them. */
	private static int request(CommandSourceStack src, TvBlockEntity tv, String link) {
		String id = youtubeId(link);
		if (id != null) return play(src, tv, id);
		URI uri = parse(link);
		if (uri == null) return fail(src, "That isn't a video link (use an http or https link).");
		src.sendSystemMessage(Component.literal("📺 Checking the link for a video…").withStyle(ChatFormatting.GRAY));
		CompletableFuture.supplyAsync(() -> check(uri)).thenAcceptAsync(r -> {
			if (tv.isRemoved()) return;
			if (r.problem() != null) fail(src, r.problem());
			else play(src, tv, (r.media() ? MEDIA : "") + r.uri());
		}, src.getServer());
		return 1;
	}

	private static final java.util.Map<java.util.UUID, Long> lastRemote = new java.util.HashMap<>();

	/** "Play on TV" / "Turn off" from the TV's own menu. The player must stand near that TV. */
	private static void remote(ServerPlayer p, BlockPos pos, String link) {
		if (link.length() > MAX_LINK || p.distanceToSqr(Vec3.atCenterOf(pos)) > 10 * 10) return;
		if (!(p.level().getBlockEntity(pos) instanceof TvBlockEntity tv)) return;
		long now = System.currentTimeMillis();
		Long last = lastRemote.put(p.getUUID(), now);
		if (last != null && now - last < 1000) return;
		CommandSourceStack src = p.createCommandSourceStack();
		if (link.isEmpty()) {
			tv.play("");
			src.sendSuccess(() -> Component.literal("📺 TV turned off."), false);
		} else {
			request(src, tv, link);
		}
	}

	private static int play(CommandSourceStack src, TvBlockEntity tv, String video) {
		tv.play(video);
		src.sendSuccess(() -> Component.literal("📺 Now playing on the TV.").withStyle(ChatFormatting.GREEN), false);
		return 1;
	}

	private static @Nullable URI parse(String link) {
		if (link.length() > MAX_LINK || link.chars().anyMatch(ch -> ch <= ' ')) return null;
		try {
			URI uri = new URI(link);
			String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
			return (scheme.equals("http") || scheme.equals("https")) && uri.getHost() != null && uri.getUserInfo() == null ? uri : null;
		} catch (Exception e) {
			return null;
		}
	}

	/** Fetches the link (off the server thread) and says why it can't be played, or null if it has a video. */
	private static Check check(URI uri) {
		try {
			for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
				// players must not be able to make the server probe its own network
				// shortcut: the HTTP client resolves the host again (DNS rebinding could slip past), fine for a friend server
				for (InetAddress a : InetAddress.getAllByName(uri.getHost()))
					if (a.isLoopbackAddress() || a.isSiteLocalAddress() || a.isLinkLocalAddress() || a.isAnyLocalAddress() || a.isMulticastAddress()
						|| (a.getAddress().length == 16 && (a.getAddress()[0] & 0xFE) == 0xFC)) // IPv6 unique-local
						return new Check("That link points to a private address.");
				HttpResponse<InputStream> r = HTTP.send(HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(8))
					.header("User-Agent", "Mozilla/5.0 (X11; Linux x86_64) JollyModTV").GET().build(), HttpResponse.BodyHandlers.ofInputStream());
				try (InputStream in = r.body()) {
					if (r.statusCode() / 100 == 3) {
						URI next = r.headers().firstValue("location").map(uri::resolve).map(u -> parse(u.toString())).orElse(null);
						if (next == null) return new Check("That link redirects somewhere that isn't a web page.");
						uri = next;
						continue;
					}
					if (r.statusCode() >= 400) return new Check("That link answered with error " + r.statusCode() + ".");
					String type = r.headers().firstValue("content-type").orElse("");
					boolean page = type.toLowerCase(Locale.ROOT).contains("html");
					String body = page ? new String(in.readNBytes(MAX_PAGE), StandardCharsets.UTF_8) : "";
					return new Check(noVideo(type, body), isMedia(type), uri);
				}
			}
			return new Check("That link redirects too many times.");
		} catch (Exception e) {
			JollyMod.LOG.debug("TV link check failed for {}", uri, e);
			return new Check("Couldn't open that link.");
		}
	}

	private static int fail(CommandSourceStack src, String why) {
		src.sendFailure(Component.literal(why));
		return 0;
	}

	/** The TV closest to where the player looks. The screen is wider than the block, so no exact ray hit is needed. */
	private static @Nullable TvBlockEntity lookedAt(ServerPlayer p) {
		Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
		TvBlockEntity best = null;
		double bestDot = 0.9;
		for (BlockPos pos : BlockPos.betweenClosed(p.blockPosition().offset(-8, -4, -8), p.blockPosition().offset(8, 5, 8))) {
			if (!(p.level().getBlockEntity(pos) instanceof TvBlockEntity tv)) continue;
			Vec3 to = Vec3.atCenterOf(pos).add(0, 0.65, 0) /* middle of the 2-block-tall screen */.subtract(eye);
			if (to.length() > 8) continue;
			double dot = to.normalize().dot(look);
			if (dot > bestDot) {
				bestDot = dot;
				best = tv;
			}
		}
		return best;
	}
}
