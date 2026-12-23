package dev.jolly.feature;

import dev.jolly.net.Net;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.item.v1.DefaultItemComponentEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlocksAttacks;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Swords block again, as they did before shields: half of what comes from the front. Whoever raises the sword just before they are hit
 * parries: nothing gets through, projectiles fly to where they look, and an attacker nearby gets the blow back.
 */
public final class Parry {
	private Parry() {}

	/** For how many ticks a raised sword parries, and how long to wait before raising it again, or it only blocks: no parrying by clicking fast. */
	private static final int WINDOW = 6, WAIT = 12;
	/** Nobody can hurt somebody whose game stands still for the freeze frame. */
	private static final int SAFE = 8;

	private static final class Guard {
		private int raised = -WAIT, safe;
		private boolean fresh;
	}

	private static final Map<UUID, Guard> guards = new HashMap<>();
	private static boolean striking;

	public static boolean sword(ItemStack stack) {
		return sword(stack.getItem());
	}

	/** By name, since tags are not there yet when items get their components; swords of other mods count too. */
	private static boolean sword(Item item) {
		return BuiltInRegistries.ITEM.getKey(item).getPath().endsWith("_sword");
	}

	public static void init() {
		DefaultItemComponentEvents.MODIFY.register(context -> context.modify(Parry::sword, (components, item) -> components.set(DataComponents.BLOCKS_ATTACKS,
			new BlocksAttacks(0, 0, List.of(new BlocksAttacks.DamageReduction(90, Optional.empty(), 0, 0.5F)), new BlocksAttacks.ItemDamageFunction(0, 0, 0), Optional.empty(), Optional.of(SoundEvents.SHIELD_BLOCK), Optional.empty()))));
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			Guard g = guards.get(entity.getUUID());
			return g == null || source.getEntity() == null || now(entity) >= g.safe;
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> guards.remove(handler.player.getUUID()));
		ServerLifecycleEvents.SERVER_STOPPED.register(s -> guards.clear());
	}

	private static int now(Entity e) {
		return e.level().getServer().getTickCount();
	}

	/** Somebody starts to block. */
	public static void raise(ServerPlayer p, ItemStack stack) {
		if (!sword(stack)) return;
		Guard g = guards.computeIfAbsent(p.getUUID(), id -> new Guard());
		int now = now(p);
		g.fresh = now - g.raised >= WAIT;
		g.raised = now;
	}

	public static boolean ready(ServerPlayer p) {
		Guard g = guards.get(p.getUUID());
		return !striking && g != null && g.fresh && now(p) - g.raised <= WINDOW && p.isUsingItem() && sword(p.getUseItem());
	}

	/** Whether a hit does nothing, because it was parried. */
	public static boolean hit(ServerPlayer p, DamageSource source, float damage) {
		if (!(source.getDirectEntity() instanceof LivingEntity attacker) || attacker == p || source.is(DamageTypeTags.BYPASSES_SHIELD) || !ready(p)) return false;
		Vec3 to = attacker.position().subtract(p.position());
		if (to.multiply(1, 0, 1).dot(p.getLookAngle()) < 0) return false;
		done(p);
		if (to.lengthSqr() < 36) {
			striking = true; // two who parry each other must not go on forever
			try {
				DamageSource back = p.damageSources().playerAttack(p);
				attacker.knockback(1.2, -to.x, -to.z, back, damage);
				attacker.hurtServer(p.level(), back, Math.max(4, damage * 1.5F));
			} finally {
				striking = false;
			}
		}
		return true;
	}

	/** Whether something that is about to hit somebody may be sent back; hooks and pearls belong to who threw them. */
	public static boolean catches(ServerPlayer p, Projectile what) {
		return !(what instanceof FishingHook) && !(what instanceof ThrownEnderpearl) && what.getOwner() != p && ready(p) && what.getDeltaMovement().dot(p.getLookAngle()) < 0;
	}

	public static void done(ServerPlayer p) {
		Guard g = guards.get(p.getUUID());
		g.safe = now(p) + SAFE;
		g.raised = now(p) - WAIT; // the next one may follow at once
		g.fresh = false;
		ServerLevel level = p.level();
		Vec3 at = p.getEyePosition().add(p.getLookAngle().scale(0.9));
		level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 24, 0.1, 0.1, 0.1, 0.6);
		level.playSound(null, at.x, at.y, at.z, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.5F, 1.8F);
		if (ServerPlayNetworking.canSend(p, Net.ParryS2C.TYPE)) ServerPlayNetworking.send(p, new Net.ParryS2C());
	}
}
