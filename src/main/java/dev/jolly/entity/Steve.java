package dev.jolly.entity;

import dev.jolly.feature.Clip;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Somebody who looks like a player of old, in the Alpha world: the one who brings you home (dev.jolly.feature.Guide) and the one who
 * watches (dev.jolly.feature.Watcher); and in the Overworld JollyStranger. Those move him; he has no will of his own, and nothing can touch him.
 */
public class Steve extends Mob {
	/** What he does: an animation from blender/build_steve.py. Only his walk is the game's own. */
	public enum Act {
		WALK, IDLE, WAVE, OPEN, SHOW, BYE, FIGHT, DANCE;

		public final String clip = "steve_" + name().toLowerCase(java.util.Locale.ROOT);

		public int ticks() {
			return this == WALK ? 0 : Math.round(Clip.of(clip).seconds * 20);
		}
	}

	private static final EntityDataAccessor<Integer> ACT = SynchedEntityData.defineId(Steve.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> WATCHER = SynchedEntityData.defineId(Steve.class, EntityDataSerializers.BOOLEAN), JOLLY = SynchedEntityData.defineId(Steve.class, EntityDataSerializers.BOOLEAN);

	/** In the player's game: when he began what he does, and what he did before that. */
	public int since;
	public Act before = Act.WALK;
	private Act last = Act.WALK;

	public Steve(EntityType<? extends Steve> type, Level level) {
		super(type, level);
		noPhysics = true;
		setNoGravity(true);
		setNoAi(true);
		setSilent(true);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(ACT, Act.WALK.ordinal());
		data.define(WATCHER, false);
		data.define(JOLLY, false);
	}

	public Act act() {
		return Act.values()[Math.floorMod(entityData.get(ACT), Act.values().length)];
	}

	public void act(Act act) {
		entityData.set(ACT, act.ordinal());
	}

	/** The one with the white eyes. */
	public boolean watcher() {
		return entityData.get(WATCHER);
	}

	public void watch() {
		entityData.set(WATCHER, true);
		act(Act.IDLE);
	}

	/** The same one in another mood: he wears a Christmas hat (dev.jolly.feature.JollyStranger). */
	public boolean isJolly() {
		return entityData.get(JOLLY);
	}

	public void jolly() {
		watch();
		entityData.set(JOLLY, true);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> data) {
		super.onSyncedDataUpdated(data);
		if (!ACT.equals(data) || last == act()) return;
		before = last;
		last = act();
		since = tickCount;
	}

	/** Turns him at once: his body and his head. */
	public void face(float yaw) {
		setYRot(yaw);
		setYBodyRot(yaw);
		setYHeadRot(yaw);
	}

	/** Turns only his head, towards a place. */
	public void stare(Vec3 at) {
		Vec3 d = at.subtract(getEyePosition());
		setYHeadRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
		setXRot((float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())));
	}

	@Override
	public void travel(Vec3 input) {}

	@Override
	protected void tickHeadTurn(float yaw) {
		yBodyRot = getYRot();
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	protected void doPush(Entity other) {}

	@Override
	public boolean isPickable() {
		return false;
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return false;
	}

	@Override
	public boolean removeWhenFarAway(double distance) {
		return false;
	}
}
