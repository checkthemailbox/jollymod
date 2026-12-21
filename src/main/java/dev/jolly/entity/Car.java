package dev.jolly.entity;

import dev.jolly.JollyRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * A drivable car (blocky box models built in Blender: blender/build_cars.py). Like a boat, the driver's own game moves it and the server checks
 * the moves, so it steers without lag. W: gas, S: brake, A/D: steer, Space: handbrake (a tap pulls it briefly, holding keeps it on),
 * which slows the car and lets the back slide out for
 * a drift, and the scroll wheel shifts the manual gearbox: R, N and 1 to 5, each gear with its own top speed.
 * <p>
 * It runs on fuel (coal, or a fill-up at a gas station), and it can crash: hitting something hard wears it and damages the
 * parts near where it was hit. A damaged part first bends and hangs loose, then breaks off and flies away, and it stays like
 * that until a mechanic fixes it. Bent wheels pull the car to their side, and a worn engine is weaker.
 * The first player to drive it, or the one who placed it, owns it ({@link CarRecords} remembers where it is for the mechanic).
 */
public class Car extends VehicleEntity {
	private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(Car.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> GEAR = SynchedEntityData.defineId(Car.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> FUEL = SynchedEntityData.defineId(Car.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> WEAR = SynchedEntityData.defineId(Car.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> LOST = SynchedEntityData.defineId(Car.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> LOCKED = SynchedEntityData.defineId(Car.class, EntityDataSerializers.BOOLEAN);
	/** Blocks per tick to km/h. */
	public static final double KMH = 20 * 3.6;
	/** About the wheels' radius in blocks (5 to 6 pixels), for how fast they spin. */
	private static final double WHEEL_RADIUS = 0.34;
	/** Sideways grip with the handbrake on: almost none, so the car slides. */
	private static final double DRIFT_GRIP = 0.06;

	/** The gearbox: R (-1), N (0) and 1 to 5. */
	public static final int REVERSE = -1, NEUTRAL = 0, TOP_GEAR = 5;
	/** Each gear's top speed, as a share of the car's top speed, and how hard it pulls (low gears pull hardest). */
	private static final double[] GEAR_TOP = {0.25, 0.42, 0.6, 0.8, 1.0}, GEAR_PULL = {1.6, 1.3, 1.0, 0.8, 0.65};
	private static final double REVERSE_TOP = 0.3;

	/**
	 * The parts that can break off, by the bone they are on in the model (build_cars.py): bumpers with the lights, mirrors,
	 * all the glass, the car's "trim" (its wing or star), the wheels, the hood, the trunk lid and the front doors.
	 */
	public static final String[] PARTS = {"front", "rear", "mirror_l", "mirror_r", "glass", "trim", "wheel_fl", "wheel_fr", "wheel_bl", "wheel_br", "hood", "trunk", "door_l", "door_r"};
	public static final int FRONT = 0, REAR = 1, MIRROR_L = 2, MIRROR_R = 3, GLASS = 4, TRIM = 5, WHEEL_FL = 6, WHEEL_FR = 7, WHEEL_BL = 8, WHEEL_BR = 9, HOOD = 10, TRUNK = 11, DOOR_L = 12, DOOR_R = 13;
	/** The bits of {@link #lost()} for parts that are gone. The same bits, shifted by as many as there are parts, are for bent and loose ones. */
	public static final int GONE = (1 << PARTS.length) - 1;
	/** Where each part is (blocks to the left and forwards of the middle) and how easily it breaks. */
	private static final double[][] PLACE = {{0, 2.3, 1.2}, {0, -2.3, 1.2}, {1, 0.8, 1.3}, {-1, 0.8, 1.3}, {0, 0.3, 0.8}, {0, -2, 0.9}, {0.85, 1.4, 0.6}, {-0.85, 1.4, 0.6},
		{0.85, -1.4, 0.6}, {-0.85, -1.4, 0.6}, {0, 1.6, 1.2}, {0, -1.9, 1.2}, {0.95, 0.2, 1}, {-0.95, 0.2, 1}};
	private static final int WHEELS = 0b1111 << WHEEL_FL;

	/** How fast and rare a car is: the engine its recipe needs and its item's rarity. */
	public enum Tier {
		NORMAL("Normal"), SPORTS("Sports car"), SUPER("Supercar"), HYPER("Hypercar");

		public final String label;

		Tier(String label) {
			this.label = label;
		}
	}

	/**
	 * Every car, a real one each (blender/build_cars.py). Speeds and acceleration are in blocks per tick, grip is how much
	 * sideways sliding each tick removes (1 = none left), turn is degrees per tick at full lock, spawn is how often it is the
	 * one parked in a new chunk (weights), range: blocks it goes on a full tank. sound: its engine (sounds/car/engine_SOUND.ogg).
	 * trim: its model has a "trim" part that can break off. Seats: the hip point of every seat in the model, driver first,
	 * in blocks from the car's centre before turning: x to the left, y up, z forwards (blender/build_cars.py prints them).
	 * A sitting player's eyes are about 1 block above it.
	 */
	public enum Kind {
		CIVIC_TYPE_R("civic_type_r", Tier.NORMAL, "i4_turbo", 0.78, 0.018, 0.84, 5.2, 16, 2600, true,
			0.3438, 0.1875, -0.1875, -0.3438, 0.1875, -0.1875, 0.3438, 0.1875, -0.75, -0.3438, 0.1875, -0.75),
		TRANS_AM("trans_am", Tier.NORMAL, "v8_classic", 0.70, 0.015, 0.74, 4.4, 14, 1800, true,
			0.3438, 0.1562, -0.4375, -0.3438, 0.1562, -0.4375, 0.3438, 0.1562, -1.0, -0.3438, 0.1562, -1.0),
		CYBERTRUCK("cybertruck", Tier.NORMAL, "electric", 0.74, 0.019, 0.82, 3.8, 14, 3200, false,
			0.4062, 0.4062, 0.4375, -0.4062, 0.4062, 0.4375, 0.4688, 0.4062, -0.375, 0, 0.4062, -0.375, -0.4688, 0.4062, -0.375),
		MUSTANG("mustang", Tier.SPORTS, "v8", 1.05, 0.025, 0.74, 4.8, 6, 2000, true,
			0.3438, 0.1875, -0.375, -0.3438, 0.1875, -0.375, 0.3438, 0.1875, -0.875, -0.3438, 0.1875, -0.875),
		GR_SUPRA("gr_supra", Tier.SPORTS, "i6", 1.10, 0.026, 0.78, 5.2, 5, 2200, true,
			0.3438, 0.1562, -0.5625, -0.3438, 0.1562, -0.5625),
		MAYBACH("maybach", Tier.SPORTS, "v12_lux", 1.00, 0.022, 0.84, 4.0, 4, 2000, true,
			0.3438, 0.25, -0.0625, -0.3438, 0.25, -0.0625, 0.3438, 0.25, -0.875, -0.3438, 0.25, -0.875),
		REVUELTO("revuelto", Tier.SUPER, "v12", 1.55, 0.036, 0.76, 5.2, 1.5, 1500, true,
			0.375, 0.0938, -0.125, -0.375, 0.0938, -0.125),
		JESKO("jesko", Tier.HYPER, "v8_hyper", 1.95, 0.042, 0.74, 5.4, 0.5, 1400, true,
			0.375, 0.0938, -0.25, -0.375, 0.0938, -0.25);

		public final String id, sound;
		public final Tier tier;
		public final double maxSpeed, accel, grip, turn, spawnWeight, range;
		public final boolean trim;
		public final int seats;
		/** x, y, z of every seat in a row. */
		private final double[] seat;
		/** The item that places this car and its engine's running loop, set when they are registered. */
		public Item item;
		public SoundEvent engine;

		Kind(String id, Tier tier, String sound, double maxSpeed, double accel, double grip, double turn, double spawnWeight, double range, boolean trim, double... seat) {
			this.id = id;
			this.tier = tier;
			this.sound = sound;
			this.maxSpeed = maxSpeed;
			this.accel = accel;
			this.grip = grip;
			this.turn = turn;
			this.spawnWeight = spawnWeight;
			this.range = range;
			this.trim = trim;
			this.seat = seat;
			this.seats = seat.length / 3;
		}

		/** Where seat i is (0 = the driver's): x to the left, y up, z forwards, in blocks, before turning. */
		public Vec3 seat(int i) {
			i = Mth.clamp(i, 0, seats - 1);
			return new Vec3(seat[3 * i], seat[3 * i + 1], seat[3 * i + 2]);
		}

		/** An electric car: a motor's whine and no starter. */
		public boolean electric() {
			return sound.equals("electric");
		}

		/** Top speed in a gear, in blocks per tick (0 in neutral). */
		public double gearTop(int gear) {
			return gear > 0 ? maxSpeed * GEAR_TOP[Math.min(gear, TOP_GEAR) - 1] : gear < 0 ? maxSpeed * REVERSE_TOP : 0;
		}

		public static Kind byId(int ordinal) {
			Kind[] all = values();
			return all[Mth.clamp(ordinal, 0, all.length - 1)];
		}

		public static Kind byName(String id) {
			for (Kind k : values()) if (k.id.equals(id)) return k;
			return CIVIC_TYPE_R; // a car from an older version that is gone
		}

		public int topSpeedKmh() {
			return (int) Math.round(maxSpeed * KMH);
		}
	}

	/** The local player's keys (set by the client; the server never needs them, the driver's game moves the car). */
	public static Function<Player, Input> clientInput = p -> Input.EMPTY;
	/** Client only: runs the engine sound of a car every tick (set by the client). */
	public static Consumer<Car> clientSounds = c -> {};
	/** Client only: a part broke off this car; the client throws a copy of it (set by the client). */
	public static BiConsumer<Car, Integer> clientDebris = (c, part) -> {};
	/** Client only: the driver's game felt a crash and tells the server (set by the client). */
	public static Crash clientCrash = (car, impact, dir, hit, victim) -> {};

	public interface Crash {
		/** hit: where it touched, from the middle of the car. */
		void report(Car car, double impact, Vec3 direction, Vec3 hit, @Nullable Car victim);
	}

	/** Degrees the car turned this tick: passengers turn with it. */
	private float deltaYaw;
	/** Client only, for the renderer: wheel spin (radians), front wheel angle (degrees), body roll from sliding. */
	public float wheelSpin, wheelSpinO, steer, steerO, roll, rollO;
	/** Client only, for the engine sound: forward speed (blocks per tick), on the gas (or speeding up), sliding sideways. */
	public float clientSpeed;
	public boolean clientThrottle, clientSliding;
	/** Client only: how fast the car slides sideways (blocks per tick, 0 off the ground), for the tyre screech. */
	public float clientSlip;
	/** Client only: this car's running engine and tyre sounds, if any. */
	public Object engineSound, screechSound;
	/** Client only: a broken-off part flying away (a copy of the car that draws only that part, see the client's CarDebris), or -1. */
	public int debrisPart = -1;
	/** Client only: ticks the handbrake stays pulled after a quick tap of Space (a tap between two ticks would be missed). */
	public int handbrakeTap;
	/** Ticks the car is still bouncing back off what it hit: the engine can't fight it. */
	private int bounceTicks;
	/** Client only: the gear the local driver picked (the server's copy may lag behind a quick run through the gears). */
	public int localGear = Integer.MIN_VALUE;
	/** Client only: the broken-off parts last seen, to throw the ones that just broke off (-1: not seen yet). */
	private int seenLost = -1;
	private boolean wasFast;
	private int crashCooldown;
	/** Ticks since the wheels last touched the ground: bumps (snow layers, slabs) lift it for a tick or two without losing control. */
	private int airTicks;
	/** Server only: where the car was a tick ago. Its driver's moves arrive as snaps that reset xo/zo, so they can't tell its speed. */
	private Vec3 lastServerPos;
	/** Client only: where the car was and which way it faced after the last tick. (The game sets xo and yRotO to the
	 * current position just before every tick, so they can't tell how far it moved.) */
	private Vec3 lastClientPos;
	private float lastClientYaw;

	/** Server: the exact fuel (the synced copy is rounded), whose car it is, and which copy of it this is (see CarRecords). */
	private double fuel = 1;
	private UUID carId = UUID.randomUUID();
	private @Nullable UUID owner;
	private int copy;
	private boolean checked, emptyTold, leaving;
	/** Server: how damaged each part is (it bends at 0.4 and breaks off at 1). Only the bent and lost ones are saved. */
	private final float[] damage = new float[PARTS.length];

	public Car(EntityType<? extends Car> type, Level level) {
		super(type, level);
		this.blocksBuilding = true;
	}

	public Kind kind() {
		return Kind.byId(entityData.get(KIND));
	}

	public void setKind(Kind kind) {
		entityData.set(KIND, kind.ordinal());
	}

	/** -1 = R, 0 = N, 1 to 5. For the local driver, the gear they picked. */
	public int gear() {
		if (localGear != Integer.MIN_VALUE && level().isClientSide() && getControllingPassenger() instanceof Player p && p.isLocalPlayer()) return localGear;
		return entityData.get(GEAR);
	}

	public void setGear(int gear) {
		entityData.set(GEAR, Mth.clamp(gear, REVERSE, TOP_GEAR));
	}

	/** 0 to 1. */
	public float fuel() {
		return entityData.get(FUEL);
	}

	public void setFuel(double amount) {
		fuel = Mth.clamp(amount, 0, 1);
		if (Math.abs(fuel - entityData.get(FUEL)) >= 0.001 || fuel == 0 || fuel == 1) entityData.set(FUEL, (float) fuel);
		if (fuel > 0) emptyTold = false;
	}

	/** How damaged it is: 0 = like new, 1 = wrecked. */
	public float wear() {
		return entityData.get(WEAR);
	}

	public void setWear(float wear) {
		entityData.set(WEAR, Mth.clamp(wear, 0, 1));
	}

	/** Bits of {@link #PARTS} that broke off ({@link #GONE}), and above them those that are bent and loose. */
	public int lost() {
		return entityData.get(LOST);
	}

	public void setLost(int lost) {
		entityData.set(LOST, lost);
		if (lost == 0) java.util.Arrays.fill(damage, 0);
	}

	public static boolean gone(int lost, int part) {
		return (lost & 1 << part) != 0;
	}

	public static boolean loose(int lost, int part) {
		return (lost & 1 << part + PARTS.length) != 0;
	}

	public static boolean isWheel(int part) {
		return part >= WHEEL_FL && part <= WHEEL_BR;
	}

	/** lost with one more part broken off, and what is mounted on it: a door's mirror, the wing on the trunk. */
	private int breakOff(int lost, int part) {
		lost = lost & ~(1 << part + PARTS.length) | 1 << part;
		if (part == DOOR_L) return breakOff(lost, MIRROR_L);
		if (part == DOOR_R) return breakOff(lost, MIRROR_R);
		return part == TRUNK && kind().trim && kind() != Kind.MAYBACH ? breakOff(lost, TRIM) : lost;
	}

	/** In the mechanic's hands: nobody can get in. */
	public boolean locked() {
		return entityData.get(LOCKED);
	}

	public void setLocked(boolean locked) {
		entityData.set(LOCKED, locked);
	}

	/** Too broken to drive: worn out, or a wheel came off. */
	public boolean wrecked() {
		return wear() >= 1 || (lost() & WHEELS) != 0;
	}

	/** The engine runs: someone drives, there is fuel, and it is not wrecked or in the shop. */
	public boolean engineOn() {
		return getControllingPassenger() != null && fuel() > 0 && !wrecked() && !locked();
	}

	public UUID carId() {
		return carId;
	}

	public @Nullable UUID owner() {
		return owner;
	}

	public void setOwner(@Nullable UUID owner) {
		this.owner = owner;
	}

	int copy() {
		return copy;
	}

	void setIdentity(UUID carId, int copy) {
		this.carId = carId;
		this.copy = copy;
	}

	/** About to be taken away by the mechanic: it is not gone for good, so its record stays. */
	void leave() {
		leaving = true;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(KIND, 0);
		builder.define(GEAR, 1); // parked in first
		builder.define(FUEL, 1F);
		builder.define(WEAR, 0F);
		builder.define(LOST, 0);
		builder.define(LOCKED, false);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		output.putString("Kind", kind().id);
		output.putInt("Gear", entityData.get(GEAR));
		output.putFloat("Fuel", (float) fuel);
		output.putFloat("Wear", wear());
		output.putInt("Lost", lost());
		output.putBoolean("Locked", locked());
		output.store("CarId", UUIDUtil.CODEC, carId);
		if (owner != null) output.store("Owner", UUIDUtil.CODEC, owner);
		output.putInt("Copy", copy);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		setKind(Kind.byName(input.getStringOr("Kind", "civic_type_r")));
		setGear(input.getIntOr("Gear", 1));
		setFuel(input.getFloatOr("Fuel", 1F));
		setWear(input.getFloatOr("Wear", 0F));
		setLost(input.getIntOr("Lost", 0));
		setLocked(input.getBooleanOr("Locked", false));
		input.read("CarId", UUIDUtil.CODEC).ifPresent(id -> carId = id);
		owner = input.read("Owner", UUIDUtil.CODEC).orElse(null);
		copy = input.getIntOr("Copy", 0);
	}

	@Override
	protected Item getDropItem() {
		return kind().item;
	}

	@Override
	public ItemStack getPickResult() {
		return new ItemStack(kind().item);
	}

	/** Picked up: the item keeps its fuel, damage and owner, and the car gets them back when it is placed again. */
	@Override
	public @Nullable ItemEntity spawnAtLocation(ServerLevel level, ItemStack stack) {
		if (stack.is(kind().item)) dev.jolly.item.CarItem.store(stack, this);
		return super.spawnAtLocation(level, stack);
	}

	/** From a car item's saved state. */
	public void restore(float fuel, float wear, int lost, @Nullable UUID carId, @Nullable UUID owner) {
		setFuel(fuel);
		setWear(wear);
		setLost(lost);
		if (carId != null) this.carId = carId;
		this.owner = owner;
	}

	@Override
	public void remove(RemovalReason reason) {
		if (level() instanceof ServerLevel level && owner != null) {
			if (reason.shouldDestroy() && !leaving) CarRecords.get(level.getServer()).forget(carId);
			else if (!leaving) CarRecords.get(level.getServer()).update(this);
		}
		super.remove(reason);
	}

	// ---------- riding ----------

	/** How many eighths of a tank an item puts in: coal and charcoal one, a block of coal nine. */
	public static int fuelIn(ItemStack stack) {
		return stack.is(Items.COAL) || stack.is(Items.CHARCOAL) ? 1 : stack.is(Items.COAL_BLOCK) ? 9 : 0;
	}

	@Override
	public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
		ItemStack held = player.getItemInHand(hand);
		if (fuelIn(held) > 0 && fuel() < 0.99F) { // coal goes in the tank
			if (level() instanceof ServerLevel server) {
				setFuel(fuel + fuelIn(held) / 8.0);
				held.consume(1, player);
				server.playSound(null, getX(), getY(), getZ(), SoundEvents.BUCKET_EMPTY_LAVA, SoundSource.NEUTRAL, 0.7F, 1.4F);
				player.sendOverlayMessage(Component.literal("Fuel: " + Math.round(fuel * 100) + "%"));
				record();
			}
			return InteractionResult.SUCCESS;
		}
		if (locked()) {
			if (!level().isClientSide()) player.sendOverlayMessage(Component.literal("The mechanic is still working on this car"));
			return InteractionResult.SUCCESS;
		}
		if (player.isSecondaryUseActive() || !canAddPassenger(player)) return InteractionResult.PASS;
		if (!level().isClientSide()) {
			return player.startRiding(this) ? InteractionResult.SUCCESS : InteractionResult.PASS;
		}
		return InteractionResult.SUCCESS;
	}

	/** The first player to drive it keeps it. */
	@Override
	protected void addPassenger(Entity passenger) {
		super.addPassenger(passenger);
		if (owner == null && passenger instanceof ServerPlayer player && getControllingPassenger() == player) {
			owner = player.getUUID();
			record();
		}
	}

	@Override
	protected boolean canAddPassenger(Entity passenger) {
		return getPassengers().size() < kind().seats && !locked(); // the driver, then every passenger seat the real car has
	}

	@Override
	public LivingEntity getControllingPassenger() {
		return getFirstPassenger() instanceof Player p ? p : null;
	}

	@Override
	protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dimensions, float scale) {
		// the first one in drives; when the driver gets out, the next one along takes the wheel
		return kind().seat(Math.max(0, getPassengers().indexOf(passenger))).yRot(-getYRot() * Mth.DEG_TO_RAD);
	}

	@Override
	protected void positionRider(Entity passenger, MoveFunction move) {
		super.positionRider(passenger, move);
		// passengers turn with the car, so the view swings round a corner
		passenger.setYRot(passenger.getYRot() + deltaYaw);
		if (passenger instanceof LivingEntity living) {
			living.setYHeadRot(living.getYHeadRot() + deltaYaw);
			living.setYBodyRot(getYRot());
		}
	}

	@Override
	public void onPassengerTurned(Entity passenger) {
		if (passenger instanceof LivingEntity living) living.setYBodyRot(getYRot());
	}

	@Override
	public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
		// out of the door next to their seat, else the other side, behind or in front
		float yaw = getYRot() * Mth.DEG_TO_RAD;
		Vec3 seat = kind().seat(Math.max(0, getPassengers().indexOf(passenger)));
		double side = seat.x < 0 ? -1 : 1, z = seat.z;
		double[][] tries = {{side * 1.8, z}, {-side * 1.8, z}, {side * 1.8, 0}, {-side * 1.8, 0}, {0, -3.4}, {0, 3.4}};
		for (double[] t : tries) {
			Vec3 spot = new Vec3(t[0], 0, t[1]).yRot(-yaw).add(position());
			for (Pose pose : passenger.getDismountPoses()) {
				for (double dy = 0; dy <= 1.0; dy += 0.5) {
					Vec3 at = spot.add(0, dy, 0);
					if (DismountHelper.canDismountTo(level(), at, passenger, pose)) {
						passenger.setPose(pose);
						return at;
					}
				}
			}
		}
		return super.getDismountLocationForPassenger(passenger);
	}

	// ---------- collisions ----------

	@Override
	public boolean canCollideWith(Entity other) {
		return !(other instanceof LivingEntity) && AbstractBoat.canVehicleCollide(this, other); // it drives over those
	}

	@Override
	public boolean canBeCollidedWith(Entity other) {
		return debrisPart < 0; // solid like a boat: you can stand on it, and cars bump into each other
	}

	/** A flying part is small. */
	@Override
	protected AABB makeBoundingBox(Vec3 pos) {
		return debrisPart >= 0 ? AABB.ofSize(pos.add(0, 0.2, 0), 0.5, 0.4, 0.5) : super.makeBoundingBox(pos);
	}

	@Override
	public boolean isPushable() {
		return false;
	}

	@Override
	public boolean isPickable() {
		return !isRemoved() && debrisPart < 0;
	}

	@Override
	public float maxUpStep() {
		return 1.0F; // drives up a block like a horse walks up one
	}

	@Override
	public boolean causeFallDamage(double distance, float multiplier, DamageSource source) {
		return false; // the suspension takes it, for the car and whoever is in it
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (locked()) return false; // the mechanic's
		return super.hurtServer(level, source, amount * 0.25F); // tougher than a boat: about 16 punches to pick it up
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 160 * 160;
	}

	/**
	 * Small things a car drives straight through and breaks: plants, bamboo, cactus, cobwebs, flower pots, dripstone. Not
	 * crops, which somebody planted, and nothing that holds things or makes redstone work.
	 */
	public static boolean breakable(BlockState state) {
		if (state.isAir() || state.hasBlockEntity() || !state.getFluidState().isEmpty()) return false;
		if (state.is(BlockTags.CROPS) || state.is(Blocks.FARMLAND)) return false;
		return state.is(BlockTags.REPLACEABLE_BY_TREES) || state.is(BlockTags.FLOWERS) || state.is(BlockTags.SAPLINGS)
			|| state.is(BlockTags.SMALL_FLOWERS) || state.is(BlockTags.FLOWER_POTS) || state.is(Blocks.BAMBOO) || state.is(Blocks.BAMBOO_SAPLING) || state.is(Blocks.CACTUS) || state.is(Blocks.SUGAR_CANE)
			|| state.is(Blocks.SWEET_BERRY_BUSH) || state.is(Blocks.COBWEB) || state.is(Blocks.POINTED_DRIPSTONE)
			|| state.is(Blocks.DEAD_BUSH) || state.is(Blocks.BIG_DRIPLEAF) || state.is(Blocks.BIG_DRIPLEAF_STEM) || state.is(Blocks.SMALL_DRIPLEAF)
			|| state.is(Blocks.CHORUS_PLANT) || state.is(Blocks.CHORUS_FLOWER) || state.is(Blocks.SEA_PICKLE) || state.is(Blocks.CACTUS_FLOWER)
			|| state.is(Blocks.BROWN_MUSHROOM) || state.is(Blocks.RED_MUSHROOM) || state.is(Blocks.GLOW_LICHEN) || state.is(Blocks.CAVE_VINES)
			|| state.is(Blocks.CAVE_VINES_PLANT) || state.is(Blocks.WEEPING_VINES) || state.is(Blocks.TWISTING_VINES) || state.is(Blocks.SCAFFOLDING);
	}

	/** Blocks in a box that the car breaks on its way. */
	private List<BlockPos> breakableIn(AABB box) {
		List<BlockPos> out = new ArrayList<>();
		for (BlockPos pos : BlockPos.betweenClosed(Mth.floor(box.minX), Mth.floor(box.minY), Mth.floor(box.minZ), Mth.floor(box.maxX), Mth.floor(box.maxY), Mth.floor(box.maxZ)))
			if (breakable(level().getBlockState(pos))) out.add(pos.immutable());
		return out;
	}

	// ---------- driving ----------

	@Override
	public void tick() {
		if (getHurtTime() > 0) setHurtTime(getHurtTime() - 1);
		if (getDamage() > 0) setDamage(getDamage() - 1);
		if (crashCooldown > 0) crashCooldown--;
		super.tick();
		deltaYaw = 0;
		if (isLocalInstanceAuthoritative()) {
			drive();
		} else {
			setDeltaMovement(Vec3.ZERO);
		}
		applyEffectsFromBlocks();
		if (level() instanceof ServerLevel server) serverTick(server);
		else clientTick();
	}

	private void serverTick(ServerLevel server) {
		if (!checked) { // an older copy of a car the mechanic has taken away
			checked = true;
			if (owner != null && !CarRecords.get(server.getServer()).current(this)) {
				leaving = true;
				discard();
				return;
			}
			if (owner != null) record();
		}
		Vec3 now = position(), moved = lastServerPos == null ? Vec3.ZERO : now.subtract(lastServerPos);
		lastServerPos = now;
		Vec3 flat = new Vec3(moved.x, 0, moved.z);
		ram(server, flat);
		// it breaks the small things it drove through
		double speed = flat.length();
		if (speed > 0.05 && speed < 5) {
			Entity driver = getControllingPassenger();
			for (BlockPos pos : breakableIn(getBoundingBox().inflate(0.25, 0, 0.25).expandTowards(flat))) server.destroyBlock(pos, true, driver);
		}
		if (speed > 0.55 && speed < 5 && random.nextInt(80) == 0) // at speed the wind tears off what hangs loose
			for (int part : new int[] {HOOD, TRUNK, DOOR_L, DOOR_R, FRONT, REAR}) if (loose(lost(), part)) {
				setLost(breakOff(lost(), part));
				server.playSound(null, getX(), getY(), getZ(), SoundEvents.ZOMBIE_ATTACK_IRON_DOOR, SoundSource.NEUTRAL, 0.6F, 1.1F);
				record();
				break;
			}
		if (getControllingPassenger() instanceof Player driver && !locked()) {
			if (fuel > 0 && !wrecked()) {
				Kind k = kind();
				double used = 1.0 / 36000 + Math.min(speed, 3) / k.range * (0.6 + 0.4 * Math.min(1, speed / k.maxSpeed));
				setFuel(fuel - used);
				if (tickCount % 100 == 0) record();
			} else if (fuel <= 0 && !emptyTold) {
				emptyTold = true;
				driver.sendOverlayMessage(Component.literal("Out of fuel! Right-click the car with coal, or find a gas station"));
			}
		}
		if (tickCount % 400 == 0 && owner != null) record();
	}

	public void refreshRecord() {
		record();
	}

	/** Brings its owner's record (for the mechanic) up to date. */
	void record() {
		if (owner != null && level() instanceof ServerLevel level && !leaving) CarRecords.get(level.getServer()).update(this);
	}

	private void drive() {
		Kind k = kind();
		Input in = getControllingPassenger() instanceof Player p ? clientInput.apply(p) : Input.EMPTY;
		float yaw = getYRot() * Mth.DEG_TO_RAD;
		Vec3 forward = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw)), side = new Vec3(Mth.cos(yaw), 0, Mth.sin(yaw));
		Vec3 v = getDeltaMovement();
		double speed = v.x * forward.x + v.z * forward.z, slide = v.x * side.x + v.z * side.z, up = v.y;
		boolean handbrake = in.jump() || handbrakeTap > 0;
		if (handbrakeTap > 0) handbrakeTap--;
		boolean water = isInWater();
		int gear = gear();
		double health = 1 - 0.4 * Mth.clamp((wear() - 0.3) / 0.7, 0, 1); // a worn engine is weaker
		double top = k.gearTop(gear) * health, accel = k.accel * health;
		int lost = lost(), bent = Integer.bitCount(lost >> PARTS.length & WHEELS);
		boolean power = fuel() > 0 && !wrecked() && !locked();

		airTicks = onGround() ? 0 : airTicks + 1;
		if (bounceTicks > 0) { // bouncing back off a wall or a car: it rolls back, slowing, whatever the pedals say
			bounceTicks--;
			speed *= 0.86;
			slide *= 0.86;
		} else if (airTicks < 4) {
			if (in.forward() && !in.backward() && power && gear != NEUTRAL) {
				double dir = gear > 0 ? 1 : -1, along = speed * dir;
				if (along < 0) along = Math.min(0, along + k.accel * 3); // still rolling the other way: that stops it first
				else if (along < top) along = Math.min(top, along + accel * (gear > 0 ? GEAR_PULL[gear - 1] : 1) * Math.max(0.15, 1 - (along / top) * (along / top)));
				speed = along * dir;
			} else if (in.backward() && !in.forward()) {
				speed = speed > 0 ? Math.max(0, speed - k.accel * 3) : Math.min(0, speed + k.accel * 3); // brakes
			} else {
				speed *= gear == NEUTRAL || !power ? 0.985 : 0.97; // rolling to a stop; in gear the engine holds it back
				if (Math.abs(speed) < 0.003) speed = 0;
			}
			// too fast for the gear it is in (shifted down): the engine brakes it down to that gear's top speed
			if (power && gear > 0 && speed > top) speed = Math.max(top, speed - k.accel * 1.5);
			if (power && gear < 0 && speed < -top) speed = Math.min(-top, speed + k.accel * 1.5);
			// the handbrake locks the back wheels: it brakes (less than the foot brake), and they slide
			if (handbrake) speed = speed > 0 ? Math.max(0, speed - k.accel * 1.4) : Math.min(0, speed + k.accel * 1.4);
			speed = Mth.clamp(speed, -k.maxSpeed * REVERSE_TOP, k.maxSpeed);

			// steering needs the car to roll; it turns less at top speed, and the handbrake swings the back out
			int steer = (in.left() ? 1 : 0) - (in.right() ? 1 : 0);
			if (steer != 0) {
				double rolling = Mth.clamp(Math.abs(speed) / 0.2, 0, 1);
				double highSpeed = 1 / (1 + Math.abs(speed) * 0.5);
				deltaYaw = (float) (-steer * k.turn * rolling * highSpeed * (handbrake ? 1.6 : 1) * Math.signum(speed));
			}
			for (int part = WHEEL_FL; part <= WHEEL_BR; part++) // a bent wheel pulls the car to its side
				if (loose(lost, part)) deltaYaw -= (float) (Math.signum(PLACE[part][0]) * (part <= WHEEL_FR ? 0.5 : 0.2) * Mth.clamp(speed / 0.3, -1, 1));
			slide *= 1 - (handbrake ? DRIFT_GRIP : k.grip * (1 - 0.1 * bent));
		} else {
			speed *= 0.995; // in the air: keep going, no grip to steer with
			slide *= 0.995;
		}
		// on the ground a small push down keeps the wheels touching it (else every other tick would count as in the air)
		up = onGround() ? -0.08 : (up - 0.08) * 0.98;
		if (water) {
			speed *= 0.7;
			slide *= 0.7;
		}

		setYRot(getYRot() + deltaYaw);
		yaw = getYRot() * Mth.DEG_TO_RAD;
		// the velocity keeps its direction when the car turns: grip then pulls it round, which is what makes it slide
		Vec3 newForward = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
		Vec3 newSide = new Vec3(Mth.cos(yaw), 0, Mth.sin(yaw));
		Vec3 keep = forward.scale(speed).add(side.scale(slide));
		double f = keep.dot(newForward), s = keep.dot(newSide);
		Vec3 motion = newForward.scale(f).add(newSide.scale(s)).add(0, up, 0);
		setDeltaMovement(motion);
		// small things in the way (bamboo, cactus, plants) don't stop it: it goes through, and the server breaks them
		if (level().isClientSide() && Math.hypot(motion.x, motion.z) > 0.05)
			for (BlockPos pos : breakableIn(getBoundingBox().expandTowards(motion.x, 0, motion.z).inflate(0.1, 0, 0.1)))
				level().setBlock(pos, Blocks.AIR.defaultBlockState(), 11);
		move(MoverType.SELF, motion);

		double hit = Math.hypot(motion.x, motion.z);
		if (horizontalCollision) {
			// the wall stops the part of the motion that went into it (a scrape along it keeps the rest): that's the hit
			Vec3 after = getDeltaMovement();
			double impact = hit - Math.hypot(after.x, after.z);
			// and it bounces back off it, farther the harder it hit (a scrape along a wall just slows it)
			Vec3 into = new Vec3(motion.x - after.x, 0, motion.z - after.z);
			if (impact > 0.12 && into.lengthSqr() > 1e-4) {
				Vec3 back = into.normalize().scale(-Math.min(0.6, impact * 0.5 + 0.08));
				setDeltaMovement(after.x * 0.5 + back.x, after.y, after.z * 0.5 + back.z);
				bounceTicks = 10;
			} else setDeltaMovement(after.x * 0.3, after.y, after.z * 0.3);
			if (impact > 0.25 && crashCooldown == 0 && level().isClientSide()) {
				crashCooldown = 10;
				Vec3 dir = new Vec3(motion.x, 0, motion.z).normalize();
				Car victim = carAhead(dir);
				clientCrash.report(this, impact, dir, touching(dir, victim), victim);
			}
		}
		wasFast = hit > 0.45;
	}

