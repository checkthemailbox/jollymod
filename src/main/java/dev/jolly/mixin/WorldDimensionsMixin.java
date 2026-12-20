package dev.jolly.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.serialization.Lifecycle;
import dev.jolly.JollyMod;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.WorldDimensions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Without this the game offers a backup because of "experimental settings" each time a world is opened. */
@Mixin(WorldDimensions.class)
public class WorldDimensionsMixin {
	@ModifyReturnValue(method = "checkStability", at = @At("RETURN"))
	private static Lifecycle jolly$ours(Lifecycle stability, @Local(argsOnly = true) ResourceKey<LevelStem> key) {
		return key.identifier().getNamespace().equals(JollyMod.MOD_ID) ? Lifecycle.stable() : stability;
	}
}
