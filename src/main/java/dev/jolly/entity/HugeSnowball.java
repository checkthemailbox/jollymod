package dev.jolly.entity;

import dev.jolly.JollyRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** What the snowball cannon shoots: it bursts on whatever it meets, throws everybody about and leaves them cold. */
public class HugeSnowball extends ThrowableItemProjectile {
	private static final double WIDE = 3.5;
	private static final float DAMAGE = 9;

	public HugeSnowball(EntityType<? extends HugeSnowball> type, Level level) {
		super(type, level);
	}

	public HugeSnowball(Level level, LivingEntity shooter) {
		super(JollyRegistry.HUGE_SNOWBALL, shooter, level, new ItemStack(Items.SNOWBALL));
	}

	@Override
	protected Item getDefaultItem() {
		return Items.SNOWBALL;
	}

	@Override
	protected double getDefaultGravity() {
		return 0.045;
	}

	@Override
	public void tick() {
		super.tick();
		if (level().isClientSide() && tickCount == 1 && getOwner() instanceof Player p) dev.jolly.item.SnowballCannon.clientFired.accept(p);
		if (level().isClientSide()) for (int i = 0; i < 3; i++)
			level().addParticle(ParticleTypes.ITEM_SNOWBALL, getRandomX(0.6), getRandomY(), getRandomZ(0.6), 0, 0, 0);
	}

	@Override
	protected void onHit(HitResult hit) {
		super.onHit(hit);
		if (!(level() instanceof ServerLevel level)) return;
		Vec3 at = hit.getLocation();
		Entity met = hit instanceof EntityHitResult e ? e.getEntity() : null;
		for (LivingEntity who : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(WIDE), LivingEntity::isAlive)) {
			if (who == getOwner() || who instanceof Player other && getOwner() instanceof Player p && !p.canHarmPlayer(other)) continue;
			double near = who == met ? 1 : 1 - who.position().add(0, who.getBbHeight() / 2, 0).distanceTo(at) / (WIDE + 1.5);
			if (near <= 0) continue;
			who.hurtServer(level, damageSources().thrown(this, getOwner()), (float) (DAMAGE * near));
			Vec3 away = who.position().subtract(at).multiply(1, 0, 1).add(getDeltaMovement().multiply(0.4, 0, 0.4)).normalize();
			who.push(away.x * 1.1 * near, 0.45 * near, away.z * 1.1 * near);
			who.syncVelocity = true;
			if (who.canFreeze()) who.setTicksFrozen(Math.max(who.getTicksFrozen(), who.getTicksRequiredToFreeze() + 80));
		}
		// a thin patch of snow where it burst
		for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(at).offset(-2, -2, -2), BlockPos.containing(at).offset(2, 1, 2)))
			if (pos.distToCenterSqr(at) < 6 && level.getBlockState(pos).isAir() && Blocks.SNOW.defaultBlockState().canSurvive(level, pos)
				&& (!(getOwner() instanceof Player p) || level.mayInteract(p, pos))) level.setBlockAndUpdate(pos, Blocks.SNOW.defaultBlockState());
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SNOW_BLOCK.defaultBlockState()), at.x, at.y + 0.3, at.z, 90, 0.7, 0.5, 0.7, 0.3);
		level.sendParticles(ParticleTypes.ITEM_SNOWBALL, at.x, at.y + 0.3, at.z, 50, 0.8, 0.6, 0.8, 0.2);
		level.sendParticles(ParticleTypes.SNOWFLAKE, at.x, at.y + 0.6, at.z, 30, 1, 0.8, 1, 0.1);
		level.playSound(null, at.x, at.y, at.z, JollyRegistry.fx("snow_splat"), SoundSource.PLAYERS, 1.6F, 0.9F + random.nextFloat() * 0.2F);
		discard();
	}
}
