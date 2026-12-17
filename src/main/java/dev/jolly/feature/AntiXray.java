package dev.jolly.feature;

import dev.jolly.JollyMod;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.jetbrains.annotations.Nullable;

import java.lang.ref.SoftReference;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Anti-xray, done while a chunk packet is built. The server world is never changed.
 * <p>
 * Every stone-like block and ore that touches no see-through block (so no player can see it) is sent as plain stone,
 * and a share of those hidden blocks is sent as a random fake ore instead. An x-ray pack or mod sees ores everywhere
 * inside the rock and can't tell the real ones apart, while everything a player can actually see is true.
 * As soon as a block is opened up, its real state is sent (see ServerLevelMixin).
 * <p>
 * Why it doesn't lag:
 * <ul>
 * <li>The disguised copy of a section is computed once and kept on the section (softly, so the GC can drop it),
 *     then reused for every player and every resend until a block in or next to that section changes.</li>
 * <li>Sections with nothing to hide (air, sky, leaves) are skipped by their palette, without reading a block.</li>
 * <li>Per block it's one palette read and an array lookup; block types are classified once and remembered.</li>
 * <li>Neighbouring chunks are only read if already loaded, never loaded or generated for this.</li>
 * </ul>
 */
public final class AntiXray {
	private AntiXray() {}

	/** Added to LevelChunkSection by LevelChunkSectionMixin. */
	public interface SectionCache {
		@Nullable Object jolly$disguise();
		void jolly$setDisguise(@Nullable Object value);
	}

	private static final Object NOTHING = new Object(); // cached "this section needs no disguise"
	private static final int OPAQUE = 1, HIDEABLE = 2, ORE = 4, KNOWN = 8;
	private static volatile byte[] FLAGS = new byte[0];
	/** Different every start, so fake ore positions can't be predicted from coordinates. */
	private static final int SALT = ThreadLocalRandom.current().nextInt();

	private static final BlockState[] FAKE_OVERWORLD = {
		Blocks.COAL_ORE.defaultBlockState(), Blocks.IRON_ORE.defaultBlockState(), Blocks.COPPER_ORE.defaultBlockState(),
		Blocks.GOLD_ORE.defaultBlockState(), Blocks.REDSTONE_ORE.defaultBlockState(), Blocks.LAPIS_ORE.defaultBlockState(),
		Blocks.DIAMOND_ORE.defaultBlockState(), Blocks.EMERALD_ORE.defaultBlockState()};
	private static final BlockState[] FAKE_DEEP = {
		Blocks.DEEPSLATE_COAL_ORE.defaultBlockState(), Blocks.DEEPSLATE_IRON_ORE.defaultBlockState(), Blocks.DEEPSLATE_COPPER_ORE.defaultBlockState(),
		Blocks.DEEPSLATE_GOLD_ORE.defaultBlockState(), Blocks.DEEPSLATE_REDSTONE_ORE.defaultBlockState(), Blocks.DEEPSLATE_LAPIS_ORE.defaultBlockState(),
		Blocks.DEEPSLATE_DIAMOND_ORE.defaultBlockState(), Blocks.DEEPSLATE_DIAMOND_ORE.defaultBlockState()};
	private static final BlockState[] FAKE_NETHER = {
		Blocks.NETHER_QUARTZ_ORE.defaultBlockState(), Blocks.NETHER_GOLD_ORE.defaultBlockState(),
		Blocks.NETHER_QUARTZ_ORE.defaultBlockState(), Blocks.ANCIENT_DEBRIS.defaultBlockState()};

	// per-thread scratch space, so building a packet allocates nothing but the disguised copy
	private static final ThreadLocal<byte[][]> SCRATCH = ThreadLocal.withInitial(() -> new byte[][]{
		new byte[4096], new byte[256], new byte[256], new byte[256], new byte[256], new byte[256], new byte[256]});