	/** The middle of what it touches in a direction, from the middle of the car: a wall's edge at one corner, or all of its front. */
	private Vec3 touching(Vec3 dir, @Nullable Car victim) {
		AABB box = getBoundingBox().move(dir.scale(0.15));
		box = box.setMinY(box.minY + 0.05);
		Vec3 sum = Vec3.ZERO;
		double weight = 0;
		List<AABB> all = new ArrayList<>();
		if (victim != null) all.add(victim.getBoundingBox());
		else for (var shape : level().getBlockCollisions(this, box)) all.addAll(shape.toAabbs());
		for (AABB one : all) if (one.intersects(box)) {
			AABB both = one.intersect(box);
			double size = both.getXsize() * both.getYsize() * both.getZsize();
			sum = sum.add(both.getCenter().scale(size));
			weight += size;
		}
		return weight < 1e-6 ? dir : sum.scale(1 / weight).subtract(position());
	}

	/** The car it just ran into, if it was one. */
	private @Nullable Car carAhead(Vec3 dir) {
		AABB box = getBoundingBox().move(dir.scale(0.6)).inflate(0.2);
		for (Entity e : level().getEntities(this, box, e -> e instanceof Car && !e.isRemoved())) return (Car) e;
		return null;
	}

	/**
	 * Server: a crash. impact: how much speed it lost (blocks per tick); from: the way the hit came from, in the world
	 * (towards the other thing); hit: where it touched, from the middle of the car. Wears the car, bends and breaks off the
	 * parts around there (farther around the harder it was), hurts whoever is inside a little on a hard one.
	 */
	public void crash(ServerLevel level, double impact, Vec3 from, Vec3 hit) {
		if (locked() || impact < 0.25) return;
		float yaw = getYRot() * Mth.DEG_TO_RAD;
		Vec3 forward = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw)), left = new Vec3(Mth.cos(yaw), 0, Mth.sin(yaw));
		// the box that hits things is square and the body longer than wide, so what touches the box is stretched onto the body
		double half = getBbWidth() / 2, f = Mth.clamp(hit.dot(forward) / half, -1, 1) * 2.3, s = Mth.clamp(hit.dot(left) / half, -1, 1) * 0.95;
		boolean wasWrecked = wrecked();
		setWear(wear() + (float) Math.max(0, (impact - 0.2) * 0.45));
		int lost = lost(), before = lost;
		double reach = 0.8 + impact * 0.7;
		for (int part = 0; part < PARTS.length; part++) {
			if (gone(lost, part) || part == TRIM && !kind().trim) continue;
			double[] at = PLACE[part];
			double ds = s - at[0], df = f - (part == TRIM && kind() == Kind.MAYBACH ? 2.3 : at[1]); // the Maybach's trim is the star on its nose
			if (loose(lost, part)) damage[part] = Math.max(damage[part], 0.4F);
			damage[part] += (float) ((impact - 0.2) * 1.6 * at[2] * Math.exp(-(ds * ds + df * df) / (reach * reach)) * (0.85 + random.nextFloat() * 0.3));
			if (damage[part] >= 1) lost = breakOff(lost, part);
			else if (damage[part] >= 0.4 && part != GLASS) lost |= 1 << part + PARTS.length;
		}
		if (lost != before) setLost(lost);
		float loud = (float) Mth.clamp(impact, 0.4, 1.5);
		level.playSound(null, getX(), getY(), getZ(), SoundEvents.ZOMBIE_ATTACK_IRON_DOOR, SoundSource.NEUTRAL, loud, 0.75F);
		if (impact > 0.8) level.playSound(null, getX(), getY(), getZ(), SoundEvents.ANVIL_LAND, SoundSource.NEUTRAL, loud * 0.6F, 0.6F);
		if ((lost & ~before & 1 << GLASS) != 0) {
			level.playSound(null, getX(), getY() + 1, getZ(), SoundEvents.GLASS_BREAK, SoundSource.NEUTRAL, 1.2F, 0.9F);
			level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.GLASS.defaultBlockState()), getX(), getY() + 1, getZ(), 40, 0.8, 0.4, 0.8, 0.2);
		}
		level.sendParticles(ParticleTypes.CRIT, getX() + from.x, getY() + 0.6, getZ() + from.z, (int) (impact * 20), 0.4, 0.3, 0.4, 0.3);
		if (impact > 0.7) for (Entity passenger : getPassengers())
			if (passenger instanceof LivingEntity living) living.hurtServer(level, damageSources().flyIntoWall(), (float) Math.min(10, (impact - 0.7) * 8));
		if (wrecked() && !wasWrecked && getControllingPassenger() instanceof Player driver)
			driver.sendOverlayMessage(Component.literal((lost & WHEELS) != 0 ? "A wheel came off! Take the car to a mechanic" : "The car is wrecked! Take it to a mechanic"));
		record();
	}

	/** Mobs and players in the way get hit, harder the faster you go. */
	private void ram(ServerLevel level, Vec3 moved) {
		double speed = moved.horizontalDistance();
		if (speed < 0.15 || speed > 5) return; // more than 5 blocks in a tick is a teleport, not driving
		LivingEntity driver = getControllingPassenger();
		DamageSource source = driver instanceof Player p ? damageSources().playerAttack(p) : driver != null ? damageSources().mobAttack(driver) : damageSources().generic();
		Vec3 dir = moved.normalize();
		for (Entity e : level.getEntities(this, getBoundingBox().inflate(0.3, 0, 0.3).expandTowards(-moved.x, 0, -moved.z), e -> e instanceof LivingEntity && !hasPassenger(e) && e.isAlive())) {
			LivingEntity target = (LivingEntity) e;
			double damage = target instanceof Player ? (speed - 0.25) * 14 : speed * 40; // a cow is dead at a quarter of a block per tick
			if (damage > 0 && target.hurtServer(level, source, (float) damage)) {
				target.knockback(Math.min(3, speed * 2), -dir.x, -dir.z, source, 0);
			}
		}
	}

	private void clientTick() {
		if (debrisPart >= 0) return; // a flying part: the client moves it
		// this tick's movement, for the car the local player drives and for others moved by the server alike
		Vec3 now = position();
		double movedX = lastClientPos == null ? 0 : now.x - lastClientPos.x, movedZ = lastClientPos == null ? 0 : now.z - lastClientPos.z;
		if (movedX * movedX + movedZ * movedZ > 25) movedX = movedZ = 0; // a teleport, not driving
		float turned = lastClientPos == null ? 0 : Mth.wrapDegrees(getYRot() - lastClientYaw);
		lastClientPos = now;
		lastClientYaw = getYRot();
		float yaw = getYRot() * Mth.DEG_TO_RAD;
		double speed = movedX * -Mth.sin(yaw) + movedZ * Mth.cos(yaw);
		double slide = movedX * Mth.cos(yaw) + movedZ * Mth.sin(yaw);
		wheelSpinO = wheelSpin;
		steerO = steer;
		rollO = roll;
		wheelSpin += (float) (speed / WHEEL_RADIUS);
		Input in = getControllingPassenger() instanceof Player p ? clientInput.apply(p) : Input.EMPTY; // only the local driver's keys are known
		int keys = (in.left() ? 1 : 0) - (in.right() ? 1 : 0);
		// the wheels and the steering wheel follow the driver's keys, also when it stands still; for others, how it turns
		float lock = keys != 0 ? keys * 30 / (1 + (float) Math.abs(speed) * 0.5F) : Mth.clamp(-turned * (speed < 0 ? -6 : 6), -30, 30);
		steer += (lock - steer) * 0.4F;
		roll += ((float) Mth.clamp(slide * 12, -6, 6) - roll) * 0.3F;
		clientThrottle = in.forward() || Math.abs(speed) - Math.abs(clientSpeed) > 0.002;
		clientSpeed = (float) speed;
		clientSliding = onGround() && Math.abs(slide) > 0.12;
		clientSlip = onGround() ? (float) Math.abs(slide) : 0;
		clientSounds.accept(this);
		// parts that just broke off fly away
		int lost = lost();
		if (seenLost != -1 && (lost & ~seenLost) != 0)
			for (int part = 0; part < PARTS.length; part++) if ((lost & ~seenLost & 1 << part) != 0) clientDebris.accept(this, part);
		seenLost = lost;
		// tyre smoke from the back wheels while sliding
		if (clientSliding) {
			Vec3 back = new Vec3(0, 0.1, -1.2).yRot(-yaw).add(position());
			Vec3 across = new Vec3(0.8, 0, 0).yRot(-yaw);
			for (int s = -1; s <= 1; s += 2) {
				level().addParticle(ParticleTypes.CLOUD, back.x + across.x * s, back.y, back.z + across.z * s, 0, 0.02, 0);
			}
		}
		// a damaged engine smokes, a wrecked one burns
		float wear = wear();
		if (wear > 0.45F && random.nextFloat() < wear * 0.6F) {
			Vec3 hood = new Vec3((random.nextFloat() - 0.5) * 0.6, 0.9, 1.4).yRot(-yaw).add(position());
			level().addParticle(wear > 0.75F ? ParticleTypes.LARGE_SMOKE : ParticleTypes.SMOKE, hood.x, hood.y, hood.z, 0, 0.04, 0);
			if (wear >= 1 && random.nextFloat() < 0.3F) level().addParticle(ParticleTypes.FLAME, hood.x, hood.y, hood.z, 0, 0.02, 0);
		}
	}
}
