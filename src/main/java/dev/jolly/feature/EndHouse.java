package dev.jolly.feature;

import com.mojang.serialization.MapCodec;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.structures.EndCityPieces.EndCityPiece;

/** The house at the foot of an end city, standing alone: shulkers inside and one chest. All of it is the game's own. */
public final class EndHouse extends Structure {
	public static final MapCodec<EndHouse> CODEC = simpleCodec(EndHouse::new);
	public static StructureType<EndHouse> type;

	public EndHouse(StructureSettings settings) {
		super(settings);
	}

	@Override
	public Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
		int x = context.chunkPos().getBlockX(7), z = context.chunkPos().getBlockZ(7);
		Rotation rotation = Rotation.getRandom(context.random());
		BlockPos start = getLowestYIn5by5Box(context, x, z, rotation);
		if (start.getY() < 55) return Optional.empty();
		for (int i = 0; i < 4; i++) // not on a slope, where a corner of it would hang in the air
			if (getLowestY(context, x, z, i < 2 ? 12 : -12, i % 2 == 0 ? 12 : -12) < start.getY() - 2) return Optional.empty();
		return Optional.of(new GenerationStub(start, builder -> {
			String[] floors = {"base_floor", "second_floor_2", "third_floor_2", "third_roof"};
			EndCityPiece below = null;
			for (int i = 0; i < floors.length; i++) {
				var piece = new EndCityPiece(context.structureTemplateManager(), floors[i], below == null ? start : below.templatePosition(), rotation, i == 0 || i == 3);
				if (below != null) { // a floor sticks out one block further than the one below it
					BlockPos by = below.template().calculateConnectedPosition(below.placeSettings(), new BlockPos(-1, (i - 1) * 4, -1), piece.placeSettings(), BlockPos.ZERO);
					piece.move(by.getX(), by.getY(), by.getZ());
				}
				builder.addPiece(piece);
				below = piece;
			}
		}));
	}

	@Override
	public StructureType<?> type() {
		return type;
	}
}
