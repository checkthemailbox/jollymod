package dev.jolly.feature;

import dev.jolly.JollyMod;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.jetbrains.annotations.Nullable;

/**
 * Anti-xray (Paper's "engine mode 1"): ores with no air, water or glass next to them are sent to clients as
 * stone, so x-ray texture packs and mods only see ores that are really visible. The server world is untouched.
 * <p>
 * Cheap by design: sections whose palette holds no ore are skipped without looking at a block, and only ore
 * blocks get their six neighbours checked. Neighbours in unloaded chunks count as solid (never loads chunks).
 * When a block next to a hidden ore is broken, the real ore is sent (see ServerLevelMixin).
 */
public final class AntiXray {
	private AntiXray() {}

	public static boolean hidden(BlockState s) {
		return s.is(ConventionalBlockTags.ORES) || s.is(Blocks.ANCIENT_DEBRIS);
	}

	/** Returns a copy of the section with enclosed ores disguised, or null if nothing needs hiding. */
	public static @Nullable LevelChunkSection obfuscate(LevelChunk chunk, LevelChunkSection section) {
		if (!JollyMod.config.antiXray || !(chunk.getLevel() instanceof ServerLevel level) || section.hasOnlyAir()
			|| !section.maybeHas(AntiXray::hidden)) return null;
		LevelChunkSection[] sections = chunk.getSections();
		int index = -1;
		for (int i = 0; i < sections.length; i++) if (sections[i] == section) index = i;
		if (index < 0) return null;
		int baseX = chunk.getPos().getMinBlockX(), baseZ = chunk.getPos().getMinBlockZ();
		int baseY = chunk.getSectionYFromSectionIndex(index) << 4;
		LevelChunkSection copy = null;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int y = 0; y < 16; y++) {
			for (int z = 0; z < 16; z++) {
				for (int x = 0; x < 16; x++) {
					BlockState s = section.getBlockState(x, y, z);
					if (!hidden(s) || exposed(level, chunk, section, x, y, z, baseX, baseY, baseZ, pos)) continue;
					if (copy == null) copy = section.copy();
					copy.setBlockState(x, y, z, disguise(level, baseY + y), false);
				}
			}
		}
		return copy;
	}

	private static boolean exposed(ServerLevel level, LevelChunk chunk, LevelChunkSection section, int x, int y, int z,
		int baseX, int baseY, int baseZ, BlockPos.MutableBlockPos pos) {
		for (Direction d : Direction.values()) {
			int nx = x + d.getStepX(), ny = y + d.getStepY(), nz = z + d.getStepZ();
			BlockState n;
			if ((nx | ny | nz) >= 0 && nx < 16 && ny < 16 && nz < 16) {
				n = section.getBlockState(nx, ny, nz);
			} else {
				pos.set(baseX + nx, baseY + ny, baseZ + nz);
				if (level.isOutsideBuildHeight(pos)) continue;
				LevelChunk c = (nx >= 0 && nx < 16 && nz >= 0 && nz < 16) ? chunk
					: level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
				if (c == null) continue; // unloaded: treat as solid, never load chunks for this
				n = c.getBlockState(pos);
			}
			if (!n.isSolidRender()) return true;
		}
		return false;
	}

	private static BlockState disguise(ServerLevel level, int y) {
		if (level.dimension() == Level.NETHER) return Blocks.NETHERRACK.defaultBlockState();
		if (level.dimension() == Level.END) return Blocks.END_STONE.defaultBlockState();
		return y < 0 ? Blocks.DEEPSLATE.defaultBlockState() : Blocks.STONE.defaultBlockState();
	}

	/** A block changed: if it no longer hides its neighbours, send them for real (they may be disguised ores). */
	public static void onBlockChanged(ServerLevel level, BlockPos pos, BlockState now) {
		if (!JollyMod.config.antiXray || now.isSolidRender()) return;
		for (Direction d : Direction.values()) {
			BlockPos n = pos.relative(d);
			if (hidden(level.getBlockState(n))) level.getChunkSource().blockChanged(n);
		}
	}
}
