package dev.jolly.entity;

import dev.jolly.JollyRegistry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.function.Consumer;

/** A sled for two: a boat that likes snow. It is fast on snow and ice, faster still downhill, and crawls on anything else. */
public class Sled extends AbstractBoat {
	private static final float SNOW = 0.955F, GROUND = 0.72F;
	/** Degrees a tick. */
	private static final float TURN = 4.2F;
	/** Client only: its sliding noise (set by the client). */
	public static Consumer<Sled> clientSounds = s -> {};
	/** Client only: the sound that runs, if any. */
	public Object sound;
	private float turned;
	private boolean braking;

	public Sled(EntityType<? extends Sled> type, Level level) {
		super(type, level, () -> JollyRegistry.SLED_ITEM);
	}

	@Override
	protected double rideHeight(EntityDimensions dimensions) {
		return 0.42;
	}

	@Override
	public float maxUpStep() {
		return 1;
	}

	public boolean onSnow() {
		var under = getBlockStateOn();
		return onGround() && (getInBlockState().is(BlockTags.SNOW) || under.is(BlockTags.SNOW) || under.is(BlockTags.ICE));
	}

	@Override
	public float getGroundFriction() {
		return super.getGroundFriction() <= 0 ? 0 : onSnow() ? SNOW : GROUND; // 0: in the air
	}

	/** Its runners would spin it round and round on snow: they only bite until it turns fast enough, and straighten it when let go. */
	@Override
	public void setInput(boolean left, boolean right, boolean up, boolean down) {
		boolean none = left == right;
		super.setInput(none ? turned > 1 : left && turned > -TURN, none ? turned < -1 : right && turned < TURN, up, down);
		braking = down;
	}

	@Override
	public void tick() {
		float yaw = getYRot();
		double high = getY();
		super.tick();
		turned = Mth.wrapDegrees(getYRot() - yaw);
		if (level().isClientSide()) {
			clientSounds.accept(this);
			Vec3 moved = position().subtract(xo, yo, zo);
			if (onSnow() && moved.horizontalDistance() > 0.25) for (int i = 0; i < 2; i++)
				level().addParticle(ParticleTypes.ITEM_SNOWBALL, getRandomX(0.5), getY() + 0.1, getRandomZ(0.5), -moved.x * 0.3, 0.12, -moved.z * 0.3);
		}
		if (!isLocalInstanceAuthoritative() || !onSnow()) return;
		Vec3 v = getDeltaMovement(), ahead = Vec3.directionFromRotation(0, getYRot());
		double along = v.x * ahead.x + v.z * ahead.z, fell = high - getY();
		if (fell > 0.01 && fell < 1.2) along += fell * 0.16 * Math.signum(along); // downhill
		if (braking) along *= 0.9;
		// the runners hold it to where it points
		setDeltaMovement(Mth.lerp(0.18, v.x, ahead.x * along), v.y, Mth.lerp(0.18, v.z, ahead.z * along));
	}
}
