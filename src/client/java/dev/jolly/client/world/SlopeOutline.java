package dev.jolly.client.world;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.jolly.world.SlopeBlock;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** The outline of the slope you point at runs along its smooth top instead of around the little steps you walk on. */
public final class SlopeOutline {
	private SlopeOutline() {}

	public static void init() {
		LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, outline) -> {
			BlockPos pos = outline.pos();
			var level = Minecraft.getInstance().level;
			if (level == null || !(level.getBlockState(pos).getBlock() instanceof SlopeBlock) || level.getBlockState(pos.above()).getBlock() instanceof SlopeBlock) return true;
			float[] h = SlopeBlock.Around.of(level, pos).corners();
			Vec3 camera = context.levelState().cameraRenderState.pos;
			PoseStack pose = context.poseStack();
			pose.pushPose();
			pose.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
			int colour = outline.highContrast() ? -11010079 : 0x66000000;
			float width = context.gameRenderer().gameRenderState().windowRenderState.appropriateLineWidth;
			context.submitNodeCollector().submitCustomGeometry(pose, outline.highContrast() ? RenderTypes.linesDepthBias() : RenderTypes.linesTranslucent(), (at, lines) -> {
				for (int c = 0; c < 4; c++) {
					int x = c >> 1, z = c & 1;
					line(at, lines, colour, width, x, 0, z, x, h[c], z);
					if (x == 0) for (int y = 0; y < 2; y++) line(at, lines, colour, width, 0, y * h[c], z, 1, y * h[c + 2], z);
					if (z == 0) for (int y = 0; y < 2; y++) line(at, lines, colour, width, x, y * h[c], 0, x, y * h[c + 1], 1);
				}
			});
			pose.popPose();
			return false;
		});
	}

	private static void line(PoseStack.Pose at, VertexConsumer lines, int colour, float width, float ax, float ay, float az, float bx, float by, float bz) {
		float lift = 0.004F; // out of the ground it lies on
		org.joml.Vector3f way = new org.joml.Vector3f(bx - ax, by - ay, bz - az);
		if (way.lengthSquared() < 1e-6F) return;
		way.normalize();
		lines.addVertex(at, ax, ay + lift, az).setColor(colour).setNormal(at, way.x, way.y, way.z).setLineWidth(width);
		lines.addVertex(at, bx, by + lift, bz).setColor(colour).setNormal(at, way.x, way.y, way.z).setLineWidth(width);
	}
}
