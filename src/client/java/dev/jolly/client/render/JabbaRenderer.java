package dev.jolly.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.jolly.JollyMod;
import dev.jolly.entity.Jabba;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Jabba: the rigged mesh from blender/rig_jabba.py, animated live. Model space: y up, he faces +Z, his right is -X. */
public class JabbaRenderer extends EntityRenderer<Jabba, JabbaRenderer.State> {
	private static final Identifier TEXTURE = JollyMod.id("textures/entity/jabba.png");
	/** Same bones, a quarter of the triangles for the far one. */
	private static final JollySkinnedMesh MESH = JollySkinnedMesh.load("jabba"), FAR_MESH = JollySkinnedMesh.load("jabba_far");
	private static final double FAR = 16;
	/** Bone order from blender/rig_jabba.py. */
	private static final int BODY = 0, CHEST = 1, HEAD = 2, R_ARM = 3, R_FOREARM = 4, L_ARM = 5, L_FOREARM = 6, TAIL = 7, TAIL_BONES = 5;
	/** Middle of his right and left hand in the mesh. */
	private static final Vector3f R_HAND = new Vector3f(-0.6F, 0.7F, 0.82F), L_HAND = new Vector3f(0.63F, 0.56F, 0.78F);
	/** Where the middle of the goggles goes. */
	private static final Vector3f EYES = new Vector3f(0.02F, 1.33F, 0.5F);
	private final ItemModelResolver items;

	/** The caps working Jabbas wear (blender/build_roadside.py): the gas station attendant's and the mechanic's. Set by the client. */
	private JollyEntityModel[] caps = new JollyEntityModel[0];
	public static final JollyModel[] CAP_MODELS = {JollyModel.load("cap_attendant"), JollyModel.load("cap_mechanic"),
		JollyModel.load("cap_santa_hat"), JollyModel.load("cap_top_hat"), JollyModel.load("cap_sunglasses")};
	private static final int GLASSES = 4;
	public static final net.minecraft.client.model.geom.ModelLayerLocation[] CAP_LAYERS = java.util.stream.Stream.of("attendant", "mechanic", "santa_hat", "top_hat", "sunglasses")
		.map(name -> new net.minecraft.client.model.geom.ModelLayerLocation(JollyMod.id("cap_" + name), "main")).toArray(net.minecraft.client.model.geom.ModelLayerLocation[]::new);
	/** The top of his head in the mesh: x, y, z and its width. */
	private static final float[] HEAD_TOP = MESH.top(HEAD);

	public static class State extends EntityRenderState {
		/** Which of the caps he wears, or -1. */
		int cap = -1;
		boolean glasses;
		float yaw, walk, speed, headYaw, headPitch, spit, death, scale;
		boolean hurt, sitting, driving;
		final ItemStackRenderState weapon = new ItemStackRenderState(), tool = new ItemStackRenderState(), goggles = new ItemStackRenderState();
	}

