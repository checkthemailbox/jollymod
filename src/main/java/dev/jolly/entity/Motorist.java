package dev.jolly.entity;

import dev.jolly.feature.Traffic;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * A villager who drives a car along the roads (see {@link Traffic}, which does the driving): an ordinary one, a police officer
 * or a road rager. When the car is wrecked or taken away they walk about on foot. They come and go with the traffic.
 */
public class Motorist extends PathfinderMob {
	/** Ordinary ones wear one of three outfits. */
	public static final int OUTFITS = 3, COP = 3, RAGER = 4;
	private static final EntityDataAccessor<Integer> LOOK = SynchedEntityData.defineId(Motorist.class, EntityDataSerializers.INT);

	/** The road they follow (see Roads): its direction and number, and whether they go up or down it. */
	public boolean alongZ;
	public int road, way = 1;
	/** The crossing they last decided at, how long they have been standing, and for how long they still back up. */
	public int crossing = Integer.MIN_VALUE, stuck, back;
	/** Whom a cop or a rager is after, for how long still, and how often the rager hit them. */
	public @Nullable Entity prey;
	public int chase, hits, near, calm;
	private int alone;

	public Motorist(EntityType<? extends Motorist> type, Level level) {
		super(type, level);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.MOVEMENT_SPEED, 0.5);
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(1, new PanicGoal(this, 0.9));
		goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 8));
		goalSelector.addGoal(4, new WaterAvoidingRandomStrollGoal(this, 0.6));
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(LOOK, 0);
	}

	/** 0 to 2: an ordinary one's outfit; or {@link #COP} or {@link #RAGER}. */
	public int look() {
		return entityData.get(LOOK);
	}

	public void setLook(int look) {
		entityData.set(LOOK, look);
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		if (getVehicle() instanceof Car car && car.getFirstPassenger() == this) Traffic.drive(level, this, car);
		if (tickCount % 20 != 0) return;
		boolean gone = !(level.getNearestPlayer(this, isPassenger() ? Traffic.FAR : 64) instanceof Player);
		alone = gone ? alone + 1 : 0;
		if (alone > (isPassenger() ? 1 : 20)) leave();
	}

	/** Gone, with the car if it is one that nobody took. */
	public void leave() {
		Entity vehicle = getVehicle();
		discard();
		if (vehicle instanceof Car car && car.traffic) car.discard();
	}

	/** Somebody pulled them out of the car. */
	public void thrownOut(Player thief) {
		stopRiding();
		angry();
		if (thief instanceof ServerPlayer player) Traffic.offence(player, blockPosition());
	}

	public void angry() {
		playSound(SoundEvents.VILLAGER_NO, 1, look() == RAGER ? 0.7F : 1);
		if (level() instanceof ServerLevel level) level.sendParticles(ParticleTypes.ANGRY_VILLAGER, getX(), getY() + 2, getZ(), 4, 0.3, 0.2, 0.3, 0);
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return isPassenger() ? null : SoundEvents.VILLAGER_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.VILLAGER_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.VILLAGER_DEATH;
	}
}
