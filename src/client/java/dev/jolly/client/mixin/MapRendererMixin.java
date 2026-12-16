package dev.jolly.client.mixin;

import dev.jolly.client.MapArtClient;
import net.minecraft.client.renderer.MapRenderer;
import net.minecraft.client.renderer.state.MapRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** /png2map pictures: draw the full-color 512x512 picture instead of the 128x128 palette map. */
@Mixin(MapRenderer.class)
public class MapRendererMixin {
	@Inject(method = "extractRenderState", at = @At("TAIL"))
	private void jolly$hdMap(MapId mapId, MapItemSavedData data, MapRenderState state, CallbackInfo ci) {
		if (!data.locked) return; // only locked maps can be /png2map pictures
		Identifier hd = MapArtClient.hdTexture(mapId.id());
		if (hd != null) state.texture = hd;
	}
}