	public JabbaRenderer(EntityRendererProvider.Context ctx) {
		super(ctx);
		this.shadowRadius = 0.8F;
		this.items = ctx.getItemModelResolver();
		caps = new JollyEntityModel[CAP_MODELS.length];
		for (int i = 0; i < caps.length; i++) caps[i] = new JollyEntityModel(ctx.bakeLayer(CAP_LAYERS[i]), CAP_MODELS[i], false);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(Jabba j, State s, float partialTicks) {
		super.extractRenderState(j, s, partialTicks);
		s.yaw = j.getPreciseBodyRotation(partialTicks);
		s.walk = j.walkAnimation.position(partialTicks);
		s.speed = Math.min(1, j.walkAnimation.speed(partialTicks));
		s.headYaw = Mth.clamp(Mth.wrapDegrees(j.getYHeadRot() - s.yaw), -50, 50) * Mth.DEG_TO_RAD;
		s.headPitch = Mth.clamp(j.getXRot(partialTicks), -30, 25) * Mth.DEG_TO_RAD;
		s.spit = j.getSwingAnimation(partialTicks);
		s.death = j.deathTime > 0 ? Math.min(1, (j.deathTime + partialTicks) / 18) : 0;
		s.hurt = j.hurtTime > 0 || j.deathTime > 0;
		s.sitting = j.isInSittingPose();
		s.scale = j.isBaby() ? 0.45F : 1;
		s.driving = j.getVehicle() instanceof dev.jolly.entity.Car;
		if (j.getVehicle() instanceof dev.jolly.entity.Car car) { // the mechanic at the wheel: he squeezes in
			s.yaw = car.getYRot(partialTicks);
			s.scale = 0.6F;
			s.speed = 0;
		}
		int wears = j instanceof dev.jolly.entity.JabbaWorker w && w.role() != dev.jolly.entity.JabbaWorker.Role.RACER ? w.role() == dev.jolly.entity.JabbaWorker.Role.TUNER ? 4 : -1 : j.outfit();
		s.glasses = wears >= 0 && (wears & 4) > 0 && !j.hasGoggles();
		s.cap = j instanceof dev.jolly.entity.JabbaWorker w && wears < 0 ? w.role().ordinal() : (wears & 3) + 1 > 1 ? (wears & 3) + 1 : -1;
		items.updateForLiving(s.goggles, j.hasGoggles() ? j.getItemBySlot(EquipmentSlot.HEAD) : ItemStack.EMPTY, ItemDisplayContext.NONE, j);
		items.updateForLiving(s.weapon, j.getMainHandItem(), ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, j);
		items.updateForLiving(s.tool, j.getOffhandItem(), ItemDisplayContext.THIRD_PERSON_LEFT_HAND, j);
	}

	private static void hold(ItemStackRenderState item, PoseStack pose, SubmitNodeCollector collector, State s, Matrix4f arm, Vector3f hand) {
		if (item.isEmpty()) return;
		pose.pushPose();
		pose.mulPose(arm);
		pose.translate(hand.x, hand.y, hand.z);
		pose.rotate(Axis.YP.rotationDegrees(180)); // items are made for models that face the other way
		pose.rotate(Axis.XP.rotationDegrees(-25));
		pose.scale(1.2F, 1.2F, 1.2F);
		item.submit(pose, collector, s.lightCoords, OverlayTexture.NO_OVERLAY, s.outlineColor);
		pose.popPose();
	}

	@Override
	public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (!s.isInvisible) {
			pose.pushPose();
			pose.rotate(Axis.YP.rotationDegrees(-s.yaw));
			// he moves like a slug: bunches up, then shoots forward long and flat
			float stretch = Mth.sin(s.walk * 0.9F) * 0.16F * s.speed;
			float breath = Mth.sin(s.ageInTicks * 0.09F) * 0.012F * (1 - s.speed);
			float flat = 1 - s.death * 0.75F; // dead, he melts into a puddle
			float wide = (1 - stretch * 0.5F + breath) * (1 + s.death * 0.35F);
			pose.translate(0, 0, stretch * 0.6F * s.scale + (s.driving ? 0.3F : 0)); // up to the wheel
			pose.scale(s.scale * wide, s.scale * (1 - stretch * 0.6F + breath) * flat, s.scale * (1 + stretch) * (1 + s.death * 0.2F));
			int overlay = OverlayTexture.pack(OverlayTexture.u(0), OverlayTexture.v(s.hurt));
			Matrix4f[] bones = MESH.matrices(pose(s));
			(s.distanceToCameraSq > FAR * FAR ? FAR_MESH : MESH).submit(pose, collector, RenderTypes.entityCutout(TEXTURE), s.lightCoords, overlay, bones);
			if (bones.length > L_FOREARM) {
				hold(s.weapon, pose, collector, s, bones[R_FOREARM], R_HAND);
				hold(s.tool, pose, collector, s, bones[L_FOREARM], L_HAND);
				if (!s.goggles.isEmpty()) {
					pose.pushPose();
					pose.mulPose(bones[HEAD]);
					pose.translate(EYES.x, EYES.y, EYES.z);
					s.goggles.submit(pose, collector, s.lightCoords, OverlayTexture.NO_OVERLAY, s.outlineColor);
					pose.popPose();
				}
			}
			if (s.glasses && bones.length > HEAD) {
				pose.pushPose();
				pose.mulPose(bones[HEAD]);
				pose.translate(EYES.x, EYES.y, EYES.z);
				pose.rotate(Axis.YP.rotationDegrees(180));
				collector.submitModel(caps[GLASSES], JollyEntityModel.Anim.NONE, pose, CAP_MODELS[GLASSES].texture, s.lightCoords, overlay, s.outlineColor);
				pose.popPose();
			}
			if (s.cap >= 0 && s.cap < caps.length && bones.length > HEAD && s.death == 0) {
				// on top of his head, turning and nodding with it; the cap is built in pixels with its brim towards -z
				pose.pushPose();
				pose.mulPose(bones[HEAD]);
				pose.translate(HEAD_TOP[0], HEAD_TOP[1] - 0.14F, HEAD_TOP[2] + 0.04F); // sits down on the dome of his head
				pose.rotate(Axis.YP.rotationDegrees(180));
				pose.rotate(Axis.XP.rotationDegrees(-8)); // tipped back a little, the brim up
				float size = Mth.clamp(HEAD_TOP[3] * 1.05F, 0.9F, 1.3F);
				pose.scale(size, size, size);
				collector.submitModel(caps[s.cap], JollyEntityModel.Anim.NONE, pose, CAP_MODELS[s.cap].texture, s.lightCoords, overlay, s.outlineColor);
				pose.popPose();
			}
			pose.popPose();
		}
		super.submit(s, pose, collector, camera);
	}

