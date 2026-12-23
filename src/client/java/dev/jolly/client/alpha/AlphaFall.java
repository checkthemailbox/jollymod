package dev.jolly.client.alpha;

import dev.jolly.feature.Alpha;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.SectionPos;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The way from one world into the next, without a loading screen. Whoever falls into the void falls through darkness, and keeps
 * falling while the worlds change; the darkness goes once the land below can be drawn.
 */
public final class AlphaFall {
	private AlphaFall() {}

	/** How dark it is, a tick ago and now; and the ticks since the worlds changed, or -1. */
	private static float old, dark;
	private static int since = -1;

	/** The worlds change around a player who falls: from here on it stays dark until there is land. */
	public static void arrive() {
		old = dark = 1;
		since = 0;
	}

	/** Whether the land here is not there yet, and gravity must not wait for it. */
	public static boolean falls() {
		return since >= 0;
	}

	/** The last blocks above the ground or the water go by slower and slower, like with feather falling: how fast somebody may fall here. */
	public static double fastest(LocalPlayer p) {
		return Math.clamp((p.getY() - p.level().getHeight(Heightmap.Types.MOTION_BLOCKING, p.getBlockX(), p.getBlockZ())) * 0.08, 0.28, 4);
	}

	public static void tick(Minecraft mc) {
		old = dark;
		var p = mc.player;
		if (p == null) {
			old = dark = 0;
			since = -1;
			return;
		}
		if (since >= 0 && (!Alpha.in(p.level()) || p.onGround())) since = -1;
		if (since >= 0) {
			since++;
			p.resetFallDistance(); // no thud
			if (since < 200 && !(since > 12 && drawn(mc, 3))) return;
			dark = Math.max(0, dark - 0.035F);
			if (dark == 0 && p.isInWater()) since = -1;
			return;
		}
		double depth = Alpha.above(p.level()) && !p.isSpectator() ? p.level().getMinY() - p.getY() : 0;
		dark = Math.clamp((float) (depth - 4) / 26, Alpha.in(p.level()) ? dark - 0.035F : 0, 1);
	}

	/** Whether the ground around the player is there to be seen. */
	static boolean drawn(Minecraft mc, int chunks) {
		int x = SectionPos.blockToSectionCoord(mc.player.getX()), z = SectionPos.blockToSectionCoord(mc.player.getZ());
		for (int dx = -chunks; dx <= chunks; dx++) for (int dz = -chunks; dz <= chunks; dz++) if (!mc.level.getChunkSource().hasChunk(x + dx, z + dz)) return false;
		return mc.levelRenderer.hasRenderedAllSections();
	}

	public static void draw(GuiGraphicsExtractor g, DeltaTracker delta) {
		float a = Mth.lerp(delta.getGameTimeDeltaPartialTick(false), old, dark);
		if (a > 0.004F) g.fill(0, 0, g.guiWidth(), g.guiHeight(), ARGB.color(a, 0));
	}
}
