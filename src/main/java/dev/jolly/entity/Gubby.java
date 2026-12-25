package dev.jolly.entity;

import dev.jolly.JollyRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.FollowOwnerGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.SitWhenOrderedToGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** A pet: tamed with carrots, it follows its owner, sits when told to, and comes from wherever it is when it is called (see Gubbies). */
public class Gubby extends TamableAnimal {
	public Gubby(EntityType<? extends Gubby> type, Level level) {
		super(type, level);
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(1, new TamableAnimalPanicGoal(1.5));
		goalSelector.addGoal(2, new SitWhenOrderedToGoal(this));
		goalSelector.addGoal(3, new BreedGoal(this, 1));
		goalSelector.addGoal(4, new TemptGoal(this, 1.1, this::isFood, false));
		goalSelector.addGoal(5, new FollowOwnerGoal(this, 1.2, 8, 2));
		goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 1));
		goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8));
		goalSelector.addGoal(8, new RandomLookAroundGoal(this));
	}

	@Override
	public boolean isFood(ItemStack stack) {
		return stack.is(Items.CARROT);
	}

	@Override
	public InteractionResult mobInteract(Player player, InteractionHand hand) {
		ItemStack held = player.getItemInHand(hand);
		if (!isTame()) {
			if (!isFood(held)) return super.mobInteract(player, hand);
			if (!level().isClientSide()) {
				usePlayerItem(player, hand, held);
				boolean tamed = random.nextInt(3) == 0;
				if (tamed) {
					tame(player);
					navigation.stop();
				}
				setPersistenceRequired();
				level().broadcastEntityEvent(this, (byte) (tamed ? 7 : 6));
			}
			return InteractionResult.SUCCESS;
		}
		if (isFood(held) && getHealth() < getMaxHealth()) {
			if (!level().isClientSide()) feed(player, hand, held, 1, 1);
			return InteractionResult.SUCCESS;
		}
		InteractionResult result = super.mobInteract(player, hand);
		if (result.consumesAction() || !isOwnedBy(player)) return result;
		setOrderedToSit(!isOrderedToSit());
		navigation.stop();
		return InteractionResult.SUCCESS;
	}

	@Override
	public void tame(Player player) {
		super.tame(player);
		if (level() instanceof ServerLevel level) Gubbies.get(level.getServer()).saw(this);
	}

	@Override
	public void tick() {
		super.tick();
		if (tickCount % 100 == 0 && isTame() && level() instanceof ServerLevel level) Gubbies.get(level.getServer()).saw(this);
	}

	@Override
	public void onRemoval(RemovalReason reason) {
		if (isTame() && level() instanceof ServerLevel level) {
			if (reason.shouldDestroy()) Gubbies.get(level.getServer()).gone(getUUID());
			else if (reason == RemovalReason.UNLOADED_TO_CHUNK) Gubbies.get(level.getServer()).saw(this);
		}
		super.onRemoval(reason);
	}

	@Override
	public @Nullable AgeableMob getBreedOffspring(ServerLevel level, AgeableMob partner) {
		Gubby baby = JollyRegistry.GUBBY.create(level, EntitySpawnReason.BREEDING);
		if (baby != null && isTame()) {
			baby.setOwnerReference(getOwnerReference());
			baby.setTame(true, true);
		}
		return baby;
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return SoundEvents.RABBIT_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return SoundEvents.RABBIT_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return SoundEvents.RABBIT_DEATH;
	}

	@Override
	protected void playStepSound(BlockPos pos, BlockState state) {
		playSound(SoundEvents.RABBIT_JUMP, 0.15F, 0.8F);
	}

	/** It is bigger than a rabbit. */
	@Override
	public float getVoicePitch() {
		return super.getVoicePitch() * 0.7F;
	}
}
