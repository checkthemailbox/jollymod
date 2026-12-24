package dev.jolly.client.phone;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.jolly.feature.Clip;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.entity.player.PlayerModelType;
import org.joml.Matrix3f;
import org.joml.Matrix3x2f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * How the phone moves in your own view, and your two arms: out of the pocket, back into it, and the right hand tapping what
 * you click. The movements are animations made in Blender (blender/build_anims.py, phone_*). They are in units in which the
 * phone is half a block high, seen from the middle of the raised phone: x right, y up, z towards your eyes.
 */
final class PhoneHands {
	private static final Clip OUT = Clip.of("phone_out"), IN = Clip.of("phone_in"), TAP = Clip.of("phone_tap");
	/** In milliseconds: putting it away, and from a click until the finger is there. */
	static final int AWAY = (int) (IN.seconds * 1000), TOUCH = (int) (TAP.mark("touch") * 1000);
	private static final float FOV = 55;

	/** Where the raised phone is, in gui pixels, and how many of them one block is. */
	private float width, height, middleX, middleY, unit;
	private float age, away;
	/** The last tap: when, at which point, and where the hand came from; held: the button is still down. */
	private long tappedAt;
	private final Vector3f point = new Vector3f(), from = new Vector3f(), hand = new Vector3f();
	private boolean held;

	/** age: seconds since it was taken out; away: seconds since it is being put away, or below 0. */
	void frame(float width, float height, float middleX, float middleY, float phoneHeight, float age, float away) {
		this.width = width;
		this.height = height;
		this.middleX = middleX;
		this.middleY = middleY;
		this.age = age;
		this.away = away;
		unit = phoneHeight * 2;
		Vector3f rest = track("right").at();
		hand.set(rest);
		float t = (System.currentTimeMillis() - tappedAt) / 1000F, touch = TAP.mark("touch");
		if (tappedAt == 0 || t > TAP.seconds || away >= 0) return;
		if (held) t = Math.min(t, touch);
		Clip.Key tap = TAP.at("hand", t);
		hand.set(t < touch ? from : rest).lerp(point, tap.amount()).add(tap.at());
	}

	private Clip.Key track(String name) {
		return away >= 0 ? IN.at(name, away) : OUT.at(name, age);
	}

	/** How far the screen is on, 0 to 1. */
	float power() {
		return track("phone").amount();
	}

	private Vector3f spot(double x, double y) {
		return new Vector3f((float) (x - middleX) / unit, (float) (middleY - y) / unit, 0);
	}

	/** You pressed a mouse button at a place on the phone (gui pixels). */
	void press(double x, double y) {
		from.set(hand);
		point.set(spot(x, y));
		tappedAt = System.currentTimeMillis();
		held = true;
	}

	void move(double x, double y) {
		if (held) point.set(spot(x, y));
	}

	void release() {
		if (held) tappedAt = Math.max(tappedAt, System.currentTimeMillis() - TOUCH);
		held = false;
	}

	/** How far the eyes are from the raised phone. */
	private float distance() {
		return height / unit / 2 / (float) Math.tan(Math.toRadians(FOV / 2));
	}

	private Vector3f eyes(Vector3f place) {
		return new Vector3f(place).add((middleX - width / 2) / unit, (height / 2 - middleY) / unit, -distance());
	}

	/** Moves everything drawn at the raised phone's place to where the phone is now. */
	Matrix3x2f place() {
		Clip.Key k = track("phone");
		Vector3f at = eyes(k.at());
		float near = distance() / -at.z;
		Matrix3f r = new Matrix3f().rotation(k.turn());
		return new Matrix3x2f().translation(width / 2 + at.x * near * unit, height / 2 - at.y * near * unit)
			.mul(new Matrix3x2f(r.m00 * near, -r.m01 * near, -r.m10 * near, r.m11 * near, 0, 0)).translate(-middleX, -middleY);
	}

	/** The arms behind the phone (the left one) or in front of it. */
	void draw(GuiGraphicsExtractor g, boolean front) {
		Minecraft mc = Minecraft.getInstance();
		var p = mc.player;
		if (p == null || dev.jolly.client.VrPlayers.on() || mc.getCameraEntity() != p || !mc.options.getCameraType().isFirstPerson() || p.isInvisible() || p.isSpectator()) return;
		int light = mc.getEntityRenderDispatcher().getPackedLightCoords(p, 1);
		light = LightCoordsUtil.pack(Math.max(LightCoordsUtil.block(light), 9), LightCoordsUtil.sky(light)); // the screen shines on them
		boolean points = front && away < 0 && System.currentTimeMillis() - tappedAt < TAP.seconds * 1000;
		g.guiRenderState.addPicturesInPictureState(new State(front, eyes(front ? hand : track("left").at()), points, light, Mth.ceil(width), Mth.ceil(height)));
	}

