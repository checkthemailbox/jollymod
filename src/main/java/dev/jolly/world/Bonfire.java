package dev.jolly.world;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.BlockHitResult;

/** Rest at it: it heals, and you come back here when you die. Unlike a bed it works in every dimension. */
public class Bonfire extends RelicBlock {
	public Bonfire(Properties properties, Relic relic) {
		super(properties, relic);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (!(player instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
		boolean known = p.getRespawnConfig() != null && p.getRespawnConfig().respawnData().dimension() == level.dimension() && p.getRespawnConfig().respawnData().pos().closerThan(pos, 5);
		p.setRespawnPosition(new ServerPlayer.RespawnConfig(LevelData.RespawnData.of(level.dimension(), p.blockPosition(), p.getYRot(), 0), true), false);
		p.heal(p.getMaxHealth());
		p.clearFire();
		level.playSound(null, pos, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.8F, 0.5F);
		p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 40, 20));
		p.connection.send(new ClientboundSetTitleTextPacket(Component.translatable(known ? "message.jollymod.bonfire_rest" : "message.jollymod.bonfire_lit").withStyle(ChatFormatting.GOLD)));
		return InteractionResult.SUCCESS_SERVER;
	}

	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		if (state.getValue(part) != 0) return;
		for (int i = 0; i < 2; i++) level.addParticle(Worlds.MOTES.get("ashen_void"), pos.getX() + 0.3 + random.nextDouble() * 0.4, pos.getY() + 0.2, pos.getZ() + 0.3 + random.nextDouble() * 0.4, 0, 0.03 + random.nextDouble() * 0.04, 0);
		if (random.nextInt(12) == 0) level.playLocalSound(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, SoundEvents.CAMPFIRE_CRACKLE, SoundSource.BLOCKS, 0.8F, 0.8F, false);
	}
}
