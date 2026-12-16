package dev.jolly.block;

import dev.jolly.JollyRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** What a TV plays: a YouTube video id or a checked https link, and when it started (server clock), so every viewer is roughly in sync. */
public class TvBlockEntity extends BlockEntity {
	public String video = "";
	public long startedAt;

	public TvBlockEntity(BlockPos pos, BlockState state) {
		super(JollyRegistry.TV_BLOCK_ENTITY, pos, state);
	}

	public void play(String id) {
		video = id;
		startedAt = System.currentTimeMillis();
		setChanged();
		if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
	}

	@Override
	protected void loadAdditional(ValueInput in) {
		super.loadAdditional(in);
		video = in.getStringOr("video", "");
		startedAt = in.getLongOr("started", 0);
	}

	@Override
	protected void saveAdditional(ValueOutput out) {
		super.saveAdditional(out);
		out.putString("video", video);
		out.putLong("started", startedAt);
	}

	@Override
	public Packet<ClientGamePacketListener> getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	@Override
	public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		return saveCustomOnly(registries);
	}
}
