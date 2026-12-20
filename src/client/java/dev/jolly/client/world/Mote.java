package dev.jolly.client.world;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;

/** Snow, blood mist, spores, sparks or embers: a soft speck that drifts through a dimension and fades. */
final class Mote extends SingleQuadParticle {
	private final float most, sway = random.nextFloat() * Mth.TWO_PI, rise;
	private final boolean glows;

	Mote(ClientLevel level, double x, double y, double z, double xd, double yd, double zd, TextureAtlasSprite sprite, String world) {
		super(level, x, y, z, sprite);
		this.xd = xd;
		this.yd = yd;
		this.zd = zd;
		hasPhysics = false;
		float size, shade = 0.75F + random.nextFloat() * 0.25F;
		switch (world) {
			case "frostgrave" -> {
				setColor(0.86F * shade, 0.93F * shade, shade);
				size = 0.05F;
				rise = -0.035F;
			}
			case "bloodmire" -> {
				setColor(0.75F * shade, 0.07F, 0.05F);
				size = 0.045F;
				rise = 0.006F;
			}
			case "hollow_woods" -> {
				setColor(0.62F * shade, 0.72F * shade, 0.34F);
				size = 0.035F;
				rise = -0.008F;
			}
			case "crystal_depths" -> {
				setColor(0.62F * shade, 0.5F * shade, 1);
				size = 0.05F;
				rise = 0.004F;
			}
			default -> {
				boolean ember = random.nextInt(3) > 0 || yd != 0;
				setColor(ember ? 1 : 0.16F, ember ? 0.42F * shade : 0.15F, ember ? 0.08F : 0.14F);
				size = 0.04F;
				rise = ember ? 0.02F : -0.012F;
			}
		}
		glows = world.equals("crystal_depths") || rCol == 1;
		quadSize = size * (0.6F + random.nextFloat() * 0.9F);
		most = 0.9F;
		alpha = 0;
		lifetime = 60 + random.nextInt(80);
	}

	@Override
	public void tick() {
		super.tick();
		xd = xd * 0.92 + Mth.sin(age * 0.06F + sway) * 0.0016;
		yd = yd * 0.92 + rise * 0.08;
		zd = zd * 0.92 + Mth.cos(age * 0.05F + sway) * 0.0016;
		alpha = most * Math.min(1, Math.min(age / 10F, (lifetime - age) / 25F));
	}

	@Override
	protected int getLightCoords(float partialTicks) {
		return glows ? LightCoordsUtil.FULL_BRIGHT : super.getLightCoords(partialTicks);
	}

	@Override
	protected Layer getLayer() {
		return Layer.TRANSLUCENT;
	}
}
