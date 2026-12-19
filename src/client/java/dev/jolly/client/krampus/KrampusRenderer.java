package dev.jolly.client.krampus;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.jolly.JollyMod;
import dev.jolly.client.render.JollySkinnedMesh;
import dev.jolly.entity.Krampus;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Krampus: the rigged Blender mesh, animated live (see {@link KrampusPose}), with glowing red eyes that show in the dark. */
public class KrampusRenderer extends EntityRenderer<Krampus, KrampusRenderer.State> {
	private static final Identifier TEXTURE = JollyMod.id("textures/entity/krampus.png");
	private static final Identifier EYES = JollyMod.id("textures/entity/krampus_eyes.png");
	private static final JollySkinnedMesh MESH = JollySkinnedMesh.load("krampus");
	private final KrampusPose poser = new KrampusPose();
	/** Eye centres in the mesh (blocks; he faces +Z), found by ray casting the model in Blender, and the glow size. */
	public static final Vector3f EYE_L = new Vector3f(0.327F, 2.168F, 0.578F), EYE_R = new Vector3f(0.21F, 2.16F, 0.61F);
	private static final float EYE = 0.045F;

	public static class State extends EntityRenderState {
		float yaw, walk, speed, stateAge, headYaw, headPitch;
		int state;
	}

	public KrampusRenderer(EntityRendererProvider.Context ctx) {
		super(ctx);
		this.shadowRadius = 0.6F;
	}

	private static void quad(com.mojang.blaze3d.vertex.VertexConsumer buf, PoseStack.Pose p, float x0, float y0, float z0, float x1, float y1, float z1) {
		buf.addVertex(p, x0, y0, z0).setColor(-1).setUv(0, 0).setOverlay(0).setLight(0xF000F0).setNormal(p, 0, 0, 1);
		buf.addVertex(p, x0, y1, z0).setColor(-1).setUv(0, 1).setOverlay(0).setLight(0xF000F0).setNormal(p, 0, 0, 1);
		buf.addVertex(p, x1, y1, z1).setColor(-1).setUv(1, 1).setOverlay(0).setLight(0xF000F0).setNormal(p, 0, 0, 1);
		buf.addVertex(p, x1, y0, z1).setColor(-1).setUv(1, 0).setOverlay(0).setLight(0xF000F0).setNormal(p, 0, 0, 1);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(Krampus k, State s, float partialTicks) {
		super.extractRenderState(k, s, partialTicks);
		s.state = k.state();
		// during the grab the server pins which way he faces; the client's own body turn would follow his
		// step towards you and can end up facing away
		s.yaw = s.state == Krampus.GRABBING ? k.getYRot(partialTicks) : k.getPreciseBodyRotation(partialTicks);
		s.walk = k.walkAnimation.position(partialTicks);
		s.speed = k.walkAnimation.speed(partialTicks);
		s.stateAge = k.stateAge(partialTicks);
		s.headYaw = Mth.wrapDegrees(k.getYHeadRot() - s.yaw) * Mth.DEG_TO_RAD;
		s.headPitch = k.getXRot(partialTicks) * Mth.DEG_TO_RAD;
	}

	@Override
	public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		pose.pushPose();
		pose.rotate(Axis.YP.rotationDegrees(-s.yaw));
		Quaternionf[] rotation = poser.pose(s.state, s.walk, s.speed, s.stateAge, s.ageInTicks, s.headYaw, s.headPitch);
		pose.translate(0, poser.lift, 0);
		Matrix4f[] bones = MESH.matrices(rotation);
		MESH.submit(pose, collector, RenderTypes.entityCutout(TEXTURE), s.lightCoords, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, bones);
		pose.mulPose(bones.length > KrampusPose.HEAD ? bones[KrampusPose.HEAD] : new Matrix4f()); // the eyes move with his head
		collector.submitCustomGeometry(pose, RenderTypes.eyes(EYES), (p, buf) -> {
			for (Vector3f e : new Vector3f[] {EYE_L, EYE_R}) {
				float x = e.x, y = e.y, z = e.z + 0.02F;
				// a glow facing forward and one facing sideways, so the eyes show from the front and the side
				quad(buf, p, x - EYE, y + EYE, z, x + EYE, y - EYE, z);
				quad(buf, p, x, y + EYE, z - EYE, x, y - EYE, z + EYE);
			}
		});
		pose.popPose();
		super.submit(s, pose, collector, camera);
	}
}
