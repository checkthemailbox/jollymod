package dev.jolly.feature;

import dev.jolly.JollyRegistry;
import dev.jolly.entity.ThrownShield;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** What a raised shield can do besides blocking: attack bashes with it, attack while sneaking throws it (see ThrownShield). */
public final class Shields {
	private Shields() {}

	private static final int WAIT = 20, STUN = 20, NO_BLOCKING = 30;
	private static final double REACH = 3.5;
	private static final float DAMAGE = 3;

	/** The server tick when somebody may bash again, and until when somebody can't hit because of a bash. */
	private static final Map<UUID, Integer> ready = new HashMap<>(), stunned = new HashMap<>();

	public static void init() {
		ServerPlayNetworking.registerGlobalReceiver(Net.ShieldC2S.TYPE, (pkt, ctx) -> {
			ServerPlayer p = ctx.player();
			ItemStack shield = p.getItemBlockingWith();
			if (shield == null || !(shield.getItem() instanceof ShieldItem)) return;
			if (pkt.thrown()) toss(p, shield);
			else bash(p, shield);
		});
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			Entity by = source.getDirectEntity();
			return !(by instanceof LivingEntity) || stunned.getOrDefault(by.getUUID(), 0) <= now((ServerLevel) entity.level());
		});
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			ServerPlayer p = handler.player;
			p.level().getEntities(JollyRegistry.SHIELD, p.getBoundingBox().inflate(200), s -> s.getOwner() == p).forEach(s -> s.give(p));
			ready.remove(p.getUUID());
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
			ready.clear();
			stunned.clear();
		});
	}

	private static int now(ServerLevel level) {
		return level.getServer().getTickCount();
	}

	/** Pets and team mates. */
	public static boolean friends(Entity e, Entity of) {
		return of != null && (e.isAlliedTo(of) || e instanceof OwnableEntity pet && pet.getOwner() == of);
	}

	private static void toss(ServerPlayer p, ItemStack shield) {
		InteractionHand hand = p.getUsedItemHand();
		ItemStack flying = shield.copy();
		p.stopUsingItem();
		p.setItemInHand(hand, ItemStack.EMPTY);
		ThrownShield thrown = new ThrownShield(p, flying, hand == InteractionHand.OFF_HAND ? Inventory.SLOT_OFFHAND : p.getInventory().getSelectedSlot());
		p.level().addFreshEntity(thrown);
		p.swing(hand, flying.getAttackAnimation(), true);
		p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.TRIDENT_THROW, SoundSource.PLAYERS, 1, 0.8F);
	}

	private static void bash(ServerPlayer p, ItemStack shield) {
		ServerLevel level = p.level();
		int now = now(level);
		if (now < ready.getOrDefault(p.getUUID(), 0)) return;
		ready.put(p.getUUID(), now + WAIT);
		stunned.values().removeIf(until -> until <= now);
		InteractionHand hand = p.getUsedItemHand();
		Vec3 look = p.getLookAngle().multiply(1, 0, 1).normalize();
		p.swing(hand, shield.getAttackAnimation(), true);
		if (p.onGround()) p.connection.send(new ClientboundSetEntityMotionPacket(p.getId(), look.scale(0.7).add(0, 0.1, 0)));
		level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 1, 0.7F);
		DamageSource source = p.damageSources().playerAttack(p);
		boolean any = false;
		for (LivingEntity t : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(REACH), t -> t != p && t.isAlive() && !t.isSpectator() && !friends(t, p))) {
			Vec3 to = t.position().subtract(p.position()).multiply(1, 0, 1);
			if (to.lengthSqr() > 0.25 && to.normalize().dot(look) < 0.5 || !p.hasLineOfSight(t) || t instanceof Player other && !p.canHarmPlayer(other)) continue;
			any = true;
			boolean parried = t instanceof ServerPlayer other && Parry.ready(other);
			t.hurtServer(level, source, DAMAGE);
			if (parried) continue;
			if (t instanceof Player other && other.isUsingItem()) {
				other.getCooldowns().addCooldown(other.getUseItem(), NO_BLOCKING);
				other.stopUsingItem();
			}
			t.knockback(1.3, -look.x, -look.z, source, DAMAGE);
			t.syncVelocity = true; // players move themselves
			t.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, STUN, 6, false, false), p);
			stunned.put(t.getUUID(), now + STUN);
		}
		if (!any) return;
		Vec3 at = p.getEyePosition().add(p.getLookAngle());
		level.sendParticles(ParticleTypes.CRIT, at.x, at.y - 0.3, at.z, 16, 0.3, 0.2, 0.3, 0.4);
		level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1, 0.7F);
		shield.hurtAndBreak(1, p, hand);
	}
}
