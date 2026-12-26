package dev.jolly.test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.levelgen.Heightmap;

/** The land of new worlds has high mountains and caverns one can walk about in. */
final class LandTest {
	private LandTest() {}

	/** Columns 8 blocks apart over 384 x 384 blocks: the caverns are looked for in there. */
	private static final int N = 48, STEP = 8, LOW = -56;

	static void run(ClientGameTestContext ctx) {
		String seed = java.util.Objects.requireNonNullElse(System.getenv("JOLLY_TEST_SEED"), "jolly");
		try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
			s.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
			s.setSeed(seed);
		}).create()) {
			var server = sp.getServer();
			for (String c : List.of("gamerule advance_time false", "gamerule advance_weather false", "gamerule spawn_mobs false", "gamerule send_command_feedback false", "time set 3000")) server.runCommand(c);
			BlockPos[] spots = server.computeOnServer(s -> {
				ServerLevel level = s.overworld();
				var gen = level.getChunkSource().getGenerator();
				var random = level.getChunkSource().randomState();
				var resolver = gen.getBiomeSource().createUncachedResolver(random);
				int[] heights = new int[80 * 80];
				BlockPos top = BlockPos.ZERO;
				Map<String, Integer> biomes = new TreeMap<>();
				for (int i = 0; i < heights.length; i++) { // 8 x 8 km
					int x = (i % 80 - 40) * 100, z = (i / 80 - 40) * 100;
					heights[i] = gen.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, random);
					if (heights[i] > top.getY()) top = new BlockPos(x, heights[i], z);
					biomes.merge(resolver.getNoiseBiome(x >> 2, heights[i] >> 2, z >> 2).getRegisteredName().replace("minecraft:", ""), 1, Integer::sum);
				}
				Arrays.sort(heights);
				double high = Arrays.stream(heights).filter(h -> h > 130).count() / (double) heights.length, sea = Arrays.stream(heights).filter(h -> h <= 63).count() / (double) heights.length;
				System.out.printf("(winter) land: highest %d, median %d, 90%% below %d, above y 130: %.0f%%, sea: %.0f%%%n", top.getY(), heights[heights.length / 2], heights[heights.length * 9 / 10], high * 100, sea * 100);
				System.out.println("(winter) biomes " + biomes);

				boolean[][] air = new boolean[N * N][];
				long open = 0, all = 0, wet = 0;
				for (int i = 0; i < N * N; i++) {
					int x = top.getX() + (i % N - N / 2) * STEP, z = top.getZ() + (i / N - N / 2) * STEP;
					NoiseColumn c = gen.getBaseColumn(x, z, level, random);
					int ground = Math.min(240, gen.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, random) - 8);
					air[i] = new boolean[300];
					for (int y = LOW; y < ground; y++) {
						all++;
						if (c.getBlock(y).isAir()) {
							air[i][y - LOW] = true;
							open++;
						} else if (!c.getBlock(y).getFluidState().isEmpty()) wet++;
					}
				}
				// the biggest ball of air: how far it is to the next rock
				List<BlockPos> halls = new ArrayList<>();
				double most = 0;
				int big = 0;
				for (int cx = 5; cx < N - 5; cx++) for (int cz = 5; cz < N - 5; cz++) for (int y = 6; y < 290; y += 4) {
					if (!air[cz * N + cx][y]) continue;
					double r = 40;
					for (int dx = -5; dx <= 5; dx++) for (int dz = -5; dz <= 5; dz++) {
						double flat = Math.hypot(dx, dz) * STEP;
						for (int dy = 0; dy * dy + flat * flat < r * r; dy++) {
							boolean[] col = air[(cz + dz) * N + cx + dx];
							if (y - dy < 0 || !col[y - dy] || y + dy >= 300 || !col[y + dy]) r = Math.hypot(dy, flat);
						}
					}
					if (r >= 12) big++;
					if (r > most) {
						most = r;
						halls.addFirst(new BlockPos(top.getX() + (cx - N / 2) * STEP, y + LOW, top.getZ() + (cz - N / 2) * STEP));
					}
				}
				BlockPos hall = halls.getFirst();
				System.out.println("(winter) biome in the cavern " + resolver.getNoiseBiome(hall.getX() >> 2, hall.getY() >> 2, hall.getZ() >> 2).getRegisteredName());
				System.out.printf("(winter) caves: %.1f%% air, %.1f%% water or lava, widest room %.0f blocks from its middle to the rock at %s, %d places with 12 or more%n", 100.0 * open / all, 100.0 * wet / all, most, halls.isEmpty() ? null : halls.getFirst(), big);
				WinterTest.check(top.getY() > 220 && high > 0.06, "no mountains");
				WinterTest.check(most >= 14, "no caverns");
				return new BlockPos[] {top, halls.getFirst()};
			});
			server.runCommand("gamemode spectator @a");
			ctx.runOnClient(mc -> {
				mc.options.renderDistance().set(20);
			});
			BlockPos top = spots[0], hall = spots[1];
			int[][] from = {{-120, -100}, {20, 150}};
			for (int i = 0; i < from.length; i++) {
int x = top.getX() + from[i][0], z = top.getZ() + from[i][1];
				int y = server.computeOnServer(sv -> sv.overworld().getChunk(x >> 4, z >> 4).getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15)) + 12;
				server.runCommand("tp @a " + x + " " + y + " " + z + " facing " + top.getX() + " " + (top.getY() - 50) + " " + top.getZ());
				ctx.waitTicks(i == 0 ? 500 : 300);
				ctx.takeScreenshot("land_mountain_" + i);
			}
			server.runCommand("effect give @a night_vision infinite 0 true");
			for (int yaw : new int[] {0, 120, 240}) {
				server.runCommand("tp @a " + hall.getX() + " " + hall.getY() + " " + hall.getZ() + " " + yaw + " 10");
				ctx.waitTicks(yaw == 0 ? 250 : 30);
				ctx.takeScreenshot("land_cavern_" + yaw);
			}
		}
	}

	private static TestSingleplayerContext world(ClientGameTestContext ctx) {
		var sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
			s.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
			s.setSeed(java.util.Objects.requireNonNullElse(System.getenv("JOLLY_TEST_SEED"), "jolly"));
		}).create();
		for (String c : List.of("gamerule spawn_mobs false", "gamerule send_command_feedback false", "gamemode spectator @a", "effect give @a night_vision infinite 0 true")) sp.getServer().runCommand(c);
		ctx.runOnClient(mc -> mc.options.renderDistance().set(16));
		return sp;
	}

	private static void look(ClientGameTestContext ctx, TestSingleplayerContext sp, String dimension, BlockPos from, BlockPos at, String name) {
		sp.getServer().runCommand("execute in minecraft:" + dimension + " run tp @a " + from.getX() + " " + from.getY() + " " + from.getZ() + " facing " + at.getX() + " " + at.getY() + " " + at.getZ());
		ctx.waitTicks(240);
		ctx.takeScreenshot(name);
	}

	/** Where the nearest one is, and how it looks. */
	private static void structure(ClientGameTestContext ctx, TestSingleplayerContext sp, net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension, BlockPos near, String name) {
		BlockPos[] box = sp.getServer().computeOnServer(s -> {
			ServerLevel level = s.getLevel(dimension);
			var structure = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE).getOrThrow(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.STRUCTURE, dev.jolly.JollyMod.id(name)));
			var hit = level.getChunkSource().getGenerator().findNearestMapStructure(level, net.minecraft.core.HolderSet.direct(structure), near, 30, false);
			WinterTest.check(hit != null, "no " + name);
			BlockPos at = hit.getFirst();
			var b = level.getChunk(at.getX() >> 4, at.getZ() >> 4).getStartForStructure(structure.value()).getBoundingBox();
			System.out.println("(winter) " + name + " " + b + ", " + (int) Math.sqrt(near.distSqr(at)) + " blocks away");
			return new BlockPos[] {b.getCenter(), new BlockPos(b.maxX() + 5, b.maxY() - 4, b.maxZ() + 5), new BlockPos(b.minX(), b.minY(), b.minZ()), new BlockPos(b.maxX(), b.maxY(), b.maxZ())};
		});
		look(ctx, sp, dimension.identifier().getPath(), box[1], box[0], name);
		String inside = sp.getServer().computeOnServer(s -> { // chests with something in them
			ServerLevel level = s.getLevel(dimension);
			int chests = 0, blocks = 0;
			for (BlockPos p : BlockPos.betweenClosed(box[2], box[3])) {
				if (level.getBlockEntity(p) instanceof net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity c && c.getLootTable() != null) chests++;
				if (level.getBlockState(p).is(net.minecraft.world.level.block.Blocks.STRUCTURE_BLOCK) || level.getBlockState(p).is(net.minecraft.world.level.block.Blocks.JIGSAW)) blocks++;
			}
			return chests + " chests, " + blocks + " blocks left over";
		});
		System.out.println("(winter) " + name + ": " + inside);
		WinterTest.check(inside.endsWith(" 0 blocks left over"), inside);
	}

	/** Lava seas, height of the rooms, how much of the area one gets to on foot; and the highest room. Four seeds, because each has its own luck. */
	private static double[] walk(ServerLevel level, net.minecraft.core.Holder<net.minecraft.world.level.levelgen.NoiseGeneratorSettings> settings, String name) {
		var gen = new net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator(level.getChunkSource().getGenerator().getBiomeSource(), settings);
		int n = 144, places = 32;
		double lava = 0, tall = 0, reach = 0;
		for (int place = 0; place < places; place++) {
			var random = net.minecraft.world.level.levelgen.RandomState.create(level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.NOISE), place % 4, settings.value());
			int ox = place * 1700 + 100, oz = place * place * -900;
			boolean[][] floor = new boolean[n * n][128];
			int[] wet = new int[n * n], room = new int[n * n];
			java.util.stream.IntStream.range(0, n * n).parallel().forEach(i -> {
				NoiseColumn c = gen.getBaseColumn(ox + i % n, oz + i / n, level, random);
				if (c.getBlock(31).is(net.minecraft.world.level.block.Blocks.LAVA) && c.getBlock(32).isAir()) wet[i] = 1;
				for (int y = 32, free = 0; y < 120; y++) {
					free = c.getBlock(y).isAir() ? free + 1 : 0;
					if (free == 2 && c.getBlock(y - 2).isSolid()) floor[i][y - 1] = true;
					room[i] = Math.max(room[i], free);
				}
			});
			lava += Arrays.stream(wet).average().orElse(0) / places;
			tall += Arrays.stream(room).average().orElse(0) / places;
			double all = 0, squares = 0; // the pieces of ground one can walk about on: one block up, three down
			var todo = new java.util.ArrayDeque<int[]>();
			for (int i = 0; i < n * n; i++) for (int y = 32; y < 120; y++) if (floor[i][y]) {
				double size = 0;
				floor[i][y] = false;
				todo.add(new int[] {i, y});
				while (!todo.isEmpty()) {
					int[] p = todo.poll();
					size++;
					for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
						int x = p[0] % n + d[0], z = p[0] / n + d[1];
						if (x < 0 || z < 0 || x >= n || z >= n) continue;
						for (int up = 1; up >= -3; up--) if (p[1] + up >= 0 && floor[z * n + x][p[1] + up]) {
							floor[z * n + x][p[1] + up] = false;
							todo.add(new int[] {z * n + x, p[1] + up});
						}
					}
				}
				all += size;
				squares += size * size;
			}
			if (all > 0) reach += squares / all / (n * n * places);
		}
		System.out.printf("(winter) nether, %s: lava %.0f%%, rooms %.0f high, on foot one gets to %.0f%% of the area%n", name, lava * 100, tall, reach * 100);
		return new double[] {lava, tall, reach};
	}

	/** One gets further on foot than in the game's own Nether, the rooms are higher, and there are still lava seas. */
	static void nether(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = world(ctx)) {
			sp.getServer().runOnServer(s -> {
				ServerLevel level = s.getLevel(net.minecraft.world.level.Level.NETHER);
				var key = net.minecraft.world.level.levelgen.NoiseGeneratorSettings.NETHER;
				var registry = net.minecraft.core.registries.Registries.NOISE_SETTINGS;
				double[] game = walk(level, net.minecraft.data.registries.VanillaRegistries.createWorldLookup().lookupOrThrow(registry).getOrThrow(key), "the game's own");
				double[] ours = walk(level, level.registryAccess().lookupOrThrow(registry).getOrThrow(key), "ours");
				WinterTest.check(ours[2] > game[2] * 1.25 && ours[1] > game[1] + 8, "the Nether is as narrow as ever");
				WinterTest.check(ours[0] > 0.12 && ours[0] < game[0], "the lava seas are gone, or bigger");
			});
			BlockPos from = new BlockPos(100, 75, 0);
			for (int i = 0; i < 3; i++) look(ctx, sp, "the_nether", from, from.offset(new int[] {20, -20, 0}[i], -8, new int[] {0, 14, -20}[i]), "nether_hall_" + i);
			structure(ctx, sp, net.minecraft.world.level.Level.NETHER, from, "bastion_tower");
		}
	}

	/** Hills, caves and more islands far out; the dragon's island and the void around it as ever. */
	static void end(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = world(ctx)) {
			BlockPos[] spots = sp.getServer().computeOnServer(s -> {
				ServerLevel level = s.getLevel(net.minecraft.world.level.Level.END);
				var gen = level.getChunkSource().getGenerator();
				var random = level.getChunkSource().randomState();
				int n = 128, step = 16;
				int[] top = new int[n * n], air = new int[n * n], rock = new int[n * n];
				int[] room = new int[n * n], at = new int[n * n];
				java.util.stream.IntStream.range(0, n * n).parallel().forEach(i -> {
					NoiseColumn c = gen.getBaseColumn(1200 + i % n * step, 1200 + i / n * step, level, random);
					int free = 0;
					boolean under = false;
					for (int y = 127; y > 0; y--) {
						if (!c.getBlock(y).isAir()) {
							if (!under) top[i] = y;
							else if (free > 0) {
								air[i] += free;
								if (free > room[i]) at[i] = y + (room[i] = free) / 2;
							}
							under = true;
							free = 0;
							rock[i]++;
						} else free++;
					}
				});
				int high = 0, deep = 0;
				for (int i = 0; i < n * n; i++) {
					if (top[i] > top[high]) high = i;
					if (room[i] > room[deep]) deep = i;
				}
				int[] land = Arrays.stream(top).filter(y -> y > 0).sorted().toArray();
				System.out.printf("(winter) end: land %.0f%%, height %d in the middle, 10%% above %d, highest %d, caves %.0f%% of the islands, %d high at most%n", 100.0 * land.length / top.length, land[land.length / 2],
					land[land.length * 9 / 10], top[high], 100.0 * Arrays.stream(air).sum() / (Arrays.stream(air).sum() + Arrays.stream(rock).sum()), room[deep]);
				long[] mid = new long[2]; // the dragon's island: its shape, and nothing between 300 and 900 blocks from the middle
				for (int x = -144; x <= 144; x += 6) for (int z = -144; z <= 144; z += 6) mid[0] = mid[0] * 31 + gen.getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, level, random);
				for (int a = 0; a < 720; a++) for (int r = 300; r <= 900; r += 60) mid[1] += gen.getBaseHeight((int) (r * Math.cos(a)), (int) (r * Math.sin(a)), Heightmap.Types.WORLD_SURFACE_WG, level, random);
				System.out.println("(winter) end: the dragon's island " + mid[0] + ", land in the ring around it " + mid[1]);
				WinterTest.check(mid[1] == 0, "one can walk from the dragon's island to the others");
				if (System.getenv("JOLLY_TEST_SEED") == null) {
					WinterTest.check(mid[0] == 6546279590967837817L, "the dragon's island is not the game's own any more");
					WinterTest.check(land[land.length * 9 / 10] > 64 && room[deep] > 20, "no hills or caves in the End");
				}
				return new BlockPos[] {new BlockPos(1200 + high % n * step, top[high], 1200 + high / n * step), new BlockPos(1200 + deep % n * step, at[deep], 1200 + deep / n * step)};
			});
			look(ctx, sp, "the_end", spots[0].offset(70, 25, 70), spots[0].offset(0, -15, 0), "end_hills");
			look(ctx, sp, "the_end", spots[0].offset(-20, 110, -160), spots[0].offset(0, -40, 0), "end_above");
			look(ctx, sp, "the_end", spots[1], spots[1].offset(20, -4, 5), "end_cave");
			structure(ctx, sp, net.minecraft.world.level.Level.END, spots[0], "end_house");
		}
	}

	/** A copy of a world from an older version (JOLLY_TEST_SAVE) opens: its old land is there, and new land joins it. */
	static void old(ClientGameTestContext ctx) {
		java.nio.file.Path from = java.nio.file.Path.of(System.getenv("JOLLY_TEST_SAVE")), to = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("saves/old");
		try (var all = java.nio.file.Files.walk(from)) {
			for (var f : (Iterable<java.nio.file.Path>) all::iterator) {
				var t = to.resolve(from.relativize(f).toString());
				if (java.nio.file.Files.isDirectory(f)) java.nio.file.Files.createDirectories(t);
				else if (!f.endsWith("session.lock")) java.nio.file.Files.copy(f, t, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
			}
		} catch (java.io.IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
		ctx.runOnClient(mc -> mc.createWorldOpenFlows().openWorld("old", () -> System.out.println("(winter) old world: cancelled")));
		for (int i = 0; i < 60 && ctx.computeOnClient(mc -> mc.player == null); i++) {
			ctx.waitTicks(10);
			ctx.runOnClient(mc -> { // the game asks because blocks and creatures are gone; this is a copy
				if (mc.gui.screen() != null) for (var c : mc.gui.screen().children())
					if (c instanceof net.minecraft.client.gui.components.Button b && b.getMessage().getString().startsWith("I Know What")) b.onPress(new net.minecraft.client.input.MouseButtonEvent(0, 0, new net.minecraft.client.input.MouseButtonInfo(0, 0)));
			});
			if (i % 10 == 9) ctx.takeScreenshot("old_wait_" + i);
		}
		WinterTest.check(ctx.computeOnClient(mc -> mc.player != null), "the old world does not open");
		ctx.waitTicks(200);
		ctx.takeScreenshot("old_world");
		System.out.println("(winter) old world: " + ctx.computeOnClient(mc -> mc.player.position() + " in " + mc.level.dimension().identifier() + ", " + mc.level.getBiome(mc.player.blockPosition()).getRegisteredName() + ", generator " + mc.getSingleplayerServer().overworld().getChunkSource().getGenerator().getBiomeSource().getClass().getSimpleName()));
		ctx.runOnClient(mc -> mc.disconnectFromWorld(net.minecraft.network.chat.Component.empty()));
		ctx.waitTicks(20);
		ctx.setScreen(net.minecraft.client.gui.screens.TitleScreen::new);
	}
}
