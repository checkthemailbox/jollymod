package dev.jolly.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Butterflies and glow moths: they fly about like a bat, but never hang from a ceiling and stay near the ground. */
public class Flutterer extends Bat {
	/** How far above the ground they go, in blocks. */
	private static final int HIGHEST = 4;

	private final SoundEvent wings;

	public Flutterer(EntityType<? extends Flutterer> type, Level level, SoundEvent wings) {
		super(type, level);
		this.wings = wings;
	}

	@Override
	public void setResting(boolean resting) {}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		BlockPos.MutableBlockPos below = blockPosition().mutable();
		for (int i = 0; i < HIGHEST; i++) if (!level.isEmptyBlock(below.move(0, -1, 0))) return;
		Vec3 way = getDeltaMovement();
		setDeltaMovement(way.x, Math.min(way.y, -0.08), way.z);
	}

	/** Butterflies are there for good, like cows; moths come and go like bats. */
	@Override
	public boolean removeWhenFarAway(double distance) {
		return getType().getCategory() == MobCategory.AMBIENT;
	}

	@Override
	public SoundEvent getAmbientSound() {
		return wings;
	}

	@Override
	protected @Nullable SoundEvent getHurtSound(DamageSource source) {
		return null;
	}

	@Override
	protected @Nullable SoundEvent getDeathSound() {
		return null;
	}

	/** A bat's squeak is high; wings are as recorded, and only heard close by. */
	@Override
	public float getVoicePitch() {
		return 0.9F + random.nextFloat() * 0.2F;
	}

	@Override
	protected float getSoundVolume() {
		return 0.4F;
	}
}
