package dev.jolly.client;

import dev.jolly.block.JollyPortalBlock;
import dev.jolly.feature.City;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;

/**
 * The way into Calora: a sunset over the city fills the view while you stand in the portal and stays while the city loads, then it
 * melts into the real one, seen from high above, and the view swoops down behind you. On the way home (see Scenes) lights rush by from
 * the moment Jensen's car is up to speed until it brakes at the other end.
 */
public final class CityArrival {
	private CityArrival() {}

	private static final float SECONDS = 5, HOME = 1.3F;
	/** Seconds since the city could be seen, or -1 when nobody arrives. */
	private static float time = -1;
	private static long last;
	/** How far the picture covers the view of somebody in a portal, a tick ago and now. */
	private static float old, covered;
	/** Whether they came out of the portal they stand in; and the world of the last tick. */
	private static boolean arrived, city;
	private static net.minecraft.resources.@org.jetbrains.annotations.Nullable ResourceKey<net.minecraft.world.level.Level> world;

	/** Whether the ride home covers the view, how far it does, a tick ago and now, and for how many ticks more at most. */
	private static float rideOld, ride;
	private static int rides;

	public static boolean on() {
		return time >= 0 || ride > 0;
	}

	/** Jensen's car leaves for home, or is there. */
	static void ride(boolean on) {
		rides = on ? 1300 : 0;
	}

	/** Once a tick. */
	static void tick(Minecraft mc) {
		LocalPlayer p = mc.player;
		old = covered;
		rideOld = ride;
		if (rides > 0 && mc.level != null && !(mc.gui.screen() instanceof LevelLoadingScreen) && !City.in(mc.level)) rides = Math.min(rides, 200) - 1; // never for ever, whatever the server does
		else if (rides > 0) rides--;
		ride = Mth.clamp(ride + (rides > 0 ? 0.06F : -0.045F), 0, 1);
		if (p == null) {
			ride = rideOld = rides = 0;
			world = null;
			old = covered = 0;
			time = -1;
			return;
		}
		boolean portal = p.level().getBlockStates(p.getBoundingBox()).anyMatch(s -> s.getBlock() instanceof JollyPortalBlock), now = City.in(p.level());
		if (world != null && world != p.level().dimension()) { // not when a world is opened
			time = (now || city) && ride == 0 ? 0 : -1;
			last = 0;
			arrived = true;
			old = covered = 0;
		}
		world = p.level().dimension();
		city = now;
		if (!portal) arrived = false;
		covered = Mth.clamp(covered + (portal && !arrived ? 1F / JollyPortalBlock.FADE : -0.1F), 0, 1);
	}

	/** Whether a world loads behind the picture. */
	public static boolean loads() {
		var level = Minecraft.getInstance().level;
		return level != null && (City.in(level) || time >= 0 || covered > 0.5F || ride > 0.5F);
	}

