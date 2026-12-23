package dev.jolly.mixin;

import dev.jolly.feature.BackElytra;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.gameevent.GameEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lets the elytra in the extra slot glide, and wears it out. */
@Mixin(LivingEntity.class)
public class LivingEntityGlideMixin {
	@Inject(method = "canGlide", at = @At("HEAD"), cancellable = true)
	private void jolly$canGlide(CallbackInfoReturnable<Boolean> cir) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (dev.jolly.feature.Alpha.in(self.level())) cir.setReturnValue(false);
		else if (BackElytra.canGlide(self) && !self.onGround() && !self.isPassenger() && !self.hasEffect(MobEffects.LEVITATION)) cir.setReturnValue(true);
	}

	/** The game picks one of the worn gliders here, and fails when there is none among the normal slots. */
	@Inject(method = "updateFallFlying", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/EquipmentSlot;VALUES:Ljava/util/List;"), cancellable = true)
	private void jolly$wear(CallbackInfo ci) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (!BackElytra.canGlide(self) || LivingEntity.canGlideUsing(self.getItemBySlot(EquipmentSlot.CHEST), EquipmentSlot.CHEST)) return;
		BackElytra.wear((Player) self);
		self.gameEvent(GameEvent.ELYTRA_GLIDE);
		ci.cancel();
	}
}
