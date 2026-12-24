package dev.jolly.feature;

import org.joml.Vector3f;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Passes the movements of players in VR (they play with Vivecraft, see VrPlayers) on to everybody who can see them. */
public final class VrRelay {
	private VrRelay() {}

	/** When somebody's movements last went out: once a tick is enough. */
	private static final Map<UUID, Integer> LAST = new HashMap<>();
	private static final Map<UUID, Net.Vr> HOLD = new HashMap<>();

	public static void init() {
		ServerPlayNetworking.registerGlobalReceiver(Net.VrC2S.TYPE, (p, c) -> {
			var player = c.player();
			Integer now = c.server().getTickCount();
			if (!p.vr().sane() || now.equals(LAST.put(player.getUUID(), now))) return;
			HOLD.put(player.getUUID(), p.vr());
			var out = new Net.VrS2C(player.getId(), p.vr());
			for (var viewer : PlayerLookup.tracking(player)) if (viewer != player && ServerPlayNetworking.canSend(viewer, Net.VrS2C.TYPE)) ServerPlayNetworking.send(viewer, out);
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			LAST.remove(handler.player.getUUID());
			HOLD.remove(handler.player.getUUID());
		});
	}

	/** Whether a player is in VR now: their news are not old. */
	public static boolean on(ServerPlayer p) {
		return p.level().getServer().getTickCount() - LAST.getOrDefault(p.getUUID(), -100) < 20;
	}

	/** Where the hand of the player at this computer points, set by the client; null outside VR. */
	public static java.util.function.Supplier<Vec3> own = () -> null;

	/** Whether the player at this computer moves with their hands, set by the client. */
	public static java.util.function.BooleanSupplier ownLegless = () -> false;

	/** Whether somebody moves with their hands instead of legs, in our fork of Vivecraft. */
	public static boolean legless(Player p) {
		if (p.level().isClientSide()) return p.isLocalPlayer() && ownLegless.getAsBoolean();
		return p instanceof ServerPlayer player && on(player) && HOLD.get(p.getUUID()).legless();
	}

	/** Where somebody aims what is in their main hand: in VR where that hand points, and else where they look. */
	public static Vec3 aim(Player p) {
		Vec3 hand = p.level().isClientSide() && p.isLocalPlayer() ? own.get() : null;
		if (hand != null) return hand;
		if (!(p instanceof ServerPlayer player) || !on(player)) return p.getLookAngle();
		return new Vec3(HOLD.get(p.getUUID()).main().turn().transform(new Vector3f(0, 0, -1)));
	}

	/** For tests: whether movements of this player have come in. */
	public static boolean heard(UUID player) {
		return LAST.containsKey(player);
	}
}
