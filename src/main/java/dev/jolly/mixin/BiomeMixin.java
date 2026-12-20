package dev.jolly.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Where it would rain it snows. The land stays as warm as it is, so water does not freeze and new land is not made white. */
@Mixin(Biome.class)
public class BiomeMixin {
	@ModifyReturnValue(method = "getPrecipitationAt", at = @At("RETURN"))
	private Biome.Precipitation jolly$snowForRain(Biome.Precipitation falls) {
		return falls == Biome.Precipitation.RAIN ? Biome.Precipitation.SNOW : falls;
	}

	@ModifyReturnValue(method = "shouldSnow", at = @At("RETURN"))
	private boolean jolly$greenNewLand(boolean snow, @Local(argsOnly = true) LevelReader level, @Local(argsOnly = true) BlockPos pos) {
		return snow && !(level instanceof WorldGenRegion && ((Biome) (Object) this).warmEnoughToRain(pos, level.getSeaLevel()));
	}
}
