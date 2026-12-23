package dev.jolly.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.jolly.JollyMod;
import dev.jolly.feature.AntiSnoop;
import dev.jolly.feature.JabbaCam;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Looking through a Jabba's goggles: the mobs around him are sent. A fast car stays with its driver where the land is still on its way to them. Anti-vanish: player visibility uses only the vanilla rules, whatever other mods did to broadcastToPlayer. */
@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity")
public class TrackedEntityMixin {
	@Shadow
	@Final
	private Entity entity;

	@ModifyExpressionValue(method = "updatePlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ChunkMap;isChunkTracked(Lnet/minecraft/server/level/ServerPlayer;II)Z"))
	private boolean jolly$ownCar(boolean sent, @Local(argsOnly = true) ServerPlayer viewer) {
		return sent || entity instanceof dev.jolly.entity.Car && viewer.getVehicle() == entity;
	}

	@ModifyExpressionValue(method = "updatePlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;position()Lnet/minecraft/world/phys/Vec3;"))
	private Vec3 jolly$jabbaCam(Vec3 own, @Local(argsOnly = true) ServerPlayer viewer) {
		var jabba = JabbaCam.of(viewer);
		return jabba == null ? own : jabba.position();
	}

	@WrapOperation(method = "updatePlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;broadcastToPlayer(Lnet/minecraft/server/level/ServerPlayer;)Z"))
	private boolean jolly$noVanish(Entity entity, ServerPlayer viewer, Operation<Boolean> original) {
		if (JollyMod.config.antiVanish && entity instanceof ServerPlayer target) return AntiSnoop.vanillaVisible(target, viewer);
		return original.call(entity, viewer);
	}
}
