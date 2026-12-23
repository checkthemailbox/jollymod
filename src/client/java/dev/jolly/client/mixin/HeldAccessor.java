package dev.jolly.client.mixin;

import net.minecraft.client.player.FirstPersonHandsAndItems;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** What the player sees in their hands, and how far each is raised. */
@Mixin(FirstPersonHandsAndItems.class)
public interface HeldAccessor {
	@Accessor("mainHandItem") ItemStack jolly$mainHandItem();
	@Accessor("mainHandItem") void jolly$mainHandItem(ItemStack value);

	@Accessor("offHandItem") ItemStack jolly$offHandItem();
	@Accessor("offHandItem") void jolly$offHandItem(ItemStack value);

	@Accessor("mainHandHeight") float jolly$mainHandHeight();
	@Accessor("mainHandHeight") void jolly$mainHandHeight(float value);

	@Accessor("oMainHandHeight") float jolly$oMainHandHeight();
	@Accessor("oMainHandHeight") void jolly$oMainHandHeight(float value);

	@Accessor("offHandHeight") float jolly$offHandHeight();
	@Accessor("offHandHeight") void jolly$offHandHeight(float value);

	@Accessor("oOffHandHeight") float jolly$oOffHandHeight();
	@Accessor("oOffHandHeight") void jolly$oOffHandHeight(float value);
}
