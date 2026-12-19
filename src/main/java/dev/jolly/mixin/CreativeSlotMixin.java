package dev.jolly.mixin;

import dev.jolly.feature.BackElytra;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Creative players may fill the elytra slot too, which comes after the game's last one. */
@Mixin(ServerGamePacketListenerImpl.class)
public class CreativeSlotMixin {
	@ModifyConstant(method = "handleSetCreativeModeSlot", constant = @Constant(intValue = 45))
	private int jolly$lastSlot(int last) {
		return BackElytra.SLOT;
	}
}