	public static void init() {
		// tags can change with /reload
		ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, ok) -> FLAGS = new byte[0]);
	}

	public static boolean isOre(BlockState s) {
		return (flags(s) & ORE) != 0;
	}

	private static int flags(BlockState s) {
		int id = Block.getId(s);
		byte[] f = FLAGS;
		if (id >= 0 && id < f.length && f[id] != 0) return f[id];
		return classify(s, id);
	}

	private static synchronized int classify(BlockState s, int id) {
		boolean ore = s.is(ConventionalBlockTags.ORES) || s.is(Blocks.ANCIENT_DEBRIS);
		boolean hideable = ore || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.BASE_STONE_NETHER)
			|| s.is(BlockTags.STONE_ORE_REPLACEABLES) || s.is(BlockTags.DEEPSLATE_ORE_REPLACEABLES)
			|| s.is(Blocks.DIRT) || s.is(Blocks.GRAVEL) || s.is(Blocks.CALCITE) || s.is(Blocks.SMOOTH_BASALT) || s.is(Blocks.END_STONE);
		int v = KNOWN | (s.isSolidRender() ? OPAQUE : 0) | (hideable && s.isSolidRender() ? HIDEABLE : 0) | (ore ? ORE : 0);
		if (id >= 0) {
			byte[] f = FLAGS;
			if (id >= f.length) f = java.util.Arrays.copyOf(f, Math.max(id + 1, Math.max(1024, Block.BLOCK_STATE_REGISTRY.size())));
			f[id] = (byte) v;
			FLAGS = f;
		}
		return v;
	}

	/** The disguised copy of a chunk section to send to players, or null to send the real one. */
	public static @Nullable LevelChunkSection disguise(LevelChunk chunk, LevelChunkSection section) {
		if (!JollyMod.config.antiXray || !(chunk.getLevel() instanceof ServerLevel level) || section.hasOnlyAir()) return null;
		if (level.dimension() == Level.END) return null; // no ores there
		SectionCache cache = (SectionCache) section;
		Object cached = cache.jolly$disguise();
		if (cached == NOTHING) return null;
		if (cached instanceof SoftReference<?> ref && ref.get() instanceof LevelChunkSection copy) return copy;

		LevelChunkSection copy = compute(level, chunk, section);
		cache.jolly$setDisguise(copy == null ? NOTHING : new SoftReference<>(copy));
		return copy;
	}

	private static @Nullable LevelChunkSection compute(ServerLevel level, LevelChunk chunk, LevelChunkSection section) {
		if (!section.maybeHas(s -> (flags(s) & HIDEABLE) != 0)) return null;
		LevelChunkSection[] sections = chunk.getSections();
		int index = -1;
		for (int i = 0; i < sections.length; i++) if (sections[i] == section) index = i;
		if (index < 0) return null;

		byte[][] scratch = SCRATCH.get();
		byte[] f = scratch[0];
		BlockState last = null;
		int lastFlags = 0;
		boolean any = false;
		for (int i = 0; i < 4096; i++) {
			BlockState s = section.getBlockState(i & 15, i >> 8, (i >> 4) & 15);
			if (s != last) {
				last = s;
				lastFlags = flags(s);
			}
			f[i] = (byte) lastFlags;
			any |= (lastFlags & HIDEABLE) != 0;
		}
		if (!any) return null;

		// opacity of the six neighbouring layers: [1]=below [2]=above [3]=north(-z) [4]=south(+z) [5]=west(-x) [6]=east(+x)
		int cx = chunk.getPos().x(), cz = chunk.getPos().z();
		byte[] down = scratch[1], up = scratch[2], north = scratch[3], south = scratch[4], west = scratch[5], east = scratch[6];
		face(index > 0 ? sections[index - 1] : null, index > 0, down, 0, 15);
		face(index < sections.length - 1 ? sections[index + 1] : null, index < sections.length - 1, up, 0, 0);
		LevelChunkSection n;
		n = neighbour(level, cx, cz - 1, index);
		face(n, n != null, north, 1, 15);
		n = neighbour(level, cx, cz + 1, index);
		face(n, n != null, south, 1, 0);
		n = neighbour(level, cx - 1, cz, index);
		face(n, n != null, west, 2, 15);
		n = neighbour(level, cx + 1, cz, index);
		face(n, n != null, east, 2, 0);

		int baseX = cx << 4, baseZ = cz << 4, baseY = chunk.getSectionYFromSectionIndex(index) << 4;
		boolean nether = level.dimension() == Level.NETHER;
		int threshold = (int) (Math.clamp(JollyMod.config.antiXrayFakeOreChance, 0, 1) * (1 << 24));
		LevelChunkSection copy = null;
		for (int i = 0; i < 4096; i++) {
			int fl = f[i];
			if ((fl & HIDEABLE) == 0) continue;
			int x = i & 15, z = (i >> 4) & 15, y = i >> 8;
			if (((x > 0 ? f[i - 1] : west[y << 4 | z]) & OPAQUE) == 0) continue;
			if (((x < 15 ? f[i + 1] : east[y << 4 | z]) & OPAQUE) == 0) continue;
			if (((z > 0 ? f[i - 16] : north[y << 4 | x]) & OPAQUE) == 0) continue;
			if (((z < 15 ? f[i + 16] : south[y << 4 | x]) & OPAQUE) == 0) continue;
			if (((y > 0 ? f[i - 256] : down[z << 4 | x]) & OPAQUE) == 0) continue;
			if (((y < 15 ? f[i + 256] : up[z << 4 | x]) & OPAQUE) == 0) continue;

			int wy = baseY + y;
			int h = hash(baseX + x, wy, baseZ + z);
			BlockState out;
			if ((h >>> 8) < threshold) {
				BlockState[] fakes = nether ? FAKE_NETHER : wy < 0 ? FAKE_DEEP : FAKE_OVERWORLD;
				out = fakes[(h & 0xFF) % fakes.length];
			} else if ((fl & ORE) != 0) {
				out = nether ? Blocks.NETHERRACK.defaultBlockState() : wy < 0 ? Blocks.DEEPSLATE.defaultBlockState() : Blocks.STONE.defaultBlockState();
			} else {
				continue;
			}
			if (copy == null) copy = section.copy();
			copy.setBlockState(x, y, z, out, false);
		}
		return copy;
	}

	private static @Nullable LevelChunkSection neighbour(ServerLevel level, int cx, int cz, int index) {
		LevelChunk c = level.getChunkSource().getChunkNow(cx, cz);
		return c == null ? null : c.getSections()[index];
	}

	/**
	 * Fills a 16x16 layer with the OPAQUE flag of one face of a neighbouring section.
	 * axis 0 = a y layer (index z*16+x), 1 = a z layer (index y*16+x), 2 = an x layer (index y*16+z).
	 * A missing neighbour inside the world (not loaded yet) counts as see-through, so nothing at a chunk edge is ever
	 * wrongly disguised; above the top or below the bottom of the world counts as solid.
	 */
	private static void face(@Nullable LevelChunkSection n, boolean exists, byte[] out, int axis, int at) {
		if (n == null || n.hasOnlyAir()) {
			java.util.Arrays.fill(out, (byte) (n == null && !exists && axis == 0 ? OPAQUE : 0));
			return;
		}
		for (int a = 0; a < 16; a++) {
			for (int b = 0; b < 16; b++) {
				BlockState s = switch (axis) {
					case 0 -> n.getBlockState(b, at, a);
					case 1 -> n.getBlockState(b, a, at);
					default -> n.getBlockState(at, a, b);
				};
				out[a << 4 | b] = (byte) (s.isSolidRender() ? OPAQUE : 0);
			}
		}
	}

	private static int hash(int x, int y, int z) {
		int h = x * 0x27d4eb2d ^ y * 0x165667b1 ^ z * 0x61c88647 ^ SALT;
		h ^= h >>> 15;
		h *= 0x2c1b3c6d;
		h ^= h >>> 12;
		h *= 0x297a2d39;
		return h ^ h >>> 15;
	}

	/**
	 * A block changed. If it can now be seen through, its neighbours may have been sent disguised: send them for
	 * real, and drop the cached disguise of any neighbouring section it borders.
	 */
	public static void onBlockChanged(ServerLevel level, BlockPos pos, BlockState now) {
		if (!JollyMod.config.antiXray || now.isSolidRender()) return;
		BlockPos.MutableBlockPos n = new BlockPos.MutableBlockPos();
		for (Direction d : Direction.values()) {
			n.setWithOffset(pos, d);
			if (level.isOutsideBuildHeight(n)) continue;
			LevelChunk c = level.getChunkSource().getChunkNow(n.getX() >> 4, n.getZ() >> 4);
			if (c == null) continue;
			LevelChunkSection s = c.getSection(level.getSectionIndex(n.getY()));
			if ((n.getX() >> 4) != (pos.getX() >> 4) || (n.getZ() >> 4) != (pos.getZ() >> 4) || (n.getY() >> 4) != (pos.getY() >> 4))
				((SectionCache) s).jolly$setDisguise(null);
			if ((flags(s.getBlockState(n.getX() & 15, n.getY() & 15, n.getZ() & 15)) & HIDEABLE) != 0)
				level.getChunkSource().blockChanged(n);
		}
	}
}