	@Override
	protected float getShadowRadius(State s) {
		return shadowRadius * s.scale;
	}

	private static Quaternionf[] pose(State s) {
		Quaternionf[] q = new Quaternionf[MESH.bones()];
		for (int i = 0; i < q.length; i++) q[i] = new Quaternionf();
		if (q.length < TAIL + TAIL_BONES) return q; // the mesh did not load
		float phase = s.walk * 0.9F, go = s.speed, idle = 1 - go, age = s.ageInTicks;

		// crawling: he leans into it, rolls from side to side and pulls himself along with his arms
		q[BODY].rotateZ(Mth.sin(phase * 0.5F) * 0.06F * go);
		q[CHEST].rotateX((0.16F + Mth.sin(phase) * 0.12F) * go + Mth.sin(age * 0.09F) * 0.02F * idle).rotateY(Mth.sin(phase * 0.5F) * 0.1F * go);
		float pull = Mth.sin(phase * 0.5F) * 0.5F * go, sway = Mth.sin(age * 0.06F) * 0.06F * idle;
		q[R_ARM].rotateX(pull + sway);
		q[L_ARM].rotateX(-pull - sway);
		q[R_FOREARM].rotateX(-Math.abs(pull) * 0.5F).rotateY(sway * 2);
		q[L_FOREARM].rotateX(-Math.abs(pull) * 0.5F).rotateY(sway * 2);
		q[HEAD].rotateY(s.headYaw).rotateX(s.headPitch - (0.14F + Mth.sin(phase - 0.6F) * 0.1F) * go);

		// a wave runs down the tail while he crawls; at rest only the tip twitches; sitting, he curls it round himself
		for (int i = 0; i < TAIL_BONES; i++) {
			float far = (i + 1F) / TAIL_BONES;
			q[TAIL + i].rotateY(Mth.sin(phase * 0.5F - i * 0.9F) * (0.12F + far * 0.22F) * go
				+ Mth.sin(age * 0.05F - i * 0.5F) * 0.1F * far * idle + (s.sitting ? 0.42F : 0));
			q[TAIL + i].rotateX(Math.max(0, Mth.sin(phase - i * 1.2F)) * 0.1F * go + (i == TAIL_BONES - 1 ? Math.max(0, Mth.sin(age * 0.11F)) * 0.3F * idle : 0));
		}

		// spitting: rears back, then snaps forward
		if (s.spit > 0) {
			float k = s.spit < 0.4F ? -Mth.sin(s.spit / 0.4F * Mth.HALF_PI) : Mth.sin((s.spit - 0.4F) / 0.6F * Mth.PI) * 1.3F - Math.max(0, 1 - (s.spit - 0.4F) / 0.15F);
			q[CHEST].rotateX(k * 0.22F);
			q[HEAD].rotateX(k * 0.3F);
		}
		return q;
	}
}
