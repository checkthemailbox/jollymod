package dev.jolly.client.mixin;

import dev.jolly.client.world.Stride;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Glides the view up after a step, and leans it with the car you sit in. */
@Mixin(Camera.class)
abstract class CameraMixin {
	@Shadow private Entity entity;
	@Shadow private net.minecraft.world.phys.Vec3 position;
	@Shadow @org.spongepowered.asm.mixin.Final private org.joml.Quaternionf rotation;
	@Shadow @org.spongepowered.asm.mixin.Final private org.joml.Vector3f forwards;
	@Shadow @org.spongepowered.asm.mixin.Final private org.joml.Vector3f up;
	@Shadow @org.spongepowered.asm.mixin.Final private org.joml.Vector3f left;
	@Shadow private int matrixPropertiesDirty;
	@Shadow protected abstract void setPosition(double x, double y, double z);
	@Shadow protected abstract void setRotation(float yRot, float xRot);
	@Shadow private float xRot;
	@Shadow private float yRot;

	/** The player's own view, not that of a phone or of Jabba's goggles. */
	@org.spongepowered.asm.mixin.Unique
	private boolean jolly$city() {
		var mc = net.minecraft.client.Minecraft.getInstance();
		return dev.jolly.client.CityCamera.on() && (Object) this == mc.gameRenderer.mainCamera() && entity == mc.player;
	}

