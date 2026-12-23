package dev.jolly.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.jolly.JollyMod;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.LightCoordsUtil;

/** The neon light under a tuned car: its glow on the ground, brightest under the car and gone a little way off. */
final class Neon {
	private Neon() {}

	private static final float OUT = 0.9F, UP = 0.05F;

	static void submit(CarMesh mesh, int rgb, PoseStack pose, SubmitNodeCollector collector) {
		float w = mesh.wide * 0.8F, l = mesh.length * 0.82F;
		collector.submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(JollyMod.id("textures/entity/white.png")), (at, out) -> {
			int in = 0xD0000000 | rgb, off = rgb;
			quad(at, out, -w, -l, in, -w, l, in, w, l, in, w, -l, in);
			quad(at, out, -w - OUT, -l - OUT, off, -w - OUT, l + OUT, off, -w, l, in, -w, -l, in);
			quad(at, out, w, -l, in, w, l, in, w + OUT, l + OUT, off, w + OUT, -l - OUT, off);
			quad(at, out, -w, l, in, -w - OUT, l + OUT, off, w + OUT, l + OUT, off, w, l, in);
			quad(at, out, -w - OUT, -l - OUT, off, -w, -l, in, w, -l, in, w + OUT, -l - OUT, off);
		});
	}

	/** Four corners on the ground: x, z and colour each. */
	private static void quad(PoseStack.Pose at, VertexConsumer out, float x0, float z0, int c0, float x1, float z1, int c1, float x2, float z2, int c2, float x3, float z3, int c3) {
		corner(at, out, x0, z0, c0);
		corner(at, out, x1, z1, c1);
		corner(at, out, x2, z2, c2);
		corner(at, out, x3, z3, c3);
	}

	private static void corner(PoseStack.Pose at, VertexConsumer out, float x, float z, int colour) {
		out.addVertex(at, x, UP, z).setColor(colour).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightCoordsUtil.FULL_BRIGHT).setNormal(at, 0, 1, 0);
	}
}
