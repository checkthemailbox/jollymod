package dev.jolly.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.jolly.JollyMod;
import dev.jolly.entity.Nuke;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

import java.io.DataInputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Draws the falling bomb from a triangle mesh made in Blender (assets/jollymod/meshes/nuke.bin, see
 * blender/export_mesh.py) with its texture, scaled up so it looks huge in the sky. Hidden once it has landed.
 */
public class NukeRenderer extends EntityRenderer<Nuke, NukeRenderer.State> {
	private static final Identifier TEXTURE = JollyMod.id("textures/entity/nuke.png");
	/** The mesh is a life-size Fat Man in metres (3.27 m), nose down; this makes it about 33 blocks tall. */
	private static final float SCALE = 10F;
	/** x, y, z, u, v, nx, ny, nz per vertex, three vertices per triangle; empty if the mesh is missing. */
	private static final float[] MESH = load();

	public static class State extends EntityRenderState {
		boolean landed;
		float spin;
	}

	public NukeRenderer(EntityRendererProvider.Context ctx) {
		super(ctx);
		this.shadowRadius = 0F;
	}

	private static float[] load() {
		try (InputStream in = NukeRenderer.class.getResourceAsStream("/assets/jollymod/meshes/nuke.bin")) {
			if (in == null) return new float[0];
			DataInputStream data = new DataInputStream(in);
			byte[] head = data.readNBytes(8);
			ByteBuffer b = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN);
			if (b.getInt() != 0x48534D4A /* "JMSH" */) throw new IllegalStateException("not a Jolly mesh");
			int floats = b.getInt() * 8;
			ByteBuffer body = ByteBuffer.wrap(data.readNBytes(floats * 4)).order(ByteOrder.LITTLE_ENDIAN);
			float[] out = new float[floats];
			body.asFloatBuffer().get(out);
			return out;
		} catch (Exception e) {
			JollyMod.LOG.error("Could not load the bomb mesh", e);
			return new float[0];
		}
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(Nuke nuke, State state, float partialTicks) {
		super.extractRenderState(nuke, state, partialTicks);
		state.landed = nuke.landed();
		state.spin = (nuke.tickCount + partialTicks) * 0.6F;
	}

	@Override
	protected boolean affectedByCulling(Nuke nuke) {
		return false; // far bigger than its hitbox
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (state.landed || MESH.length == 0) return;
		pose.pushPose();
		pose.rotate(Axis.YP.rotationDegrees(state.spin));
		pose.rotate(Axis.ZP.rotationDegrees((float) Math.sin(state.spin * 0.05F) * 4F)); // a slow wobble on the way down
		pose.scale(SCALE, SCALE, SCALE);
		int light = 0xF000F0; // lit by the sky, never a dark silhouette
		collector.submitCustomGeometry(pose, RenderTypes.entityCutout(TEXTURE), (p, buf) -> {
			for (int i = 0; i < MESH.length; i += 24) { // one triangle, sent as a quad with the last corner doubled
				for (int k = 0; k < 4; k++) {
					int v = i + Math.min(k, 2) * 8;
					buf.addVertex(p, MESH[v], MESH[v + 1], MESH[v + 2]).setColor(-1).setUv(MESH[v + 3], MESH[v + 4])
						.setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, MESH[v + 5], MESH[v + 6], MESH[v + 7]);
				}
			}
		});
		pose.popPose();
	}
}
