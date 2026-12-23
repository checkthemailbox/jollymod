package dev.jolly.entity;

import dev.jolly.JollyMod;
import dev.jolly.JollyRegistry;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/**
 * A Jabba the Hutt at work, at a gas station or a garage ({@link dev.jolly.feature.Roadside} builds them). He wears his
 * job's cap, stays at his post, can't be hurt and doesn't lay eggs.
 * <ul>
 * <li>The attendant (a Jolly Gas cap) fills up your car for free, crawling out to it, and runs the shop: candy and drinks
 * from the North Pole, and coal, for emeralds.</li>
 * <li>The mechanic (a black cap) lists your cars and how damaged they are. Pick one and it is brought into his garage,
 * wherever it was; he crawls over, works on it for 20 seconds, and then it is like new, waiting there for you to drive it out.</li>
 * <li>The tuner (sunglasses) tunes the car in his shop for emeralds: engine, tyres, paint and a neon light under it (Tune).</li>
 * <li>The racers and their bookie (see feature.Races) open the app to bet with.</li>
 * </ul>
 */
public class JabbaWorker extends Jabba implements Merchant {
	public enum Role { ATTENDANT, MECHANIC, TUNER, RACER }

	private static final EntityDataAccessor<Integer> ROLE = SynchedEntityData.defineId(JabbaWorker.class, EntityDataSerializers.INT);
	public static final int FILL_TICKS = 60, REPAIR_TICKS = 400, TUNE_TICKS = 130;
	/** How far from the attendant a car can be for him to fill it up. */
	private static final double FILL_RANGE = 40;

	/** Where he waits, and (mechanic) where cars are worked on and which way they face there. */
	private BlockPos post = BlockPos.ZERO, bay = BlockPos.ZERO;
	private float bayYaw;
	/** The job in hand: the car (its entity), who asked, how long he has worked on it. */
	private @Nullable UUID taskCar, taskFor;
	private int taskTicks;
	/** What the tuner is making of the car (Tune.bits). */
	private int taskTune;
	private @Nullable Player trading;
	private @Nullable MerchantOffers offers;

	public JabbaWorker(EntityType<? extends JabbaWorker> type, Level level) {
		super(type, level);
		setPersistenceRequired();
	}

	/** A new one at his post. */
	public static @Nullable JabbaWorker hire(ServerLevel level, Role role, BlockPos post, BlockPos bay, float bayYaw, float facing) {
		JabbaWorker w = JollyRegistry.JABBA_WORKER.create(level, EntitySpawnReason.STRUCTURE);
		if (w == null) return null;
		w.setRole(role);
		w.post = post;
		w.bay = bay;
		w.bayYaw = bayYaw;
		w.snapTo(post.getX() + 0.5, post.getY(), post.getZ() + 0.5, facing, 0);
		w.setYHeadRot(facing);
		w.setYBodyRot(facing);
		w.setCustomName(Component.literal(switch (role) {
			case ATTENDANT -> "Jabba · Jolly Gas";
			case MECHANIC -> "Jabba the Mechanic";
			case TUNER -> "Jabba the Tuner";
			case RACER -> "Jabba the Racer";
		}));
		level.addFreshEntity(w);
		return w;
	}

	public Role role() {
		return Role.values()[Mth.clamp(entityData.get(ROLE), 0, Role.values().length - 1)];
	}

	public void setRole(Role role) {
		entityData.set(ROLE, role.ordinal());
	}

	public BlockPos bay() {
		return bay;
	}

	public boolean busy() {
		return taskCar != null;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(ROLE, 0);
	}

	@Override
	protected void registerGoals() {
		job = new JabbaJob(this); // never sent anywhere
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(1, new Work());
		goalSelector.addGoal(2, new LookAtPlayerGoal(this, Player.class, 8));
		goalSelector.addGoal(3, new RandomLookAroundGoal(this));
	}

	@Override
	public void aiStep() {
		eggTime = Integer.MAX_VALUE; // at work
		super.aiStep();
	}

	@Override
	public boolean isFood(ItemStack stack) {
		return false; // can't be tamed: he has a job
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
		return source.isCreativePlayer() && super.hurtServer(level, source, amount); // only someone in creative can get rid of him
	}

	@Override
	public boolean removeWhenFarAway(double distance) {
		return false;
	}

