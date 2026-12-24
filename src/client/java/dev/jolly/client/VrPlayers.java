package dev.jolly.client;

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

	private static void failed(Throwable e) {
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
		if (client == null || mc.player == null || mc.getCameraEntity() != mc.player || !ClientPlayNetworking.canSend(Net.VrC2S.TYPE)) return;
		try {
			sent = null;
			if (fork && Scenes.locked()) ask(client, "client.VRClientAPI", "pauseJollyMovement"); // an animation moves them
			if (!(boolean) ask(client, "client.VRClientAPI", "isVRActive") || (boolean) ask(client, "client.VRClientAPI", "isSeated")) return;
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
