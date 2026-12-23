package dev.jolly.entity;

import dev.jolly.feature.City;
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
	public static final int OUTFITS = 3, COP = 3, RAGER = 4, SWAT = 5;
	/** More outfits, after those. */
	public static final int MORE = 6, CLERK = 12, SUIT = 13, LOOKS = 15;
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
	/** What a frightened one does, for everybody to see. */
	public static final int CALM = 0, HANDS_UP = 1, DOWN = 2, WORKING = 3;
	private static final EntityDataAccessor<Integer> MOOD = SynchedEntityData.defineId(Motorist.class, EntityDataSerializers.INT);
	/** Where a clerk stands, and the store a customer is in. */
	public net.minecraft.core.@Nullable BlockPos post;
	public dev.jolly.world.Calora.@Nullable Store shop;
	/** The chair of somebody who works in an office, where they go for a break, where they are going now, and for how long they have been up. */
	public net.minecraft.core.@Nullable BlockPos desk;
	private java.util.List<net.minecraft.world.phys.Vec3> errands = java.util.List.of();
	private net.minecraft.world.phys.@Nullable Vec3 errand;
	private int up, rest;
	/** How long they are still afraid, how long they keep still for it, of whom, and when they last screamed. */
	private int panic, still, screamed;
	private @Nullable Entity fear;
	/** Ticks they still lie or stumble about after somebody dragged them out of their car (see Theft). */
	public int dazed;

	public Motorist(EntityType<? extends Motorist> type, Level level) {
		super(type, level);
	}

	public static AttributeSupplier.Builder createAttributes() {
		return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.MOVEMENT_SPEED, 0.5);
	}

	/** They walk around desks, not over them. */
	@Override
	protected net.minecraft.world.entity.ai.navigation.PathNavigation createNavigation(Level level) {
		return new net.minecraft.world.entity.ai.navigation.GroundPathNavigation(this, level) {
			@Override
			protected net.minecraft.world.level.pathfinder.PathFinder createPathFinder(int maxVisitedNodes) {
				nodeEvaluator = new net.minecraft.world.level.pathfinder.WalkNodeEvaluator() {
					@Override
					public net.minecraft.world.level.pathfinder.PathType getPathType(net.minecraft.world.level.pathfinder.PathfindingContext context, int x, int y, int z) {
						return City.in(Motorist.this.level()) && dev.jolly.world.Calora.furniture(context.getBlockState(new net.minecraft.core.BlockPos(x, y - 1, z)))
							? net.minecraft.world.level.pathfinder.PathType.BLOCKED : super.getPathType(context, x, y, z);
					}
				};
				return new net.minecraft.world.level.pathfinder.PathFinder(nodeEvaluator, maxVisitedNodes);
			}
		};
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(1, new PanicGoal(this, 0.9) {
			@Override
			protected boolean shouldPanic() {
				return !isPolice() && super.shouldPanic();
			}
		});
		goalSelector.addGoal(2, new net.minecraft.world.entity.ai.goal.RandomStrollGoal(this, 0.5, 20) {
			@Override
			public boolean canUse() {
				return City.in(level()) && prey == null && (shop == null || getRandom().nextInt(4) == 0) && super.canUse();
			}

			@Override
			protected @Nullable net.minecraft.world.phys.Vec3 getPosition() {
				return City.stroll(Motorist.this);
			}
		});
		goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 8));
		goalSelector.addGoal(4, new WaterAvoidingRandomStrollGoal(this, 0.6));
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(LOOK, 0);
		builder.define(MOOD, CALM);
	}

	/** 0 to 2: an ordinary one's outfit; or {@link #COP} or {@link #RAGER}. */
	public int look() {
		return entityData.get(LOOK);
	}

	/** The outfit of somebody on the pavement. */
	public static int anyone(net.minecraft.util.RandomSource random) {
		int n = random.nextInt(OUTFITS + CLERK - MORE);
		return n < OUTFITS ? n : n - OUTFITS + MORE;
	}

	public boolean isPolice() {
		return look() == COP || look() == SWAT;
	}

	public void setLook(int look) {
		entityData.set(LOOK, look);
		if (look == SWAT) {
			getAttribute(Attributes.MAX_HEALTH).setBaseValue(40);
			setHealth(40);
		}
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		if (isPolice() && !City.in(level)) { // from before they were only in Calora
			leave();
			return;
		}
		if (dazed > 0) {
			dazed--;
			getNavigation().stop();
			setDeltaMovement(0, Math.min(0, getDeltaMovement().y), 0);
		} else if (dev.jolly.feature.Theft.holds(getVehicle()) && getVehicle() instanceof Car car) {
			car.botGas = false;
			car.botBrake = car.moved().horizontalDistance() > 0.01;
			car.botSteer = 0;
		} else if (getVehicle() instanceof Car car && car.getFirstPassenger() == this) Traffic.drive(level, this, car);
		else if (prey != null && isPolice() && City.in(level)) City.officer(level, this);
		else if (City.in(level)) feel(level);
		if (tickCount % 20 != 0) return;
		if (desk != null && dev.jolly.feature.Offices.unseen(this)) {
			discard();
			return;
		}
		boolean gone = !(level.getNearestPlayer(this, isPassenger() ? Traffic.FAR : 64) instanceof Player);
		alone = gone ? alone + 1 : 0;
		if (alone > (isPassenger() ? 1 : 20)) leave();
	}

	public boolean isClerk() {
		return look() == CLERK;
	}

	public int mood() {
		return entityData.get(MOOD);
	}

	public boolean afraid() {
		return panic > 0 || prey != null;
	}

	public void calmDown() {
		if (mood() == WORKING) return;
		panic = still = 0;
		entityData.set(MOOD, CALM);
	}

	/** Something terrible happened near: they run, or a few drop to the ground. */
	public void frighten(Entity from) {
		if (isPolice() || prey != null) return;
		getUp();
		boolean first = panic == 0;
		panic = 160 + random.nextInt(100);
		fear = from;
		if (!first) return;
		scream();
		if (isClerk() || random.nextInt(6) == 0) {
			still = panic;
			entityData.set(MOOD, DOWN);
			getNavigation().stop();
		} else scare(from);
	}

	/** Somebody points a gun at them: near, some put their hands up for as long as it lasts. */
	public void threatened(Entity from) {
		if (mood() == HANDS_UP) still = 12;
		else if (panic == 0 && distanceTo(from) < 8 && random.nextInt(5) < 2) handsUp(from);
		else frighten(from);
	}

	public void handsUp(Entity from) {
		getUp();
		if (panic == 0) scream();
		panic = 200;
		still = 12;
		fear = from;
		entityData.set(MOOD, HANDS_UP);
		getNavigation().stop();
		getLookControl().setLookAt(from, 60, 60);
	}

	private void scream() {
		if (tickCount - screamed < 50 && screamed > 0) return;
		screamed = tickCount;
		playSound(dev.jolly.feature.Guns.SCREAMS[getUUID().hashCode() & 1], 1.6F, 0.92F + random.nextFloat() * 0.16F); // everybody keeps their voice
	}

	/** One tick of somebody on foot in Calora: afraid, at the counter, or in the way of a car. */
	private void feel(ServerLevel level) {
		goalSelector.setControlFlag(net.minecraft.world.entity.ai.goal.Goal.Flag.MOVE, panic == 0 && !isClerk() && desk == null);
		if (prey instanceof ServerPlayer p) { // a clerk who shoots back
			if (!p.isAlive() || p.level() != level || --chase <= 0 || distanceToSqr(p) > 40 * 40) {
				prey = null;
				setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
			} else {
				getLookControl().setLookAt(p, 60, 60);
				if (tickCount % 32 == 0 && hasLineOfSight(p)) dev.jolly.feature.Guns.fire(level, this, dev.jolly.feature.Guns.Gun.SHOTGUN, p.getEyePosition().subtract(0, 0.4, 0).subtract(getEyePosition()).normalize(), 1.3, 0.35F);
			}
			return;
		}
		if (still > 0 && --still == 0) {
			entityData.set(MOOD, CALM);
			if (fear != null && panic > 0 && !isClerk()) scare(fear);
		}
		if (panic > 0) {
			panic--;
			if (panic == 0) calmDown();
			else if (still == 0 && fear != null && !isClerk() && tickCount % 5 == 0) {
				if (getNavigation().isDone() && distanceToSqr(fear) < 40 * 40) scare(fear);
				if (random.nextInt(12) == 0) scream();
			}
			if (still > 0 && fear != null && mood() == HANDS_UP) getLookControl().setLookAt(fear, 60, 60);
			return;
		}
		if (isClerk()) {
			if (post != null && tickCount % 20 == 0 && distanceToSqr(net.minecraft.world.phys.Vec3.atBottomCenterOf(post)) > 1) getNavigation().moveTo(post.getX() + 0.5, post.getY(), post.getZ() + 0.5, 1);
			return;
		}
		if (desk != null) {
			work();
			return;
		}
		if (tickCount % 4 != 0) return;
		for (Car car : level.getEntitiesOfClass(Car.class, getBoundingBox().inflate(9, 1, 9), c -> c.moved().horizontalDistance() > 0.3 && c.getFirstPassenger() instanceof Player)) {
			net.minecraft.world.phys.Vec3 go = car.moved().multiply(1, 0, 1).normalize(), to = position().subtract(car.position());
			double ahead = to.dot(go), beside = to.x * -go.z + to.z * go.x;
			if (ahead < 0 || Math.abs(beside) > 2.2) continue;
			double side = beside < 0 ? -1 : 1; // a jump out of the way
			setDeltaMovement(-go.z * side * 0.45, 0.32, go.x * side * 0.45);
			needsSync = true;
			frighten(car.getFirstPassenger());
			return;
		}
	}

	@Override
	protected net.minecraft.world.InteractionResult mobInteract(Player player, net.minecraft.world.InteractionHand hand) {
		if (!isClerk() || dev.jolly.feature.Guns.held(player) != null) return super.mobInteract(player, hand);
		if (player instanceof ServerPlayer p) dev.jolly.feature.Stores.talk(p, this);
		return net.minecraft.world.InteractionResult.SUCCESS;
	}

	// ---------- in an office ----------

	public void startWork(net.minecraft.core.BlockPos chair, java.util.List<net.minecraft.world.phys.Vec3> breaks) {
		desk = chair;
		errands = breaks;
		sit();
	}

	private void sit() {
		errand = null;
		getNavigation().stop();
		setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
		noPhysics = true; // the chair would push them out
		setNoGravity(true);
		snapTo(desk.getX() + 0.5, desk.getY() - 0.08, desk.getZ() + 0.4, 180, 0);
		entityData.set(MOOD, WORKING);
	}

	/** Out of the chair, into the aisle behind it. */
	private void getUp() {
		if (mood() != WORKING) return;
		noPhysics = false;
		setNoGravity(false);
		snapTo(desk.getX() + 0.5, desk.getY(), desk.getZ() + 1.5, getYRot(), 0);
		entityData.set(MOOD, CALM);
		up = rest = 0;
	}

	/** At the desk, now and then to the water cooler or a cabinet, and back. */
	private void work() {
		if (mood() == WORKING) {
			setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO); // without gravity the smallest push would carry them off
			if (errands.isEmpty() || random.nextInt(1200) != 0) return;
			getUp();
			errand = errands.get(random.nextInt(errands.size()));
		}
		net.minecraft.world.phys.Vec3 to = errand != null ? errand : new net.minecraft.world.phys.Vec3(desk.getX() + 0.5, desk.getY(), desk.getZ() + 1.5);
		if (++up > 600) sit(); // the way is blocked
		else if (distanceToSqr(to) < 2.5) { // the path ends up to a block and a half away
			if (errand == null) sit();
			else if (++rest > 80) errand = null;
		} else if (tickCount % 10 == 0 && getNavigation().isDone()) getNavigation().moveTo(to.x, to.y, to.z, 0.8);
	}

	/** Out of the chair first: nothing holds somebody in it, so the knock of a bullet (also a police one that missed) would carry them off into the sky. */
	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		getUp();
		boolean hurt = super.hurtServer(level, source, damage);
		if (hurt && isAlive() && !isPassenger() && City.in(level) && source.getEntity() != null) frighten(source.getEntity());
		return hurt;
	}

	@Override
	public boolean isPushable() {
		return mood() != WORKING && super.isPushable();
	}

	/** Runs from somebody. */
	public void scare(Entity from) {
		net.minecraft.world.phys.Vec3 away = net.minecraft.world.entity.ai.util.DefaultRandomPos.getPosAway(this, 24, 4, from.position());
		if (away != null) getNavigation().moveTo(away.x, away.y, away.z, 1.15);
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
		return isPassenger() || desk != null && random.nextInt(4) != 0 ? null : SoundEvents.VILLAGER_AMBIENT; // an office full of them would be loud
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
