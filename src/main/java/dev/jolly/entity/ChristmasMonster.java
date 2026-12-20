package dev.jolly.entity;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.SwingAnimationType;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.Level;

/** The gingerbread man, nutcracker and Evergrim, which fight hand to hand. */
public class ChristmasMonster extends Monster {
	public record Kind(SoundEvent ambient, SoundEvent hurt, SoundEvent death) {}

	/** Long enough to see the attack animations made in Blender. */
	private static final SwingAnimation SWING = new SwingAnimation(SwingAnimationType.WHACK, 12);

	private final Kind kind;

	public ChristmasMonster(EntityType<? extends ChristmasMonster> type, Level level, Kind kind) {
		super(type, level);
		this.kind = kind;
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0, false));
		goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8));
		goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8));
		goalSelector.addGoal(7, new RandomLookAroundGoal(this));
		targetSelector.addGoal(1, new HurtByTargetGoal(this));
		targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	@Override
	public void swingForAttack(InteractionHand hand) {
		swing(hand, SWING, false);
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return kind.ambient;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return kind.hurt;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return kind.death;
	}
}
