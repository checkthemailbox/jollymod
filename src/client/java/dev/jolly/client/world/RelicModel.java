package dev.jolly.client.world;

import dev.jolly.world.Relic;
import dev.jolly.world.RelicBlock;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

import java.nio.ByteBuffer;
import java.util.List;
import java.util.function.Predicate;

/** Draws a piece of a {@link Relic}, straight from its file. */
public final class RelicModel implements BlockStateModel {
	private static final int CRYSTAL = 5;
	private static final float TINT = 255 / 170F;
	private final Material.Baked[] materials;
	private final Material.Baked particle;

	/** @param materials in the order of the texture numbers in the file: wood, rock, ruin, bone, iron, crystal, ground */
	public RelicModel(Material.Baked[] materials, Material.Baked particle) {
		this.materials = materials;
		this.particle = particle;
	}

	@Override
	public void emitQuads(QuadEmitter e, BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, Predicate<Direction> cull) {
		int turn = Relic.turn(state.getValue(RelicBlock.FACING));
		ByteBuffer b = ((RelicBlock) state.getBlock()).piece(state).quads();
		for (int q = 0; q < b.limit(); q += Relic.QUAD) {
			var sprite = materials[b.get(q)].sprite();
			boolean glow = b.get(q + 1) != 0;
			for (int k = 0; k < 4; k++) {
				int o = q + 2 + k * 26;
				float x = b.getFloat(o) - 0.5F, y = b.getFloat(o + 4), z = b.getFloat(o + 8) - 0.5F, nx = b.get(o + 20) / 127F, ny = b.get(o + 21) / 127F, nz = b.get(o + 22) / 127F;
				for (int i = 0; i < turn; i++) {
					float t = x;
					x = -z;
					z = t;
					t = nx;
					nx = -nz;
					nz = t;
				}
				float lit = SmoothModel.shade(nx, ny, nz), shade = TINT * (!glow ? lit : b.get(q) == CRYSTAL && (b.get(o + 25) & 255) > (b.get(o + 23) & 255) ? 0.12F + lit * lit * 1.1F : 1); // the sides of a crystal (blue, unlike flames) differ even when it shines
				int colour = 0xFF;
				for (int i = 0; i < 3; i++) colour = colour << 8 | Math.min(255, (int) ((b.get(o + 23 + i) & 255) * shade));
				e.pos(k, x + 0.5F, y, z + 0.5F).normal(k, nx, ny, nz).color(k, colour).lightmap(k, 0).uv(k, sprite.getU(b.getFloat(o + 12)), sprite.getV(b.getFloat(o + 16)));
			}
			e.cullFace(null).emissive(glow).ambientOcclusion(TriState.FALSE).shadeDirectionOverride(Direction.UP).emit();
		}
	}

	@Override
	public Object createGeometryKey(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
		return null;
	}

	@Override
	public void collectParts(RandomSource random, List<BlockStateModelPart> output) {}

	@Override
	public Material.Baked particleMaterial() {
		return particle;
	}

	@Override
	public int materialFlags() {
		return 0;
	}
}
