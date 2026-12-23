package dev.jolly.entity;

import dev.jolly.JollyRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.FollowOwnerGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.ai.goal.SitWhenOrderedToGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtTargetGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.LlamaSpit;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwingAnimationType;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Jabba the Hutt: a quick, slimy crawler. He lays eggs that hatch into little Jabbas, which stay little. Green apples
 * tame him; a tame one, big or little, follows its owner and spits at monsters. Sneak and right-click him for his
 * inventory ({@link JabbaMenu}): armor, a weapon to fight with, and tools for his {@link JabbaJob}.
 */
public class Jabba extends TamableAnimal implements RangedAttackMob {
	public static final float SPIT_DAMAGE = 8;
	public static final int STORAGE = 27;
	private static final net.minecraft.network.syncher.EntityDataAccessor<Integer> OUTFIT = net.minecraft.network.syncher.SynchedEntityData.defineId(Jabba.class, net.minecraft.network.syncher.EntityDataSerializers.INT);
	private static final SwingAnimation SPIT = new SwingAnimation(SwingAnimationType.WHACK, 12);
	/** Ticks until the next egg, like a chicken. */
	public int eggTime;
	public final SimpleContainer storage = new SimpleContainer(STORAGE);
	/** Only on the server. No initial value here: registerGoals sets it while the superclass is still being made. */
	public JabbaJob job;

	public Jabba(EntityType<? extends Jabba> type, Level level) {
		super(type, level);
		eggTime = random.nextInt(6000) + 6000;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Animal.createAnimalAttributes().add(Attributes.MAX_HEALTH, 30).add(Attributes.MOVEMENT_SPEED, 0.36).add(Attributes.FOLLOW_RANGE, 24).add(Attributes.ATTACK_DAMAGE, 3)
			.add(Attributes.STEP_HEIGHT, 1.1); // slides up a block instead of catching on it
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(1, new PanicGoal(this, 1.2) { // wild ones flee, tame ones fight back
			@Override
			public boolean canUse() {
				return !isTame() && super.canUse();
			}
		});
		goalSelector.addGoal(1, new TamableAnimalPanicGoal(1.2, DamageTypeTags.PANIC_ENVIRONMENTAL_CAUSES));
		goalSelector.addGoal(2, new SitWhenOrderedToGoal(this) {
			@Override
			public boolean canUse() { // pets also sit down while their owner is offline or in another dimension
				return !job.busy() && super.canUse();
			}
		});
		goalSelector.addGoal(3, new RangedAttackGoal(this, 1.0, 20, 12) {
			@Override
			public boolean canUse() {
				return !closeCombat() && super.canUse();
			}
		});
		goalSelector.addGoal(3, new MeleeAttackGoal(this, 1.2, true) { // charges with his weapon, and spits on the way
			private int spit;

			@Override
			public boolean canUse() {
				return closeCombat() && super.canUse();
			}

			@Override
			public boolean canContinueToUse() {
				return closeCombat() && super.canContinueToUse();
			}

			@Override
			public void tick() {
				super.tick();
				LivingEntity target = getTarget();
				if (--spit > 0 || target == null || distanceToSqr(target) > 144 || isWithinMeleeAttackRange(target) || !getSensing().hasLineOfSight(target)) return;
				performRangedAttack(target, 1);
				spit = 30;
			}
		});
		job = new JabbaJob(this);
		goalSelector.addGoal(4, job);
		goalSelector.addGoal(5, new FollowOwnerGoal(this, 1.0, 8, 3));
		goalSelector.addGoal(6, new BreedGoal(this, 0.8));
		goalSelector.addGoal(7, new TemptGoal(this, 0.8, this::isFood, false));
		goalSelector.addGoal(8, new WaterAvoidingRandomStrollGoal(this, 0.8));
		goalSelector.addGoal(9, new LookAtPlayerGoal(this, Player.class, 8));
		goalSelector.addGoal(9, new RandomLookAroundGoal(this));
		targetSelector.addGoal(1, new OwnerHurtByTargetGoal(this));
		targetSelector.addGoal(2, new OwnerHurtTargetGoal(this));
		targetSelector.addGoal(3, new HurtByTargetGoal(this) {
			@Override
			public boolean canUse() {
				return isTame() && super.canUse();
			}
		});
		// not endermen or zombified piglins: those leave the owner alone until somebody starts it
		targetSelector.addGoal(4, new NearestAttackableTargetGoal<>(this, Mob.class, 10, true, false,
			(target, level) -> isTame() && target instanceof Enemy && !(target instanceof NeutralMob) && (!job.busy() || distanceToSqr(target) < 144)));
	}

