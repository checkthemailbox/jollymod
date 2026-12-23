package dev.jolly.entity;

import dev.jolly.JollyRegistry;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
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
 * <p>
 * It has weight: it follows the slope of the ground, takes off over a crest when it is fast enough, and
 * hitting something sideways, sliding sideways too fast or landing askew makes it tumble, onto its side or its roof
 * ({@link #body}). A and D rock it back onto its wheels, and somebody outside can push it upright.
 * The first player to drive it, or the one who placed it, owns it ({@link CarRecords} remembers where it is for the mechanic).
 */
public class Car extends VehicleEntity {
	private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(Car.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> GEAR = SynchedEntityData.defineId(Car.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Float> FUEL = SynchedEntityData.defineId(Car.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> WEAR = SynchedEntityData.defineId(Car.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Integer> LOST = SynchedEntityData.defineId(Car.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> LOCKED = SynchedEntityData.defineId(Car.class, EntityDataSerializers.BOOLEAN);
	/** Tipped over (the driver's side works it out and the others follow), and then how far, in degrees. */
	private static final EntityDataAccessor<Boolean> TUMBLING = SynchedEntityData.defineId(Car.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Float> FLIP = SynchedEntityData.defineId(Car.class, EntityDataSerializers.FLOAT);
	private static final EntityDataAccessor<Float> NOSE = SynchedEntityData.defineId(Car.class, EntityDataSerializers.FLOAT);
	/** A police car, with its lights off (1) or on (2). */
	private static final EntityDataAccessor<Integer> POLICE = SynchedEntityData.defineId(Car.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> TUNE = SynchedEntityData.defineId(Car.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> TOWED_BY = SynchedEntityData.defineId(Car.class, EntityDataSerializers.INT);
	/** Blocks per tick to km/h. */
	public static final double KMH = 20 * 3.6;
	/** Whoever gets further than this in a tick did not drive there. */
	private static final double TELEPORT = 10;
	/** About the wheels' radius in blocks (5 to 6 pixels), for how fast they spin. */
	private static final double WHEEL_RADIUS = 0.34;

	/** From the middle to each axle, how hard the car is to turn (its radius of gyration, squared), and how many steps the tyres are worked out in a tick. */
	private static final double AXLE = 1.35, INERTIA = 1.7;
	private static final int STEPS = 8;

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
	/** Another bit: somebody broke the driver's window to steal it. */
	public static final int BROKEN_WINDOW = 1 << 2 * PARTS.length;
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
	 * Every car, a real one each (blender/build_cars.py). Speeds and acceleration are in blocks per tick (1 = 72 km/h), as fast as the real ones without a limiter, grip is how much
	 * sideways sliding each tick removes (1 = none left), turn is degrees per tick at full lock, spawn is how often it is the
	 * one parked in a new chunk (weights), range: blocks it goes on a full tank. sound: its engine (sounds/car/engine_SOUND.ogg).
	 * trim: its model has a "trim" part that can break off. Seats: the hip point of every seat in the model, driver first,
	 * in blocks from the car's centre before turning: x to the left, y up, z forwards (blender/build_cars.py prints them).
	 * A sitting player's eyes are about 1 block above it.
	 */
	public enum Kind {
		CIVIC_TYPE_R("civic_type_r", Tier.NORMAL, "i4_turbo", 3.06, 0.021, 0.84, 5.2, 16, 9000, true,
			0.3438, 0.1875, -0.1875, -0.3438, 0.1875, -0.1875, 0.3438, 0.1875, -0.75, -0.3438, 0.1875, -0.75),
		TRANS_AM("trans_am", Tier.NORMAL, "v8_classic", 2.64, 0.018, 0.74, 4.4, 14, 6500, true,
			0.3438, 0.1562, -0.4375, -0.3438, 0.1562, -0.4375, 0.3438, 0.1562, -1.0, -0.3438, 0.1562, -1.0),
		CYBERTRUCK("cybertruck", Tier.NORMAL, "electric", 2.9, 0.026, 0.82, 3.8, 14, 11000, false,
			0.4062, 0.4062, 0.4375, -0.4062, 0.4062, 0.4375, 0.4688, 0.4062, -0.375, 0, 0.4062, -0.375, -0.4688, 0.4062, -0.375),
		MUSTANG("mustang", Tier.SPORTS, "v8", 4.03, 0.029, 0.74, 4.8, 6, 7500, true,
			0.3438, 0.1875, -0.375, -0.3438, 0.1875, -0.375, 0.3438, 0.1875, -0.875, -0.3438, 0.1875, -0.875),
		GR_SUPRA("gr_supra", Tier.SPORTS, "i6", 4.1, 0.03, 0.78, 5.2, 5, 8000, true,
			0.3438, 0.1562, -0.5625, -0.3438, 0.1562, -0.5625),
		MAYBACH("maybach", Tier.SPORTS, "v12_lux", 3.75, 0.027, 0.84, 4.0, 4, 8000, true,
			0.3438, 0.25, -0.0625, -0.3438, 0.25, -0.0625, 0.3438, 0.25, -0.875, -0.3438, 0.25, -0.875),
		REVUELTO("revuelto", Tier.SUPER, "v12", 4.86, 0.042, 0.76, 5.2, 1.5, 6500, true,
			0.375, 0.0938, -0.125, -0.375, 0.0938, -0.125),
		JESKO("jesko", Tier.HYPER, "v8_hyper", 6.94, 0.05, 0.74, 5.4, 0.5, 6500, true,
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

		/** The most the tyres can push the car, in blocks per tick each tick. */
		public double tyres() {
			return (0.09 + 0.012 * tier.ordinal()) * grip / 0.78;
		}

		/** How much of the engine's pull goes to the front wheels: they lose grip to it in a bend and run wide, back wheels step out. */
		public double frontDrive() {
			return switch (this) {
				case CIVIC_TYPE_R -> 1;
				case CYBERTRUCK -> 0.5;
				case REVUELTO -> 0.4;
				default -> 0;
			};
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

	public interface Shove {
		void send(ServerPlayer driver, Car car, Vec3 push, float spin, float roll);
	}

	/** How far it leans to its right and lifts its nose (degrees), how fast that changes, and how far the body is above or below the entity. */
	public float flip, flipO, nose, noseO, ride, rideO;
	private float flipSpeed, noseSpeed, groundFlip, groundNose;
	/** Turning on its own after a hit (degrees per tick). */
	private float spin;
	/** With a player at the wheel: the front wheels' angle and how fast the car turns (radians, a tick; to the left), how far the pedals are down, and how hard it speeds up. */
	private double wheel, turning, gasPedal, brakePedal, push;
	/** How far the springs let the body lean out of a bend and lift or dip its nose (degrees). */
	private float leans, dips;
	/** How fast it goes up or down with the ground (blocks per tick): what it takes off with. */
	private double climb;
	private boolean tumbling, toldOver;
	private float sentFlip, sentNose;
	private boolean sentTumbling;
	/** Server: what the villager at the wheel does: steer (1 = all the way left), gas or brake. */
	public float botSteer;
	public boolean botGas, botBrake;
	/** Server: one of the cars that come and go on the roads. It is not saved until somebody takes it. */
	public boolean traffic;
	/** Server: moved by the mechanic (see Tow), not by its engine: his own car, or the one he has on the rope. */
	public boolean hauled;
	/** Server: who may get into the mechanic's own car. */
	public @Nullable UUID guest;
	/** Degrees the car turned this tick: passengers turn with it. */
	private float deltaYaw;
	/** Client only, for the renderer: wheel spin (radians), front wheel angle (degrees). */
	public float wheelSpin, wheelSpinO, steer, steerO;
	/** Client only, for the engine sound: forward speed (blocks per tick), on the gas (or speeding up), sliding sideways. */
	public float clientSpeed;
	public boolean clientThrottle, clientSliding;
	/** Client only: how fast the back tyres slide sideways (blocks per tick, 0 while they grip or are off the ground), for the tyre screech. */
	public float clientSlip;
	/** Client only: this car's running engine and tyre sounds, if any. */
	public Object engineSound, screechSound;
	/** Client only: a broken-off part flying away (a copy of the car that draws only that part, see the client's CarDebris), or -1. */
	public int debrisPart = -1;
	/** Client only: ticks the handbrake stays pulled after a quick tap of Space (a tap between two ticks would be missed). */
	public int handbrakeTap;
	/** Ticks the car is still bouncing back off what it hit: the engine can't fight it. */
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
	/** Server: how fast it went over the ground in the last tick (blocks per tick). */
	private double lastSpeed;
	private Vec3 lastMoved = Vec3.ZERO;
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

	/** Glides between the places the server sends, like a boat: without it a car that somebody else drives jumps, and whoever sits in it is a tick behind. */
	@Override
	protected net.minecraft.world.entity.InterpolationHandler createInterpolationHandler() {
		return net.minecraft.world.entity.LinearInterpolationHandler.create(this, 3);
	}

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

	/** The mechanic at the wheel of his own car, or null. The game puts players first among the passengers, also behind him. */
	public @Nullable JabbaWorker mechanic() {
		for (Entity e : getPassengers()) if (e instanceof JabbaWorker w) return w;
		return null;
	}

	private Vec3 seatOf(Entity passenger) {
		return kind().seat(mechanic() == null ? Math.max(0, getPassengers().indexOf(passenger)) : passenger instanceof JabbaWorker ? 0 : 1);
	}

	/** The entity id of the car that tows this one, or -1. */
	public int towedBy() {
		return entityData.get(TOWED_BY);
	}

	public void setTowedBy(@Nullable Car car) {
		entityData.set(TOWED_BY, car == null ? -1 : car.getId());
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
		return getFirstPassenger() instanceof LivingEntity && fuel() > 0 && !wrecked() && !locked();
	}

	/** Server: how it moved over the ground in the last tick, whoever drives it. */
	public Vec3 moved() {
		return lastMoved;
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
		builder.define(TUMBLING, false);
		builder.define(FLIP, 0F);
		builder.define(NOSE, 0F);
		builder.define(POLICE, 0);
		builder.define(TUNE, 0);
		builder.define(TOWED_BY, -1);
	}

	public int police() {
		return entityData.get(POLICE);
	}

	public void setPolice(int police) {
		entityData.set(POLICE, police);
	}

	@Override
	public boolean shouldBeSaved() {
		return !traffic && super.shouldBeSaved();
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		output.putFloat("Flip", tumbling ? flip : 0);
		output.putString("Kind", kind().id);
		output.putInt("Gear", entityData.get(GEAR));
		output.putFloat("Fuel", (float) fuel);
		output.putFloat("Wear", wear());
		output.putInt("Lost", lost());
		output.putInt("Tune", tune().bits());
		output.putBoolean("Locked", locked() && !hauled);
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
		setTune(input.getIntOr("Tune", 0));
		setLocked(input.getBooleanOr("Locked", false));
		input.read("CarId", UUIDUtil.CODEC).ifPresent(id -> carId = id);
		owner = input.read("Owner", UUIDUtil.CODEC).orElse(null);
		copy = input.getIntOr("Copy", 0);
		flip = flipO = input.getFloatOr("Flip", 0);
		if (Math.abs(flip) > 45) setTilt(true, flip, 0);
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

	/** Client only: what a tuning is tried on with before it is paid for (see TuningScreen), or -1. */
	public int tryOn = -1;

	public Tune tune() {
		return Tune.of(tryOn >= 0 ? tryOn : entityData.get(TUNE));
	}

	public void setTune(int bits) {
		entityData.set(TUNE, bits);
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
		if (overturned() && getPassengers().isEmpty()) { // push it back onto its wheels
			if (level() instanceof ServerLevel server) {
				flipSpeed = flip > 0 ? -21 : 21;
				tumbling = true;
				server.playSound(null, getX(), getY(), getZ(), SoundEvents.IRON_GOLEM_STEP, SoundSource.NEUTRAL, 1, 0.7F);
			}
			return InteractionResult.SUCCESS;
		}
		if (getFirstPassenger() instanceof Motorist motorist && !player.isSecondaryUseActive()) { // pull the driver out, if it stands still
			if (level() instanceof ServerLevel) {
				if (lastSpeed > 0.12) return InteractionResult.PASS;
				if (!(player instanceof ServerPlayer thief) || dev.jolly.feature.Theft.busy(thief) || dev.jolly.feature.Theft.holds(this)) return InteractionResult.PASS;
				if (!dev.jolly.feature.Theft.start(thief, this, motorist)) motorist.thrownOut(player);
			}
			return InteractionResult.SUCCESS;
		}
		if (player.isSecondaryUseActive() || !canAddPassenger(player) || dev.jolly.feature.Theft.holds(this)) return InteractionResult.PASS;
		if (!level().isClientSide()) {
			return player.startRiding(this) ? InteractionResult.SUCCESS : InteractionResult.PASS;
		}
		return InteractionResult.SUCCESS;
	}

	/** The first player to drive it keeps it. */
	@Override
	protected void addPassenger(Entity passenger) {
		super.addPassenger(passenger);
		if (passenger instanceof Player && !level().isClientSide() && !hauled) {
			traffic = false; // somebody's now
			setPolice(0);
		}
		if (owner == null && passenger instanceof ServerPlayer player && getControllingPassenger() == player) {
			owner = player.getUUID();
			record();
		}
	}

	@Override
	protected boolean canAddPassenger(Entity passenger) {
		if (hauled && traffic) return passenger instanceof JabbaWorker || !getPassengers().isEmpty() && passenger.getUUID().equals(guest);
		return getPassengers().size() < kind().seats && !locked(); // the driver, then every passenger seat the real car has
	}

	@Override
	public LivingEntity getControllingPassenger() {
		return getFirstPassenger() instanceof Player p && mechanic() == null ? p : null;
	}

	@Override
	protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dimensions, float scale) {
		// the first one in drives; when the driver gets out, the next one along takes the wheel
		Vec3 eyes = new Vec3(0, 1.02, 0); // the eyes stay where the leaning car puts them
		return tilted(seatOf(passenger).add(eyes), flip, nose, ride + lift(flip, nose)).subtract(eyes).yRot(-getYRot() * Mth.DEG_TO_RAD);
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
		Vec3 seat = seatOf(passenger);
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
		return besideCar ? 0.5F : 1.0F; // drives up a block like a horse walks up one
	}

	@Override
	public boolean causeFallDamage(double distance, float multiplier, DamageSource source) {
		return false; // the suspension takes it, for the car and whoever is in it
	}

	/** How many hits by hand pick it up, how many it has had, and when the last one was: after five seconds they count from the start. */
	private static final int PUNCHES = 5;
	private int punches, punchedAt;

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		if (locked() || hauled) return false; // the mechanic's
		if (!isRemoved() && source.getDirectEntity() instanceof Player p && !p.getAbilities().instabuild) {
			punches = tickCount - punchedAt > 100 ? 1 : punches + 1;
			punchedAt = tickCount;
			if (punches >= PUNCHES) {
				destroy(level, source);
				return true;
			}
			amount = 0; // it only shakes
		}
		return super.hurtServer(level, source, amount * 0.25F); // tougher than a boat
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
		flipO = flip;
		noseO = nose;
		rideO = ride;
		if (debrisPart < 0) body();
		// a wreck or an empty car left over from the traffic is cleared away once nobody is near
		if (traffic && !hauled && tickCount % 200 == 0 && getPassengers().isEmpty() && level() instanceof ServerLevel && level().getNearestPlayer(this, 40) == null) discard();
		if (isLocalInstanceAuthoritative()) {
			if (!hauled) drive();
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
		if (!hauled) ram(server, flat);
		// it breaks the small things it drove through
		double speed = flat.length();
		lastSpeed = speed;
		lastMoved = speed < TELEPORT ? flat : Vec3.ZERO;
		if (speed > 0.05 && speed < TELEPORT && !hauled) {
			Entity driver = getControllingPassenger();
			for (BlockPos pos : breakableIn(getBoundingBox().inflate(0.25, 0, 0.25).expandTowards(flat))) server.destroyBlock(pos, true, driver);
		}
		if (speed > 0.55 && speed < TELEPORT && !hauled && random.nextInt(80) == 0) // at speed the wind tears off what hangs loose
			for (int part : new int[] {HOOD, TRUNK, DOOR_L, DOOR_R, FRONT, REAR}) if (loose(lost(), part)) {
				setLost(breakOff(lost(), part));
				server.playSound(null, getX(), getY(), getZ(), SoundEvents.ZOMBIE_ATTACK_IRON_DOOR, SoundSource.NEUTRAL, 0.6F, 1.1F);
				record();
				break;
			}
		if (getControllingPassenger() instanceof Player driver && !locked()) {
			if (fuel > 0 && !wrecked()) {
				Kind k = kind();
				double used = 1.0 / 36000 + Math.min(speed, TELEPORT) / k.range * (0.6 + 0.4 * Math.min(1, speed / k.maxSpeed));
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

	/** The driver's game moves the car, unless it can't: Jolly Mod for Horizon, which doesn't take shoves, leaves it to the server. */
	@Override
	public boolean isClientAuthoritative() {
		return super.isClientAuthoritative()
			&& !(getControllingPassenger() instanceof ServerPlayer driver && !ServerPlayNetworking.canSend(driver, Net.CarShoveS2C.TYPE));
	}

	private static Input input(Player driver) {
		return driver instanceof ServerPlayer p ? p.getLastClientInput() : clientInput.apply(driver);
	}

	private void drive() {
		Kind k = kind();
		Input in = getControllingPassenger() instanceof Player p ? input(p) : Input.EMPTY;
		boolean bot = getFirstPassenger() instanceof Motorist, gas = bot ? botGas : in.forward(), brake = bot ? botBrake : in.backward();
		float yaw = getYRot() * Mth.DEG_TO_RAD;
		Vec3 forward = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw)), side = new Vec3(Mth.cos(yaw), 0, Mth.sin(yaw));
		Vec3 v = getDeltaMovement();
		double speed = v.x * forward.x + v.z * forward.z, slide = v.x * side.x + v.z * side.z, up = v.y;
		boolean handbrake = in.jump() || handbrakeTap > 0;
		if (handbrakeTap > 0) handbrakeTap--;
		boolean water = isInWater();
		int gear = gear();
		double health = 1 - 0.4 * Mth.clamp((wear() - 0.3) / 0.7, 0, 1); // a worn engine is weaker
		Tune tune = tune();
		double top = k.gearTop(gear) * health * tune.top(), accel = k.accel * health * tune.pull(), hold = k.tyres() * tune.grip();
		int lost = lost(), bent = Integer.bitCount(lost >> PARTS.length & WHEELS);
		boolean power = fuel() > 0 && !wrecked() && !locked(), over = overturned();

		// feet and hands take a moment
		gasPedal += ((gas && !brake ? 1 : 0) - gasPedal) * 0.3;
		brakePedal += ((brake && !gas ? 1 : 0) - brakePedal) * 0.35;
		if (!bot) steerTo((in.left() ? 1 : 0) - (in.right() ? 1 : 0), speed, slide, lost);
		double before = speed, engine = 0;

		boolean grounded = touchesGround();
		airTicks = grounded ? 0 : airTicks + 1;
		if (tumbling && airTicks < 4) { // it grinds along on its side or roof
			speed *= over ? 0.93 : 0.96;
			slide *= over ? 0.93 : 0.96;
			turning = 0;
		} else if (airTicks < 4) {
			if (gas && !brake && power && gear != NEUTRAL) {
				double dir = gear > 0 ? 1 : -1, along = speed * dir;
				if (along < 0) along = Math.min(0, along + k.accel * 3); // still rolling the other way: that stops it first
				else if (along < top) {
					engine = accel * (gear > 0 ? GEAR_PULL[gear - 1] : 1) * Math.max(0.15, 1 - (along / top) * (along / top)) * (bot ? 1 : gasPedal);
					along = Math.min(top, along + engine);
				}
				speed = along * dir;
			} else if (brake && !gas) {
				speed = slower(speed, bot ? k.accel * 3 : hold * 0.7 * brakePedal); // brakes
			} else if (!bot && getControllingPassenger() != null) {
				speed = slower(speed, (gear == NEUTRAL || !power ? 0.0008 : 0.001) + Math.abs(speed) * (gear == NEUTRAL || !power ? 0.002 : 0.005)); // it rolls on
			} else {
				speed *= gear == NEUTRAL || !power ? 0.985 : 0.97; // rolling to a stop; in gear the engine holds it back
				if (Math.abs(speed) < 0.003) speed = 0;
			}
			// too fast for the gear it is in (shifted down): the engine brakes it down to that gear's top speed
			if (power && gear > 0 && speed > top) speed = Math.max(top, speed - k.accel * 1.5);
			if (power && gear < 0 && speed < -top) speed = Math.min(-top, speed + k.accel * 1.5);
			// the handbrake locks the back wheels: it brakes (less than the foot brake), and they slide
			if (handbrake) speed = slower(speed, hold * 0.38);
			if (!bot && Math.abs(speed) > 0.03) speed -= Mth.sin(groundNose * Mth.DEG_TO_RAD) * 0.012; // hills hold it back or pull it on
			speed = Mth.clamp(speed, -k.maxSpeed * REVERSE_TOP, k.maxSpeed * tune.top());

			// the land ahead is still being made or sent: it eases off instead of driving out of the world
			if (level().isClientSide() && Math.abs(speed) > 1.2 && !level().hasChunk(Mth.floor(getX() + v.x * 10) >> 4, Mth.floor(getZ() + v.z * 10) >> 4)) speed *= 0.94;

			push += (speed - before - push) * 0.3;
			if (!bot) {
				Vec3 now = tyres(k, speed, slide, engine, brake && !gas, handbrake, bent);
				speed = now.z;
				slide = now.x;
				if (Math.abs(slide) > 1.4) { // sideways at a hundred: the tyres bite and it goes over
					tumble((float) (-slide * 14), 0);
					climb = 0.08 + Math.abs(slide) * 0.16;
				}
			} else {
				// villagers steer like on rails: steering needs the car to roll, and it turns less at top speed
				float steer = botSteer;
				if (steer != 0) {
					double rolling = Mth.clamp(Math.abs(speed) / 0.2, 0, 1);
					double highSpeed = 1 / (1 + Math.abs(speed) * 0.5);
					deltaYaw = (float) (-steer * k.turn * rolling * highSpeed * Math.signum(speed));
				}
				for (int part = WHEEL_FL; part <= WHEEL_BR; part++) // a bent wheel pulls the car to its side
					if (loose(lost, part)) deltaYaw -= (float) (Math.signum(PLACE[part][0]) * (part <= WHEEL_FR ? 0.5 : 0.2) * Mth.clamp(speed / 0.3, -1, 1));
				double slid = slide;
				slide *= 1 - k.grip * (1 - 0.1 * bent);
				// the tyres bite while it still slides sideways fast: that trips it, and it rolls the way it was sliding
				if (Math.abs(slid) - Math.abs(slide) > 0.62) {
					tumble((float) (-slid * 16), 0);
					climb = 0.08 + Math.abs(slid) * 0.22;
					slide = slid * 0.7;
				}
			}
		} else {
			speed *= 0.995; // in the air: keep going, no grip to steer with
			slide *= 0.995;
			turning *= 0.99;
			deltaYaw = (float) -turning * Mth.RAD_TO_DEG;
		}
		// on the ground it goes up and down with the land, and leaves it where the land falls away faster than the car does
		up = !grounded ? (up - 0.08) * 0.98 : climb > 0.16 ? climb - 0.08 : -0.25; // pressed onto the ground, unless it comes up a real ramp
		if (Math.abs(spin) > 0.2) {
			deltaYaw += spin;
			spin *= grounded ? 0.88F : 0.98F;
		}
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
		if (airTicks < 4) setOnGround(true); // so it still climbs steps while it hops over bumps
		double beforeY = getY();
		move(MoverType.SELF, motion);
		boolean touches = touchesGround();
		if (touches && airTicks > 2 && motion.y < -0.2) {
			// landing: it stays down, and a hard one bends what is under it
			climb = 0;
			if (motion.y < -0.85) hitSomething((-motion.y - 0.5) * 0.9, newForward, newForward.scale(0.8), null);
		} else if (touches) {
			// one step up counts as a slope, no steeper than the car is fast
			double most = Math.hypot(motion.x, motion.z) * 0.55;
			climb += (Mth.clamp(getY() - beforeY, -most, most) - climb) * 0.2; // slowly: a single step is no ramp
		} else climb = 0;

		double hit = Math.hypot(motion.x, motion.z);
		if (horizontalCollision) {
			// the wall stops the part of the motion that went into it (a scrape along it keeps the rest): that's the hit
			Vec3 after = getDeltaMovement();
			double impact = hit - Math.hypot(after.x, after.z);
			Vec3 into = new Vec3(motion.x - after.x, 0, motion.z - after.z);
			double rest = 1 - 0.5 * Math.min(1, 2 * impact / Math.max(hit, 0.01)); // a scrape along it costs little
			setDeltaMovement(after.x * rest, after.y, after.z * rest);
			turning *= rest;
			if (impact > 0.25 && crashCooldown == 0) {
				crashCooldown = 10;
				Vec3 dir = new Vec3(motion.x, 0, motion.z).normalize();
				Car victim = carAhead(dir);
				Vec3 at = touching(dir, victim);
				hitSomething(impact, dir, at, victim);
				// a hit on its side tips it over what it hit, a very hard one on the nose lifts its tail; off the middle it spins
				double sideways = into.lengthSqr() > 1e-4 ? into.normalize().dot(newSide) * impact : 0;
				if (Math.abs(sideways) > 0.5) tumble((float) (-sideways * 17), 0);
				else if (impact > 1.15) tumble(0, (float) (-impact * 7));
				if (Math.abs(sideways) > 0.5 || impact > 1.15) setDeltaMovement(getDeltaMovement().add(0, 0.12 + impact * 0.14, 0));
				spin += (float) Mth.clamp((at.z * dir.x - at.x * dir.z) * impact * 9, -14, 14);
			}
		}
		wasFast = hit > 0.45;
	}

	/** Slower by so much, but not backwards. */
	private static double slower(double speed, double by) {
		return speed > 0 ? Math.max(0, speed - by) : Math.min(0, speed + by);
	}

	/**
	 * Turns the front wheels to where the driver wants them: as far as the tyres can use at this speed, and not at once. When the
	 * back comes round they run straight on by themselves, as real ones do, which steers against the slide.
	 */
	private void steerTo(int keys, double speed, double slide, int lost) {
		double v = Math.max(0.1, Math.abs(speed)), most = 2 * AXLE * kind().tyres() * tune().grip() / (v * v) + 0.13 / (1 + 0.25 * v);
		double off = speed > 0.3 ? Math.atan2(slide, speed) : 0;
		double to = keys * Math.min(0.6, most) + off - Mth.clamp(off, -0.08, 0.08);
		for (int part = WHEEL_FL; part <= WHEEL_BR; part++) // a bent wheel pulls the car to its side
			if (loose(lost, part)) to += Math.signum(PLACE[part][0]) * (part <= WHEEL_FR ? 0.03 : 0.012);
		wheel += Mth.clamp(Mth.clamp(to, -0.6, 0.6) - wheel, -0.12, 0.12);
	}

	/**
	 * What the four tyres do to the car in a tick. Each axle slips a little to the side to hold it in a bend, holds best at about
	 * eleven degrees and less beyond that, and has less left for bends the more it pulls or brakes. The weight moves back
	 * when it speeds up and forwards when it slows down. Returns how fast it goes to the left (x) and forwards (z) then, along the
	 * way it pointed before the tick, and sets how far it turns.
	 */
	private Vec3 tyres(Kind k, double speed, double slide, double engine, boolean brake, boolean handbrake, int bent) {
		double v = Math.abs(speed), most = k.tyres() * tune().grip() * (1 + 0.08 * v) * (1 - 0.1 * bent), load = Mth.clamp(0.5 - push * 2.2, 0.3, 0.7);
		double front = most * load, back = most * (1 - load) * (1.08 + Math.min(0.5, 0.15 * v)); // the wing holds the back at speed
		front *= left(engine * k.frontDrive() / (front * 1.6) + (brake ? 0.6 : 0));
		back *= left(engine * (1 - k.frontDrive()) / (back * 1.6) + (brake ? 0.4 : 0)) * (handbrake ? 0.42 : 1);
		// the deeper the slide, the harder it is to turn further: a driver with only keys could not catch it otherwise
		turning *= (handbrake ? 0.95 : 1) - 0.14 * Mth.clamp((Math.abs(Math.atan2(slide, Math.max(0.1, v))) - 0.35) / 0.35, 0, 1);
		double turned = 0;
		for (int i = 0; i < STEPS; i++) {
			double rolls = Math.max(0.1, Math.abs(speed));
			double f = -front * bite(Math.atan2(slide + AXLE * turning, rolls) - wheel * Math.signum(speed)), b = -back * bite(Math.atan2(slide - AXLE * turning, rolls));
			speed -= f * Math.sin(wheel) / STEPS;
			slide += (f * Math.cos(wheel) + b) / STEPS;
			turning += AXLE * (f * Math.cos(wheel) - b) / INERTIA / STEPS;
			double free = Mth.clamp((Math.hypot(speed, slide) - 0.15) / 0.25, 0, 1);
			if (free < 1) { // at a walk it goes just where the wheels point
				double rail = speed * Math.tan(wheel) / (2 * AXLE);
				turning = Mth.lerp(free, rail, turning);
				slide = Mth.lerp(free, AXLE * rail, slide);
			}
			double a = turning / STEPS, cos = Math.cos(a), sin = Math.sin(a), ahead = speed * cos + slide * sin;
			slide = slide * cos - speed * sin;
			speed = ahead;
			turned += a;
		}
		deltaYaw = (float) -turned * Mth.RAD_TO_DEG;
		double cos = Math.cos(turned), sin = Math.sin(turned);
		return new Vec3(speed * sin + slide * cos, 0, speed * cos - slide * sin);
	}

	/** The share of its hold a tyre has at a slip angle. */
	private static double bite(double slip) {
		return Math.sin(1.5 * Math.atan(9 * slip));
	}

	/** What is left of a tyre's hold for bends when it uses this share to pull or brake. */
	private static double left(double used) {
		used = Math.min(0.9, used);
		return Math.sqrt(1 - used * used);
	}

	/** On the ground, or just over the next step down of a slope: the springs reach that far. */
	private boolean touchesGround() {
		return onGround() || !level().noCollision(this, getBoundingBox().move(0, -0.1 - 0.12 * Math.min(1.5, getDeltaMovement().horizontalDistance()), 0));
	}

	/**
	 * Goes in pieces of half a block, each tried again as long as it gets on: vanilla climbs only the first step in the way, so at
	 * speed a slope of small steps would count as a wall (for the server too, which moves the car after the driver's game).
	 */
	@Override
	public void move(MoverType type, Vec3 motion) {
		double far = motion.horizontalDistance();
		besideCar = far > 1e-3 && !level().getEntitiesOfClass(Car.class, getBoundingBox().expandTowards(motion).inflate(0.2), c -> c != this).isEmpty();
		if (far <= 0.25 || far > TELEPORT) {
			super.move(type, motion);
			return;
		}
		boolean ground = onGround() || type == MoverType.PLAYER; // the server is told where the car climbed to, not that it was on the ground
		Vec3 speed = getDeltaMovement(), left = motion;
		for (int i = 0; i < 24; i++) {
			double rest = left.horizontalDistance();
			Vec3 piece = rest > 0.5 ? left.scale(0.5 / rest) : left, from = position();
			setDeltaMovement(speed);
			if (ground) setOnGround(true);
			super.move(type, piece);
			Vec3 went = position().subtract(from);
			left = new Vec3(left.x - went.x, left.y - piece.y, left.z - went.z);
			if (left.horizontalDistance() < 1e-3 || went.horizontalDistance() < 0.02) break;
		}
	}

	/** Tells the server about a hit the driver's game felt, or handles it here for a car that the server moves. */
	private void hitSomething(double impact, Vec3 dir, Vec3 at, @Nullable Car victim) {
		if (level() instanceof ServerLevel server) collided(server, impact, dir, at, victim);
		else clientCrash.report(this, impact, dir, at, victim);
	}

	/** Server: this car ran into something, perhaps another car (dir: the way it was going; at: where, from its middle). */
	public void collided(ServerLevel level, double impact, Vec3 dir, Vec3 at, @Nullable Car victim) {
		crash(level, impact, dir, at);
		if (victim == null || victim.locked()) return;
		Vec3 there = at.add(position()).subtract(victim.position());
		victim.crash(level, impact * 0.8, dir.reverse(), there);
		// it is shoved off, spins when hit off its middle, and rolls over when hit hard in the side
		float yaw = victim.getYRot() * Mth.DEG_TO_RAD;
		double sideways = (dir.x * Mth.cos(yaw) + dir.z * Mth.sin(yaw)) * impact;
		float roll = Math.abs(sideways) > 0.65 ? (float) (-sideways * 15) : 0, turn = (float) Mth.clamp((there.x * dir.z - there.z * dir.x) * impact * 9, -14, 14);
		Vec3 push = dir.scale(Math.min(1.2, impact * 0.65)).add(0, roll != 0 ? 0.12 + impact * 0.12 : 0, 0);
		if (victim.isClientAuthoritative() && victim.getControllingPassenger() instanceof ServerPlayer driver) shoveDriver.send(driver, victim, push, turn, roll);
		else victim.shove(push, turn, roll);
		dev.jolly.feature.Traffic.crashed(level, this, victim, impact);
	}

	/** Sends a shove to the game of the player who drives the car (set by dev.jolly.feature.Traffic). */
	public static Shove shoveDriver = (driver, car, push, turn, roll) -> {};

	public void shove(Vec3 push, float turn, float roll) {
		setDeltaMovement(getDeltaMovement().add(push));
		if (push.y > 0.05) {
			setOnGround(false);
			climb = push.y + 0.08;
		}
		spin += turn;
		if (roll != 0) tumble(roll, 0);
		crashCooldown = 8;
	}

	// ---------- the body: slopes, jumps and rolling over ----------

	/** On its side or its roof: no driving like that. */
	public boolean overturned() {
		return Math.abs(Mth.wrapDegrees(flip)) > 50 || Math.abs(nose) > 60;
	}

	public boolean tumbling() {
		return tumbling;
	}

	/** Server: what the driver's game says about a car that tips over. */
	public void setTilt(boolean tumbling, float flip, float nose) {
		this.tumbling = tumbling;
		entityData.set(TUMBLING, tumbling);
		entityData.set(FLIP, flip % 720);
		entityData.set(NOSE, Mth.clamp(nose, -360, 360));
	}

	private void tumble(float roll, float pitch) {
		tumbling = true;
		flipSpeed = Mth.clamp(flipSpeed + roll, -32, 32);
		noseSpeed = Mth.clamp(noseSpeed + pitch, -22, 22);
	}

	/** A place on the car (x to the left, y up, z forwards) after it leans and is raised. */
	public static Vec3 tilted(Vec3 p, float flip, float nose, float raised) {
		return p.subtract(0, 0.7, 0).zRot(-flip * Mth.DEG_TO_RAD).xRot(nose * Mth.DEG_TO_RAD).add(0, 0.7 + raised, 0);
	}

	/** How much the body must rise for its lowest corner to rest on the ground. Leaning with a slope needs none. */
	public static float lift(float flip, float nose) {
		float f = Math.max(0, Math.abs(Mth.wrapDegrees(flip)) - 30) / 150, n = Math.max(0, Math.abs(Mth.wrapDegrees(nose)) - 30) / 150;
		if (f == 0 && n == 0) return 0;
		double low = 0;
		for (int i = 0; i < 8; i++) low = Math.min(low, tilted(new Vec3((i & 1) == 0 ? 0.95 : -0.95, (i & 2) == 0 ? 0.05 : 1.3, (i & 4) == 0 ? 2.1 : -2.1), flip, nose, 0).y);
		return (float) -low * Math.min(1, Math.max(f, n) * 6);
	}

	/** The height of the ground at a place beside the car, from its own height; far down: -0.8. */
	private double groundAt(double left, double forwards, float yaw) {
		Vec3 at = new Vec3(left, 0, forwards).yRot(-yaw).add(position());
		var ray = new net.minecraft.world.level.ClipContext(at.add(0, 1.4, 0), at.add(0, -1.2, 0), net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, this);
		var hit = level().clip(ray);
		return hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? -0.8 : hit.isInside() ? 0 : hit.getLocation().y - getY();
	}

	/** Leans the car with the ground, or lets it tumble. */
	private void body() {
		boolean mine = isLocalInstanceAuthoritative(), grounded = onGround() || airTicks < 2 && mine;
		if (!mine) {
			grounded = !level().noCollision(this, getBoundingBox().move(0, -0.1, 0));
			tumbling = entityData.get(TUMBLING);
			if (tumbling) {
				float f = entityData.get(FLIP), n = entityData.get(NOSE);
				flip = Math.abs(f - flip) > 200 ? flipO = f : Mth.lerp(0.5F, flip, f);
				nose = Math.abs(n - nose) > 120 ? noseO = n : Mth.lerp(0.5F, nose, n);
				ride *= 0.7F;
				return;
			}
			flip = Mth.wrapDegrees(flip); // back on its wheels: the short way round
			if (Math.abs(flip - flipO) > 180) flipO = flip;
		}
		if (grounded && !overturned() && (tickCount % 20 == 0 || tickCount < 5 || lastBody == null || lastBody.distanceToSqr(position()) > 1e-6 || Math.abs(spin) > 0.2 || lastBodyYaw != getYRot())) {
			lastBody = position();
			lastBodyYaw = getYRot();
			float yaw = getYRot() * Mth.DEG_TO_RAD;
			double fl = groundAt(0.8, 1.35, yaw), fr = groundAt(-0.8, 1.35, yaw), bl = groundAt(0.8, -1.35, yaw), br = groundAt(-0.8, -1.35, yaw);
			groundNose = (float) Mth.clamp(Math.atan2((fl + fr - bl - br) / 2, 2.7) * Mth.RAD_TO_DEG, -35, 35);
			groundFlip = (float) Mth.clamp(Math.atan2((fl + bl - fr - br) / 2, 1.6) * Mth.RAD_TO_DEG, -30, 30);
			groundRide = (float) Mth.clamp((fl + fr + bl + br) / 4, -0.7, 0.3);
		}
		ride += ((grounded && !tumbling ? groundRide : 0) - ride) * 0.4F;
		if (!tumbling) {
			if (grounded) {
				flipSpeed = Mth.clamp((groundFlip + leans - flip) * 0.35F, -9, 9); // straight there, without swinging past it
				noseSpeed = Mth.clamp((groundNose + dips - nose) * 0.35F, -9, 9);
			} else { // in the air it points where it flies; leaving the ground askew and fast, it turns over
				Vec3 v = getDeltaMovement();
				double fast = v.horizontalDistance();
				if (mine && airTicks == 3 && fast > 0.7 && Math.abs(groundFlip) > 18) tumble(groundFlip * 0.5F, 0);
				flipSpeed *= 0.5F;
				noseSpeed = noseSpeed * 0.6F + ((float) (Mth.clamp(Math.atan2(v.y, fast + 0.2) * Mth.RAD_TO_DEG, -40, 40)) - nose) * 0.06F;
			}
			flip += flipSpeed;
			nose += noseSpeed;
			if (mine && (Math.abs(flip - groundFlip) > 42 || Math.abs(nose - groundNose) > 48)) tumbling = true;
		} else if (mine) tumbling(grounded);
		if (mine) share();
	}

	/** Another car is in the way: it must not climb onto that one like up a step. */
	private boolean besideCar;
	private float groundRide, lastBodyYaw;
	private Vec3 lastBody;

	private void tumbling(boolean grounded) {
		float yaw = getYRot() * Mth.DEG_TO_RAD;
		Vec3 v = getDeltaMovement();
		double slide = v.x * Mth.cos(yaw) + v.z * Mth.sin(yaw);
		float rest = Math.round(flip / 90) * 90F, level = Math.round(nose / 180) * 180F;
		if (grounded) {
			if (Math.abs(slide) > 0.1) flipSpeed += ((float) (-slide * 55) - flipSpeed) * 0.12F; // it rolls along the way it slides
			boolean falling = Math.abs(rest - flip) < 14 && Math.abs(flipSpeed) > 7;
			flipSpeed = flipSpeed * 0.9F + (rest - flip) * 0.07F;
			noseSpeed = noseSpeed * 0.9F + (level - nose) * 0.05F;
			if (falling && crashCooldown == 0) { // slams down on a side
				crashCooldown = 9;
				Vec3 side = new Vec3(Mth.cos(yaw), 0, Mth.sin(yaw)).scale(flipSpeed > 0 ? -1 : 1);
				hitSomething(0.32 + Math.abs(flipSpeed) * 0.014, side, side.scale(0.7), null);
				flipSpeed *= 0.8F;
			}
			// the driver throws it about until it falls back onto its wheels
			if (overturned() && getControllingPassenger() instanceof Player p && v.horizontalDistanceSqr() < 0.04) {
				Input in = input(p);
				flipSpeed = Mth.clamp(flipSpeed + ((in.right() ? 1 : 0) - (in.left() ? 1 : 0)) * 3.8F, -16, 16);
				if (!toldOver) {
					toldOver = true;
					p.sendOverlayMessage(Component.literal("Hold A or D to roll the car back onto its wheels"));
				}
			}
		} else {
			flipSpeed *= 0.99F;
			noseSpeed *= 0.99F;
		}
		flip += flipSpeed;
		nose += noseSpeed;
		if (!grounded || Math.abs(flipSpeed) > 0.6 || Math.abs(noseSpeed) > 0.6 || Math.abs(rest - flip) > 4 || Math.abs(level - nose) > 4) return;
		// it lies still
		if (Math.round(nose / 180) % 2 != 0) { // it went over its nose: the same as lying the other way round, turned over
			flip += 180;
			flipO += 180;
			setYRot(getYRot() + 180);
			yRotO += 180;
		}
		nose -= level;
		noseO = nose;
		flipSpeed = noseSpeed = 0;
		float turns = Math.round(flip / 360) * 360F;
		flip -= turns;
		flipO -= turns;
		if (Math.abs(flip) < 10) tumbling = toldOver = false;
	}

	/** Tells the others how a tumbling car lies. */
	private void share() {
		if (!level().isClientSide()) {
			if (tumbling || entityData.get(TUMBLING)) setTilt(tumbling, flip, nose);
		} else if (tumbling != sentTumbling || tumbling && (Math.abs(flip - sentFlip) > 1 || Math.abs(nose - sentNose) > 1)) {
			sentTumbling = tumbling;
			sentFlip = flip;
			sentNose = nose;
			clientTilt.accept(this);
		}
	}

	/** Client only: tells the server how the driver's car lies (set by the client). */
	public static Consumer<Car> clientTilt = c -> {};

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
		if (speed < 0.15 || speed > TELEPORT) return; // more than that in a tick is a teleport, not driving
		LivingEntity driver = getFirstPassenger() instanceof LivingEntity l ? l : null;
		DamageSource source = driver instanceof Player p ? damageSources().playerAttack(p) : driver != null ? damageSources().mobAttack(driver) : damageSources().generic();
		Vec3 dir = moved.normalize();
		for (Entity e : level.getEntities(this, getBoundingBox().inflate(0.3, 0, 0.3).expandTowards(-moved.x, 0, -moved.z), e -> e instanceof LivingEntity && !hasPassenger(e) && e.isAlive())) {
			LivingEntity target = (LivingEntity) e;
			double damage = target instanceof Player ? (speed - 0.25) * 14 : speed * 40; // a cow is dead at a quarter of a block per tick
			if (damage > 0 && target.hurtServer(level, source, (float) damage)) {
				target.knockback(Math.min(3, speed * 2), -dir.x, -dir.z, source, 0);
				dev.jolly.feature.Traffic.ranOver(level, driver, target);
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
		wheelSpin += (float) (speed / WHEEL_RADIUS);
		Input in = getControllingPassenger() instanceof Player p ? clientInput.apply(p) : Input.EMPTY; // only the local driver's keys are known
		// the wheels and the steering wheel: as the driver turns them; for others, how it turns
		float lock = Mth.clamp(-turned * (speed < 0 ? -6 : 6), -30, 30);
		if (getControllingPassenger() != null && isLocalInstanceAuthoritative()) steer = (float) wheel * Mth.RAD_TO_DEG;
		else steer += (lock - steer) * 0.4F;
		// the weight leans out of a bend, back when it speeds up and forwards when it brakes
		float round = -turned * Mth.DEG_TO_RAD;
		leans += ((onGround() ? (float) Mth.clamp(speed * round * 40, -4, 4) : 0) - leans) * 0.2F;
		dips += ((onGround() ? (float) Mth.clamp((speed - clientSpeed) * 45, -3, 2.5) : 0) - dips) * 0.2F;
		double slip = slide - AXLE * round; // of the back wheels
		clientThrottle = in.forward() || Math.abs(speed) - Math.abs(clientSpeed) > 0.002;
		clientSpeed = (float) speed;
		clientSlip = onGround() && !locked() ? (float) (Math.abs(slip) * Mth.clamp((Math.abs(Math.atan2(slip, Math.max(0.1, Math.abs(speed)))) - 0.1) / 0.1, 0, 1)) : 0;
		clientSliding = clientSlip > 0.12;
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
