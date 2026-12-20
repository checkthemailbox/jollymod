package dev.jolly.client.world;

import dev.jolly.world.SmoothBlock;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.function.Predicate;

/**
 * Draws {@link SmoothBlock}s as one rolling surface instead of cubes: every corner of a block moves towards the air or the land, depending on
 * which there is more of in the 4 x 4 x 4 blocks around it. Neighbours agree about that, so no gaps open. Next to an ordinary block
 * the corners stay where they are.
 */
public final class SmoothModel implements BlockStateModel {
	/** For each direction, the corners of that side (x, y, z as bits 4, 2, 1), anticlockwise from outside. */
	private static final int[][] SIDES = {{1, 0, 4, 5}, {2, 3, 7, 6}, {6, 4, 0, 2}, {3, 1, 5, 7}, {2, 0, 1, 3}, {7, 5, 4, 6}};
	private static final int AIR = 1, LAND = 2, OTHER = 3;
	private static final int TILE = 4;
	private static final float ROUNDING = 2, FARTHEST = 0.48F, ROUGH = 0.08F;
	private static final float[] NEAR = {0.125F, 0.375F, 0.375F, 0.125F};
	/** Ground that is steeper than this shows the rock under it. */
	private static final float STEEP = 0.62F;
	private static final float[] SUN = {0.36F, 0.86F, -0.36F};
	private final Material.Baked material, steep;

	/** @param steep for what is nearly upright */
	public SmoothModel(Material.Baked material, Material.Baked steep) {
		this.material = material;
		this.steep = steep;
	}

	/** The blocks around one, up to two away, looked up when needed. */
	private static final class Around {
		final BlockAndTintGetter level;
		final BlockPos pos;
		final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		final byte[] kinds = new byte[125];

		Around(BlockAndTintGetter level, BlockPos pos) {
			this.level = level;
			this.pos = pos;
		}

		int kind(int x, int y, int z) {
			int i = 25 * x + 5 * y + z + 62;
			if (kinds[i] == 0) {
				BlockState state = level.getBlockState(at.setWithOffset(pos, x, y, z));
				kinds[i] = (byte) (state.getBlock() instanceof SmoothBlock ? LAND : state.isSolidRender() ? OTHER : AIR);
			}
			return kinds[i];
		}
	}

	/** Corner values: place, normal, shade and light. */
	private static void corner(Around a, int bits, float[] v, int[] light) {
		int cx = bits >> 2 & 1, cy = bits >> 1 & 1, cz = bits & 1, o = bits * 7;
		int count = 0, lit = 0, block = 0, sky = 0;
		boolean fixed = false;
		float nx = 0, ny = 0, nz = 0, land = 0;
		for (int i = 0; i < 64; i++) {
			int dx = i >> 4, dy = i >> 2 & 3, dz = i & 3, x = cx - 2 + dx, y = cy - 2 + dy, z = cz - 2 + dz;
			int kind = a.kind(x, y, z);
			boolean touches = dx % 3 != 0 && dy % 3 != 0 && dz % 3 != 0;
			if (kind != AIR) {
				float weight = NEAR[dx] * NEAR[dy] * NEAR[dz];
				land += weight;
				nx -= dx < 2 ? -weight : weight;
				ny -= dy < 2 ? -weight : weight;
				nz -= dz < 2 ? -weight : weight;
				if (touches) {
					count++;
					fixed |= kind == OTHER;
				}
			} else if (touches) {
				int l = LightCoordsUtil.getLightCoords(a.level, a.at.setWithOffset(a.pos, x, y, z));
				block += LightCoordsUtil.smoothBlock(l);
				sky += LightCoordsUtil.smoothSky(l);
				lit++;
			}
		}
		float length = Math.max(1e-3F, Mth.sqrt(nx * nx + ny * ny + nz * nz));
		nx /= length;
		ny /= length;
		nz /= length;
		float mx = 0, my = 0, mz = 0;
		if (!fixed) {
			float out = Mth.clamp((land - 0.5F) * ROUNDING, -FARTHEST, FARTHEST);
			long hash = Mth.getSeed(a.pos.getX() + cx, a.pos.getY() + cy, a.pos.getZ() + cz);
			mx = nx * out + ((hash & 255) / 255F - 0.5F) * 2 * ROUGH;
			my = ny * out + ((hash >> 8 & 255) / 255F - 0.5F) * 2 * ROUGH;
			mz = nz * out + ((hash >> 16 & 255) / 255F - 0.5F) * 2 * ROUGH;
		}
		v[o] = cx + mx;
		v[o + 1] = cy + my;
		v[o + 2] = cz + mz;
		v[o + 3] = nx;
		v[o + 4] = ny;
		v[o + 5] = nz;
		v[o + 6] = shade(nx, ny, nz) * (1 - Math.max(0, count - 4) * 0.12F) * patchy(a.pos.getX() + cx, a.pos.getY() + cy, a.pos.getZ() + cz);
		light[bits] = lit == 0 ? 0 : LightCoordsUtil.smoothPack(block / lit, sky / lit);
	}