	/** With a weapon he goes up to his enemy, but never to a creeper. */
	private boolean closeCombat() {
		return !getMainHandItem().isEmpty() && !(getTarget() instanceof Creeper);
	}

	@Override
	public void swingForAttack(InteractionHand hand) {
		swing(hand, SPIT, false);
	}

	@Override
	public boolean doHurtTarget(ServerLevel level, Entity target) {
		ItemStack weapon = getMainHandItem();
		boolean hurt = super.doHurtTarget(level, target);
		if (hurt && target instanceof LivingEntity living) weapon.postHurtEnemy(living, this); // wears it out, which the game only does for players
		return hurt;
	}

	@Override
	public void hurtArmor(DamageSource source, float damage) {
		doHurtEquipment(source, damage, EquipmentSlot.FEET, EquipmentSlot.LEGS, EquipmentSlot.CHEST, EquipmentSlot.HEAD);
	}

	@Override
	public void hurtHelmet(DamageSource source, float damage) {
		doHurtEquipment(source, damage, EquipmentSlot.HEAD);
	}

	@Override
	public boolean isInWall() {
		return !(job != null && job.busy()) && super.isInWall(); // on his trips he crawls through hills
	}

	@Override
	public boolean causeFallDamage(double distance, float modifier, DamageSource source) {
		return false; // he just goes splat
	}

	@Override
	public boolean canUsePortal(boolean ignorePassenger) {
		return !(job != null && job.busy()) && super.canUsePortal(ignorePassenger);
	}

	@Override
	protected void dropEquipment(ServerLevel level) {
		super.dropEquipment(level);
		undress(level, 7);
		storage.removeAllItems().forEach(stack -> spawnAtLocation(level, stack));
	}

	@Override
	public void die(DamageSource source) {
		if (job != null && job.active()) job.tell(Component.literal("died at " + getBlockX() + ", " + getBlockY() + ", " + getBlockZ() + ". His things lie there."));
		super.die(source);
	}

	@Override
	public void remove(RemovalReason reason) {
		if (job != null && reason.shouldDestroy()) {
			job.end();
			if (level() instanceof ServerLevel level) {
				job.forgetBuilds();
				JabbaTrips.get(level.getServer()).gone(this);
			}
		}
		super.remove(reason);
	}

	private static boolean friends(Entity entity, @Nullable LivingEntity owner) {
		return owner != null && (entity == owner || entity instanceof TamableAnimal pet && pet.getOwner() == owner);
	}

	@Override
	public boolean wantsToAttack(LivingEntity target, LivingEntity owner) {
		return !friends(target, owner) && !(target instanceof Player);
	}

	/** Never a player, whoever started it: a pack of Jabbas would kill anyone at once. */
	@Override
	public boolean canAttack(LivingEntity target) {
		return !(target instanceof Player) && super.canAttack(target);
	}

	@Override
	public void setTarget(@Nullable LivingEntity target) {
		super.setTarget(target instanceof Player || job != null && job.hardy() ? null : target); // a fight over lava or the void would be his last
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		if (job.farming() && (source.is(net.minecraft.world.damagesource.DamageTypes.CACTUS) || source.is(net.minecraft.world.damagesource.DamageTypes.SWEET_BERRY_BUSH))) return false;
		return super.hurtServer(level, source, damage * 0.75F);
	}

	@Override
	public boolean fireImmune() { // he crawls through lava for what he needs in the Nether
		return job != null && job.hardy() || super.fireImmune();
	}

	@Override
	public boolean canBreatheUnderwater() {
		return job != null && job.hardy() || super.canBreatheUnderwater();
	}

	/** What he wears for fun: the lowest two bits are his hat (0 none, 1 Santa's, 2 a top hat), the third is for sunglasses. */
	public int outfit() {
		return entityData.get(OUTFIT);
	}

	public void setOutfit(int outfit) {
		entityData.set(OUTFIT, outfit);
	}

	private void undress(ServerLevel level, int what) {
		int off = outfit() & what;
		if ((off & 3) > 0) spawnAtLocation(level, (off & 3) == 1 ? JollyRegistry.JABBA_SANTA_HAT : JollyRegistry.JABBA_TOP_HAT);
		if ((off & 4) > 0) spawnAtLocation(level, JollyRegistry.JABBA_SUNGLASSES);
		setOutfit(outfit() & ~what);
	}

	public boolean hasGoggles() {
		return getItemBySlot(EquipmentSlot.HEAD).is(JollyRegistry.JABBA_GOGGLES);
	}

