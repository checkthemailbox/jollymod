package dev.jolly.mixin;

import dev.jolly.feature.Alpha;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import com.llamalad7.mixinextras.sugar.Local;

/** No fortune and no silk touch in the Alpha world. */
@Mixin(Block.class)
abstract class AlphaDropsMixin {
	@ModifyVariable(method = "getDrops(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemInstance;)Ljava/util/List;", at = @At("HEAD"), argsOnly = true)
	private static ItemInstance jolly$plain(ItemInstance tool, @Local(argsOnly = true) ServerLevel level) {
		if (!Alpha.in(level) || !(tool instanceof ItemStack stack) || stack.isEmpty()) return tool;
		if (!Alpha.knows(stack)) return ItemStack.EMPTY;
		ItemStack plain = stack.copy();
		plain.remove(DataComponents.ENCHANTMENTS);
		return plain;
	}
}
