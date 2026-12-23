package dev.jolly.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.jolly.feature.Clip;
import dev.jolly.item.SnowballCannon;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/** The kick of the snowball cannon (blender/build_visits.py), in the hands of whoever fired it. */
public final class CannonKick {
	private CannonKick() {}

	private static final Map<Integer, Integer> fired = new HashMap<>();

	static void init() {
		SnowballCannon.clientFired = p -> {
			Integer before = fired.get(p.getId());
			if (before == null || p.tickCount - before > 10 || p.tickCount < before) fired.put(p.getId(), p.tickCount); // the ball tells of the same shot a little later
		};
	}

	/** gun, body or view; null while it rests. */
	public static Clip.@Nullable Key at(Player p, String track, float partialTicks) {
		Integer when = fired.get(p.getId());
		if (when == null || !(p.getMainHandItem().getItem() instanceof SnowballCannon || p.getOffhandItem().getItem() instanceof SnowballCannon)) return null;
		Clip clip = Clip.of("cannon_fire");
		float t = (p.tickCount - when + partialTicks) / 20;
		return t < 0 || t > clip.seconds ? null : clip.at(track, t);
	}

	/** Moves what is drawn in the first person. */
	public static void apply(Player p, PoseStack pose, float partialTicks) {
		Clip.Key gun = at(p, "gun", partialTicks);
		if (gun == null) return;
		pose.translate(gun.at().x, gun.at().y, gun.at().z);
		pose.rotateAround(gun.turn(), 0.4F, -0.4F, -0.5F);
	}
}
