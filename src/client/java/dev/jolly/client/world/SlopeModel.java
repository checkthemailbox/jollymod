package dev.jolly.client.world;

import dev.jolly.world.SlopeBlock;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.function.Predicate;

/**
 * Draws {@link SlopeBlock}s as one smooth surface: every corner is as high as the up to four columns around it are on average,
 * so steps of an eighth of a block become a slope. It ends at the height of the ordinary ground beside it. A painted line lies
 * on top of it.
 */
public final class SlopeModel implements BlockStateModel {
	private final Material.Baked top, side, line;
	private final boolean grass;

	public SlopeModel(Material.Baked top, Material.Baked side, Material.Baked line, boolean grass) {
		this.top = top;
		this.side = side;
		this.line = line;
		this.grass = grass;
	}

	/** How far to the side the same line goes on in the next row (row: -1 or 1), or 9 if it ends. */
	private static int shift(BlockAndTintGetter level, BlockPos.MutableBlockPos at, BlockPos pos, SlopeBlock.Line line, boolean alongX, int row) {
		for (int side : new int[] {0, -1, 1, -2, 2}) for (int dy = 1; dy >= -1; dy--) {
			BlockState state = level.getBlockState(at.setWithOffset(pos, alongX ? row : side, dy, alongX ? side : row));
			if (state.getBlock() instanceof SlopeBlock && state.getValue(SlopeBlock.LINE) == line) return side;
		}
		return 9;
	}

	@Override
	public void emitQuads(QuadEmitter e, BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, Predicate<Direction> cull) {
		if (level.getBlockState(pos.above()).getBlock() instanceof SlopeBlock) return; // the one on top shows
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		int[] lights = new int[9];
		for (int i = 0; i < 9; i++) {
			lights[i] = LightCoordsUtil.getLightCoords(level, at.setWithOffset(pos, i / 3 - 1, 1, i % 3 - 1));
		}
		// the corners, by x * 2 + z
		SlopeBlock.Around around = SlopeBlock.Around.of(level, pos);
		float[] h = around.corners();
		int[] light = new int[4];
		for (int c = 0; c < 4; c++) {
			int x = c >> 1, z = c & 1, lit = 0, block = 0, sky = 0;
			for (int i = 0; i < 4; i++) {
				int cell = (x + (i >> 1)) * 3 + z + (i & 1);
				if (lights[cell] != 0) {
					block += LightCoordsUtil.smoothBlock(lights[cell]);
					sky += LightCoordsUtil.smoothSky(lights[cell]);
					lit++;
				}
			}
			light[c] = lit == 0 ? lights[4] : LightCoordsUtil.smoothPack(block / lit, sky / lit);
		}
		int tint = grass ? BiomeColors.getAverageGrassColor(level, pos) : 0xFFFFFF;
		float nx = (h[0] + h[1] - h[2] - h[3]) / 2, nz = (h[0] + h[2] - h[1] - h[3]) / 2, length = (float) Math.sqrt(nx * nx + 1 + nz * nz);
		nx /= length;
		nz /= length;
		float shade = Math.min(1, 0.4F + 0.6F / length + nx * 0.25F - nz * 0.1F);
		if (grass) shade = (1 + shade) / 2; // the squares of grass beside it are all equally bright
		surface(e, h, light, colour(tint, shade), nx, 1 / length, nz, top);
		SlopeBlock.Line painted = state.getValue(SlopeBlock.LINE);
		if (painted != SlopeBlock.Line.NONE) {
			boolean yellow = painted == SlopeBlock.Line.YELLOW_X || painted == SlopeBlock.Line.YELLOW_Z, alongX = painted == SlopeBlock.Line.YELLOW_X || painted == SlopeBlock.Line.WHITE_X;
			int colour = colour(yellow ? 0xE8B020 : 0xE6E6E0, shade);
			// it runs on into the painted blocks of the rows before and after, so it stays one line where the road goes at a slant
			int before = shift(level, at, pos, painted, alongX, -1), after = shift(level, at, pos, painted, alongX, 1);
			float a = 0.5F + (before == 9 ? after == 9 ? 0 : -after : before) / 2F, b = 0.5F + (after == 9 ? before == 9 ? 0 : -before : after) / 2F;
			for (int k = 0; k < 4; k++) {
				float x = k < 2 ? 0 : 1, z = k == 0 || k == 3 ? 0 : 1;
				float along = alongX ? x : z, across = a + (b - a) * along + ((alongX ? z : x) - 0.5F) * 0.2F;
				if (alongX) z = across;
				else x = across;
				float y = (h[0] * (1 - x) + h[2] * x) * (1 - z) + (h[1] * (1 - x) + h[3] * x) * z;
				e.pos(k, x, y + 0.006F, z).color(k, colour).lightmap(k, light[(k < 2 ? 0 : 2) + (k == 0 || k == 3 ? 0 : 1)]).normal(k, nx, 1 / length, nz);
				uv(e, line, k, 0.5F, 0.5F);
			}
			e.nominalFace(Direction.UP).cullFace(null).ambientOcclusion(TriState.FALSE).shadeDirectionOverride(Direction.UP).emit();
		}
		// the sides that stand free: down to the neighbour's surface
		for (Direction d : Direction.Plane.HORIZONTAL) {
			int a, b; // left and right corner, seen from outside
			switch (d) {
				case NORTH -> { a = 2; b = 0; }
				case SOUTH -> { a = 1; b = 3; }
				case WEST -> { a = 0; b = 1; }
				default -> { a = 3; b = 2; }
			}
			int next = (d.getStepX() + 1) * 3 + d.getStepZ() + 1;
			boolean slope = around.slope(next);
			float lowA = Math.max(0, slope ? around.corner(a, next) : around.top()[next]), lowB = Math.max(0, slope ? around.corner(b, next) : around.top()[next]);
			if (h[a] - lowA < 0.001F && h[b] - lowB < 0.001F) continue;
			float ax = a >> 1, az = a & 1, bx = b >> 1, bz = b & 1;
			e.pos(0, ax, h[a], az).pos(1, ax, Math.min(lowA, h[a]), az).pos(2, bx, Math.min(lowB, h[b]), bz).pos(3, bx, h[b], bz);
			uv(e, side, 0, 0, 0);
			uv(e, side, 1, 0, h[a] - lowA);
			uv(e, side, 2, 1, h[b] - lowB);
			uv(e, side, 3, 1, 0);
			int dark = colour(0xFFFFFF, d.getAxis() == Direction.Axis.X ? 0.6F : 0.8F);
			for (int k = 0; k < 4; k++) e.color(k, dark).lightmap(k, lights[4]).normal(k, d.getStepX(), 0, d.getStepZ());
			e.nominalFace(d).cullFace(null).ambientOcclusion(TriState.FALSE).shadeDirectionOverride(Direction.UP).emit();
		}
	}

