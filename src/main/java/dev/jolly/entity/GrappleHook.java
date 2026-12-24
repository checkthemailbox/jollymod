package dev.jolly.entity;

import dev.jolly.JollyRegistry;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalEntityTypeTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

/**
 * The hook of a grappling hook, on its rope. In a block it pulls whoever threw it there, and up over the edge if there is one near;
 * in a mob that is not too big it pulls the mob to them. The player's own game moves the player, the server moves the mob.
 */
public class GrappleHook extends ThrowableItemProjectile {
	public static final double FAR = 42, SPEED = 2.4;
	private static final int HANG = 100;
	private static final EntityDataAccessor<Optional<BlockPos>> BLOCK = SynchedEntityData.defineId(GrappleHook.class, EntityDataSerializers.OPTIONAL_BLOCK_POS);
	private static final EntityDataAccessor<Integer> CAUGHT = SynchedEntityData.defineId(GrappleHook.class, EntityDataSerializers.INT);
	private int held;

	public GrappleHook(EntityType<? extends GrappleHook> type, Level level) {
		super(type, level);
	}

	public GrappleHook(Player p, ItemStack stack) {
		super(JollyRegistry.GRAPPLE_HOOK, p, p.level(), stack);
		setDeltaMovement(dev.jolly.feature.VrRelay.aim(p).scale(SPEED));
	}

	/** Not the big ones: nothing larger than an iron golem, and no boss. */
	public static boolean light(Entity e) {
		return e instanceof LivingEntity && !(e instanceof Player) && !e.is(ConventionalEntityTypeTags.BOSSES) && e.getBbWidth() <= 1.45F && e.getBbHeight() <= 2.8F;
	}

	/** The hook somebody has out, or null. */
	public static GrappleHook of(Player p) {
		return p.level().getEntitiesOfClass(GrappleHook.class, p.getBoundingBox().inflate(FAR + 10), h -> h.getOwner() == p && !h.isRemoved()).stream().findFirst().orElse(null);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(BLOCK, Optional.empty());
		builder.define(CAUGHT, -1);
	}

	@Override
	protected Item getDefaultItem() {
		return JollyRegistry.GRAPPLING_HOOK;
	}

	@Override
	protected double getDefaultGravity() {
		return 0.02;
	}

	public boolean fixed() {
		return entityData.get(BLOCK).isPresent();
	}

	public Entity caught() {
		return level().getEntity(entityData.get(CAUGHT));
	}

	@Override
	public void tick() {
		Player p = getOwner() instanceof Player owner ? owner : null;
		if (!level().isClientSide() && (p == null || !p.isAlive() || p.isSpectator() || p.level() != level() || distanceTo(p) > FAR || !p.isHolding(JollyRegistry.GRAPPLING_HOOK))) {
			discard();
			return;
		}
		if (fixed()) {
			baseTick();
			setDeltaMovement(Vec3.ZERO);
			if (p != null) pull(p);
		} else if (entityData.get(CAUGHT) >= 0) {
			baseTick();
			if (caught() instanceof LivingEntity mob) setPos(mob.position().add(0, mob.getBbHeight() * 0.6, 0));
			if (level() instanceof ServerLevel level && p != null) reel(level, p);
		} else {
			super.tick();
			if (!level().isClientSide() && tickCount > 40) discard();
		}
	}

	/** The top of what it caught on, if that is no more than three blocks up; else a place just below the hook. */
	private Vec3 goal(BlockPos block) {
		for (int up = 0; up <= 3; up++) {
			BlockPos feet = block.above(up + 1);
			if (free(feet) && free(feet.above()) && !free(feet.below())) return Vec3.atBottomCenterOf(feet).add(0, 0.05, 0);
		}
		return position().add(0, -1.7, 0);
	}

	private boolean free(BlockPos pos) {
		return level().getBlockState(pos).getCollisionShape(level(), pos).isEmpty();
	}

