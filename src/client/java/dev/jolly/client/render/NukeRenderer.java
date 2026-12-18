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
import net.minecraft.resources.Identifier;


/**
 * Draws the falling bomb from a triangle mesh made in Blender (assets/jollymod/meshes/nuke.bin, see
 * blender/export_mesh.py) with its texture, scaled up so it looks huge in the sky. Hidden once it has landed.
 */
public class NukeRenderer extends EntityRenderer<Nuke, NukeRenderer.State> {
	private static final Identifier TEXTURE = JollyMod.id("textures/entity/nuke.png");
	/** The mesh is a life-size Fat Man in metres (3.27 m), nose down; this makes it about 33 blocks tall. */
	private static final float SCALE = 10F;
	private static final JollyMesh MESH = JollyMesh.load("nuke");

	public static class State extends EntityRenderState {
		boolean landed;
		float spin;
	}

	public NukeRenderer(EntityRendererProvider.Context ctx) {
		super(ctx);
		this.shadowRadius = 0F;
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
		if (state.landed || MESH.isEmpty()) return;
		pose.pushPose();
		pose.rotate(Axis.YP.rotationDegrees(state.spin));
		pose.rotate(Axis.ZP.rotationDegrees((float) Math.sin(state.spin * 0.05F) * 4F)); // a slow wobble on the way down
		pose.scale(SCALE, SCALE, SCALE);
		int light = 0xF000F0; // lit by the sky, never a dark silhouette
		MESH.submit(pose, collector, RenderTypes.entityCutout(TEXTURE), light);
		pose.popPose();
	}
}
