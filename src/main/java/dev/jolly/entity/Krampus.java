package dev.jolly.entity;

import dev.jolly.JollyRegistry;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

/**
 * Krampus lurks in dark caves and in the night, one per server, staring with glowing red eyes while slow,
 * warped Christmas music gives him away. Look him in the eyes and he roars and charges, lifts you by the neck
 * to his face, says "ho ho ho, merry Christmas", puts you down with a gift of coal, iron, gold or diamonds and
 * vanishes in a puff of smoke. He never hurts anyone and cannot be hurt.
 */
public class Krampus extends PathfinderMob {
	public static final int LURKING = 0, CHASING = 1, GRABBING = 2;
	/** The grab: lifted by LIFT_TICKS, the voice at VOICE_TICK, put down from DROP_TICK, gone at SCARE_TICKS. */
	public static final int SCARE_TICKS = 100, LIFT_TICKS = 6, VOICE_TICK = 24, DROP_TICK = 88;
	/** He roars this long once spotted before he runs. */
	public static final int ROAR_TICKS = 20;
	/** Where he holds you, in his own frame (x to his left, z ahead) and how high your feet are lifted. */
	private static final double HOLD_X = -0.08, HOLD_Z = 1.11, HOLD_LIFT = 0.31; // his fist ends up at your neck (measured on the posed mesh)
	/** His eyes in the grab pose, in his frame (measured on the posed mesh): where your camera is held. */
	private static final double EYES_X = 0.1, EYES_Y = 2.1, EYES_Z = 0.75;
	private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(Krampus.class, EntityDataSerializers.INT);
	private static final int SPAWN_EVERY = 400, LIFETIME = 3 * 60 * 20, CHASE_TIMEOUT = 30 * 20;
	private static final double SPOT_RANGE = 40, SPOT_COS = Math.cos(Math.toRadians(7));
	private static @Nullable Krampus current;
	/** The day he last came. Forgotten on a restart, so he may come a second time that night. */
	private static long lastDay = -1;
	private @Nullable UUID target;
	private int stateTicks;
	/** Client side: when the current state began, for the animations. */
	private int clientState = -1, clientStateStart;
	private float grabYaw;
	private @Nullable Vec3 grabAt, holdAt;

	public Krampus(EntityType<? extends Krampus> type, Level level) {
		super(type, level);
		setPersistenceRequired();
	}

