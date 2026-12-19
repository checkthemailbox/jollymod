package dev.jolly.item;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;

/** Dropped and thrown by frostbite snowmen: hurts, and leaves the target frozen and slow for a few seconds. */
public class Frostball extends Item {
	public Frostball(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.SNOWBALL_THROW, SoundSource.NEUTRAL, 0.5F, 0.4F / (level.getRandom().nextFloat() * 0.4F + 0.8F));
		if (level instanceof ServerLevel server) Projectile.spawnProjectileFromRotation(Thrown::new, server, stack, player, 0, 1.5F, 1);
		stack.consume(1, player);
		return InteractionResult.SUCCESS;
	}

	/** Server-side behaviour on top of a vanilla snowball, so clients need no extra entity: the ball's item is synced. */
	public static class Thrown extends Snowball {
		public Thrown(Level level, LivingEntity thrower, ItemStack stack) {
			super(level, thrower, stack);
		}

		@Override
		protected void onHitEntity(EntityHitResult hit) {
			if (!(level() instanceof ServerLevel level) || !(hit.getEntity() instanceof LivingEntity target)) return;
			if (getOwner() instanceof Enemy && target instanceof Enemy) return; // snowmen don't start fights with other monsters
			target.hurtServer(level, damageSources().thrown(this, getOwner()), 3);
			if (!target.canFreeze()) return;
			target.setTicksFrozen(Math.max(target.getTicksFrozen(), target.getTicksRequiredToFreeze() + 60));
			target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 1), getOwner());
		}
	}
}
