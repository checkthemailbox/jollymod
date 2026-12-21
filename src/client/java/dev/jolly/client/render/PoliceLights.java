package dev.jolly.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.jolly.JollyMod;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;

/** The bar with a red and a blue light on a police car's roof; they flash in turn during a chase. */
final class PoliceLights {
	private PoliceLights() {}

	private static final Identifier WHITE = JollyMod.id("textures/block/road_paint.png");

	static void submit(CarMesh mesh, boolean on, float time, PoseStack pose, SubmitNodeCollector collector, int light) {
		float y = mesh.roof - 0.02F, z = -mesh.roofAt; // the mesh faces the other way
		boolean red = on && (int) (time / 4) % 2 == 0, blue = on && !red;
		collector.submitCustomGeometry(pose, RenderTypes.entityCutoutCull(WHITE), (at, out) -> {
			box(at, out, -0.5F, y, z - 0.09F, 0.5F, y + 0.05F, z + 0.09F, 0xFF202226, light);
			box(at, out, 0.06F, y + 0.05F, z - 0.08F, 0.48F, y + 0.15F, z + 0.08F, red ? 0xFFFF3020 : 0xFF7A1512, red ? LightCoordsUtil.FULL_BRIGHT : light);
			box(at, out, -0.48F, y + 0.05F, z - 0.08F, -0.06F, y + 0.15F, z + 0.08F, blue ? 0xFF3060FF : 0xFF14246E, blue ? LightCoordsUtil.FULL_BRIGHT : light);
		});
	}

	private static void box(PoseStack.Pose at, VertexConsumer out, float x0, float y0, float z0, float x1, float y1, float z1, int colour, int light) {
		float[][] faces = {{0, 1, 0, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0}, {0, 0, 1, x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1}, {0, 0, -1, x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0},
			{1, 0, 0, x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0}, {-1, 0, 0, x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1}};
		for (float[] f : faces) for (int k = 0; k < 4; k++)
			out.addVertex(at, f[3 + k * 3], f[4 + k * 3], f[5 + k * 3]).setColor(colour).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(at, f[0], f[1], f[2]);
	}
}
