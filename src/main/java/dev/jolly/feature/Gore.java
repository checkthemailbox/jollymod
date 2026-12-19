package dev.jolly.feature;

import dev.jolly.net.Net;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;

/** Killing a mob with a sword or axe cuts its head off or slices it in half, with blood. Bosses and players are spared. */
public final class Gore {
	private Gore() {}

	public static void init() {
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof Player || entity.getMaxHealth() > 100 || entity instanceof dev.jolly.entity.Jabba) return; // no players, no bosses; Jabba is one piece and melts
			if (!(source.getEntity() instanceof ServerPlayer killer) || source.getDirectEntity() != killer) return;
			ItemStack blade = killer.getMainHandItem();
			if (!blade.is(ItemTags.SWORDS) && !blade.is(ItemTags.AXES)) return;
			ServerLevel level = (ServerLevel) entity.level();
			byte kind = (byte) (level.getRandom().nextBoolean() ? 0 : 1);
			bleed(level, entity, kind);
			var packet = new Net.GoreS2C(entity.getId(), kind, killer.getYRot());
			for (ServerPlayer p : PlayerLookup.tracking(entity))
				if (ServerPlayNetworking.canSend(p, Net.GoreS2C.TYPE)) ServerPlayNetworking.send(p, packet);
		});
	}

	private static void bleed(ServerLevel level, LivingEntity e, byte kind) {
		double y = e.getY() + e.getBbHeight() * (kind == 0 ? 0.85 : 0.5);
		double w = e.getBbWidth() * 0.4;
		level.sendParticles(new DustParticleOptions(0x8A0303, 2.0F), e.getX(), y, e.getZ(), 60, w, 0.15, w, 0.05);
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.defaultBlockState()), e.getX(), y, e.getZ(), 40, w, 0.2, w, 0.2);
		level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.NETHER_WART_BLOCK.defaultBlockState()), e.getX(), e.getY() + 0.05, e.getZ(), 25, w * 2, 0, w * 2, 0.05);
		level.playSound(null, e.getX(), y, e.getZ(), SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 1.0F, 0.6F);
	}
}
