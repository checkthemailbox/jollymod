package dev.jolly.mixin;

import dev.jolly.feature.Parry;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileDeflection;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Parried arrows and the like fly on, faster, to where the player looks, and are theirs from then on. */
@Mixin(Projectile.class)
abstract class ProjectileMixin {
	@Shadow private boolean leftOwner;

	@Inject(method = "hitTargetOrDeflectSelf", at = @At("HEAD"), cancellable = true)
	private void jolly$parry(HitResult hit, CallbackInfoReturnable<ProjectileDeflection> cir) {
		Projectile self = (Projectile) (Object) this;
		if (!(hit instanceof EntityHitResult e) || !(e.getEntity() instanceof ServerPlayer p) || !Parry.catches(p, self)) return;
		if (self instanceof dev.jolly.entity.ThrownShield shield) { // that one goes home instead
			shield.goBack();
			Parry.done(p);
			cir.setReturnValue(ProjectileDeflection.AIM_DEFLECT);
			return;
		}
		self.setPos(p.getEyePosition().add(p.getLookAngle().scale(0.5)));
		self.deflect(ProjectileDeflection.AIM_DEFLECT, p, EntityReference.of(p), true, Math.max(2, self.getDeltaMovement().length() * 1.5));
		leftOwner = false; // it starts inside of them
		Parry.done(p);
		cir.setReturnValue(ProjectileDeflection.AIM_DEFLECT);
	}
}