	/** Lets the time go on, once the loading screen is gone; faster for somebody who wants to move. */
	private static void go() {
		Minecraft mc = Minecraft.getInstance();
		if (time < 0 || mc.gui.screen() instanceof LevelLoadingScreen) return;
		long now = System.nanoTime();
		if (last == 0) {
			if (city) mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.TRIDENT_RIPTIDE_3.value(), 0.6F, 0.5F));
		} else {
			var o = mc.options;
			boolean hurry = o.keyUp.isDown() || o.keyDown.isDown() || o.keyLeft.isDown() || o.keyRight.isDown() || o.keyJump.isDown() || o.keyAttack.isDown() || o.keyUse.isDown();
			time += Math.min(0.1F, (now - last) / 1e9F) * (hurry ? 3 : 1);
		}
		last = now;
		if (time > (city ? SECONDS : HOME)) time = -1;
	}

	/** Slow, fast, slow, from 0 to 1 between two times. */
	private static float between(float from, float to) {
		float t = Mth.clamp((time - from) / (to - from), 0, 1);
		return t * t * t * (t * (t * 6 - 15) + 10);
	}

	/** Once a frame: how far up the view still is, from 1 to 0. Stays down for players who turned Distortion Effects off. */
	public static float up() {
		go();
		return time < 0 || !city || VrPlayers.on() || Minecraft.getInstance().options.screenEffectScale().get() == 0 ? 0 : 1 - between(0.5F, 4.6F);
	}

	/** Draws over everything else. */
	static void draw(GuiGraphicsExtractor g, float partialTicks) {
		go();
		if (VrPlayers.on()) return; // that would only be on the wrist
		float in = Mth.lerp(partialTicks, old, covered);
		sunset(g, in * in * (3 - 2 * in));
		if (!city) title(g, Mth.clamp(in * 2 - 1, 0, 1));
		float go = Mth.lerp(partialTicks, rideOld, ride);
		tunnel(g, go * go * (3 - 2 * go));
		if (time < 0) return;
		if (!city) {
			sunset(g, 1 - between(0, HOME));
			return;
		}
		int w = g.guiWidth(), h = g.guiHeight(), bar = Math.round(Math.max(h * 0.12F, 46) * (1 - between(3.9F, 5)));
		g.fill(0, 0, w, bar, 0xFF000000);
		g.fill(0, h - bar, w, h, 0xFF000000);
		sunset(g, 1 - between(0, 1.3F));
		title(g, 1 - between(2.4F, 3.4F));
	}

	/** The whole picture, for the loading screen. */
	public static void picture(GuiGraphicsExtractor g) {
		if (ride > 0) {
			tunnel(g, 1);
			return;
		}
		sunset(g, 1);
		if (City.in(Minecraft.getInstance().level)) title(g, 1);
	}

	/** Green light rushing past out of the middle: first only streaks over the view, then the dark between them closes too. */
	private static void tunnel(GuiGraphicsExtractor g, float alpha) {
		if (alpha < 0.01F) return;
		int w = g.guiWidth(), h = g.guiHeight();
		float t = System.nanoTime() / 1e9F % 1000, far = Mth.sqrt(w * w + h * h) / 2;
		g.fill(0, 0, w, h, ARGB.color(alpha * alpha, 0x050807));
		var pose = g.pose();
		for (int i = 0; i < 110; i++) {
			float a = i * 2.39996F, speed = 0.55F + (i * 37 % 100) / 140F, p = Mth.frac(t * speed + i * 0.618F), out = p * p * p;
			int colour = i % 7 == 0 ? 0xFFFFFF : i % 3 == 0 ? 0xB6FF4A : 0x76B900;
			float from = 0.05F + out, length = 0.02F + out * 0.45F, wide = 0.4F + out * 5 * (1 + i % 3);
			pose.pushMatrix();
			pose.translate(w / 2F, h / 2F);
			pose.rotate(a);
			pose.translate(from * far, -wide / 2);
			pose.scale(length * far / 100, wide / 10);
			g.fill(0, 0, 100, 10, ARGB.color(alpha * Math.min(1, p * 3) * (i % 7 == 0 ? 0.8F : 0.95F), colour));
			pose.popMatrix();
		}
		int glow = Math.round(h * 0.03F * (1 + 0.15F * Mth.sin(t * 9)));
		for (int i = 6; i > 0; i--) g.fill(w / 2 - glow * i / 2, h / 2 - glow * i / 4, w / 2 + glow * i / 2, h / 2 + glow * i / 4, ARGB.color(alpha * 0.12F, 0xD8FFB0));
	}

	private static void sunset(GuiGraphicsExtractor g, float alpha) {
		if (alpha < 0.01F) return;
		int w = g.guiWidth(), h = g.guiHeight(), sea = h * 7 / 10, r = h / 4, middle = sea - r / 2;
		g.fillGradient(0, 0, w, sea / 2, ARGB.color(alpha, 0x1B1145), ARGB.color(alpha, 0xB03A8C));
		g.fillGradient(0, sea / 2, w, sea, ARGB.color(alpha, 0xB03A8C), ARGB.color(alpha, 0xFFB070));
		for (int y = -r; y < sea - middle; y++) { // the sun, cut by haze that drifts down
			float low = (y + r) / (float) (2 * r);
			if (low > 0.45F && Mth.frac(low * 9 - System.nanoTime() / 1e9F * 0.4F) < (low - 0.4F) * 0.7F) continue;
			int half = (int) Math.sqrt(r * r - y * y);
			g.fill(w / 2 - half, middle + y, w / 2 + half, middle + y + 1, ARGB.color(alpha, ARGB.srgbLerp(low, 0xFFFFF0A0, 0xFFFF4F9A)));
		}
		for (int i = 0, x = 0; x < w; i++) { // towers
			int wide = h / 24 + Math.floorMod(i * 7919, h / 16 + 1), tall = h / 22 + Math.floorMod(i * 104729, h / 6 + 1) * Math.abs(2 * x - w) / w;
			g.fill(x, sea - tall, Math.min(w, x + wide), sea, ARGB.color(alpha, 0x2A1240));
			x += wide + 1;
		}
		g.fillGradient(0, sea, w, h, ARGB.color(alpha, 0x7A2A78), ARGB.color(alpha, 0x140C34));
		for (int i = 0; i < 14; i++) { // the sun in the water
			int y = sea + 2 + i * i * (h - sea) / 200, half = (int) (r * (0.9F - i * 0.045F) * (0.75F + 0.25F * Mth.sin(System.nanoTime() / 1e9F * 1.6F + i * 1.9F)));
			g.fill(w / 2 - half, y, w / 2 + half, y + 1 + i / 5, ARGB.color(alpha * 0.7F, 0xFF9A78));
		}
	}

	private static void title(GuiGraphicsExtractor g, float alpha) {
		if (alpha < 0.05F) return; // the font draws the faintest text solid
		var pose = g.pose();
		float size = g.guiHeight() / 45F;
		pose.pushMatrix();
		pose.translate(g.guiWidth() / 2F, g.guiHeight() * 0.3F);
		pose.scale(size, size);
		var font = Minecraft.getInstance().font;
		String name = "CALORA";
		g.text(font, name, -font.width(name) / 2, -4, ARGB.color(alpha, 0xFFFFFF), true);
		pose.popMatrix();
	}
}
