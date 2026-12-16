package dev.jolly.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.jolly.JollyMod;
import dev.jolly.feature.AntiSnoop;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Anti-vanish: player visibility uses only the vanilla rules, whatever other mods did to broadcastToPlayer. */
@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
public class TrackedEntityMixin {
	@WrapOperation(method = "updatePlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;broadcastToPlayer(Lnet/minecraft/server/level/ServerPlayer;)Z"))
	private boolean jolly$noVanish(Entity entity, ServerPlayer viewer, Operation<Boolean> original) {
		if (JollyMod.config.antiVanish && entity instanceof ServerPlayer target) return AntiSnoop.vanillaVisible(target, viewer);
		return original.call(entity, viewer);
	}
}
