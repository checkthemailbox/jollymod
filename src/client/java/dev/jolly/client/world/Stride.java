package dev.jolly.client.world;

import dev.jolly.feature.Dimensions;
import dev.jolly.world.SlopeBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/**
 * Walking up a block in the mod's dimensions lifts the player at once; the view and their body glide up after it instead.
 * On a slope, anywhere, they follow the smooth surface that is drawn and not the little steps the feet stand on.
 */
public final class Stride {
	private Stride() {}

	/** How far the player is drawn above where they are (never more than 0), in this tick and the last. */
	private static double shown, shownOld;
	/** What is left of the last block climbed, and how much the slope counts (0 to 1). */
	private static double lag, slope;
	private static boolean grounded;
	/** In the air after a jump or a fall, not just between two steps of a slope. */
	private static boolean jumping;

	public static void tick(Minecraft mc) {
		if (mc.isPaused()) return;
		var p = mc.player;
		shownOld = shown;
		if (p == null || p.isPassenger() || p.getAbilities().flying) {
			shown = shownOld = lag = slope = 0;
			grounded = jumping = false;
			return;
		}
		double up = p.getY() - p.yo, below = SlopeBlock.surface(p.level(), p.position()) - p.getY();
		double way = p.getDeltaMovement().y;
		jumping = !p.onGround() && (jumping || way > 0.05 || way < -0.5);
		boolean onSlope = !jumping && below > -0.8 && below < 0.3; // NaN is no slope
		if (!onSlope && grounded && p.onGround() && up > 0 && up <= p.maxUpStep() && Dimensions.ALL.stream().anyMatch(place -> place.level() == p.level().dimension())) lag -= up;
		grounded = p.onGround();
		lag = Math.min(0, lag + Math.max(0.2, -0.3 * lag)); // about walking speed, so that a slope is one even climb
		slope = Math.clamp(slope + (onSlope ? 0.5 : -0.5), 0, 1);
		shown = onSlope ? lag + slope * Math.min(0, below) : Math.min(lag, shownOld + 0.15);
	}

	public static double lag(Entity entity, float partialTicks) {
		return entity == Minecraft.getInstance().player ? Mth.lerp(partialTicks, shownOld, shown) : 0;
	}
}