	@com.llamalad7.mixinextras.injector.ModifyExpressionValue(method = "alignWithEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;getMaxZoom(F)F"))
	private float jolly$back(float free) {
		return jolly$city() ? dev.jolly.client.CityCamera.back(free) : free;
	}

	/** In Calora the view is over the shoulder: closer on foot and closer still when aiming. Behind a car it is farther away, everywhere. */
	@com.llamalad7.mixinextras.injector.ModifyExpressionValue(method = "alignWithEntity", at = @At(value = "INVOKE", target = "Ljava/lang/Math;max(FF)F"))
	private float jolly$distance(float distance, @com.llamalad7.mixinextras.sugar.Local(argsOnly = true) float partialTicks) {
		float back = dev.jolly.client.Scenes.back(partialTicks);
		if (back > 0) return net.minecraft.util.Mth.lerp(back, dev.jolly.client.CityClient.inside() ? 3.4F : 4, 7) * dev.jolly.client.Scenes.near(partialTicks);
		if (!dev.jolly.client.CityClient.inside() && !(jolly$city() && entity.getVehicle() instanceof dev.jolly.entity.Car)) return distance * dev.jolly.client.Scenes.near(partialTicks);
		return entity.getVehicle() instanceof dev.jolly.entity.Car ? 7 : net.minecraft.util.Mth.lerp(dev.jolly.client.CityClient.aim(partialTicks), 3.4F, 2.5F);
	}

	@Inject(method = "alignWithEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;move(FFF)V", ordinal = 0))
	private void jolly$shoulder(float partialTicks, CallbackInfo ci) {
		var type = net.minecraft.client.Minecraft.getInstance().options.getCameraType();
		if (!dev.jolly.client.CityClient.inside() && !jolly$city() || type.isMirrored()) return;
		boolean car = entity.getVehicle() instanceof dev.jolly.entity.Car;
		float across = jolly$city() ? dev.jolly.client.CityCamera.across() : car ? 0 : 0.7F, over = car ? 1.1F : 0.15F;
		var offset = new org.joml.Vector3f(left).mul(-across).add(0, over, 0);
		var hit = entity.level().clip(new net.minecraft.world.level.ClipContext(position, position.add(offset.x * 1.3, offset.y * 1.3, offset.z * 1.3),
			net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE, entity));
		double room = hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? 1 : Math.min(1, hit.getLocation().distanceTo(position) / (offset.length() * 1.3) * 0.75);
		setPosition(position.x + offset.x * room, position.y + offset.y * room, position.z + offset.z * room);
	}

	/** Down from the sky to its place behind somebody who just came to Calora. */
	@Inject(method = "alignWithEntity", at = @At("TAIL"))
	private void jolly$swoop(CallbackInfo ci) {
		float up = jolly$city() ? dev.jolly.client.CityArrival.up() : 0;
		if (up == 0) return;
		var o = net.minecraft.client.Minecraft.getInstance().options;
		float yaw = yRot + 80 * up, turn = yaw * net.minecraft.util.Mth.DEG_TO_RAD;
		double high = Math.min(90, o.getEffectiveRenderDistance() * 9) * up, behind = 24 * up * up;
		setRotation(yaw, net.minecraft.util.Mth.lerp(1 - (1 - up) * (1 - up) * (1 - up), xRot, 80));
		setPosition(position.x + net.minecraft.util.Mth.sin(turn) * behind, position.y + high, position.z - net.minecraft.util.Mth.cos(turn) * behind);
	}

	/** Of whoever sleeps while somebody comes to the Christmas tree. */
	@Inject(method = "alignWithEntity", at = @At("TAIL"))
	private void jolly$visit(float partialTicks, CallbackInfo ci) {
		var mc = net.minecraft.client.Minecraft.getInstance();
		if ((Object) this != mc.gameRenderer.mainCamera() || entity != mc.player) return;
		var view = dev.jolly.client.Visit.view(partialTicks);
		if (view == null) return;
		setPosition(view.eye().x, view.eye().y, view.eye().z);
		setRotation(view.yaw(), view.pitch());
		var turn = new org.joml.Quaternionf().rotationAxis(view.roll() * net.minecraft.util.Mth.DEG_TO_RAD, forwards.x(), forwards.y(), forwards.z());
		rotation.premul(turn);
		turn.transform(up);
		turn.transform(left);
		matrixPropertiesDirty |= 3;
	}

	@com.llamalad7.mixinextras.injector.ModifyReturnValue(method = "calculateFov", at = @At("RETURN"))
	private float jolly$aim(float fov, float partialTicks) {
		return dev.jolly.client.Visit.fov(fov * dev.jolly.client.CityClient.zoom(partialTicks) * dev.jolly.client.CityCamera.wide());
	}

	@Inject(method = "alignWithEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Camera;setPosition(DDD)V", shift = At.Shift.AFTER))
	private void jolly$glide(float partialTicks, CallbackInfo ci) {
		double lag = Stride.lag(entity, partialTicks);
		if (lag != 0) setPosition(position.x, position.y + lag, position.z);
		var eyes = entity == net.minecraft.client.Minecraft.getInstance().player ? dev.jolly.client.Scenes.eyes(position, partialTicks) : null;
		if (eyes != null) setPosition(eyes.x, eyes.y, eyes.z);
		if (entity == net.minecraft.client.Minecraft.getInstance().player) dev.jolly.client.CityClient.recoil(partialTicks);
		var kick = entity == net.minecraft.client.Minecraft.getInstance().player ? dev.jolly.client.CannonKick.at((net.minecraft.world.entity.player.Player) entity, "view", partialTicks) : null;
		if (kick != null) {
			var turn = kick.turn().getEulerAnglesXYZ(new org.joml.Vector3f());
			setRotation(yRot - turn.y * net.minecraft.util.Mth.RAD_TO_DEG, xRot - turn.x * net.minecraft.util.Mth.RAD_TO_DEG);
		}
		if (jolly$city()) {
			var at = dev.jolly.client.CityCamera.pivot(position, entity, partialTicks);
			setRotation(dev.jolly.client.CityCamera.yaw(), dev.jolly.client.CityCamera.pitch());
			setPosition(at.x, at.y, at.z);
			return;
		}
		var tilt = net.minecraft.client.Minecraft.getInstance().options.getCameraType().isFirstPerson() ? dev.jolly.client.render.CarTilt.of(entity, partialTicks) : null;
		if (tilt == null) return;
		var turn = tilt.turn();
		rotation.premul(turn);
		turn.transform(forwards);
		turn.transform(up);
		turn.transform(left);
		matrixPropertiesDirty |= 3;
	}
}
