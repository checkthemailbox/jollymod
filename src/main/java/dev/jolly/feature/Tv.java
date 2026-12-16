package dev.jolly.feature;

import com.mojang.brigadier.arguments.StringArgumentType;
import dev.jolly.block.TvBlockEntity;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/** /tv play <youtube link> and /tv stop, for the TV you are looking at. */
public final class Tv {
	private Tv() {}

	// only the 11-character video id is kept: clients build the URL themselves, so a link can't point the TV anywhere else
	private static final Pattern LINK = Pattern.compile("(?:youtube\\.com/(?:watch\\?(?:[^#]*&)?v=|shorts/|embed/|live/)|youtu\\.be/)([A-Za-z0-9_-]{11})");
	private static final Pattern BARE_ID = Pattern.compile("[A-Za-z0-9_-]{11}");

	public static @Nullable String videoId(String link) {
		link = link.trim();
		if (BARE_ID.matcher(link).matches()) return link;
		Matcher m = LINK.matcher(link);
		return m.find() ? m.group(1) : null;
	}

	public static void init() {
		assert "dQw4w9WgXcQ".equals(videoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=10s"));
		assert "dQw4w9WgXcQ".equals(videoId("https://youtu.be/dQw4w9WgXcQ?si=abc"));
		assert videoId("https://evil.example/dQw4w9WgXcQ") == null;
		CommandRegistrationCallback.EVENT.register((d, ctx, env) -> d.register(literal("tv")
			.then(literal("play").then(argument("link", StringArgumentType.greedyString()).executes(c -> {
				String id = videoId(StringArgumentType.getString(c, "link"));
				if (id == null) return fail(c.getSource(), "That isn't a YouTube link.");
				TvBlockEntity tv = lookedAt(c.getSource().getPlayerOrException());
				if (tv == null) return fail(c.getSource(), "Look at a TV (within 8 blocks) first.");
				tv.play(id);
				c.getSource().sendSuccess(() -> Component.literal("📺 Now playing on the TV.").withStyle(ChatFormatting.GREEN), false);
				return 1;
			})))
			.then(literal("stop").executes(c -> {
				TvBlockEntity tv = lookedAt(c.getSource().getPlayerOrException());
				if (tv == null) return fail(c.getSource(), "Look at a TV (within 8 blocks) first.");
				tv.play("");
				c.getSource().sendSuccess(() -> Component.literal("📺 TV turned off."), false);
				return 1;
			}))));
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
			Vec3 to = Vec3.atCenterOf(pos).add(0, 0.3, 0).subtract(eye);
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