	public static AttributeSupplier.Builder createAttributes() {
		return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 100).add(Attributes.MOVEMENT_SPEED, 0.3)
			.add(Attributes.FOLLOW_RANGE, 64).add(Attributes.STEP_HEIGHT, 1.1);
	}

	public int state() {
		return entityData.get(STATE);
	}

	/** Client side: ticks since the current state began. */
	public float stateAge(float partialTicks) {
		return tickCount - clientStateStart + partialTicks;
	}

	private void setState(int s) {
		entityData.set(STATE, s);
		stateTicks = 0;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(STATE, LURKING);
	}

	@Override
	public void tick() {
		super.tick();
		if (!(level() instanceof ServerLevel level)) {
			if (state() != clientState) {
				clientState = state();
				clientStateStart = tickCount;
			}
			return;
		}
		stateTicks++;
		ServerPlayer prey = target == null ? null : level.getServer().getPlayerList().getPlayer(target);
		switch (state()) {
			case LURKING -> {
				ServerPlayer nearest = null;
				for (ServerPlayer p : level.players()) {
					if (!prey(p) || p.distanceToSqr(this) > SPOT_RANGE * SPOT_RANGE) continue;
					if (nearest == null || p.distanceToSqr(this) < nearest.distanceToSqr(this)) nearest = p;
					// he only comes for you once you look him in the eyes (or walk right up to him)
					Vec3 toEyes = getEyePosition().subtract(p.getEyePosition());
					boolean looking = toEyes.normalize().dot(p.getViewVector(1)) > SPOT_COS && p.hasLineOfSight(this);
					if (looking || p.distanceToSqr(this) < 9) {
						target = p.getUUID();
						setState(CHASING);
						level.playSound(null, getX(), getY(), getZ(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 3F, 0.6F);
						return;
					}
				}
				if (nearest != null) {
					getLookControl().setLookAt(nearest, 30, 30);
					// he stalks closer, slowly, and stops to stare once he is near
					if (distanceToSqr(nearest) > 12 * 12) {
						if (stateTicks % 20 == 0) getNavigation().moveTo(nearest, 0.55);
					} else getNavigation().stop();
				}
				if (stateTicks > LIFETIME || nearest == null && stateTicks > 20 * 20) poof(level);
			}
			case CHASING -> {
				if (prey == null || !prey(prey) || stateTicks > CHASE_TIMEOUT) {
					poof(level);
					return;
				}
				getLookControl().setLookAt(prey, 60, 60);
				if (stateTicks < ROAR_TICKS) { // rears up and roars first
					getNavigation().stop();
					return;
				}
				if (stateTicks % 4 == 0 && !getNavigation().moveTo(prey, 2.4)) {
					getMoveControl().setWantedPosition(prey.getX(), prey.getY(), prey.getZ(), 2.4); // no path: straight at you
				}
				if (distanceToSqr(prey) < 2.2 * 2.2) grab(prey);
			}
			case GRABBING -> {
				if (prey == null) {
					poof(level);
					return;
				}
				hold(level, prey);
				if (stateTicks >= SCARE_TICKS) {
					gift(prey);
					poof(level);
				}
			}
			default -> {}
		}
	}

	/** Grabs the player where they stand: he steps up so they are right in front of him, facing him. */
	private void grab(ServerPlayer prey) {
		getNavigation().stop();
		target = prey.getUUID();
		grabAt = prey.position();
		grabYaw = (float) Math.toDegrees(Math.atan2(-(prey.getX() - getX()), prey.getZ() - getZ()));
		Vec3 me = grabAt.subtract(local(HOLD_X, HOLD_Z));
		setNoGravity(true);
		noPhysics = true;
		setNoAi(true); // else his chase move target keeps walking him into you
		snapTo(me.x, prey.getY(), me.z, grabYaw, 0);
		holdAt = position();
		setState(GRABBING);
		level().playSound(null, getX(), getY(), getZ(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 2F, 0.8F);
	}

	/** A point in his frame (x to his left, z ahead) as a world offset. */
	private Vec3 local(double x, double z) {
		double yaw = Math.toRadians(grabYaw);
		return new Vec3(x * Math.cos(yaw) - z * Math.sin(yaw), 0, x * Math.sin(yaw) + z * Math.cos(yaw));
	}

	/** Each tick of the grab: holds him still and the player up at his face, looking him in the eyes. */
	private void hold(ServerLevel level, ServerPlayer prey) {
		int t = stateTicks;
		setDeltaMovement(Vec3.ZERO);
		if (holdAt != null) setPos(holdAt);
		setYRot(grabYaw);
		setYBodyRot(grabYaw);
		setYHeadRot(grabYaw);
		if (grabAt == null) grabAt = prey.position();
		double up = t < LIFT_TICKS ? (double) t / LIFT_TICKS : t < DROP_TICK ? 1 : Math.max(0, 1 - (t - DROP_TICK) / 6.0);
		// no room above (a low tunnel): he holds you where you stand
		BlockPos head = BlockPos.containing(grabAt.x, grabAt.y + 2.3, grabAt.z);
		if (!level.getBlockState(head).getCollisionShape(level, head).isEmpty()) up = 0;
		Vec3 at = grabAt.add(0, up * HOLD_LIFT, 0);
		Vec3 eyes = position().add(local(EYES_X, EYES_Z)).add(0, EYES_Y, 0);
		Vec3 look = eyes.subtract(at.add(0, prey.getEyeHeight(), 0));
		RandomSource r = getRandom();
		float shake = t < LIFT_TICKS + 8 ? 4F : t > VOICE_TICK && t < VOICE_TICK + 30 ? 1.5F : 0.6F;
		float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z)) + (r.nextFloat() - 0.5F) * shake;
		float pitch = (float) -Math.toDegrees(Math.atan2(look.y, look.horizontalDistance())) + (r.nextFloat() - 0.5F) * shake;
		prey.connection.teleport(at.x, at.y, at.z, yaw, pitch);
		prey.setDeltaMovement(Vec3.ZERO);
		prey.resetFallDistance();
		if (t == VOICE_TICK) level.playSound(null, eyes.x, eyes.y, eyes.z, JollyRegistry.KRAMPUS_VOICE, SoundSource.HOSTILE, 2.5F, 1F);
	}

	private static boolean prey(ServerPlayer p) {
		return p.isAlive() && !p.isSpectator() && !p.isCreative();
	}

	/** One of: 16 coal, 5 iron, 5 gold or 2 diamonds. */
	public static ItemStack randomGift(RandomSource random) {
		return switch (random.nextInt(4)) {
			case 0 -> new ItemStack(Items.COAL, 16);
			case 1 -> new ItemStack(Items.IRON_INGOT, 5);
			case 2 -> new ItemStack(Items.GOLD_INGOT, 5);
			default -> new ItemStack(Items.DIAMOND, 2);
		};
	}

	private void gift(ServerPlayer p) {
		ItemStack gift = randomGift(getRandom());
		if (!p.getInventory().add(gift)) spawnAtLocation((ServerLevel) level(), gift);
	}

	private void poof(ServerLevel level) {
		level.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + 1.3, getZ(), 60, 0.5, 1, 0.5, 0.03);
		level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, getX(), getY() + 1.3, getZ(), 20, 0.4, 0.8, 0.4, 0.02);
		level.playSound(null, getX(), getY(), getZ(), SoundEvents.EVOKER_CAST_SPELL, SoundSource.HOSTILE, 1.5F, 0.5F);
		discard();
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		return false;
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	public boolean removeWhenFarAway(double distance) {
		return false; // he leaves by himself
	}

	@Override
	public boolean shouldBeSaved() {
		return false; // a restart sends him away
	}

	/** Once every third night he appears near a player who is in a dark cave or outside. */
	public static void init() {
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			if (level.getGameTime() % SPAWN_EVERY != 0 || level.dimension() != Level.OVERWORLD) return;
			if (current != null && !current.isRemoved()) return; // only one at a time
			long day = level.getOverworldClockTime() / 24000L;
			if (day % 3 != 2 || day == lastDay || !level.isDarkOutside()) return;
			if (level.getRandom().nextInt(6) != 0) return;
			List<ServerPlayer> candidates = level.players().stream().filter(p -> prey(p) && scary(level, p.blockPosition())).toList();
			if (candidates.isEmpty()) return;
			if (spawnNear(level, candidates.get(level.getRandom().nextInt(candidates.size()))) != null) lastDay = day;
		});
	}

	/** A dark cave, or outside at night. */
	private static boolean scary(ServerLevel level, BlockPos pos) {
		boolean cave = level.getBrightness(LightLayer.SKY, pos) == 0 && pos.getY() < level.getSeaLevel() - 8;
		boolean night = level.isDarkOutside() && level.canSeeSky(pos);
		return cave || night;
	}

	public static @Nullable Krampus spawnNear(ServerLevel level, ServerPlayer p) {
		RandomSource r = level.getRandom();
		for (int i = 0; i < 40; i++) {
			double a = r.nextDouble() * Math.PI * 2, d = 14 + r.nextDouble() * 14;
			BlockPos pos = BlockPos.containing(p.getX() + Math.cos(a) * d, p.getY() + r.nextInt(13) - 6, p.getZ() + Math.sin(a) * d);
			for (int dy = 0; dy < 8 && !level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP); dy++) pos = pos.below();
			if (!level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)) continue;
			if (!level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() || !level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()
				|| !level.getBlockState(pos.above(2)).getCollisionShape(level, pos.above(2)).isEmpty()) continue;
			if (level.getMaxLocalRawBrightness(pos) > 4) continue; // he only shows up where it is dark
			Krampus k = JollyRegistry.KRAMPUS.create(level, EntitySpawnReason.EVENT);
			if (k == null) return null;
			k.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, (float) Mth.wrapDegrees(Math.toDegrees(a) + 90), 0);
			level.addFreshEntity(k);
			current = k;
			return k;
		}
		return null;
	}
}
