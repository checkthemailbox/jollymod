package dev.jolly.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

/**
 * A tree, ruin or plant made by blender/worlds/relics.py, cut into pieces of one block (assets/jollymod/relics/NAME.bin, "JREL").
 * The server needs the places, light and boxes of the pieces, the client also their quads.
 */
public record Relic(String name, String dimension, String kind, List<Piece> pieces) {
	/** Bytes of one quad: texture, glow, 4 x (3 floats place, 2 floats uv, 3 bytes normal, 3 bytes tint). */
	public static final int QUAD = 2 + 4 * 26;

	/** @param shape what stops you, for each {@link #turn}; @param quads the mesh, {@link #QUAD} bytes each */
	public record Piece(BlockPos cell, int light, VoxelShape[] shape, ByteBuffer quads) {}

	public static Relic load(String name, String dimension, String kind) {
		try (InputStream in = Relic.class.getResourceAsStream("/assets/jollymod/relics/" + name + ".bin")) {
			ByteBuffer b = ByteBuffer.wrap(in.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN);
			if (b.getInt() != 0x4C45524A) throw new IllegalStateException(name + " is not a relic");
			List<Piece> pieces = new ArrayList<>();
			for (int n = b.getInt(); n > 0; n--) {
				BlockPos cell = new BlockPos(b.get(), b.get(), b.get());
				int light = b.get(), x0 = b.get(), y0 = b.get(), z0 = b.get(), x1 = b.get(), y1 = b.get(), z1 = b.get();
				VoxelShape[] shape = new VoxelShape[4];
				for (int turn = 0; turn < 4; turn++) {
					shape[turn] = x1 <= x0 ? Shapes.empty() : Block.box(x0, y0, z0, x1, y1, z1);
					int x = x0, right = x1;
					x0 = 16 - z1;
					x1 = 16 - z0;
					z0 = x;
					z1 = right;
				}
				int length = b.getInt() * QUAD;
				pieces.add(new Piece(cell, light, shape, b.slice(b.position(), length).order(ByteOrder.LITTLE_ENDIAN)));
				b.position(b.position() + length);
			}
			return new Relic(name, dimension, kind, pieces);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	/** Quarter turns clockwise for a direction it faces; it is made facing north. */
	public static int turn(Direction facing) {
		return (facing.get2DDataValue() + 2) % 4;
	}

	/** Where a piece is, seen from the first block, for a direction. */
	public BlockPos offset(int piece, Direction facing) {
		return pieces.get(piece).cell.rotate(Rotation.values()[turn(facing)]);
	}
}