	@Override
	public InteractionResult mobInteract(Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (player.isSecondaryUseActive() && isTame() && isOwnedBy(player)) {
			if (player instanceof ServerPlayer owner) owner.openMenu(new SimpleMenuProvider((id, inventory, p) -> new JabbaMenu(id, inventory, this), getDisplayName()));
			return InteractionResult.SUCCESS.withoutItem();
		}
		if (stack.is(JollyRegistry.JABBA_GOGGLES) && isTame() && isOwnedBy(player) && getItemBySlot(EquipmentSlot.HEAD).isEmpty()) {
			if (!level().isClientSide()) setItemSlot(EquipmentSlot.HEAD, stack.consumeAndReturn(1, player));
			return InteractionResult.SUCCESS;
		}
		int wear = stack.is(JollyRegistry.JABBA_SANTA_HAT) ? 1 : stack.is(JollyRegistry.JABBA_TOP_HAT) ? 2 : stack.is(JollyRegistry.JABBA_SUNGLASSES) ? 4 : 0;
		boolean shears = stack.is(net.minecraft.world.item.Items.SHEARS) && outfit() != 0;
		if ((wear > 0 || shears) && isTame() && isOwnedBy(player)) {
			if (level() instanceof ServerLevel level) {
				undress(level, shears ? 7 : wear == 4 ? 4 : 3);
				if (!shears) {
					setOutfit(outfit() | wear);
					stack.consume(1, player);
				}
				playSound(shears ? net.minecraft.sounds.SoundEvents.SHEARS_SNIP : net.minecraft.sounds.SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1, 1);
			}
			return InteractionResult.SUCCESS;
		}
		if (isFood(stack) && !isTame()) {
			if (level() instanceof ServerLevel level) {
				if (player instanceof ServerPlayer p && JabbaTrips.get(level.getServer()).has(p)) {
					p.sendOverlayMessage(Component.literal("You already have a Jabba, and nobody can have two."));
					return InteractionResult.SUCCESS;
				}
				stack.consume(1, player);
				playEatingSound();
				boolean tamed = random.nextInt(3) == 0;
				if (tamed) {
					tame(player);
					JabbaTrips.get(level.getServer()).seen(this);
					navigation.stop();
					setTarget(null);
				}
				level.broadcastEntityEvent(this, (byte) (tamed ? 7 : 6)); // hearts or smoke
			}
			return InteractionResult.SUCCESS;
		}
		if (isTame() && stack.has(DataComponents.FOOD) && getHealth() < getMaxHealth()) { // he eats anything
			feed(player, hand, stack, 2, 2);
			return InteractionResult.SUCCESS;
		}
		// a little one eats nothing more: an apple would make it grow up
		InteractionResult result = isFood(stack) && isBaby() ? InteractionResult.PASS : super.mobInteract(player, hand);
		if (result.consumesAction() || !isTame() || !isOwnedBy(player)) return result;
		if (job != null && job.busy()) return InteractionResult.PASS; // he can't sit down now
		setOrderedToSit(!isOrderedToSit());
		jumping = false;
		navigation.stop();
		setTarget(null);
		return InteractionResult.SUCCESS.withoutItem();
	}

	@Override
	public void performRangedAttack(LivingEntity target, float power) {
		if (!(level() instanceof ServerLevel level)) return;
		swing(InteractionHand.MAIN_HAND, SPIT, false);
		Vec3 mouth = new Vec3(getX(), getY() + getBbHeight() * 0.7, getZ()).add(Vec3.directionFromRotation(0, yHeadRot).scale(getBbWidth() * 0.7));
		double x = target.getX() - mouth.x, z = target.getZ() - mouth.z, arc = Math.sqrt(x * x + z * z) * 0.12;
		Spit spit = new Spit(level, this);
		spit.setPos(mouth);
		Projectile.spawnProjectile(spit, level, ItemStack.EMPTY, p -> p.shoot(x, target.getY(0.5) + arc - mouth.y, z, 1.6F, 2));
		playSound(JollyRegistry.JABBA_SPIT, 0.3F, getVoicePitch());
	}

	@Override
	public void aiStep() {
		super.aiStep();
		if (level() instanceof ServerLevel level) {
			if (job.farming()) {} // no trip: he waits with his farm while nobody is near
			else if (job.busy() && !isRemoved() && JabbaTrips.WORK.contains(level.dimension())) JabbaTrips.get(level.getServer()).at(this);
			else if (job.busy() && !isRemoved() && tickCount % 20 == 0) level.getChunkSource().addTicketWithRadius(TicketType.ENDER_PEARL, chunkPosition(), JabbaTrips.RADIUS); // builds in another dimension
			if (isTame() && isAlive() && tickCount % 20 == 0) JabbaTrips.get(level.getServer()).seen(this);
			if (isTame() && isAlive() && getHealth() < getMaxHealth() && tickCount % 40 == 0 && !eatFromPack(level) && tickCount % 80 == 0) heal(1);
			if (isAlive() && !isBaby() && --eggTime <= 0) {
				layEgg(level);
				eggTime = random.nextInt(6000) + 6000;
			}
		} else if (walkAnimation.isMoving() && onGround()) { // leaves slime behind
			Vec3 tail = position().subtract(Vec3.directionFromRotation(0, yBodyRot).scale(getBbWidth() * random.nextDouble() * 2));
			level().addParticle(ParticleTypes.ITEM_SLIME, tail.x + random.nextGaussian() * 0.2, tail.y + 0.1, tail.z + random.nextGaussian() * 0.2, 0, 0, 0);
		}
	}

