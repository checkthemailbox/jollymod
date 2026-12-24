package dev.jolly.entity;

import dev.jolly.JollyRegistry;
import dev.jolly.feature.Shields;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;

/** A shield on its way: from one enemy to the next, up to three, and then back through anything to who threw it. It is the item itself, so it must never get lost. */
public class ThrownShield extends ThrowableItemProjectile {
	private static final int HITS = 3, OUT = 14;
	private static final double SPEED = 1.6, JUMP = 9, FAR = 48; // after a respawn far away it would fly out of the loaded chunks
	private static final float DAMAGE = 7;

	private final Set<Entity> hit = new HashSet<>();
	private boolean back;
	private int out, flown;
	/** Where in the inventory it came from. */
	private int slot;

	public ThrownShield(EntityType<? extends ThrownShield> type, Level level) {
		super(type, level);
	}

	public ThrownShield(ServerPlayer p, ItemStack stack, int slot) {
		super(JollyRegistry.SHIELD, p, p.level(), stack);
		this.slot = slot;
		Vec3 aim = dev.jolly.feature.VrRelay.aim(p);
		setPos(p.getEyePosition().add(aim.scale(0.6)).add(0, -0.12 * p.getEyeHeight(), 0));
		setDeltaMovement(aim.scale(SPEED));
	}

	@Override
	protected Item getDefaultItem() {
		return Items.SHIELD;
	}

	@Override
	protected double getDefaultGravity() {
		return 0;
	}

	@Override
	public void tick() {
		if (level() instanceof ServerLevel level && !steer(level)) return;
		if (level().isClientSide() || back) {
			baseTick();
			setPos(position().add(getDeltaMovement()));
		} else super.tick();
	}

	/** False if it is gone. */
	private boolean steer(ServerLevel level) {
		if (++out > OUT) back = true;
		if (!back) return true;
		ServerPlayer p = thrower(level);
		if (p == null) { // offline: it waits here
			setDeltaMovement(Vec3.ZERO);
			return true;
		}
		Vec3 way = p.getEyePosition().add(0, -0.4, 0).subtract(position());
		if (!p.isAlive() || p.isSpectator() || p.level() != level || ++flown > 100 || way.length() < SPEED || way.length() > FAR) {
			give(p);
			return false;
		}
		setDeltaMovement(way.normalize().scale(SPEED));
		needsSync = true;
		return true;
	}

	private ServerPlayer thrower(ServerLevel level) {
		return owner == null ? null : level.getServer().getPlayerList().getPlayer(owner.getUUID());
	}

	/** Back into the hand it came from, or wherever there is room. Who died finds it where it was. */
	public void give(ServerPlayer p) {
		if (isRemoved()) return;
		ItemStack stack = getItem().copy();
		discard();
		if (!p.isAlive()) {
			spawnAtLocation((ServerLevel) level(), stack);
			return;
		}
		if (p.getInventory().getItem(slot).isEmpty()) p.getInventory().setItem(slot, stack);
		else if (!p.getInventory().add(stack)) p.spawnAtLocation(p.level(), stack);
		p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ARMOR_EQUIP_GENERIC, SoundSource.PLAYERS, 1, 1.2F);
	}

	public void goBack() {
		back = true;
	}

	@Override
	protected boolean canHitEntity(Entity e) {
		return !back && !hit.contains(e) && e != getOwner() && !Shields.friends(e, getOwner()) && super.canHitEntity(e)
			&& !(e instanceof Player other && getOwner() instanceof Player p && !p.canHarmPlayer(other));
	}

	@Override
	protected void onHitEntity(EntityHitResult result) {
		if (!(level() instanceof ServerLevel level)) return;
		Entity e = result.getEntity();
		hit.add(e);
		e.hurtServer(level, damageSources().thrown(this, getOwner()), DAMAGE);
		clang(level);
		ItemStack stack = getItem().copy();
		stack.hurtAndBreak(1, level, thrower(level), broken -> {});
		if (stack.isEmpty()) {
			level.playSound(null, getX(), getY(), getZ(), SoundEvents.SHIELD_BREAK, SoundSource.PLAYERS, 1, 1);
			discard();
			return;
		}
		setItem(stack);
		LivingEntity next = hit.size() >= HITS || !(e instanceof LivingEntity) ? null : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(JUMP),
			t -> t.isAlive() && canHitEntity(t) && !(t instanceof Player) && (t instanceof Enemy || t.getType() == e.getType()) && t.hasLineOfSight(e))
			.stream().min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
		if (next == null) goBack();
		else {
			out = 0;
			setPos(e.getBoundingBox().getCenter());
			setDeltaMovement(next.getBoundingBox().getCenter().subtract(position()).normalize().scale(SPEED));
			needsSync = true;
		}
	}

	@Override
	protected void onHitBlock(BlockHitResult result) {
		super.onHitBlock(result); // bells and targets notice it
		if (level() instanceof ServerLevel level) clang(level);
		goBack();
	}

	private void clang(ServerLevel level) {
		level.playSound(null, getX(), getY(), getZ(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1, 1.5F);
		level.sendParticles(ParticleTypes.CRIT, getX(), getY(), getZ(), 12, 0.1, 0.1, 0.1, 0.4);
	}

	@Override
	protected void onBelowWorld() {
		goBack();
	}

	@Override
	public boolean canUsePortal(boolean ignorePassenger) {
		return false;
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putInt("Slot", slot);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		slot = input.getIntOr("Slot", 0);
		back = true;
	}
}
