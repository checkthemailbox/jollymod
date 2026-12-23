package dev.jolly.feature;

import dev.jolly.JollyRegistry;
import dev.jolly.entity.Steve;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The feeling of being watched in the Alpha world. Now and then somebody with white eyes stands at the edge of the fog or at the end of a
 * cave and stares; whoever looks back for long or comes near finds nobody there. And after a walk there are sometimes a few steps behind
 * the player, once they have stopped. He never does anything.
 */
public final class Watcher {
	private Watcher() {}

	private static final class Dread {
		Steve steve;
		/** Ticks until he shows himself, how long he has been there, and how long he has been looked at. */
		int wait, age, seen;
		/** How far the player has gone without a rest, how long they have stood still, and the steps still to come. */
		double gone;
		int still, steps;
		Vec3 last;
	}

	private static final Map<UUID, Dread> players = new HashMap<>();

	public static void init() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			players.entrySet().removeIf(e -> {
				ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
				if (p != null && p.isAlive() && Alpha.in(p.level())) return false;
				if (e.getValue().steve != null) e.getValue().steve.discard();
				return true;
			});
			for (ServerPlayer p : server.getPlayerList().getPlayers()) if (Alpha.in(p.level()) && p.isAlive() && !p.isSpectator()) tick(p, players.computeIfAbsent(p.getUUID(), id -> {
				Dread d = new Dread();
				d.wait = 900 + p.getRandom().nextInt(900);
				return d;
			}));
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(s -> players.clear());
	}

	private static void tick(ServerPlayer p, Dread d) {
		follow(p, d);
		if (d.steve == null) {
			if (--d.wait > 0) return;
			d.wait = appear(p) ? 1600 + p.getRandom().nextInt(3600) : 40;
			return;
		}
		d.age++;
		d.steve.stare(p.getEyePosition());
		d.steve.face(d.steve.getYHeadRot());
		Vec3 to = d.steve.getEyePosition().subtract(p.getEyePosition());
		if (p.getLookAngle().dot(to.normalize()) > 0.97) d.seen++;
		boolean near = to.length() < (dark(p) ? 7 : 16);
		if (!near && d.seen < 45 && d.age < 900 && to.length() < 90) return;
		if (near || d.seen >= 45) hear(p, net.minecraft.sounds.SoundEvents.AMBIENT_CAVE, d.steve.position(), 0.7F, 0.6F);
		d.steve.discard();
		d.steve = null;
	}

	private static boolean dark(ServerPlayer p) {
		return p.level().getBrightness(LightLayer.SKY, p.blockPosition().above()) < 4;
	}

	/** Puts him where the player can see him, far off and rather at the edge of their view. */
	public static boolean appear(ServerPlayer p) {
		ServerLevel level = p.level();
		RandomSource random = p.getRandom();
		boolean dark = dark(p);
		for (int i = 0; i < 24; i++) {
			double far = dark ? 10 + random.nextDouble() * 8 : 28 + random.nextDouble() * 18, turn = Math.toRadians(p.getYRot()) + (random.nextBoolean() ? 1 : -1) * (0.25 + random.nextDouble() * 0.7);
			double x = p.getX() - Math.sin(turn) * far, z = p.getZ() + Math.cos(turn) * far;
			BlockPos column = BlockPos.containing(x, p.getY(), z);
			if (!level.isLoaded(column)) continue;
			double y = dark ? p.getY() : level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ());
			Vec3 at = Guide.ground(level, new Vec3(x, y, z));
			if (at == null || !level.getFluidState(BlockPos.containing(at.add(0, -0.5, 0))).isEmpty()) continue;
			if (level.clip(new ClipContext(p.getEyePosition(), at.add(0, 1.6, 0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p)).getType() != HitResult.Type.MISS) continue;
			Steve steve = new Steve(JollyRegistry.STEVE, level);
			steve.setPos(at);
			steve.watch();
			steve.stare(p.getEyePosition());
			steve.face(steve.getYHeadRot());
			level.addFreshEntity(steve);
			Dread d = players.computeIfAbsent(p.getUUID(), id -> new Dread());
			if (d.steve != null) d.steve.discard();
			d.steve = steve;
			d.age = d.seen = 0;
			return true;
		}
		return false;
	}

	/** Steps behind them that go on a little after theirs have ended. */
	private static void follow(ServerPlayer p, Dread d) {
		Vec3 now = p.position();
		double moved = d.last == null ? 0 : now.subtract(d.last).horizontalDistance();
		d.last = now;
		if (moved > 0.05 && moved < 1) {
			d.gone += moved;
			d.still = d.steps = 0;
			return;
		}
		if (++d.still == 7) {
			if (d.gone > 24 && p.onGround() && p.getRandom().nextInt(4) == 0) d.steps = 2 + p.getRandom().nextInt(2);
			if (d.gone > 24) d.gone = 0;
		}
		if (d.steps == 0 || d.still % 7 != 0) return;
		d.steps--;
		double turn = Math.toRadians(p.getYRot());
		Vec3 behind = now.add(Math.sin(turn) * (3 + d.steps * 0.8), 0, -Math.cos(turn) * (3 + d.steps * 0.8));
		BlockState ground = p.level().getBlockState(p.blockPosition().below());
		hear(p, ground.getSoundType().getStepSound(), behind, 0.5F, 0.85F);
	}

	/** Only this player hears it. */
	private static void hear(ServerPlayer p, Holder<SoundEvent> sound, Vec3 at, float loud, float pitch) {
		p.connection.send(new ClientboundSoundPacket(sound, SoundSource.AMBIENT, at.x, at.y, at.z, loud, pitch, p.getRandom().nextLong()));
	}

	private static void hear(ServerPlayer p, SoundEvent sound, Vec3 at, float loud, float pitch) {
		hear(p, Holder.direct(sound), at, loud, pitch);
	}
}
