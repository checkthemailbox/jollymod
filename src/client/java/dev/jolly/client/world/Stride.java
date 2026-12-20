package dev.jolly.client.world;

import dev.jolly.feature.Dimensions;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/** Walking up a block in the mod's dimensions lifts the player at once; the view and their body glide up after it instead. */
public final class Stride {
	private Stride() {}

	/** How far the player is drawn above where they are (never more than 0), in this tick and the last. */
	private static double lag, lagOld;
	private static boolean grounded;

	public static void tick(Minecraft mc) {
		if (mc.isPaused()) return;
		var p = mc.player;
		lagOld = lag;
		if (p == null || p.isPassenger() || Dimensions.ALL.stream().noneMatch(place -> place.level() == p.level().dimension())) {
			lag = lagOld = 0;
			grounded = false;
			return;
		}
		double up = p.getY() - p.yo;
		if (grounded && p.onGround() && up > 0 && up <= p.maxUpStep()) lag -= up;
		grounded = p.onGround();
		lag = Math.min(0, lag + Math.max(0.2, -0.3 * lag)); // about walking speed, so that a slope is one even climb
	}

	public static double lag(Entity entity, float partialTicks) {
		return entity == Minecraft.getInstance().player ? Mth.lerp(partialTicks, lagOld, lag) : 0;
	}
}