	@Override
	public InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (player instanceof ServerPlayer sp) open(sp);
		return InteractionResult.SUCCESS;
	}

	// ---------------------------------------------------------------- his screen

	private void open(ServerPlayer player) {
		if (role() == Role.RACER) {
			dev.jolly.feature.Races.show(player, true);
			return;
		}
		String busy = "";
		Car car = taskCar == null ? null : car();
		if (car != null) busy = (role() == Role.ATTENDANT ? "Filling up a " : "Working on a ") + carName(car.kind())
			+ (role() == Role.MECHANIC ? ", " + Math.max(1, (REPAIR_TICKS - taskTicks) / 20) + " s left" : "");
		List<Net.CarEntry> cars = new ArrayList<>();
		if (role() == Role.MECHANIC) {
			for (var e : CarRecords.get(player.level().getServer()).of(player.getUUID())) {
				var rec = e.getValue();
				String where = rec.at().dimension() != player.level().dimension() ? "in another dimension"
					: (int) Math.sqrt(rec.at().pos().distSqr(blockPosition())) + " blocks away";
				cars.add(new Net.CarEntry(e.getKey().toString(), rec.kind(), rec.wear(), rec.lost(), rec.fuel(), where, rec.tune()));
				if (cars.size() >= Net.MAX_CAR_ENTRIES) break;
			}
		}
		if (role() == Role.TUNER) {
			Car here = parked(player);
			if (here != null) cars.add(new Net.CarEntry(here.getUUID().toString(), here.kind().id, here.wear(), here.lost(), here.fuel(), "", here.tune().bits()));
		}
		ServerPlayNetworking.send(player, new Net.WorkerS2C(getId(), role().ordinal(), busy, cars));
		playSound(getAmbientSound(), 0.8F, getVoicePitch());
	}

	/** A button in his screen. */
	public void act(ServerPlayer player, int action, String carId) {
		if (distanceToSqr(player) > 10 * 10 || !isAlive()) return;
		if (action == Net.SHOP && role() == Role.ATTENDANT) {
			setTradingPlayer(player);
			openTradingScreen(player, getDisplayName(), 1);
		} else if (action == Net.FILL_UP && role() == Role.ATTENDANT) fillUp(player);
		else if ((action & 15) == Net.TUNE && role() == Role.TUNER) tune(player, carId, Tune.of(action >> 4));
		else if (action == Net.REPAIR && role() == Role.MECHANIC) {
			try {
				repair(player, UUID.fromString(carId));
			} catch (IllegalArgumentException ignored) {
				// not a car id
			}
		}
	}

	private void say(Player player, String text) {
		player.sendSystemMessage(Component.literal("<" + getDisplayName().getString() + "> " + text));
	}

	private static String carName(Car.Kind kind) {
		return Component.translatable("item.jollymod." + kind.id).getString();
	}

	private void fillUp(ServerPlayer player) {
		if (busy()) {
			say(player, "Hang on, I'm filling up another car!");
			return;
		}
		// the car you're in, else your nearest car, else the nearest one nobody owns that you're standing by
		Car best = null;
		double bestD = Double.MAX_VALUE;
		for (Car car : level().getEntitiesOfClass(Car.class, getBoundingBox().inflate(FILL_RANGE), c -> !c.isRemoved() && !c.locked())) {
			double d = car.distanceToSqr(player);
			if (car.hasPassenger(player)) d = -1;
			else if (!player.getUUID().equals(car.owner()) && !(car.owner() == null && d < 8 * 8)) continue;
			if (d < bestD) {
				bestD = d;
				best = car;
			}
		}
		if (best == null) {
			say(player, "Park your car here at the pumps, and I'll fill it up for you!");
			return;
		}
		if (best.fuel() >= 0.99F) {
			say(player, "Your " + carName(best.kind()) + "'s tank is already full!");
			return;
		}
		taskCar = best.getUUID();
		taskFor = player.getUUID();
		taskTicks = 0;
		say(player, "Coming! I'll fill up your " + carName(best.kind()) + ", on the house.");
	}

	private void repair(ServerPlayer player, UUID carId) {
		CarRecords records = CarRecords.get(player.level().getServer());
		CarRecords.Rec rec = records.get(carId);
		if (rec == null || !rec.owner().equals(player.getUUID())) return;
		if (busy()) {
			say(player, "I'm working on another car right now. Come back in a bit!");
			return;
		}
		if (rec.wear() <= 0 && rec.lost() == 0) {
			say(player, "Your " + carName(rec.carKind()) + " is in perfect shape!");
			return;
		}
		ServerLevel level = (ServerLevel) level();
		Car there = CarRecords.find(level.getServer(), rec);
		AABB bayBox = new AABB(bay).inflate(2, 1, 3);
		for (Car other : level.getEntitiesOfClass(Car.class, bayBox, c -> c != there && !c.isRemoved())) {
			say(player, "There's still a car in my garage. Drive it out first!");
			return;
		}
		Car car = deliver(level, carId, Vec3.atBottomCenterOf(bay), bayYaw);
		if (car == null) return;
		car.setLocked(true);
		level.playSound(null, bay, SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 0.8F, 0.6F);
		taskCar = car.getUUID();
		taskFor = player.getUUID();
		taskTicks = 0;
		say(player, "Got it, your " + carName(rec.carKind()) + " is in my garage now. Give me about 20 seconds!");
	}

	/** The car in the tuner's bay, if it is this player's or nobody's. */
	private @Nullable Car parked(ServerPlayer player) {
		Car best = null;
		for (Car car : level().getEntitiesOfClass(Car.class, new AABB(bay).inflate(5, 2, 7), c -> !c.isRemoved() && !c.locked()))
			if ((car.owner() == null || player.getUUID().equals(car.owner())) && (best == null || car.distanceToSqr(Vec3.atCenterOf(bay)) < best.distanceToSqr(Vec3.atCenterOf(bay)))) best = car;
		return best;
	}

	private void tune(ServerPlayer player, String carId, Tune to) {
		Car car = parked(player);
		if (busy() || car == null || !car.getUUID().toString().equals(carId)) {
			say(player, busy() ? "One car at a time!" : "Park your car in here first.");
			return;
		}
		int cost = car.tune().cost(to);
		if (cost < 0 || to.equals(car.tune()) || !dev.jolly.feature.CityLife.pay(player, cost)) return;
		car.setLocked(true);
		taskCar = car.getUUID();
		taskFor = player.getUUID();
		taskTicks = 0;
		taskTune = to.bits();
		say(player, "Ooh, this will look good. Give me a moment!");
	}

	/** Brings a car from wherever it is to a place, or null if there is no such car. */
	public static @Nullable Car deliver(ServerLevel level, UUID carId, Vec3 at, float yaw) {
		CarRecords records = CarRecords.get(level.getServer());
		CarRecords.Rec rec = records.get(carId);
		Car car = rec == null ? null : JollyRegistry.CAR.create(level, EntitySpawnReason.TRIGGERED);
		if (car == null) return null;
		int copy = records.fetch(level.getServer(), carId);
		car.setKind(rec.carKind());
		car.restore(rec.fuel(), rec.wear(), rec.lost(), carId, rec.owner());
		car.setTune(rec.tune());
		car.setIdentity(carId, copy);
		car.setGear(Car.NEUTRAL);
		car.snapTo(at.x, at.y, at.z, yaw, 0);
		level.addFreshEntity(car);
		car.record();
		return car;
	}

	// ---------------------------------------------------------------- called out (see Tow)

	/** The car he is about to get into. */
	public @Nullable Car ride;
	private boolean quiet;

	/** The mechanic of the garage with this corner; a new one if he is gone. */
	public static @Nullable JabbaWorker mechanic(ServerLevel level, BlockPos corner) {
		BlockPos post = corner.offset(2, 0, 3);
		for (JabbaWorker w : level.getEntitiesOfClass(JabbaWorker.class, new AABB(corner).inflate(24, 8, 24), w -> w.role() == Role.MECHANIC && w.post.equals(post))) return w;
		return hire(level, Role.MECHANIC, post, corner.offset(7, 0, 6), 0, 0);
	}

	/** One without a garage, for a car that is put at a place: made right there, or players would never see him move. */
	public static @Nullable JabbaWorker driver(ServerLevel level, BlockPos at, float yaw) {
		JabbaWorker w = hire(level, Role.MECHANIC, at, BlockPos.ZERO, 0, yaw);
		if (w != null) w.post = BlockPos.ZERO;
		return w;
	}

	/** Whether he belongs to a garage, or is only out on the road. */
	public boolean atWork() {
		return !post.equals(BlockPos.ZERO);
	}

	public void toPost() {
		snapTo(post.getX() + 0.5, post.getY(), post.getZ() + 0.5, 0, 0);
	}

	/** Works on a car where it stands, unless he is busy with another. */
	public void fix(ServerPlayer player, Car car) {
		if (busy()) return;
		car.setLocked(true);
		taskCar = car.getUUID();
		taskFor = player.getUUID();
		taskTicks = 0;
		quiet = true;
	}

	private @Nullable Car car() {
		return taskCar != null && level() instanceof ServerLevel level && level.getEntity(taskCar) instanceof Car car && !car.isRemoved() ? car : null;
	}

	private void done(boolean ok) {
		Car car = car();
		Player who = taskFor == null ? null : level().getPlayerByUUID(taskFor);
		if (car != null && ok) {
			if (role() == Role.TUNER) {
				car.setTune(taskTune);
				car.setLocked(false);
				playSound(JollyRegistry.fx("order_ding"), 1, 1);
				if (who != null) say(who, "There she is! Go show her off.");
			} else if (role() == Role.MECHANIC) {
				car.setWear(0);
				car.setLost(0);
				car.setLocked(false);
				playSound(SoundEvents.ANVIL_USE, 0.8F, 1.2F);
				if (who != null && !quiet) say(who, "Your " + carName(car.kind()) + " is fixed, good as new! It's waiting in my garage, come and drive it out.");
			} else {
				car.setFuel(1);
				playSound(SoundEvents.BUCKET_FILL_LAVA, 0.8F, 1.3F);
				if (who != null) say(who, "Your " + carName(car.kind()) + " is filled up! Have a jolly day.");
			}
			car.record();
		} else if (car != null) car.setLocked(false);
		taskCar = taskFor = null;
		quiet = false;
		taskTicks = 0;
		setInSittingPose(false);
	}

	/** Goes to the car he was asked to see to and works on it, then back to his post. */
	private class Work extends Goal {
		private double lastDistance = Double.MAX_VALUE;
		private int check, phase;

		Work() {
			setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
		}

		@Override
		public boolean canUse() {
			return !isPassenger() && (taskCar != null || ride != null || !post.equals(BlockPos.ZERO) && distanceToSqr(Vec3.atBottomCenterOf(post)) > 1.5 * 1.5);
		}

		@Override
		public boolean requiresUpdateEveryTick() {
			return true;
		}

		@Override
		public void stop() {
			noPhysics = false;
			setNoGravity(false);
		}

		@Override
		public void tick() {
			if (taskCar != null) {
				Car car = car();
				if (car == null) {
					done(false);
					return;
				}
				// beside the driver's door
				float yaw = car.getYRot() * Mth.DEG_TO_RAD;
				Vec3 spot = car.position().add(new Vec3(Mth.cos(yaw), 0, Mth.sin(yaw)).scale(1.9));
				if (go(spot)) {
					getNavigation().stop();
					getLookControl().setLookAt(car.getX(), car.getY() + 0.6, car.getZ());
					work(car);
				}
			} else if (ride != null) {
				if (distanceToSqr(ride) < 3 * 3 || go(ride.position())) startRiding(ride, true, true);
			} else if (go(Vec3.atBottomCenterOf(post))) getNavigation().stop();
		}

		/** Crawls towards a spot; true once he is there. If he gets stuck, he slithers straight over (or through) the way. */
		private boolean go(Vec3 to) {
			double d = Math.hypot(to.x - getX(), to.z - getZ());
			if (d < 1.2) {
				noPhysics = false;
				setNoGravity(false);
				return true;
			}
			if (phase > 0) { // stuck: straight there
				phase--;
				noPhysics = true;
				setNoGravity(true);
				setDeltaMovement(Vec3.ZERO);
				Vec3 way = to.subtract(position());
				setPos(position().add(way.scale(Math.min(1, 0.2 / way.length()))));
				setYRot((float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90);
				setYBodyRot(getYRot());
				return false;
			}
			noPhysics = false;
			setNoGravity(false);
			if (check % 10 == 0 || getNavigation().isDone()) getNavigation().moveTo(to.x, to.y, to.z, 1.0);
			if (++check >= 40) {
				if (lastDistance - d < 1) phase = 60;
				lastDistance = d;
				check = 0;
			}
			return false;
		}

		private void work(Car car) {
			ServerLevel level = (ServerLevel) level();
			taskTicks++;
			if (role() == Role.MECHANIC) {
				setInSittingPose(true); // settles down by the car while he works on it
				if (taskTicks % 30 == 0) {
					level.playSound(null, car.getX(), car.getY(), car.getZ(), taskTicks % 90 == 0 ? SoundEvents.ANVIL_USE : SoundEvents.SMITHING_TABLE_USE, SoundSource.NEUTRAL, 0.5F, 1.1F + random.nextFloat() * 0.3F);
					level.sendParticles(ParticleTypes.CRIT, car.getX(), car.getY() + 0.8, car.getZ(), 8, 0.8, 0.3, 0.8, 0.2);
				}
				if (taskTicks >= REPAIR_TICKS) done(true);
			} else if (role() == Role.TUNER) {
				setInSittingPose(true);
				Tune to = Tune.of(taskTune);
				boolean sprays = taskTicks > 50 && to.paint() != car.tune().paint();
				if (taskTicks == 1 || taskTicks == 45 && !sprays) level.playSound(null, car.getX(), car.getY(), car.getZ(), JollyRegistry.fx("wrench"), SoundSource.NEUTRAL, 1, 1);
				if (sprays && taskTicks % 40 == 11) level.playSound(null, car.getX(), car.getY(), car.getZ(), JollyRegistry.fx("spray"), SoundSource.NEUTRAL, 1, 1);
				if (sprays && to.paint() > 0) level.sendParticles(new net.minecraft.core.particles.DustParticleOptions(Tune.COLOURS[to.paint() - 1], 1.6F), car.getX(), car.getY() + 0.8, car.getZ(), 10, 1, 0.4, 1.3, 0);
				else if (taskTicks % 12 == 0) level.sendParticles(ParticleTypes.CRIT, car.getX(), car.getY() + 0.6, car.getZ(), 6, 0.8, 0.3, 0.8, 0.2);
				if (taskTicks >= TUNE_TICKS) done(true);
			} else {
				if (taskTicks % 20 == 0) level.playSound(null, car.getX(), car.getY(), car.getZ(), SoundEvents.BUCKET_EMPTY, SoundSource.NEUTRAL, 0.5F, 0.7F);
				if (taskTicks >= FILL_TICKS) done(true);
			}
		}
	}

	// ---------------------------------------------------------------- the shop

	private static MerchantOffers shop() {
		MerchantOffers out = new MerchantOffers();
		for (var g : dev.jolly.feature.Shop.GOODS) { // the same goods as on the shelves
			Item item = g.item();
			if (item == Items.AIR) continue;
			out.add(new MerchantOffer(new ItemCost(Items.EMERALD, g.price()), new ItemStack(item, g.count()), Integer.MAX_VALUE, 0, 0));
		}
		return out;
	}

	@Override
	public void setTradingPlayer(@Nullable Player player) {
		trading = player;
	}

	@Override
	public @Nullable Player getTradingPlayer() {
		return trading;
	}

	@Override
	public MerchantOffers getOffers() {
		if (offers == null) offers = shop();
		return offers;
	}

	@Override
	public void overrideOffers(MerchantOffers offers) {
		this.offers = offers;
	}

	@Override
	public void notifyTrade(MerchantOffer offer) {
		offer.increaseUses();
		playSound(getAmbientSound(), 0.8F, getVoicePitch());
	}

	@Override
	public void notifyTradeUpdated(ItemStack stack) {}

	@Override
	public int getVillagerXp() {
		return 0;
	}

	@Override
	public void overrideXp(int xp) {}

	@Override
	public boolean showProgressBar() {
		return false;
	}

	@Override
	public SoundEvent getNotifyTradeSound() {
		return JollyRegistry.JABBA_AMBIENT;
	}

	@Override
	public boolean isClientSide() {
		return level().isClientSide();
	}

	@Override
	public boolean stillValid(Player player) {
		return trading == player && isAlive() && distanceToSqr(player) < 8 * 8;
	}

	// ---------------------------------------------------------------- saving

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
		super.addAdditionalSaveData(out);
		out.putInt("role", role().ordinal());
		out.store("post", BlockPos.CODEC, post);
		out.store("bay", BlockPos.CODEC, bay);
		out.putFloat("bay_yaw", bayYaw);
		if (taskCar != null) out.store("task_car", UUIDUtil.CODEC, taskCar);
		if (taskFor != null) out.store("task_for", UUIDUtil.CODEC, taskFor);
		out.putInt("task_ticks", taskTicks);
		out.putInt("task_tune", taskTune);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
		super.readAdditionalSaveData(in);
		setRole(Role.values()[Mth.clamp(in.getIntOr("role", 0), 0, Role.values().length - 1)]);
		post = in.read("post", BlockPos.CODEC).orElse(blockPosition());
		bay = in.read("bay", BlockPos.CODEC).orElse(BlockPos.ZERO);
		bayYaw = in.getFloatOr("bay_yaw", 0F);
		taskCar = in.read("task_car", UUIDUtil.CODEC).orElse(null);
		taskFor = in.read("task_for", UUIDUtil.CODEC).orElse(null);
		taskTicks = in.getIntOr("task_ticks", 0);
		taskTune = in.getIntOr("task_tune", 0);
	}
}
