package dev.jolly.client.mixin;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** What somebody held a tick ago: another thing makes their hand sink. */
@Mixin(Player.class)
public interface LastItemAccessor {
	@Accessor("lastItemInMainHand") void jolly$lastItem(ItemStack stack);
}
