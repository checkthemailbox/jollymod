package dev.jolly.world;

import dev.jolly.entity.ChristmasMonster;
import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * A monster of the dimensions, or one of their bosses: those have a health bar, strike the ground and call others to help.
 * Every attack is seen coming: it only lands some time after it began, and not on somebody who is out of reach by then.
 */
public class Fiend extends ChristmasMonster {
	/** @param world whose particles fly when it strikes the ground; @param helper which monster comes when half its health is gone */
	public record Boss(BossEvent.BossBarColor colour, String world, String helper) {}

	/** What it is doing with its whole body. Lasts some ticks (longer for a boss) and lands after this part of them. */
	public enum Move {
		NONE(1, 2), CHOP(17, 0.5F), SWEEP(17, 0.5F), SLAM(24, 0.62F), ROAR(24, 2);

		final int ticks;
		public final float lands;

		Move(int ticks, float lands) {
			this.ticks = ticks;
			this.lands = lands;
		}
	}

	private static final EntityDataAccessor<Byte> MOVE = SynchedEntityData.defineId(Fiend.class, EntityDataSerializers.BYTE);
	private static final double REACH = 7;
	private static final int BETWEEN_SLAMS = 110;
	private final float pitch;
	private final @Nullable Boss boss;
	private final @Nullable ServerBossEvent bar;
	private int slam = BETWEEN_SLAMS;
	private boolean helped, angry;
	private int moveStart;
	private @Nullable Entity struck;

	public Fiend(EntityType<? extends Fiend> type, Level level, Kind kind, float pitch, @Nullable Boss boss) {
		super(type, level, kind);
		this.pitch = pitch;
		this.boss = boss;
		this.bar = boss == null ? null : new ServerBossEvent(getUUID(), getDisplayName(), boss.colour, BossEvent.BossBarOverlay.PROGRESS);
		xpReward = boss == null ? 8 : 250;
	}

	public boolean isBoss() {
		return boss != null;
	}

	@Override
	public float getVoicePitch() {
		return pitch * (0.9F + random.nextFloat() * 0.2F);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(MOVE, (byte) 0);
	}

	@Override
	public void onSyncedDataUpdated(EntityDataAccessor<?> data) {
		super.onSyncedDataUpdated(data);
		if (MOVE.equals(data)) moveStart = tickCount;
	}

	public Move move() {
		return Move.values()[entityData.get(MOVE)];
	}

	/** How far through its move it is, 0 to 1. */
	public float moveTime(float partialTicks) {
		return Math.min(1, (tickCount - moveStart + partialTicks) / moveTicks(move()));
	}

	private int moveTicks(Move move) {
		return boss == null ? move.ticks : move.ticks * 3 / 2;
	}

	public void begin(Move move) {
		entityData.set(MOVE, (byte) move.ordinal());
	}

	/** Only starts the attack: {@link #customServerAiStep} lands it. */
	@Override
	public boolean doHurtTarget(ServerLevel level, Entity target) {
		if (move() != Move.NONE) return false;
		struck = target;
		begin(random.nextBoolean() ? Move.CHOP : Move.SWEEP);
		return true;
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		LivingEntity target = getTarget();
		Move move = move();
		if (move != Move.NONE) {
			int time = tickCount - moveStart, lands = (int) (moveTicks(move) * move.lands);
			getMoveControl().setWantedPosition(getX(), getY(), getZ(), 0); // it stands its ground meanwhile
			if (move == Move.SLAM) {
				if (time == lands) slam(level);
			} else if (struck != null) {
				if (time == lands - 4) setDeltaMovement(getDeltaMovement().add(struck.position().subtract(position()).multiply(1, 0, 1).normalize().scale(0.35)));
				if (time == lands) {
					playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1, pitch);
					if (struck.isAlive() && struck instanceof LivingEntity victim && isWithinMeleeAttackRange(victim)) super.doHurtTarget(level, struck);
				}
			}
			if (time >= moveTicks(move)) {
				begin(Move.NONE);
				struck = null;
			}
		} else if (target != null && !angry && distanceTo(target) > 4) {
			roar();
		}
		angry = target != null;
		if (boss == null) return;
		bar.setProgress(getHealth() / getMaxHealth());
		if (slam > 0) slam--;
		else if (move() == Move.NONE && target != null && distanceTo(target) < REACH) {
			begin(Move.SLAM);
			playSound(SoundEvents.WARDEN_SONIC_CHARGE, 2, 1.4F);
			slam = BETWEEN_SLAMS;
		}
		if (!helped && getHealth() < getMaxHealth() / 2) {
			helped = true;
			roar();
			for (int i = 0; i < 3; i++) {
				BlockPos at = blockPosition().offset(random.nextInt(9) - 4, 1, random.nextInt(9) - 4);
				if (Worlds.CREATURES.get(boss.helper).spawn(level, at, EntitySpawnReason.MOB_SUMMONED) instanceof Mob help) help.setTarget(target);
			}
		}
	}

	private void roar() {
		struck = null;
		begin(Move.ROAR);
		playSound(getAmbientSound(), 2, getVoicePitch() * 0.8F);
	}

	/** Strikes the ground: everybody near who does not jump is hurt and thrown. */
	private void slam(ServerLevel level) {
		level.sendParticles(Worlds.MOTES.get(boss.world), getX(), getY() + 0.3, getZ(), 160, REACH / 2, 0.2, REACH / 2, 0.15);
		playSound(SoundEvents.GENERIC_EXPLODE.value(), 2, 0.6F);
		for (Player player : level.getEntitiesOfClass(Player.class, getBoundingBox().inflate(REACH, 1, REACH), p -> p.onGround() && distanceTo(p) < REACH)) {
			if (player.hurtServer(level, damageSources().mobAttack(this), (float) getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE) * 0.6F)) {
				player.push(player.position().subtract(position()).normalize().scale(0.9).add(0, 0.6, 0));
				player.syncVelocity = true;
			}
		}
	}

	@Override
	public void startSeenByPlayer(ServerPlayer player) {
		super.startSeenByPlayer(player);
		if (bar != null) bar.addPlayer(player);
	}

	@Override
	public void stopSeenByPlayer(ServerPlayer player) {
		super.stopSeenByPlayer(player);
		if (bar != null) bar.removePlayer(player);
	}
}
