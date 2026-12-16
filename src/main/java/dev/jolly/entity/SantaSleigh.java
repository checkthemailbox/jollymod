package dev.jolly.entity;

import dev.jolly.JollyMod;
import dev.jolly.feature.Christmas;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Santa's sleigh with eight reindeer (Rudolph in front). Flies a straight line across the night sky over a
 * player, rings Jingle Bells on note-block bells, and drops wrapped presents over everyone it passes.
 */
public class SantaSleigh extends Entity {
	private static final EntityDataAccessor<Float> VEL_X = SynchedEntityData.defineId(SantaSleigh.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> VEL_Z = SynchedEntityData.defineId(SantaSleigh.class, EntityDataSerializers.FLOAT);
	public static final double SPEED = 0.75;
	private static final int LIFETIME = 20 * 30;

	/** Jingle Bells (public domain): note-block pitch steps, -1 = rest. 4 ticks per step. */
	private static final int[] JINGLE = {
		10, 10, 10, -1, 10, 10, 10, -1, 10, 13, 6, 8, 10, -1, -1, -1,
		11, 11, 11, 11, 11, 10, 10, 10, 10, 8, 8, 10, 8, -1, 13, -1,
	};

	private final Set<UUID> gifted = new HashSet<>();
	private int life;

	public SantaSleigh(EntityType<? extends SantaSleigh> type, Level level) {
		super(type, level);
		this.noPhysics = true;
		this.setNoGravity(true);
	}

	public void launch(Vec3 start, Vec3 direction) {
		Vec3 v = direction.normalize().scale(SPEED);
		setPos(start.x, start.y, start.z);
		entityData.set(VEL_X, (float) v.x);
		entityData.set(VEL_Z, (float) v.z);
		setYRot((float) (Math.toDegrees(Math.atan2(-v.x, v.z))));
	}

	public Vec3 velocity() {
		return new Vec3(entityData.get(VEL_X), Math.sin(tickCount * 0.08) * 0.03, entityData.get(VEL_Z));
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(VEL_X, 0F);
		builder.define(VEL_Z, (float) SPEED);
	}

	@Override
	public void tick() {
		super.tick();
		Vec3 v = velocity();
		if (level() instanceof ServerLevel server) {
			// server moves it; clients interpolate the per-tick position syncs (updateInterval 1)
			setPos(getX() + v.x, getY() + v.y, getZ() + v.z);
			setYRot((float) Math.toDegrees(Math.atan2(-v.x, v.z)));
			serverTick(server);
		} else if (tickCount % 2 == 0) {
			// sparkle trail behind the sleigh and Rudolph's glow
			Vec3 back = getPosition(1F).subtract(v.normalize().scale(3.5));
			level().addParticle(ParticleTypes.END_ROD, back.x, back.y + 0.5, back.z, 0, -0.02, 0);
			level().addParticle(ParticleTypes.SNOWFLAKE, back.x, back.y + 0.3, back.z, 0, -0.05, 0);
		}
	}

	private void serverTick(ServerLevel server) {
		if (++life > LIFETIME) {
			discard();
			return;
		}
		if (life % 4 == 0) {
			int note = JINGLE[(life / 4) % JINGLE.length];
			if (note >= 0) {
				float pitch = (float) Math.pow(2.0, (note - 12) / 12.0);
				server.playSound(null, getX(), getY(), getZ(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.NEUTRAL, 4.0F, pitch);
				if (life % 8 == 0) server.playSound(null, getX(), getY(), getZ(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.NEUTRAL, 2.0F, pitch);
			}
		}
		for (ServerPlayer p : server.players()) {
			double dx = p.getX() - getX(), dz = p.getZ() - getZ();
			if (dx * dx + dz * dz < 10 * 10 && gifted.add(p.getUUID())) dropPresents(server, p);
		}
	}

	private void dropPresents(ServerLevel server, ServerPlayer p) {
		int n = Math.max(1, JollyMod.config.presentsPerPlayer);
		for (int i = 0; i < n; i++) {
			ItemStack present = Christmas.randomPresentItem(server.getRandom());
			ItemEntity item = new ItemEntity(server, getX(), getY() - 1, getZ(), present);
			item.setDeltaMovement((p.getX() - getX()) * 0.04 + server.getRandom().nextGaussian() * 0.08, -0.1,
				(p.getZ() - getZ()) * 0.04 + server.getRandom().nextGaussian() * 0.08);
			item.setGlowingTag(true);
			item.setPickUpDelay(10);
			server.addFreshEntity(item);
		}
		server.sendParticles(ParticleTypes.FIREWORK, getX(), getY(), getZ(), 40, 1.5, 0.5, 1.5, 0.1);
		p.sendSystemMessage(Component.literal("🎅 Ho ho ho! Merry Christmas, " + p.getName().getString() + "! Look up!")
			.withStyle(s -> s.withColor(0xFF4040).withBold(true)));
		server.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.NEUTRAL, 1F, 0.6F);
		Christmas.notifyPhone(p, "Santa Tracker", "Santa dropped " + n + " presents!", "Catch them before they land in the snow 🎁");
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		return false; // you can't shoot down Santa
	}

	@Override
	public boolean isPickable() {
		return false;
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 256 * 256;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {}
}
