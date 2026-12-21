package dev.jolly.client.render;

import dev.jolly.client.world.SlopeModel;
import dev.jolly.world.SlopeBlock;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Quaternionf;

/** A drop of blood: it flies, and where it hits the ground or a wall it leaves a stain that darkens as it dries, then fades. */
public final class BloodParticle extends SingleQuadParticle {
	/** The sprites: a drop, then the stains. */
	private static final int STAINS = 4;
	private final SpriteSet sprites;
	private final float turn = random.nextFloat() * Mth.TWO_PI, size;
	/** How the stain lies, once there is one, and how long ago it was made. */
	private Quaternionf lies;
	private int dried;

	public BloodParticle(ClientLevel level, double x, double y, double z, double xd, double yd, double zd, SpriteSet sprites, RandomSource random) {
		super(level, x, y, z, sprites.get(0, STAINS));
		this.sprites = sprites;
		this.xd = xd;
		this.yd = yd + 0.08;
		this.zd = zd;
		gravity = 1.1F;
		friction = 0.98F;
		setSize(0.05F, 0.05F);
		size = 0.14F + random.nextFloat() * random.nextFloat() * 0.6F;
		quadSize = 0.03F + random.nextFloat() * 0.04F;
		float shade = 0.75F + random.nextFloat() * 0.25F;
		setColor(0.62F * shade, 0.02F, 0.02F);
		lifetime = 700 + random.nextInt(300);
	}

	@Override
	public void tick() {
		if (lies != null) {
			xo = x;
			yo = y;
			zo = z;
			if (++dried > lifetime) remove();
			quadSize = size * Math.min(1, 0.4F + dried / 12F); // it spreads
			if (dried < 400) setColor(rCol * 0.9985F, gCol, bCol);
			alpha = Math.min(1, (lifetime - dried) / 100F);
			return;
		}
		double vx = xd, vz = zd;
		super.tick();
		if (age > 100) remove();
		if (onGround) {
			Quaternionf flat = new Quaternionf();
			BlockPos below = BlockPos.containing(x, y - 0.01, z);
			BlockState state = level.getBlockState(below);
			if (state.getBlock() instanceof SlopeBlock) { // it lies on the smooth slope that is drawn, not on the step under it
				float[] h = SlopeModel.corners(level, below, state);
				float fx = (float) (x - below.getX()), fz = (float) (z - below.getZ());
				setPos(x, below.getY() + Mth.lerp2(fx, fz, h[0], h[2], h[1], h[3]), z);
				flat.rotationTo(0, 1, 0, (h[0] + h[1] - h[2] - h[3]) / 2, 1, (h[0] + h[2] - h[1] - h[3]) / 2);
			}
			land(flat.rotateX(-Mth.HALF_PI).rotateZ(turn), 0, 1, 0);
		}
		else if (vx != 0 && xd == 0) land(new Quaternionf().rotateY(vx > 0 ? -Mth.HALF_PI : Mth.HALF_PI).rotateZ(turn), vx > 0 ? -1 : 1, 0, 0);
		else if (vz != 0 && zd == 0) land(new Quaternionf().rotateY(vz > 0 ? Mth.PI : 0).rotateZ(turn), 0, 0, vz > 0 ? -1 : 1);
	}

	private void land(Quaternionf how, int nx, int ny, int nz) {
		lies = how;
		double off = 0.008 + random.nextFloat() * 0.012; // stains on top of each other must not flicker
		setPos(x + nx * (off - 0.02), y + ny * off, z + nz * (off - 0.02));
		xo = x;
		yo = y;
		zo = z;
		setSprite(sprites.get(1 + random.nextInt(STAINS), STAINS));
	}

	@Override
	public void extract(QuadParticleRenderState state, Camera camera, float partialTicks) {
		if (lies == null) super.extract(state, camera, partialTicks);
		else extractRotatedQuad(state, camera, lies, partialTicks);
	}

	@Override
	protected Layer getLayer() {
		return Layer.TRANSLUCENT;
	}
}
