package dev.jolly.world;

import dev.jolly.JollyMod;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Opens once, for what is in it. Now and then somebody is. */
public class Coffin extends RelicBlock {
	public Coffin(Properties properties, Relic relic) {
		super(properties, relic);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (!(level instanceof ServerLevel world)) return InteractionResult.SUCCESS;
		if (!player.mayBuild() || !world.mayInteract(player, pos)) return InteractionResult.FAIL;
		BlockPos origin = origin(state, pos);
		Direction facing = state.getValue(FACING);
		clear(level, state, pos);
		((RelicBlock) Worlds.block("open_coffin")).put(level, origin, facing, null, UPDATE_ALL);
		level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS, 1, 0.5F);
		var loot = world.getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, JollyMod.id("chests/coffin")));
		loot.getRandomItems(new LootParams.Builder(world).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(origin)).withParameter(LootContextParams.THIS_ENTITY, player).create(LootContextParamSets.CHEST))
			.forEach(stack -> popResource(level, origin.above(), stack));
		if (level.getRandom().nextInt(5) == 0) Worlds.CREATURES.get("ash_wraith").spawn(world, origin.above(), EntitySpawnReason.TRIGGERED);
		return InteractionResult.SUCCESS_SERVER;
	}
}