	private void pull(Player p) {
		held++;
		p.resetFallDistance();
		if (p instanceof ServerPlayer sp && (level().getBlockState(entityData.get(BLOCK).get()).isAir() || held > HANG || held > 3 && (sp.getLastClientInput().jump() || sp.getLastClientInput().shift()))) {
			discard();
			return;
		}
		Vec3 goal = goal(entityData.get(BLOCK).get()), way = goal.subtract(p.position());
		boolean ledge = goal.y > getY() - 1.6 || goal.y > blockPosition().getY(), there = way.length() < 0.7;
		if (there && ledge && !level().isClientSide()) {
			discard();
			return;
		}
		if (!p.isLocalInstanceAuthoritative() || p.isPassenger()) return;
		if (held > 3 && Car.clientInput.apply(p).jump()) { // off with a leap
			p.setDeltaMovement(p.getDeltaMovement().multiply(0.8, 0, 0.8).add(0, 0.7, 0));
			return;
		}
		Vec3 v;
		if (there) v = way.scale(0.3);
		else if (ledge && way.y > 0.1) { // up along the wall first, or its edge would stop them
			Vec3 flat = way.multiply(1, 0, 1);
			double near = flat.length();
			v = near < 1.6 ? flat.scale(0.12).add(0, Math.min(0.85, 0.32 + way.y * 0.3), 0) : way.normalize().scale(1.05).add(0, 0.12, 0);
		} else v = way.normalize().scale(Math.min(1.05, 0.2 + way.length() * 0.3));
		p.setDeltaMovement(p.getDeltaMovement().lerp(v, 0.45));
	}

	private void reel(ServerLevel level, Player p) {
		if (!(caught() instanceof LivingEntity mob) || !mob.isAlive() || ++held > HANG || p.isShiftKeyDown()) {
			discard();
			return;
		}
		Vec3 way = p.position().subtract(mob.position());
		if (way.length() < 2.3) {
			mob.setDeltaMovement(mob.getDeltaMovement().scale(0.2));
			mob.syncVelocity = true;
			discard();
			return;
		}
		mob.resetFallDistance();
		mob.setDeltaMovement(mob.getDeltaMovement().lerp(way.normalize().scale(Math.min(1.1, way.length() * 0.22)).add(0, mob.horizontalCollision ? 0.45 : 0.1, 0), 0.5));
		mob.syncVelocity = true;
	}

	@Override
	protected void onHitBlock(BlockHitResult hit) {
		super.onHitBlock(hit);
		setDeltaMovement(Vec3.ZERO);
		if (!(level() instanceof ServerLevel level)) return;
		entityData.set(BLOCK, Optional.of(hit.getBlockPos()));
		needsSync = true;
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(hit.getBlockPos())), getX(), getY(), getZ(), 12, 0.1, 0.1, 0.1, 0.1);
		level.playSound(null, getX(), getY(), getZ(), SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS, 1.4F, 0.7F);
		reelSound(level);
	}

	@Override
	protected void onHitEntity(EntityHitResult hit) {
		if (!(level() instanceof ServerLevel level)) return;
		if (!light(hit.getEntity())) {
			if (hit.getEntity() instanceof LivingEntity big && getOwner() instanceof ServerPlayer p) p.sendOverlayMessage(Component.translatable("jollymod.hook.too_big", big.getDisplayName()));
			level.playSound(null, getX(), getY(), getZ(), SoundEvents.CHAIN_BREAK, SoundSource.PLAYERS, 1, 0.8F);
			discard();
			return;
		}
		entityData.set(CAUGHT, hit.getEntity().getId());
		level.playSound(null, getX(), getY(), getZ(), SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS, 1.2F, 1);
		reelSound(level);
	}

	private void reelSound(ServerLevel level) {
		if (getOwner() != null) level.playSound(null, getOwner(), JollyRegistry.fx("hook_reel"), SoundSource.PLAYERS, 0.8F, 1);
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 96 * 96;
	}
}
