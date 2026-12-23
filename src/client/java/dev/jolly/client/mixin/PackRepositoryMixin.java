package dev.jolly.client.mixin;

import com.google.common.collect.ImmutableMap;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.jolly.client.alpha.AlphaPack;
import net.minecraft.client.resources.ClientPackSource;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.RepositorySource;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Map;
import java.util.Set;

/** Puts the textures of the Alpha world among the game's resource packs. */
@Mixin(PackRepository.class)
abstract class PackRepositoryMixin {
	@Shadow @Final private Set<RepositorySource> sources;

	@ModifyReturnValue(method = "discoverAvailable", at = @At("RETURN"))
	private Map<String, Pack> jolly$alpha(Map<String, Pack> packs) {
		if (sources.stream().noneMatch(s -> s instanceof ClientPackSource)) return packs; // a world's data packs
		Pack ours = AlphaPack.pack();
		return ImmutableMap.<String, Pack>builder().putAll(packs).put(ours.getId(), ours).build();
	}
}
