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