	/** One arm, seen from the eyes: where its hand is, and whether a finger points. */
	private record State(boolean right, Vector3f hand, boolean points, int light, int x1, int y1) implements PictureInPictureRenderState {
		@Override
		public int x0() {
			return 0;
		}

		@Override
		public int y0() {
			return 0;
		}

		@Override
		public float scale() {
			return 1;
		}

		@Override
		public @Nullable ScreenRectangle scissorArea() {
			return null;
		}

		@Override
		public ScreenRectangle bounds() {
			return new ScreenRectangle(0, 0, x1, y1);
		}
	}

	static final class Renderer extends PictureInPictureRenderer<State> {
		/** Thinner than on the player's model, or they would hide the phone. */
		private static final float THICK = 0.36F;
		private static final Map<Boolean, ModelPart> BODIES = new HashMap<>();
		private static @Nullable ModelPart finger;
		private final Projection view = new Projection();
		private final ProjectionMatrixBuffer buffer = new ProjectionMatrixBuffer("phone hands");

		@Override
		public Class<State> getRenderStateClass() {
			return State.class;
		}

		@Override
		protected void renderToTexture(State s, PoseStack unused, SubmitNodeCollector collector) {
			Minecraft mc = Minecraft.getInstance();
			if (mc.player == null) return;
			mc.gameRenderer.lighting().setupFor(Lighting.Entry.LEVEL);
			view.setupPerspective(0.01F, 10, FOV, s.x1, s.y1);
			RenderSystem.setProjectionMatrix(buffer.getBuffer(view), ProjectionType.PERSPECTIVE);
			RenderSystem.getModelViewStack().identity();
			var skin = mc.player.getSkin();
			boolean slim = skin.model() == PlayerModelType.SLIM;
			int side = s.right ? 1 : -1;
			var type = RenderTypes.entityTranslucent(skin.body().texturePath());
			ModelPart arm = BODIES.computeIfAbsent(slim, k -> dev.jolly.client.render.VrPose.whole(mc.getEntityModels().bakeLayer(k ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER))).getChild(s.right ? "right_arm" : "left_arm");
			arm.getChild(s.right ? "right_sleeve" : "left_sleeve").visible = mc.player.isModelPartShown(s.right ? PlayerModelPart.RIGHT_SLEEVE : PlayerModelPart.LEFT_SLEEVE);
			arm.setPos(0, 0, 0);
			arm.setRotation(0, 0, 0);
			// from the shoulder, below the view, to the hand
			Vector3f way = new Vector3f(s.hand).sub(side * 0.3F, -0.62F, 0.02F).normalize();
			PoseStack pose = new PoseStack();
			pose.translate(s.hand.x, s.hand.y, s.hand.z);
			pose.mulPose(new org.joml.Matrix4f().rotation(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), way)));
			if (s.points) {
				if (finger == null) finger = finger();
				pose.pushPose();
				pose.scale(THICK, THICK, THICK);
				pose.translate(0, -3 / 16F, 0);
				collector.submitModelPart(finger, pose, type, s.light, OverlayTexture.NO_OVERLAY, null);
				pose.popPose();
				pose.translate(side * 0.6F * THICK / 16, -2.6F * THICK / 16, 0);
			}
			pose.scale(THICK, 1, THICK);
			pose.translate(side * (slim ? 0.5F : 1) / 16, -10 / 16F, 0);
			collector.submitModelPart(arm, pose, type, s.light, OverlayTexture.NO_OVERLAY, null);
		}

		/** A finger with the skin of the back of the hand. */
		private static ModelPart finger() {
			MeshDefinition mesh = new MeshDefinition();
			mesh.getRoot().addOrReplaceChild("finger", CubeListBuilder.create().texOffs(44, 28).addBox(-0.5F, 0, -0.5F, 1, 3, 1), PartPose.ZERO);
			return LayerDefinition.create(mesh, 64, 64).bakeRoot();
		}

		@Override
		protected String getTextureLabel() {
			return "phone hands";
		}

		@Override
		public void close() {
			super.close();
			buffer.close();
		}
	}
}
