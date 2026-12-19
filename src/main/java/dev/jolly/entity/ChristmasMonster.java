package dev.jolly.entity;

import dev.jolly.JollyRegistry;
import dev.jolly.item.Frostball;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwingAnimationType;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.Level;

/** The gingerbread man, nutcracker and Evergrim, which fight hand to hand; {@link Snowman} throws frostballs instead. */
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
		goalSelector.addGoal(2, attackGoal());
		goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8));
		goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8));
		goalSelector.addGoal(7, new RandomLookAroundGoal(this));
		targetSelector.addGoal(1, new HurtByTargetGoal(this));
		targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
	}

	protected Goal attackGoal() {
		return new MeleeAttackGoal(this, 1.0, false);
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

	public static class Snowman extends ChristmasMonster implements RangedAttackMob {
		public Snowman(EntityType<? extends Snowman> type, Level level, Kind kind) {
			super(type, level, kind);
		}

		@Override
		protected Goal attackGoal() {
			return new RangedAttackGoal(this, 1.0, 40, 12);
		}

		@Override
		public void performRangedAttack(LivingEntity target, float power) {
			swingForAttack(InteractionHand.MAIN_HAND);
			if (level() instanceof ServerLevel level) {
				double x = target.getX() - getX(), z = target.getZ() - getZ(), arc = Math.sqrt(x * x + z * z) * 0.2;
				ItemStack ball = new ItemStack(JollyRegistry.FROSTBALL);
				Projectile.spawnProjectile(new Frostball.Thrown(level, this, ball), level, ball,
					p -> p.shoot(x, target.getEyeY() - 1.1 + arc - p.getY(), z, 1.4F, 6));
			}
			playSound(SoundEvents.SNOW_GOLEM_SHOOT, 1, getVoicePitch());
		}
	}
}
