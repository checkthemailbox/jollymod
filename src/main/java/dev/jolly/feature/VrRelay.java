package dev.jolly.feature;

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

	public static void init() {
		ServerPlayNetworking.registerGlobalReceiver(Net.VrC2S.TYPE, (p, c) -> {
			var player = c.player();
			Integer now = c.server().getTickCount();
			if (!p.vr().sane() || now.equals(LAST.put(player.getUUID(), now))) return;
			var out = new Net.VrS2C(player.getId(), p.vr());
			for (var viewer : PlayerLookup.tracking(player)) if (viewer != player && ServerPlayNetworking.canSend(viewer, Net.VrS2C.TYPE)) ServerPlayNetworking.send(viewer, out);
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> LAST.remove(handler.player.getUUID()));
	}

	/** For tests: whether movements of this player have come in. */
	public static boolean heard(UUID player) {
		return LAST.containsKey(player);
	}
}
