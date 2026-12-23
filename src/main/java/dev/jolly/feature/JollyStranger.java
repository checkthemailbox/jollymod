package dev.jolly.feature;

import dev.jolly.JollyRegistry;
import dev.jolly.entity.Steve;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Now and then somebody with white eyes stands about in the Overworld and looks at a player. But he is in the Christmas spirit: he wears
 * the hat, waves when he is seen, and dances. Whoever gets close finds only a present.
 */
public final class JollyStranger {
	private JollyStranger() {}

	/** About how many seconds pass between two times a player meets him, and for how many he stays. */
	private static final int EVERY = 60 * 15, STAYS = 40;

	private static final class Meeting {
		Steve him;
		/** Ticks since he came, and since he was seen first; -1 before that. */
		int age, seen = -1;
	}

	private static final Map<UUID, Meeting> meetings = new HashMap<>();

	public static void init() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 20 == 0) for (ServerPlayer p : server.getPlayerList().getPlayers()) if (p.level().getRandom().nextInt(EVERY) == 0) come(p);
			meetings.entrySet().removeIf(e -> tick(server.getPlayerList().getPlayer(e.getKey()), e.getValue()));
		});
		ServerLifecycleEvents.SERVER_STOPPING.register(s -> meetings.clear());
	}

	/** Has him appear where the player can see him. False if there is no place. */
	public static boolean come(ServerPlayer p) {
		ServerLevel level = p.level();
		if (level.dimension() != Level.OVERWORLD || p.isSpectator() || p.isSleeping() || meetings.containsKey(p.getUUID())) return false;
		for (int n = 0; n < 12; n++) {
			Vec3 at = JollyEats.place(level, p, 16, 30);
			if (at.distanceTo(p.position()) < 14 || !sees(level, p, at.add(0, 1.6, 0))) continue;
			Meeting m = new Meeting();
			m.him = JollyRegistry.STEVE.create(level, EntitySpawnReason.EVENT);
			if (m.him == null) return false;
			m.him.snapTo(at.x, at.y, at.z, 0, 0);
			Vec3 d = p.position().subtract(at);
			m.him.face((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
			m.him.jolly();
			level.addFreshEntity(m.him);
			meetings.put(p.getUUID(), m);
			return true;
		}
		return false;
	}

	private static boolean sees(ServerLevel level, ServerPlayer p, Vec3 at) {
		return level.clip(new ClipContext(p.getEyePosition(), at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS;
	}

	/** True once he is gone. */
	private static boolean tick(@org.jspecify.annotations.Nullable ServerPlayer p, Meeting m) {
		if (m.him.isRemoved()) return true;
		ServerLevel level = (ServerLevel) m.him.level();
		if (p == null || p.level() != level || ++m.age > STAYS * 20 || p.distanceTo(m.him) > 60) {
			gone(level, m, false);
			return true;
		}
		if (p.distanceTo(m.him) < 6) {
			gone(level, m, true);
			return true;
		}
		m.him.stare(p.getEyePosition());
		if (m.seen < 0) {
			Vec3 to = m.him.getEyePosition().subtract(p.getEyePosition()).normalize();
			if (to.dot(p.getLookAngle()) > 0.96 && sees(level, p, m.him.getEyePosition())) {
				m.seen = m.age;
				m.him.act(Steve.Act.WAVE);
			}
			return false;
		}
		int since = m.age - m.seen - Steve.Act.WAVE.ticks();
		if (since == 0) m.him.act(Steve.Act.DANCE);
		if (since >= 0 && since % Steve.Act.DANCE.ticks() == 0) level.playSound(null, m.him.getX(), m.him.getY(), m.him.getZ(), JollyRegistry.fx("hero_jig"), SoundSource.NEUTRAL, 2, 1);
		return false;
	}

	private static void gone(ServerLevel level, Meeting m, boolean gift) {
		Vec3 at = m.him.position();
		m.him.discard();
		level.sendParticles(ParticleTypes.SMOKE, at.x, at.y + 1, at.z, 25, 0.25, 0.5, 0.25, 0.02);
		level.sendParticles(ParticleTypes.SNOWFLAKE, at.x, at.y + 1, at.z, 30, 0.3, 0.6, 0.3, 0.05);
		level.playSound(null, at.x, at.y, at.z, JollyRegistry.fx("hero_gone"), SoundSource.NEUTRAL, 1.5F, 1);
		BlockPos b = BlockPos.containing(at);
		if (gift && level.getBlockState(b).canBeReplaced()) level.setBlock(b, JollyRegistry.GREEN_PRESENT.defaultBlockState(), Block.UPDATE_ALL);
	}
}
