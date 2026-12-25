package dev.jolly.test;

import dev.jolly.entity.Sled;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;

import java.util.List;

/** The sled, the Christmas tree and players in VR. */
final class WinterTest {
	private WinterTest() {}

	static boolean run(ClientGameTestContext ctx, String key) {
		if (key == null) return false;
		switch (key) {
			case "sled" -> sled(ctx);
			case "visit" -> visit(ctx);
			case "film_santa" -> film(ctx, key.replace("film", "visit"));
			case "vr", "film_vr", "film_movement", "movement", "movement_mods", "movement_phone", "movement_big", "movement_ice", "movement_record" -> {
				try { // with -Pvivecraft=JAR there is MovementTest instead of VrTest, see build.gradle
					Class.forName("dev.jolly.test." + (key.startsWith("movement") ? "MovementTest" : "VrTest")).getDeclaredMethod("run", ClientGameTestContext.class, String.class).invoke(null, ctx, key);
				} catch (java.lang.reflect.InvocationTargetException e) {
					if (e.getCause() instanceof Error wrong) throw wrong;
					throw new RuntimeException(e.getCause());
				} catch (ReflectiveOperationException e) {
					throw new AssertionError(e);
				}
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	static void check(boolean ok, String wrong) {
		if (!ok) throw new AssertionError(wrong);
	}

	/** A flat stone floor at y 100 with nothing around. */
	static void floor(ClientGameTestContext ctx, TestServerContext server, String mode) {
		server.runCommand("forceload add 80 80 120 150");
		ctx.waitTicks(40);
		for (String c : List.of("gamerule send_command_feedback false", "gamerule spawn_mobs false", "gamerule advance_time false", "gamerule advance_weather false", "difficulty normal", "gamemode " + mode + " @a", "time set noon", "effect give @a night_vision infinite 0 true",
			"fill 85 100 85 115 100 115 stone", "fill 85 101 85 115 118 115 air", "fill 85 100 116 115 100 146 stone", "fill 85 101 116 115 118 146 air", "tp @a 100.5 101 100.5 0 0", "clear @a")) server.runCommand(c);
		ctx.waitTicks(40);
	}

	private static void look(ClientGameTestContext ctx, CameraType type) {
		ctx.runOnClient(mc -> mc.options.setCameraType(type));
		ctx.waitTicks(4);
	}

	private static void sled(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			var server = sp.getServer();
			floor(ctx, server, "survival");
			server.runCommand("fill 85 100 85 115 100 115 snow_block");
			server.runCommand("fill 85 100 116 115 100 146 snow_block");
			double[] went = new double[2];
			for (int i = 0; i < 2; i++) {
				if (i == 1) {
					server.runCommand("fill 85 100 85 115 100 115 stone");
					server.runCommand("fill 85 100 116 115 100 146 stone");
				}
				for (String c : List.of("kill @e[type=jollymod:sled]", "tp @a 100.5 101 90.5 0 0", "summon jollymod:sled 100.5 101 92.5 {Rotation:[0f,0f]}")) server.runCommand(c);
				ctx.waitTicks(20);
				server.runOnServer(s -> {
					var p = s.getPlayerList().getPlayers().getFirst();
					p.startRiding(p.level().getEntitiesOfClass(Sled.class, new AABB(80, 90, 80, 120, 130, 150)).getFirst());
				});
				ctx.waitTicks(10);
				double from = server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().getZ());
				ctx.getInput().holdKey(o -> o.keyUp);
				ctx.waitTicks(18);
				if (i == 0) {
					look(ctx, CameraType.THIRD_PERSON_BACK);
					ctx.takeScreenshot("sled-1-back");
					ctx.getInput().holdKey(o -> o.keyLeft);
					ctx.waitTicks(12);
					ctx.takeScreenshot("sled-2-turn");
					ctx.getInput().releaseKey(o -> o.keyLeft);
				} else ctx.waitTicks(16);
				ctx.getInput().releaseKey(o -> o.keyUp);
				went[i] = server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().getZ()) - from;
				if (i == 0) {
					ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
					ctx.waitTicks(3);
					ctx.takeScreenshot("sled-3-front");
				}
				look(ctx, CameraType.FIRST_PERSON);
			}
			org.slf4j.LoggerFactory.getLogger("winter").info("SLED snow {} stone {}", went[0], went[1]);
			ctx.takeScreenshot("sled-4-first");
			check(went[0] > 14 && went[0] > went[1] * 2.5, "on snow it went " + went[0] + ", on stone " + went[1]);
			ctx.getInput().holdKey(o -> o.keyShift);
			ctx.waitTicks(5);
			ctx.getInput().releaseKey(o -> o.keyShift);
			check(server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().getVehicle() == null), "cannot get off");
		}
	}

	// ---------- Calora ----------

	private static ServerPlayer me(net.minecraft.server.MinecraftServer s) {
		return s.getPlayerList().getPlayers().getFirst();
	}

	private static void go(TestServerContext server, BlockPos at, float yaw, float pitch) {
		server.runCommand("execute in jollymod:calora run tp @a " + (at.getX() + 0.5) + " " + at.getY() + " " + (at.getZ() + 0.5) + " " + yaw + " " + pitch);
	}

	private static dev.jolly.client.phone.PhoneScreen ctx2;

	/** A room to sleep in: the tree at 100 100 100 with its front to the south, the bed west of it. */
	static void bedroom(net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext server) {
		for (String c : List.of("fill 94 99 97 106 105 107 spruce_planks", "fill 95 100 98 105 103 106 air", "fill 95 104 98 105 104 106 dark_oak_planks",
			"fill 94 100 97 94 103 97 spruce_log", "fill 106 100 97 106 103 97 spruce_log", "fill 95 100 98 105 103 98 stripped_spruce_wood", "fill 95 100 99 95 103 106 stripped_spruce_wood",
			"fill 96 101 98 97 102 98 glass_pane[east=true,west=true]", "fill 95 101 102 95 102 103 glass_pane[north=true,south=true]", "fill 102 100 98 104 103 98 bricks", "setblock 103 100 98 campfire", "setblock 103 101 98 air",
			"fill 102 102 99 104 102 99 spruce_slab[type=top]", "setblock 102 103 99 red_candle[candles=3,lit=true]", "setblock 104 103 99 potted_red_tulip", "fill 98 100 101 102 100 103 red_carpet", "fill 99 100 102 101 100 102 white_carpet",
			"setblock 97 100 101 red_bed[part=foot,facing=north]", "setblock 97 100 100 red_bed[part=head,facing=north]", "setblock 96 100 100 barrel", "setblock 96 101 100 lantern", "setblock 105 100 99 bookshelf", "setblock 105 101 99 bookshelf",
			"setblock 104 100 105 lantern", "setblock 98 103 105 lantern[hanging=true]", "setblock 104 103 103 lantern[hanging=true]", "fill 96 101 97 97 102 97 air", "fill 94 101 102 94 102 103 air",
			"fill 85 100 85 93 100 115 grass_block", "fill 94 100 85 115 100 96 grass_block", "place feature minecraft:spruce 90 101 100", "place feature minecraft:spruce 88 101 104", "place feature minecraft:spruce 97 101 91",
			"place feature minecraft:spruce 94 101 89", "fill 85 101 85 93 101 115 snow replace air", "fill 94 101 85 115 101 96 snow replace air", "setblock 100 100 100 jollymod:christmas_tree[facing=south]")) server.runCommand(c);
	}

	static void sleep(net.minecraft.server.level.ServerPlayer p) {
		BlockPos bed = new BlockPos(97, 100, 100);
		var state = p.level().getBlockState(bed);
		var block = (net.minecraft.world.level.block.AbstractBedBlock) state.getBlock();
		var problem = p.startSleepInBed(block, state, block.getBedRule(p.level(), bed), bed).left();
		check(problem.isEmpty(), "no sleep: " + problem);
	}

	/** Asleep beside a tree: Santa comes, the night waits for him, his presents are there; only once a night. */
	private static void visit(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			var server = sp.getServer();
			floor(ctx, server, "survival");
			bedroom(server);
			server.runCommand("effect clear @a");
			server.runCommand("gamerule advance_time true");
			{
				String who = "visit_santa";
				server.runCommand("time set 18000");
				server.runCommand("tp @a 98.5 100 101.5 0 20");
				ctx.waitTicks(30);
				server.runOnServer(s -> {
					sleep(me(s));
				});
				var clip = dev.jolly.feature.Clip.of(who);
				int at = -dev.jolly.feature.Visits.EYES;
				var marks = List.of("land", "hush", "tiptoe1", "rummage", "pop", "put", "land1", "hoho", "off");
				for (String m : marks) {
					int to = Math.round(clip.mark(m) * 20) + 5;
					if (to > at) ctx.waitTicks(to - at);
					at = Math.max(at, to) + 1;
					ctx.takeScreenshot("visit-" + "1-" + (char) ('a' + marks.indexOf(m)) + "-" + m);
					check(server.computeOnServer(s -> me(s).isSleeping()), "awake at " + m);
				}
				ctx.waitTicks(Math.round(clip.seconds * 20) - at + 45);
				server.runOnServer(s -> check(!me(s).isSleeping(), "the night does not end"));
				check(ctx.computeOnClient(mc -> !dev.jolly.client.Visit.on()), "the picture stays");
				server.runCommand("tp @a 100.5 100 103.8 180 30");
				ctx.waitTicks(5);
				ctx.takeScreenshot("visit-" + "1" + "-z-presents");
				server.runOnServer(s -> {
					int n = 0;
					for (BlockPos b : BlockPos.betweenClosed(97, 100, 98, 103, 100, 104)) if (me(s).level().getBlockState(b).getBlock() instanceof dev.jolly.block.PresentBlock) {
						n++;
						me(s).level().removeBlock(b, false);
					}
					check(n == 3, n + " presents");
				});
			}
		}
	}

	/** Films build/film/NAME.mp4 without sound, sixty pictures a second; before each tick and, on the client, before each picture (at how many ticks) something can happen. */
	static java.nio.file.Path record(ClientGameTestContext ctx, String name, int ticks, java.util.function.IntConsumer before, java.util.function.DoubleConsumer frame) throws Exception {
		java.nio.file.Path dir = java.nio.file.Files.createDirectories(java.nio.file.Path.of("../../film").toAbsolutePath().normalize());
		var size = ctx.computeOnClient(mc -> new int[] {mc.getWindow().getWidth(), mc.getWindow().getHeight()});
		var ffmpeg = new ProcessBuilder("ffmpeg", "-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "rgba", "-s", size[0] + "x" + size[1], "-r", "60", "-i", "-",
			"-c:v", "libx264", "-preset", "veryfast", "-crf", "17", "-pix_fmt", "yuv420p", dir.resolve(name + ".mp4").toString()).redirectOutput(ProcessBuilder.Redirect.INHERIT).redirectError(ProcessBuilder.Redirect.INHERIT).start();
		var out = new java.io.BufferedOutputStream(ffmpeg.getOutputStream(), 1 << 20);
		int[] done = {0};
		for (int i = 0; i < ticks; i++) {
			int tick = i;
			before.accept(i);
			ctx.runOnClient(mc -> {
				mc.gui.toastManager().clear();
				mc.gui.hud.getChat().clearMessages(false);
				for (int k = 0; k < 3; k++) {
					float part = k / 3F;
					var time = new net.minecraft.client.DeltaTracker() {
						@Override public float getGameTimeDeltaTicks() { return 1 / 3F; }
						@Override public float getGameTimeDeltaPartialTick(boolean ignoreFrozen) { return part; }
						@Override public float getRealtimeDeltaTicks() { return 1 / 3F; }
					};
					frame.accept(tick + part);
					mc.gameRenderer.update(time);
					mc.gameRenderer.extract(time, true);
					mc.gameRenderer.render();
					com.mojang.blaze3d.systems.RenderSystem.getDevice().createCommandEncoder().submit();
					net.minecraft.client.Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), image -> {
						try (image) {
							int[] pixels = image.getPixelsABGR();
							var bytes = java.nio.ByteBuffer.allocate(pixels.length * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN);
							bytes.asIntBuffer().put(pixels);
							out.write(bytes.array());
						} catch (java.io.IOException e) {
							throw new java.io.UncheckedIOException(e);
						}
						done[0]++;
					});
				}
			});
			ctx.waitTick();
		}
		for (int i = 0; i < 100 && done[0] < ticks * 3; i++) ctx.waitTick();
		check(done[0] == ticks * 3, done[0] + " pictures of " + ticks * 3);
		out.close();
		check(ffmpeg.waitFor() == 0, "ffmpeg failed");
		return dir;
	}

	/** Films a whole visit, sixty pictures a second, from going to bed to the presents in the morning: build/film/NAME.mp4 without sound, and beside it which sound belongs where (NAME.txt), for tools/film_sound.py. */
	private static void film(ClientGameTestContext ctx, String who) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			var server = sp.getServer();
			floor(ctx, server, "survival");
			bedroom(server);
			for (String c : List.of("effect clear @a", "gamerule show_advancement_messages false", "gamerule advance_time true", "time set 18000", "tp @a 99.9 100 103.4 163 9")) server.runCommand(c);
			ctx.runOnClient(mc -> {
				mc.options.fov().set(70);
				mc.getWindow().setWindowed(1920, 1080);
			});
			ctx.waitTicks(80);
			var clip = dev.jolly.feature.Clip.of(who);
			int bed = 24, ticks = bed + dev.jolly.feature.Visits.EYES + Math.round(clip.seconds * 20) + 85;
			double[] start = {-1};
			var now = dev.jolly.client.Visit.class.getDeclaredField("now");
			now.setAccessible(true);
			java.nio.file.Path dir = record(ctx, who, ticks, i -> {
				if (i == bed) server.runOnServer(s -> sleep(me(s)));
				if (i == ticks - 75) server.runCommand("tp @a 100.5 100 103.8 180 26");
			}, t -> {
				try {
					if (start[0] < 0 && dev.jolly.client.Visit.on()) start[0] = Math.floor(t) / 20 - now.getFloat(null);
				} catch (IllegalAccessException e) {
					throw new RuntimeException(e);
				}
			});
			var lines = new java.util.ArrayList<String>();
			for (var c : dev.jolly.client.Visit.CUES) if (c.clip().equals(who)) lines.add(String.format(java.util.Locale.ROOT, "%.3f %s %.2f %.2f", start[0] + Math.round(clip.mark(c.mark()) * 20) / 20.0, c.sound().location(), c.loud(), c.pitch()));
			java.nio.file.Files.write(dir.resolve(who + ".txt"), lines);
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
	}
}
