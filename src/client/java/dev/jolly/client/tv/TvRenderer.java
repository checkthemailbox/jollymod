package dev.jolly.client.tv;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.jolly.block.TvBlock;
import dev.jolly.block.TvBlockEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/** Draws the playing video on the TV screen. The TV body is a normal block model. */
public class TvRenderer implements BlockEntityRenderer<TvBlockEntity, TvRenderer.State> {
	// screen rectangle (16:9, 44 x 24.75 px, 3 blocks wide) for a north-facing TV, just in front of the black screen box
	private static final float X0 = (8 - 22F) / 16, X1 = (8 + 22F) / 16, Y0 = (18.5F - 12.375F) / 16, Y1 = (18.5F + 12.375F) / 16, Z = 7.68F / 16;

	public static class State extends BlockEntityRenderState {
		@Nullable Identifier frame;
		Direction facing = Direction.NORTH;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(TvBlockEntity tv, State state, float partialTicks, Vec3 camera, ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
		BlockEntityRenderer.super.extractRenderState(tv, state, partialTicks, camera, breakProgress);
		state.facing = tv.getBlockState().getValue(TvBlock.FACING);
		boolean near = Vec3.atCenterOf(tv.getBlockPos()).closerThan(camera, 48);
		state.frame = near && !tv.video.isEmpty() ? TvVideos.frame(tv.getBlockPos(), tv.video, tv.startedAt) : null;
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (state.frame == null) return;
		pose.pushPose();
		pose.translate(0.5F, 0, 0.5F);
		pose.rotateDegrees(Axis.YP, -(state.facing.toYRot() + 180)); // same turn as the blockstate's y rotation
		pose.translate(-0.5F, 0, -0.5F);
		collector.submitCustomGeometry(pose, RenderTypes.text(state.frame), (p, buf) -> {
			// as seen from the front (north): top-left, bottom-left, bottom-right, top-right
			vertex(buf, p, X1, Y1, 0, 0);
			vertex(buf, p, X1, Y0, 0, 1);
			vertex(buf, p, X0, Y0, 1, 1);
			vertex(buf, p, X0, Y1, 1, 0);
		});
		pose.popPose();
	}

	private static void vertex(com.mojang.blaze3d.vertex.VertexConsumer buf, PoseStack.Pose p, float x, float y, float u, float v) {
		Vector3f pos = p.pose().transformPosition(x, y, Z, new Vector3f());
		buf.addVertex(pos.x(), pos.y(), pos.z()).setColor(-1).setUv(u, v).setLight(LightCoordsUtil.FULL_BRIGHT);
	}

	@Override
	public boolean shouldRenderOffScreen() {
		return true; // the screen is wider than the block
	}
}
