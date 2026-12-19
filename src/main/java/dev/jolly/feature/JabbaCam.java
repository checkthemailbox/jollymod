package dev.jolly.feature;

import dev.jolly.entity.Jabba;
import dev.jolly.entity.JabbaTrips;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Looking through a Jabba's goggles on the phone. Meanwhile the owner is sent the land and the mobs around the Jabba
 * instead of those around themselves (see ChunkMapMixin and TrackedEntityMixin); they stay where they are.
 */
public final class JabbaCam {
	private JabbaCam() {}

	/** How far he can see, in chunks: this much land around him is loaded. */
	private static final int SIGHT = 6;

	private record Watch(Jabba jabba, int until) {}

	private static final Map<UUID, Watch> watching = new HashMap<>();

	public static void init() {
		ServerPlayNetworking.registerGlobalReceiver(Net.JabbaCamC2S.TYPE, (pkt, ctx) -> {
			ServerPlayer player = ctx.player();
			if (pkt.jabba().isEmpty()) {
				stop(player);
				return;
			}
			String problem = watch(player, pkt.jabba().get());
			if (problem != null) stop(player);
			Jabba jabba = of(player);
			ctx.responseSender().sendPacket(new Net.JabbaCamS2C(jabba == null ? -1 : jabba.getId(), problem == null ? "" : problem));
		});
		ServerTickEvents.END_SERVER_TICK.register(JabbaCam::tick);
		ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> watching.remove(h.player.getUUID()));
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(s -> watching.clear());
	}

	/** The Jabba whose goggles this player looks through. */
	public static @Nullable Jabba of(ServerPlayer player) {
		Watch w = watching.isEmpty() ? null : watching.get(player.getUUID());
		return w == null || w.jabba.isRemoved() || w.jabba.level() != player.level() ? null : w.jabba;
	}

	private static @Nullable String watch(ServerPlayer player, UUID id) {
		if (!player.isAlive() || !player.onGround() || player.isPassenger()) return "Stand on the ground first.";
		if (!(player.level().getEntity(id) instanceof Jabba jabba)) return JabbaTrips.get(player.level().getServer()).wake(player, id);
		if (!jabba.isAlive() || !jabba.isOwnedBy(player)) return "He is gone.";
		if (!jabba.hasGoggles()) return "He is not wearing his goggles.";
		player.level().getChunkSource().addTicketWithRadius(TicketType.ENDER_PEARL, jabba.chunkPosition(), SIGHT); // lasts two seconds
		watching.put(player.getUUID(), new Watch(jabba, player.level().getServer().getTickCount() + 60));
		return null;
	}

	private static void stop(ServerPlayer player) {
		if (watching.remove(player.getUUID()) != null) player.level().getChunkSource().move(player);
	}

	private static void tick(MinecraftServer server) {
		if (watching.isEmpty()) return;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			Watch w = watching.get(player.getUUID());
			if (w == null) continue;
			if (of(player) == null || server.getTickCount() > w.until) stop(player);
			else if (server.getTickCount() % 10 == 0) player.level().getChunkSource().move(player); // the mobs around him, as the land arrives
		}
	}
}