	/** Lighter and darker stretches some 30 blocks wide, so that the repeating texture does not show from afar. */
	private static float patchy(int x, int y, int z) {
		return 0.88F + 0.08F * Mth.sin(x * 0.21F + 1.7F * Mth.sin(z * 0.13F)) + 0.08F * Mth.sin(z * 0.17F + 1.9F * Mth.sin(x * 0.09F + y * 0.2F));
	}

	/** How bright a side is that looks in a direction. */
	static float shade(float nx, float ny, float nz) {
		return 0.66F + 0.34F * (nx * SUN[0] + ny * SUN[1] + nz * SUN[2]);
	}

	@Override
	public void emitQuads(QuadEmitter e, BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, Predicate<Direction> cull) {
		Around around = new Around(level, pos);
		float[] v = null;
		int[] light = null;
		int known = 0;
		for (Direction side : Direction.values()) {
			if (around.kind(side.getStepX(), side.getStepY(), side.getStepZ()) != AIR) continue;
			if (v == null) {
				v = new float[56];
				light = new int[8];
			}
			int[] corners = SIDES[side.get3DDataValue()];
			float up = 0;
			for (int c : corners) {
				if ((known & 1 << c) == 0) {
					corner(around, c, v, light);
					known |= 1 << c;
				}
				up += v[c * 7 + 4] / 4;
			}
			Material.Baked shown = up < STEEP ? steep : material;
			for (int k = 0; k < 4; k++) {
				int c = corners[k], o = c * 7;
				float x = (pos.getX() & TILE - 1) + (c >> 2 & 1), y = TILE - (pos.getY() & TILE - 1) - (c >> 1 & 1), z = (pos.getZ() & TILE - 1) + (c & 1);
				int grey = Math.min(255, (int) (v[o + 6] * 255));
				e.pos(k, v[o], v[o + 1], v[o + 2]).normal(k, v[o + 3], v[o + 4], v[o + 5]).color(k, 0xFF000000 | grey << 16 | grey << 8 | grey).lightmap(k, light[c]);
				float s = side.getAxis() == Direction.Axis.X ? z : x, t = side.getAxis() == Direction.Axis.Y ? z : y;
				e.uv(k, shown.sprite().getU(s / TILE), shown.sprite().getV(t / TILE));
			}
			e.nominalFace(side).cullFace(null).ambientOcclusion(TriState.FALSE).shadeDirectionOverride(Direction.UP).emit();
		}
	}

	@Override
	public Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
		return null; // it looks different everywhere
	}

	@Override
	public void collectParts(RandomSource random, List<BlockStateModelPart> output) {}

	@Override
	public Material.Baked particleMaterial() {
		return material;
	}

	@Override
	public int materialFlags() {
		return 0;
	}
}
