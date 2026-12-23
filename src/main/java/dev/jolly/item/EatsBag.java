package dev.jolly.item;

import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;

/** What the Jolly Eats elf brings: use it to take the food out. */
public class EatsBag extends Item {
	public EatsBag(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (!(player instanceof ServerPlayer p)) return InteractionResult.CONSUME;
		ItemStack bag = p.getItemInHand(hand);
		var food = bag.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
		bag.shrink(1);
		food.nonEmptyItemCopyStream().forEach(s -> {
			if (!p.getInventory().add(s)) p.spawnAtLocation(p.level(), s);
		});
		level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.BUNDLE_DROP_CONTENTS, SoundSource.PLAYERS, 1, 1);
		return InteractionResult.CONSUME;
	}
}
