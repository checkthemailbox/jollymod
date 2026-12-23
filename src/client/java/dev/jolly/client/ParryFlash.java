package dev.jolly.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.util.ARGB;
import net.minecraft.util.Util;

/** After a parry the picture stands still for a moment, under a white flash. The server goes on, and nothing can hurt the player meanwhile. */
public final class ParryFlash {
	private ParryFlash() {}

	private static final int FREEZE = 250, WHITE = 60, FADE = 340;
	private static long since = -FADE;

	public static void start() {
		since = Util.getMillis();
	}

	public static boolean frozen() {
		return Util.getMillis() - since < FREEZE;
	}

	public static void draw(GuiGraphicsExtractor g) {
		long t = Util.getMillis() - since;
		if (t >= FADE) return;
		float a = t < WHITE ? 0.9F : 0.55F * (FADE - t) / (FADE - WHITE);
		if (Minecraft.getInstance().options.hideLightningFlash().get()) a *= 0.15F; // for whom flashes are bad
		g.fill(0, 0, g.guiWidth(), g.guiHeight(), ARGB.color(a, 0xFFFFFF));
	}
}
