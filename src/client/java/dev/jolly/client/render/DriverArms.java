package dev.jolly.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.jolly.client.phone.PhoneScreen;
import dev.jolly.entity.Car;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.Map;

/** A driver's arms reach for the steering wheel and turn it, on every player's model and in your own view. */
public final class DriverArms {
	private DriverArms() {}

	/** The size a player's model is drawn at, and how far down its arm (in pixels) the hand closes. */
	static final float SCALE = 0.9375F, PALM = 9;
	/** Your own arms are drawn thinner in your own view, or they would hide the dashboard. */
	private static final float VIEW = 0.6F;
	/** Arms of its own (slim ones and not), as every other player's model is posed while yours are still to be drawn. */
	private static final Map<Boolean, ModelPart> OWN = new HashMap<>();

	/** Driving, with both hands free (eating or drawing a bow takes them off the wheel). */
	public static boolean driving(Player player) {
		return player.getVehicle() instanceof Car car && car.getControllingPassenger() == player && !player.isUsingItem() && !player.isSpectator();
	}

	/** Your own hands are on the wheel in your own view. */
	public static boolean firstPerson(LocalPlayer player) {
		Minecraft mc = Minecraft.getInstance();
		return driving(player) && dev.jolly.client.VrPlayers.sent == null && player == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson() && !(mc.gui.screen() instanceof PhoneScreen) && !player.isInvisible();
	}

	/** Where a hand goes on the wheel (side: -1 left, 1 right), in the pixels of the driver's own model (y down, x to the left). */
	public static Vector3f hand(Car.Kind kind, float steer, int side) {
		Vec3 seat = kind.seat(0);
		Vector3f g = CarMesh.of(kind, false).grip(side, steer);
		// a rider's feet are 0.6 blocks below the seat
		return new Vector3f(-(g.x + (float) seat.x), 1.501F * SCALE - (g.y - (float) seat.y + 0.6F), g.z + (float) seat.z).mul(16 / SCALE);
	}

	/** Points an arm at its place on the wheel, and moves it so that the palm is right there. */
	public static void reach(ModelPart arm, Vector3f hand, int side, boolean slim) {
		reach(arm, hand, side, slim, new Vector3f(side * -5, 2, 0));
	}

	/** shoulder: where the arm starts. */
	static void reach(ModelPart arm, Vector3f hand, int side, boolean slim, Vector3f shoulder) {
		float middle = side * (slim ? -0.5F : -1) * arm.xScale; // the arm's middle is that far from its joint
		Vector3f to = new Vector3f(hand).sub(shoulder).sub(middle, 0, 0).normalize();
		arm.xRot = -(float) Math.acos(Mth.clamp(to.y, -1, 1));
		arm.yRot = (float) Mth.atan2(-to.x, -to.z);
		arm.zRot = 0;
		Vector3f palm = new Matrix4f().rotateY(arm.yRot).rotateX(arm.xRot).transformPosition(new Vector3f(middle, PALM, 0));
		arm.x = hand.x - palm.x;
		arm.y = hand.y - palm.y;
		arm.z = hand.z - palm.z;
	}

	/** Your own arms, at the pose of the car (its front towards +Z). */
	static void submit(LocalPlayer player, Car.Kind kind, float steer, PoseStack pose, SubmitNodeCollector collector, int light) {
		Vec3 seat = kind.seat(0);
		pose.pushPose();
		pose.rotate(Axis.YP.rotationDegrees(180));
		pose.translate(-seat.x, seat.y - 0.6, -seat.z);
		pose.scale(-SCALE, -SCALE, SCALE);
		pose.translate(0, -1.501F, 0);
		submit(player, hand(kind, steer, -1), hand(kind, steer, 1), pose, collector, light);
		pose.popPose();
	}

	/** Your own arms with the hands at these places, at the pose of your own model. */
	static void submit(LocalPlayer player, Vector3f left, Vector3f right, PoseStack pose, SubmitNodeCollector collector, int light) {
		var skin = player.getSkin();
		boolean slim = skin.model() == PlayerModelType.SLIM;
		ModelPart body = OWN.computeIfAbsent(slim, s -> VrPose.whole(Minecraft.getInstance().getEntityModels().bakeLayer(s ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER)));
		for (int side = -1; side <= 1; side += 2) {
			ModelPart arm = body.getChild(side > 0 ? "right_arm" : "left_arm");
			arm.getChild(side > 0 ? "right_sleeve" : "left_sleeve").visible = player.isModelPartShown(side > 0 ? PlayerModelPart.RIGHT_SLEEVE : PlayerModelPart.LEFT_SLEEVE);
			arm.xScale = arm.zScale = VIEW; // before reach: the palm stays on the wheel
			reach(arm, side > 0 ? right : left, side, slim);
			collector.submitModelPart(arm, pose, RenderTypes.entityTranslucent(skin.body().texturePath()), light, OverlayTexture.NO_OVERLAY, null);
		}
	}
}
