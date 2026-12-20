package dev.jolly.client.phone;

import dev.jolly.entity.Jabba;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;
import java.util.UUID;

/** Looks through a Jabba's goggles for as long as the Jabba Cam app keeps asking. */
public final class JabbaCam {
	private JabbaCam() {}

	private static @Nullable UUID wanted;
	private static long wantedUntil;
	private static int ticks, entity = -1;
	private static String problem = "";
	/** The player's own view, to go back to; only set while looking through the goggles. */
	private static @Nullable CameraType before;
	/** Where the player stands. The land there is not loaded meanwhile, so they would fall through it. */
	private static @Nullable Vec3 body;

	/** The app calls this every frame it shows his view. */
	public static void keepAlive(UUID jabba) {
		if (!jabba.equals(wanted)) {
			ticks = 0;
			entity = -1;
			problem = "";
		}
		wanted = jabba;
		wantedUntil = System.currentTimeMillis() + 500;
	}

	public static boolean live() {
		return before != null;
	}

	public static String status() {
		return problem.isEmpty() ? "Connecting..." : problem;
	}

	public static void onReply(Net.JabbaCamS2C p) {
		if (wanted == null) return; // too late
		entity = p.entity();
		problem = p.problem();
	}

	public static void tick(Minecraft mc) {
		var me = mc.player;
		if (me == null || mc.level == null) {
			wanted = null;
			entity = -1;
			body = null;
			if (before != null) mc.options.setCameraType(before);
			before = null;
			return;
		}
		if (wanted != null && (System.currentTimeMillis() > wantedUntil || !me.isAlive())) {
			wanted = null;
			entity = -1;
			send(Optional.empty());
		}
		if (wanted != null && ticks++ % 10 == 0) send(Optional.of(wanted));

		if (entity >= 0 && mc.level.getEntity(entity) instanceof Jabba jabba && jabba.isAlive()) {
			if (before == null) {
				before = mc.options.getCameraType();
				mc.options.setCameraType(CameraType.FIRST_PERSON);
			}
			if (mc.getCameraEntity() != jabba) mc.setCameraEntity(jabba);
		} else if (before != null) {
			mc.options.setCameraType(before);
			before = null;
			mc.setCameraEntity(me);
		}

		if (entity >= 0 && body == null) body = me.position();
		if (body == null) return;
		if (me.position().distanceToSqr(body) > 1) body = me.position(); // teleported
		me.setPos(body);
		me.setDeltaMovement(Vec3.ZERO);
		if (entity < 0 && mc.level.getChunkSource().getChunk(SectionPos.blockToSectionCoord(me.getX()), SectionPos.blockToSectionCoord(me.getZ()), ChunkStatus.FULL, false) != null) body = null;
	}

	private static void send(Optional<UUID> jabba) {
		if (ClientPlayNetworking.canSend(Net.JabbaCamC2S.TYPE)) ClientPlayNetworking.send(new Net.JabbaCamC2S(jabba));
	}
}
