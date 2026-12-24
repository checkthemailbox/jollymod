package dev.jolly.client.mixin;

import dev.jolly.client.render.JollyAvatarData;
import dev.jolly.feature.Pockets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Copies pockets and phone state into the player's render state so the render layer can draw them. */
@Mixin(AvatarRenderer.class)
public class AvatarRendererMixin {
	/** Your own hand is drawn with the same model as everybody else, somebody in VR among them. */
	@Inject(method = "renderHand", at = @At("HEAD"))
	private void jolly$hand(CallbackInfo ci) {
		dev.jolly.client.render.VrPose.whole(((AvatarRenderer<?>) (Object) this).getModel().root());
	}

	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("TAIL"))
	private void jolly$extract(Avatar entity, AvatarRenderState state, float partialTicks, CallbackInfo ci) {
		state.y += dev.jolly.client.world.Stride.lag(entity, partialTicks);
		JollyAvatarData data = state.getData(JollyAvatarData.KEY);
		if (data == null) {
			data = new JollyAvatarData();
			state.setData(JollyAvatarData.KEY, data);
		}
		data.left.clear();
		data.right.clear();
		data.phoneOut = false;
		data.phone = -1;
		data.elytra = net.minecraft.world.item.ItemStack.EMPTY;
		data.leftHand = data.rightHand = null;
		data.gun = null;
		data.vr = null;
		if (!(entity instanceof Player player)) return;
		data.elytra = dev.jolly.feature.BackElytra.get(player).copy();
		Pockets.Contents pockets = Pockets.get(player);
		ItemModelResolver resolver = Minecraft.getInstance().getItemModelResolver();
		resolver.updateForLiving(data.left, pockets.left(), ItemDisplayContext.GROUND, player);
		resolver.updateForLiving(data.right, pockets.right(), ItemDisplayContext.GROUND, player);
		data.phone(player, player.tickCount + partialTicks);
		data.time = player.tickCount + partialTicks;
		if (data.phone >= 0) {
			state.rightHandItemState.clear(); // the phone replaces whatever is in the main hand
		}
		// shortcut: left-handed players hold it like an ordinary item, a mirrored pose when somebody asks
		if (data.phone < 0 && player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT) data.gun = dev.jolly.client.CityClient.pose(player, partialTicks);
		data.kick = dev.jolly.client.CannonKick.at(player, "gun", partialTicks);
		if (data.phone < 0 && player.getMainHandItem().getItem() instanceof dev.jolly.item.SnowballCannon) { // held with both arms
			if (player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT) state.rightArmPose = net.minecraft.client.model.HumanoidModel.ArmPose.CROSSBOW_HOLD;
			else state.leftArmPose = net.minecraft.client.model.HumanoidModel.ArmPose.CROSSBOW_HOLD;
		}
		if (state.getData(dev.jolly.client.render.Figure.KEY) != null) { // an animation moves them, with empty hands
			data.gun = null;
			data.phoneOut = false;
			data.phone = -1;
			return;
		}
		if (dev.jolly.client.render.DriverArms.driving(player) && player.getVehicle() instanceof dev.jolly.entity.Car car) {
			float steer = net.minecraft.util.Mth.lerp(partialTicks, car.steerO, car.steer);
			data.leftHand = dev.jolly.client.render.DriverArms.hand(car.kind(), steer, -1);
			state.leftHandItemState.clear();
			if (data.gun != null && dev.jolly.client.CityClient.raised(player)) return; // or for firing out of the window
			data.gun = null;
			if (!data.phoneOut) { // one hand on the wheel is enough for a phone call
				data.rightHand = dev.jolly.client.render.DriverArms.hand(car.kind(), steer, 1);
				state.rightHandItemState.clear();
			}
		}
		var vr = dev.jolly.client.VrPlayers.at(player, partialTicks);
		if (vr == null || !vr.extract(state, player.getScale(), player.isCrouching(), data.leftHand == null)) return;
		data.vr = vr;
		boolean left = player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT;
		if (left != vr.leftHanded() && data.leftHand == null && !data.phoneOut) { // their main hand is the other one than in the game's options
			resolver.updateForLiving(state.rightHandItemState, left ? player.getMainHandItem() : player.getOffhandItem(), ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, player);
			resolver.updateForLiving(state.leftHandItemState, left ? player.getOffhandItem() : player.getMainHandItem(), ItemDisplayContext.THIRD_PERSON_LEFT_HAND, player);
		}
	}
}