	private boolean eatFromPack(ServerLevel level) {
		for (int i = 0; i < STORAGE; i++) {
			var food = storage.getItem(i).get(DataComponents.FOOD);
			if (food == null) continue;
			storage.setItem(i, storage.getItem(i).finishUsingItem(level, this)); // leaves the bowl of a stew
			heal(2 * food.nutrition());
			return true;
		}
		return false;
	}

	private void layEgg(ServerLevel level) {
		spawnAtLocation(level, new ItemStack(JollyRegistry.JABBA_EGG));
		playSound(SoundEvents.SNIFFER_EGG_PLOP, 1, (random.nextFloat() - random.nextFloat()) * 0.2F + 0.8F);
	}

	/** Two tame ones fed with green apples make an egg, as sniffers do. */
	@Override
	public void spawnChildFromBreeding(ServerLevel level, Animal partner) {
		finalizeSpawnChildFromBreeding(level, partner, null);
		layEgg(level);
	}

	@Override
	public @Nullable AgeableMob getBreedOffspring(ServerLevel level, AgeableMob partner) {
		return JollyRegistry.JABBA.create(level, EntitySpawnReason.BREEDING);
	}

	@Override
	public boolean isFood(ItemStack stack) {
		return stack.is(JollyRegistry.GREEN_APPLE);
	}

	@Override
	protected void defineSynchedData(net.minecraft.network.syncher.SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(OUTFIT, 0);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
		super.addAdditionalSaveData(out);
		out.putInt("outfit", outfit());
		out.putInt("egg_lay_time", eggTime);
		ContainerHelper.saveAllItems(out, storage.getItems());
		if (job != null) job.save(out);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
		super.readAdditionalSaveData(in);
		setOutfit(in.getIntOr("outfit", 0));
		in.getInt("egg_lay_time").ifPresent(t -> eggTime = t);
		ContainerHelper.loadAllItems(in, storage.getItems());
		if (job != null) job.load(in);
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		// silent: a few of them crawling about were unbearable
	}

	@Override
	protected float getSoundVolume() {
		return 0.35F;
	}

	/** About once a minute. */
	@Override
	public int getAmbientSoundInterval() {
		return 1200;
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return JollyRegistry.JABBA_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return JollyRegistry.JABBA_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return JollyRegistry.JABBA_DEATH;
	}

	/** Used on the ground, hatches a little Jabba that never grows up. */
	public static class Egg extends Item {
		public Egg(Properties properties) {
			super(properties);
		}

		@Override
		public InteractionResult useOn(UseOnContext ctx) {
			if (!(ctx.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
			Jabba little = JollyRegistry.JABBA.spawn(level, ctx.getClickedPos().relative(ctx.getClickedFace()), EntitySpawnReason.SPAWN_ITEM_USE);
			if (little == null) return InteractionResult.FAIL;
			little.setBaby(true);
			little.setAgeLocked(true);
			little.playSound(SoundEvents.SNIFFER_EGG_HATCH, 1, 1.2F);
			ctx.getItemInHand().consume(1, ctx.getPlayer());
			return InteractionResult.SUCCESS;
		}
	}

	/** Server-side behaviour on top of a llama's spit, so clients need no extra entity. Flies past players and the owner's pets. */
	private static class Spit extends LlamaSpit {
		Spit(Level level, Jabba jabba) {
			super(EntityTypes.LLAMA_SPIT, level);
			setOwner(jabba);
		}

		@Override
		protected boolean canHitEntity(Entity entity) {
			return super.canHitEntity(entity) && !(entity instanceof Player) && entity != getOwner() && !(getOwner() instanceof Jabba jabba && friends(entity, jabba.getOwner()));
		}

		@Override
		protected void onHitEntity(EntityHitResult hit) {
			if (!(level() instanceof ServerLevel level) || !(getOwner() instanceof LivingEntity jabba)) return;
			hit.getEntity().hurtServer(level, damageSources().spit(this, jabba), SPIT_DAMAGE);
			discard();
		}
	}
}
