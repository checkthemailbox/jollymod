package dev.jolly.entity;

import dev.jolly.JollyRegistry;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jetbrains.annotations.Nullable;

/**
 * A mallard drake with a graphics card strapped to its back. Right-click it with an empty hand to take the card;
 * a new one turns up 5 to 10 minutes later. The card repairs tools and armour in an anvil.
 */
public class Duck extends Animal {
	private static final EntityDataAccessor<Boolean> HAS_CARD = SynchedEntityData.defineId(Duck.class, EntityDataSerializers.BOOLEAN);
	private int cardRegrow;
	/** Ticks until the next egg, like a chicken. */
	public int eggTime;

	public Duck(EntityType<? extends Duck> type, Level level) {
		super(type, level);
		eggTime = random.nextInt(6000) + 6000;
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Animal.createAnimalAttributes().add(Attributes.MAX_HEALTH, 6).add(Attributes.MOVEMENT_SPEED, 0.25);
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this)); // paddles on the surface
		goalSelector.addGoal(1, new PanicGoal(this, 1.4));
		goalSelector.addGoal(3, new TemptGoal(this, 1.0, s -> s.is(ItemTags.CHICKEN_FOOD), false));
		goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 1.0));
		goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 6));
		goalSelector.addGoal(7, new RandomLookAroundGoal(this));
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder data) {
		super.defineSynchedData(data);
		data.define(HAS_CARD, true);
	}

	public boolean hasCard() {
		return entityData.get(HAS_CARD);
	}

	@Override
	public InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (!hasCard() || !player.getItemInHand(hand).isEmpty()) return super.mobInteract(player, hand);
		if (level() instanceof ServerLevel) {
			entityData.set(HAS_CARD, false);
			cardRegrow = 6000 + random.nextInt(6000);
			player.setItemInHand(hand, new ItemStack(JollyRegistry.GPU));
			level().playSound(null, this, SoundEvents.ITEM_PICKUP, SoundSource.NEUTRAL, 0.8F, 1.0F);
			level().playSound(null, this, SoundEvents.PARROT_HURT, SoundSource.NEUTRAL, 0.8F, 0.7F);
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public void aiStep() {
		super.aiStep();
		if (!(level() instanceof ServerLevel level)) return;
		if (!hasCard() && --cardRegrow <= 0) entityData.set(HAS_CARD, true);
		if (isAlive() && !isBaby() && --eggTime <= 0) {
			spawnAtLocation(level, new ItemStack(net.minecraft.world.item.Items.EGG));
			playSound(SoundEvents.CHICKEN_EGG, 1.0F, (random.nextFloat() - random.nextFloat()) * 0.2F + 1.0F);
			gameEvent(net.minecraft.world.level.gameevent.GameEvent.ENTITY_PLACE);
			eggTime = random.nextInt(6000) + 6000;
		}
	}

	@Override
	protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean killedByPlayer) {
		super.dropCustomDeathLoot(level, source, killedByPlayer);
		if (hasCard()) spawnAtLocation(level, new ItemStack(JollyRegistry.GPU));
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput out) {
		super.addAdditionalSaveData(out);
		out.putBoolean("has_card", hasCard());
		out.putInt("card_regrow", cardRegrow);
		out.putInt("egg_lay_time", eggTime);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput in) {
		super.readAdditionalSaveData(in);
		entityData.set(HAS_CARD, in.getBooleanOr("has_card", true));
		cardRegrow = in.getIntOr("card_regrow", 0);
		in.getInt("egg_lay_time").ifPresent(t -> eggTime = t);
	}

	@Override
	public boolean isFood(ItemStack stack) {
		return stack.is(ItemTags.CHICKEN_FOOD);
	}

	@Override
	public @Nullable AgeableMob getBreedOffspring(ServerLevel level, AgeableMob partner) {
		Duck baby = JollyRegistry.DUCK.create(level, net.minecraft.world.entity.EntitySpawnReason.BREEDING);
		if (baby != null) { // ducklings are born without a card and grow one later
			baby.entityData.set(HAS_CARD, false);
			baby.cardRegrow = 24000;
		}
		return baby;
	}

	// no quack in vanilla: a lowered parrot voice is the closest
	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.PARROT_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.PARROT_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.PARROT_DEATH;
	}

	@Override
	public float getVoicePitch() {
		return super.getVoicePitch() * 0.7F;
	}
}
