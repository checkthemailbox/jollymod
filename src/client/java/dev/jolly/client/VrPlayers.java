package dev.jolly.client;

import dev.jolly.feature.VrRelay;
import dev.jolly.JollyMod;
import dev.jolly.client.render.VrPose;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Quaternionfc;
import org.jspecify.annotations.Nullable;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

/**
 * Players in VR as everybody else sees them, on an ordinary screen too. They play with the mod Vivecraft: this mod asks its
 * official API (org.vivecraft.api, by name, so that it need not be there) where their head and hands are and sends that along.
 */
public final class VrPlayers {
	private VrPlayers() {}

	/** How high the eyes of a player are, and for how many ticks somebody without news still counts as in VR. */
	private static final float EYES = 1.62F;
	private static final int QUIET = 20;

	private static final class Seen {
		Net.Vr before, now, next;
		int quiet;
	}

	private static final Map<Integer, Seen> SEEN = new HashMap<>();
	private static @Nullable Object client, common;
	/** Our fork of Vivecraft, where players without legs move with their hands. */
	private static boolean fork;
	/** What the player here sent in the last tick; null when they are not in VR, or sit in it. */
	public static Net.@Nullable Vr sent;
	/** Whether the player here stands in VR. */
	private static boolean on;
	/** The keys that a controller has no button for; our fork puts them into its radial menu. */
	private static final String[] KEYS = {"key.jollymod.phone", "key.jollymod.weapon_wheel", "key.jollymod.reload", "key.jollymod.whistle", "key.jollymod.pocket_left", "key.jollymod.right_pocket"};
	private static @Nullable Object level;
	/** The height of whoever wears the headset here, as it seems so far; 0 before the first look. */
	private static float tall;

