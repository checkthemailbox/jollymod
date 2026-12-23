package dev.jolly.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.jolly.JollyMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Lava fills the caves of the Alpha world up to the height it always had; the game's own height for it is below that world. */
@Mixin(NoiseBasedChunkGenerator.class)
abstract class NoiseBasedChunkGeneratorMixin {
	@ModifyReturnValue(method = "createFluidPicker", at = @At("RETURN"))
	private static Aquifer.FluidPicker jolly$lava(Aquifer.FluidPicker fluids, @Local(argsOnly = true) NoiseGeneratorSettings settings) {
		if (!settings.materialRule().is(ResourceKey.create(Registries.MATERIAL_RULE, JollyMod.id("alpha")))) return fluids;
		Aquifer.FluidStatus lava = new Aquifer.FluidStatus(11, Blocks.LAVA.defaultBlockState());
		return (x, y, z) -> y < 11 ? lava : fluids.computeFluid(x, y, z);
	}
}