	private static QuadEmitter uv(QuadEmitter e, Material.Baked m, int k, float u, float v) {
		return e.uv(k, m.sprite().getU(u), m.sprite().getV(Math.clamp(v, 0, 1)));
	}

	private static int colour(int rgb, float shade) {
		return 0xFF000000 | (int) ((rgb >> 16 & 255) * shade) << 16 | (int) ((rgb >> 8 & 255) * shade) << 8 | (int) ((rgb & 255) * shade);
	}

	/** The top. */
	private static void surface(QuadEmitter e, float[] h, int[] light, int colour, float nx, float ny, float nz, Material.Baked m) {
		for (int k = 0; k < 4; k++) {
			float x = k < 2 ? 0 : 1, z = k == 0 || k == 3 ? 0 : 1;
			float y = (h[0] * (1 - x) + h[2] * x) * (1 - z) + (h[1] * (1 - x) + h[3] * x) * z;
			e.pos(k, x, y, z).color(k, colour).lightmap(k, light[(k < 2 ? 0 : 2) + (k == 0 || k == 3 ? 0 : 1)]).normal(k, nx, ny, nz);
			uv(e, m, k, x, z);
		}
		e.nominalFace(Direction.UP).cullFace(null).ambientOcclusion(TriState.FALSE).shadeDirectionOverride(Direction.UP).emit();
	}

	@Override
	public Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
		return null; // it depends on its neighbours
	}

	@Override
	public void collectParts(RandomSource random, List<BlockStateModelPart> output) {}

	@Override
	public Material.Baked particleMaterial() {
		return side;
	}

	@Override
	public int materialFlags() {
		return 0;
	}
}