	static void init() {
		try {
			client = Class.forName("org.vivecraft.api.client.VRClientAPI").getMethod("instance").invoke(null);
			common = Class.forName("org.vivecraft.api.VRAPI").getMethod("instance").invoke(null);
			fork = java.util.Arrays.stream(Class.forName("org.vivecraft.api.client.VRClientAPI").getMethods()).anyMatch(m -> m.getName().equals("isJollyMovement"));
			JollyMod.LOG.info("Vivecraft found: others will see your movements in VR");
		} catch (ClassNotFoundException e) { // nobody plays in VR here
		} catch (ReflectiveOperationException | LinkageError e) {
			failed(e);
		}
		ClientPlayNetworking.registerGlobalReceiver(Net.VrS2C.TYPE, (p, c) -> {
			if (!p.vr().sane()) return;
			Seen s = SEEN.computeIfAbsent(p.player(), id -> new Seen());
			s.next = p.vr();
			s.quiet = 0;
		});
		VrRelay.ownLegless = () -> sent != null && sent.legless();
		VrRelay.own = () -> hand() instanceof Hand h ? h.forward() : null;
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (mc.level != level) {
				level = mc.level;
				SEEN.clear();
				tall = 0;
			}
			if (mc.level == null || mc.isPaused()) return;
			SEEN.values().removeIf(s -> ++s.quiet > QUIET);
			for (Seen s : SEEN.values()) {
				s.before = s.now == null ? s.next : s.now;
				s.now = s.next;
			}
			send(mc);
		});
	}

	/** Whether the player here is in VR (sitting at a desk with it is like without). */
	public static boolean on() {
		return on;
	}

	/** A hand in the world, as the player here sees it at the moment. */
	public record Hand(Vec3 at, Quaternionf turn, float scale) {
		public Vec3 forward() {
			return new Vec3(turn.transform(new org.joml.Vector3f(0, 0, -1)));
		}
	}

	/** The main hand of the player here, or null when they are not in VR. */
	public static @Nullable Hand hand() {
		if (!on || Minecraft.getInstance().player == null) return null;
		try {
			Object pose = ask(client, "client.VRClientAPI", "getWorldRenderPose");
			if (pose == null) return null;
			Object hand = ask(pose, "data.VRPose", "getMainHand");
			return new Hand((Vec3) ask(hand, "data.VRBodyPartData", "getPos"), new Quaternionf((Quaternionfc) ask(hand, "data.VRBodyPartData", "getRotation")).normalize(), (float) ask(client, "client.VRClientAPI", "getWorldScale"));
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			failed(e);
			return null;
		}
	}

	/** Shakes the controller in the main hand for so many seconds. */
	public static void buzz(float seconds) {
		if (on) tell("triggerHapticPulse", constant("org.vivecraft.api.data.VRBodyPart", "MAIN_HAND"), seconds);
	}

	/** Opens or closes the keyboard that floats in front of the player. */
	public static void keyboard(boolean open) {
		if (on) tell(open ? "openKeyboard" : "closeKeyboard", constant("org.vivecraft.api.client.data." + (open ? "OpenKeyboardContext" : "CloseKeyboardContext"), "FORCE"));
	}

	/** The screen that opens is held in the other hand. */
	public static void hold(net.minecraft.client.gui.screens.Screen screen) {
		if (on && fork) tell("holdScreen", screen);
	}

	/** Whether the camera of the phone is on; our fork has it look out of the back of the phone. */
	public static void camera(boolean wanted) {
		if (on && fork) tell("setHeldCamera", wanted);
	}

	/** Whether the picture that is drawn at the moment is the one for the camera of the phone. */
	public static boolean films() {
		try {
			Object api = Class.forName("org.vivecraft.api.client.VRRenderingAPI").getMethod("instance").invoke(null);
			return ask(api, "client.VRRenderingAPI", "getCurrentRenderPass").toString().equals(fork ? "CAMERA" : "LEFT");
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			return false;
		}
	}

	private static @Nullable Object constant(String type, String name) {
		try {
			return Class.forName(type).getField(name).get(null);
		} catch (ReflectiveOperationException | LinkageError e) {
			return null;
		}
	}

	/** For what is not worth more than a try: an older Vivecraft may not have it. */
	private static void tell(String method, @Nullable Object... with) {
		try {
			ask(client, "client.VRClientAPI", method, with);
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			JollyMod.LOG.debug("Vivecraft: no {}", method, e);
		}
	}

	private static void failed(Throwable e) {
		on = false;
		sent = null;
		JollyMod.LOG.warn("This Vivecraft does not tell where the head and hands are; others will not see them move", e);
		client = common = null;
	}

	/** Calls a method of Vivecraft's API, through the interface it is declared in: the classes behind it are not public. */
	private static Object ask(Object of, String type, String method, Object... with) throws ReflectiveOperationException {
		for (Method m : Class.forName("org.vivecraft.api." + type).getMethods()) if (m.getName().equals(method) && m.getParameterCount() == with.length) return m.invoke(of, with);
		throw new NoSuchMethodException(type + "." + method);
	}

	private static Net.VrPart part(Object pose, String which, Vec3 feet, float scale) throws ReflectiveOperationException {
		Object part = ask(pose, "data.VRPose", which);
		return new Net.VrPart(((Vec3) ask(part, "data.VRBodyPartData", "getPos")).subtract(feet).scale(1 / scale).toVector3f(),
			new Quaternionf((Quaternionfc) ask(part, "data.VRBodyPartData", "getRotation")).normalize());
	}

	/** Tells the server how the player here holds themselves, if they are in VR (sitting at a desk with it is like without). */
	private static void send(Minecraft mc) {
		boolean was = on;
		on = false;
		sent = null;
		if (client == null || mc.player == null) return;
		try {
			if (fork && Scenes.locked()) ask(client, "client.VRClientAPI", "pauseJollyMovement"); // an animation moves them
			if (!(boolean) ask(client, "client.VRClientAPI", "isVRActive") || (boolean) ask(client, "client.VRClientAPI", "isSeated")) return;
			on = true;
			if (!was && fork) tell("addRadialKeys", (Object) KEYS);
			if (mc.getCameraEntity() != mc.player || !ClientPlayNetworking.canSend(Net.VrC2S.TYPE)) return;
			Object pose = ask(client, "client.VRClientAPI", "getPostTickWorldPose");
			if (pose == null) return;
			float scale = (float) ask(client, "client.VRClientAPI", "getWorldScale");
			Vec3 feet = mc.player.position();
			Net.VrPart head = part(pose, "getHead", feet, scale);
			// shortcut: the API does not tell the height set in Vivecraft, so it is how high the head stays; whoever begins on their knees grows as they get up
			float high = Mth.clamp(head.at().y() / EYES, 0.7F, 1.3F);
			tall = tall == 0 ? high : high > tall ? Mth.lerp(0.03F, tall, high) : tall;
			boolean legless = fork && (boolean) ask(client, "client.VRClientAPI", "isJollyMovement");
			Net.Vr vr = new Net.Vr(legless ? 1 : tall, (boolean) ask(client, "client.VRClientAPI", "isLeftHanded"), legless, head, part(pose, "getMainHand", feet, scale), part(pose, "getOffHand", feet, scale));
			sent = vr;
			if (vr.sane()) ClientPlayNetworking.send(new Net.VrC2S(vr));
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			failed(e);
		}
	}

	/** How a player in VR holds themselves in this frame, or null for everybody else. */
	public static @Nullable VrPose at(Player player, float partialTicks) {
		Seen s = SEEN.get(player.getId());
		if (s == null || s.now == null || player == Minecraft.getInstance().player) return null;
		try { // whoever has Vivecraft on a server with it sees them move already
			if (common != null && (boolean) ask(common, "VRAPI", "isVRPlayer", player)) return null;
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			failed(e);
		}
		return VrPose.between(s.before, s.now, partialTicks);
	}
}
