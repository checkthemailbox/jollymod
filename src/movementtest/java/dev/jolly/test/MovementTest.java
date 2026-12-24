package dev.jolly.test;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.vivecraft.client_vr.ClientDataHolderVR;
import org.vivecraft.client_vr.VRState;
import org.vivecraft.client_vr.provider.nullvr.NullVR;
import org.vivecraft.client_vr.settings.VRSettings;


/** Our fork of Vivecraft with Jolly Mod, for real: only the headset is made up, its hands are moved from here. Everything is in metres in the room, facing -z. */
final class MovementTest {
	private MovementTest() {}

	/** Where the ground is in the room of somebody who stands upright (their eyes are 1.62 high and 0.92 above it). */
	private static final float GROUND = 0.70F;
	private static final int RIGHT = 0, LEFT = 1, HEAD = 2;

	static void run(ClientGameTestContext ctx, String key) {
		headset(ctx);
		switch (key) {
			case "movement" -> moves(ctx);
			case "movement_mods" -> plays(ctx);
			case "movement_record" -> record(ctx);
			default -> throw new AssertionError(key);
		}
	}

	private static void headset(ClientGameTestContext ctx) {
		ctx.runOnClient(mc -> {
			VRSettings s = ClientDataHolderVR.getInstance().vrSettings;
			s.stereoProviderPluginID = VRSettings.VRProvider.NULLVR;
			s.disableGarbageCollectorMessage = true;
			s.vrEnabled = VRState.VR_ENABLED = true;
		});
		for (int i = 0; i < 100 && !ctx.computeOnClient(mc -> VRState.VR_RUNNING); i++) ctx.waitTick();
		WinterTest.check(ctx.computeOnClient(mc -> VRState.VR_RUNNING), "VR does not start");
		ctx.runOnClient(mc -> ClientDataHolderVR.getInstance().vrSettings.seated = false); // it sits down when there is no headset
		rest();
	}

	// ---------- the headset ----------

	private static void put(int part, float x, float y, float z, Quaternionf turn) {
		try {
			var offsets = NullVR.class.getDeclaredField("deviceOffsets");
			var turns = NullVR.class.getDeclaredField("deviceRotations");
			offsets.setAccessible(true);
			turns.setAccessible(true);
			((Vector3f[]) offsets.get(NullVR.get()))[part].set(x, y, z);
			((Quaternionf[]) turns.get(NullVR.get()))[part].set(turn);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	/** side: 1 right, -1 left. */
	private static void hand(int side, float x, float y, float z, float dx, float dy, float dz) {
		put(side > 0 ? RIGHT : LEFT, side * x, y, z, new Quaternionf().rotationTo(new Vector3f(0, 0, -1), new Vector3f(side * dx, dy, dz).normalize()));
	}

	private static void hands(float x, float y, float z) {
		hand(1, x, y, z, 0, -0.6F, -1);
		hand(-1, x, y, z, 0, -0.6F, -1);
	}

	/** Standing upright, the hands in front of the chest, off the ground. */
	private static void rest() {
		put(HEAD, 0, 1.62F, 0, new Quaternionf());
		hands(0.3F, 1.2F, -0.3F);
	}

	// ---------- the player ----------

	private static Vec3 at(ClientGameTestContext ctx) {
		return ctx.computeOnClient(mc -> mc.player.position());
	}

	private static Block block(ClientGameTestContext ctx, int x, int y, int z) {
		return ctx.computeOnClient(mc -> mc.level.getBlockState(new BlockPos(x, y, z)).getBlock());
	}

	private static void go(ClientGameTestContext ctx, TestServerContext server, double x, double y, double z) {
		rest();
		server.runCommand("tp @a " + x + " " + y + " " + z);
		ctx.waitTicks(15);
	}

	/** Both hands go down in front and are pushed down and back within that many ticks, then up again. */
	private static void leap(ClientGameTestContext ctx, int ticks, float down, float back) {
		hands(0.3F, GROUND - 0.02F, -0.35F);
		ctx.waitTicks(2);
		for (int i = 1; i <= ticks; i++) {
			hands(0.3F, GROUND - 0.02F - down * i / ticks, -0.35F + back * i / ticks);
			ctx.waitTick();
		}
		rest();
	}

	private static void moves(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			var server = sp.getServer();
			WinterTest.floor(ctx, server, "survival");
			go(ctx, server, 100.5, 101, 130.5);

			// the head is a body's length above the ground, and nothing moves by itself
			double eyes = eyes(ctx);
			WinterTest.check(Math.abs(eyes - 0.92) < 0.02, "the eyes are " + eyes + " above the ground");
			ctx.takeScreenshot("movement_view"); // the picture itself moves the room for a tick
			Vec3 from = at(ctx);
			ctx.waitTicks(20);
			WinterTest.check(at(ctx).distanceTo(from) < 0.01, "moved without touching anything");

			// no legs: the keys for walking and jumping do nothing
			ctx.getInput().holdKey(o -> o.keyUp);
			ctx.getInput().holdKey(o -> o.keyJump);
			ctx.waitTicks(20);
			ctx.getInput().releaseKey(o -> o.keyUp);
			ctx.getInput().releaseKey(o -> o.keyJump);
			WinterTest.check(at(ctx).distanceTo(from) < 0.01, "walked to " + at(ctx));

			// pulls themselves along the ground
			hands(0.3F, GROUND - 0.02F, -0.5F);
			ctx.waitTicks(2);
			for (int i = 1; i <= 20; i++) {
				hands(0.3F, GROUND - 0.02F, -0.5F + 0.6F * i / 20);
				ctx.waitTick();
			}
			double pulled = from.z - at(ctx).z;
			System.out.println("(winter) pulled " + pulled);
			WinterTest.check(pulled > 0.5 && pulled < 0.7, "pulled themselves " + pulled + " blocks instead of 0.6");
			rest();
			ctx.waitTicks(10);

			// leaps
			from = at(ctx);
			leap(ctx, 3, 0.4F, 0.35F);
			double top = 0;
			for (int i = 0; i < 60; i++) {
				ctx.waitTick();
				top = Math.max(top, at(ctx).y - from.y);
			}
			double far = from.z - at(ctx).z;
			System.out.println("(winter) leapt " + far + " far, " + top + " high");
			WinterTest.check(top > 1.1 && top < 4 && far > 3 && far < 9, "leapt " + far + " far and " + top + " high");

			// climbs a wall, hand over hand, and hangs on it for a moment only
			server.runCommand("fill 97 101 126 103 112 126 bricks");
			go(ctx, server, 100.5, 101, 127.35);
			top = 0;
			for (int grip = 0; grip < 16; grip++) {
				int side = grip % 2 == 0 ? 1 : -1;
				hand(-side, 0.3F, 1.7F, -0.1F, 0, 0.3F, -1);
				for (int i = 0; i <= 5; i++) {
					hand(side, 0.25F, 1.85F - 0.7F * i / 5, -0.6F + 0.2F * i / 5, 0, 0.5F, -1); // up, and towards the wall
					ctx.waitTick();
					top = Math.max(top, at(ctx).y - 101);
				}
			}
			System.out.println("(winter) climbed " + top);
			WinterTest.check(top > 5, "climbed only " + top + " blocks");
			ctx.waitTicks(60);
			WinterTest.check(at(ctx).y < 101.01, "still hangs on the wall");

			// Jolly Mod sends the pose, and the fork tells the server, which tells everybody
			var me = ctx.computeOnClient(mc -> mc.player.getUUID());
			WinterTest.check(dev.jolly.feature.VrRelay.heard(me), "Jolly Mod does not send the movements");
			WinterTest.check(org.vivecraft.client_vr.gameplay.trackers.JollyMovementTracker.OTHERS.contains(me), "nobody was told about the legs");
			rest();
			ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
			ctx.waitTicks(5);
			ctx.takeScreenshot("movement_behind");
			ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));

			// with legs again
			ctx.runOnClient(mc -> ClientDataHolderVR.getInstance().vrSettings.jollyMovement = false);
			ctx.waitTicks(10);
			WinterTest.check(!org.vivecraft.client_vr.gameplay.trackers.JollyMovementTracker.OTHERS.contains(me), "nobody was told that the legs are back");
			WinterTest.check(eyes(ctx) > 1.6, "still low with legs");
		}
	}

	private static double eyes(ClientGameTestContext ctx) {
		return ctx.computeOnClient(mc -> ClientDataHolderVR.getInstance().vrPlayer.vrdata_world_post.hmd.getPosition().y - mc.player.getY());
	}

	// ---------- everything else ----------

	private static void give(TestServerContext server, String main) {
		server.runCommand("item replace entity @a weapon.mainhand with " + main);
	}

	/** Swings the right hand at what is in front, five metres a second. */
	private static void swing(ClientGameTestContext ctx, float y) {
		for (int i = 0; i < 4; i++) {
			hand(1, 0, y, -0.05F - 0.25F * i, 0, 0, -1);
			ctx.waitTick();
		}
		for (int i = 3; i >= 0; i--) {
			hand(1, 0, y, -0.05F - 0.25F * i, 0, 0, -1);
			ctx.waitTick();
		}
	}

	private static void plays(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			var server = sp.getServer();
			WinterTest.floor(ctx, server, "survival");

			// mining with the trigger, the hand points at the block
			server.runCommand("fill 98 101 126 102 104 126 stone");
			give(server, "diamond_pickaxe");
			go(ctx, server, 100.5, 101, 128.5);
			hand(1, 0, 1.4F, -0.3F, 0, 0, -1);
			ctx.waitTicks(3);
			Vec3 from = at(ctx);
			ctx.getInput().holdKey(o -> o.keyAttack);
			for (int i = 0; i < 60 && block(ctx, 100, 101, 126) == Blocks.STONE; i++) ctx.waitTick();
			ctx.getInput().releaseKey(o -> o.keyAttack);
			WinterTest.check(block(ctx, 100, 101, 126) == Blocks.AIR, "the trigger does not mine");

			// mining by swinging; the hand with the pickaxe does not push off the wall
			go(ctx, server, 101.5, 101, 127.6);
			from = at(ctx);
			int swings = 0;
			for (; swings < 25 && block(ctx, 101, 101, 126) == Blocks.STONE; swings++) swing(ctx, 1.4F);
			System.out.println("(winter) mined with " + swings + " swings, moved " + at(ctx).distanceTo(from));
			WinterTest.check(block(ctx, 101, 101, 126) == Blocks.AIR, "swinging does not mine");
			ctx.waitTicks(5);
			WinterTest.check(server.computeOnServer(sv -> sv.overworld().getBlockState(new BlockPos(101, 101, 126)).isAir()), "not mined on the server");

			// the same pickaxe pushes off the ground, and leaves it whole
			go(ctx, server, 100.5, 101, 135.5);
			from = at(ctx);
			for (int i = 0; i < 6; i++) {
				leap(ctx, 3, 0.4F, 0.35F);
				ctx.waitTicks(25);
			}
			double far = from.z - at(ctx).z;
			System.out.println("(winter) leapt " + far + " with a pickaxe");
			WinterTest.check(far > 5, "a pickaxe in the hand stops the pushing, " + far);
			WinterTest.check(server.computeOnServer(sv -> BlockPos.betweenClosedStream(90, 100, 120, 110, 100, 140).allMatch(b -> sv.overworld().getBlockState(b).is(Blocks.STONE))), "a push mined the ground");

			// placing
			give(server, "oak_planks 64");
			go(ctx, server, 90.5, 101, 135.5);
			hand(1, 0, 1.4F, -0.3F, 0, -1, -1);
			ctx.waitTicks(3);
			ctx.getInput().pressKey(o -> o.keyUse);
			ctx.waitTicks(6);
			WinterTest.check(server.computeOnServer(sv -> BlockPos.betweenClosedStream(89, 101, 132, 92, 102, 136).anyMatch(b -> sv.overworld().getBlockState(b).is(Blocks.OAK_PLANKS))), "no block placed");

			// crafting; the hands do not push while a screen is open
			server.runCommand("setblock 95 101 133 crafting_table");
			go(ctx, server, 95.5, 101, 135.2);
			hand(1, 0, 1.3F, -0.3F, 0, -0.15F, -1);
			ctx.waitTicks(3);
			ctx.getInput().pressKey(o -> o.keyUse);
			ctx.waitTicks(6);
			WinterTest.check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.CraftingScreen), "the crafting table does not open");
			from = at(ctx);
			leap(ctx, 3, 0.4F, 0.35F);
			ctx.waitTicks(5);
			WinterTest.check(at(ctx).distanceTo(from) < 0.01, "pushed off with a screen open");
			eye(ctx, "eye_crafting");
			ctx.runOnClient(mc -> {
				var menu = mc.player.containerMenu;
				int planks = java.util.stream.IntStream.range(10, menu.slots.size()).filter(i -> menu.getSlot(i).getItem().is(net.minecraft.world.item.Items.OAK_PLANKS)).findFirst().orElseThrow();
				click(mc, planks, 0, net.minecraft.world.inventory.ContainerInput.PICKUP);
				click(mc, 2, 1, net.minecraft.world.inventory.ContainerInput.PICKUP);
				click(mc, 5, 1, net.minecraft.world.inventory.ContainerInput.PICKUP);
				click(mc, planks, 0, net.minecraft.world.inventory.ContainerInput.PICKUP);
			});
			ctx.waitTicks(5);
			ctx.runOnClient(mc -> click(mc, 0, 0, net.minecraft.world.inventory.ContainerInput.QUICK_MOVE));
			ctx.waitTicks(5);
			WinterTest.check(server.computeOnServer(sv -> sv.getPlayerList().getPlayers().getFirst().getInventory().countItem(net.minecraft.world.item.Items.STICK)) == 4, "no sticks crafted");
			ctx.runOnClient(mc -> mc.player.closeContainer());

			// fighting: a swing of the sword hits
			give(server, "iron_sword");
			server.runCommand("summon pig 105.5 101 133.9 {NoAI:1b,Tags:[\"hit\"]}");
			go(ctx, server, 105.5, 101, 135.5);
			for (int i = 0; i < 3; i++) swing(ctx, 1.2F);
			WinterTest.check(server.computeOnServer(sv -> sv.overworld().getEntities(net.minecraft.world.entity.EntityTypes.PIG, e -> true).stream().noneMatch(e -> e.getHealth() == e.getMaxHealth())), "the sword does not hit");
			server.runCommand("kill @e[type=pig]");
			give(server, "air");

			// a Jolly Mod car still drives with the keys, and hands reaching out of it do not push
			server.runCommand("summon jollymod:car 110.5 101 130.5 {Kind:\"pickup\"}");
			go(ctx, server, 107.5, 101, 130.5);
			server.runCommand("ride @p mount @e[type=jollymod:car,limit=1]");
			ctx.waitTicks(10);
			WinterTest.check(ctx.computeOnClient(mc -> mc.player.getVehicle() instanceof dev.jolly.entity.Car), "not in the car");
			from = at(ctx);
			ctx.getInput().holdKey(o -> o.keyUp);
			ctx.waitTicks(15);
			eye(ctx, "eye_car");
			ctx.getInput().releaseKey(o -> o.keyUp);
			WinterTest.check(at(ctx).distanceTo(from) > 0.5, "the car does not drive");
			server.runCommand("ride @p dismount");
			ctx.waitTicks(5);
			server.runCommand("kill @e[type=jollymod:car]");

			// swimming with the keys
			server.runCommand("fill 86 101 100 114 104 112 water");
			go(ctx, server, 100.5, 102, 110.5);
			from = at(ctx);
			ctx.getInput().holdKey(o -> o.keyUp);
			ctx.waitTicks(15);
			ctx.getInput().releaseKey(o -> o.keyUp);
			WinterTest.check(at(ctx).multiply(1, 0, 1).distanceTo(from.multiply(1, 0, 1)) > 0.3, "cannot swim");
		}
	}

	private static void click(Minecraft mc, int slot, int button, net.minecraft.world.inventory.ContainerInput how) {
		mc.gameMode.handleContainerInput(mc.player.containerMenu.containerId, slot, button, how, mc.player);
	}

	/** What the VR player sees with the right eye, as build/film/NAME.png. */
	private static void eye(ClientGameTestContext ctx, String name) {
		ctx.runOnClient(mc -> net.minecraft.client.Screenshot.takeScreenshot(ClientDataHolderVR.getInstance().vrRenderer.framebufferVrRender, image -> {
			try (image) {
				image.writeToFile(java.nio.file.Files.createDirectories(java.nio.file.Path.of("../../film")).resolve(name + ".png"));
			} catch (java.io.IOException e) {
				throw new java.io.UncheckedIOException(e);
			}
		}));
		ctx.waitTicks(3);
	}

	// ---------- the film: this player moves by hand, "film_movement" shows it from outside ----------

	private static final java.util.List<String> FILM = new java.util.ArrayList<>();
	/** Right hand, left hand and where they point, then the head: turned left, looking down. */
	private static float[] now = {0.3F, 1.2F, -0.3F, 0, -0.6F, -1, 0.3F, 1.2F, -0.3F, 0, -0.6F, -1, 0, 0};
	private static float yaw;
	private static java.util.Map<BlockPos, net.minecraft.world.level.block.state.BlockState> blocks = new java.util.HashMap<>();
	private static String more = "";

	private static float[] pose(float... p) {
		return p;
	}

	/** Moves the hands and the head there within that many ticks; even: with the same speed all the way. */
	private static void to(ClientGameTestContext ctx, int ticks, boolean even, float... p) {
		float[] from = now;
		now = p;
		for (int i = 1; i <= ticks; i++) {
			float t = i / (float) ticks, k = even ? t : t * t * (3 - 2 * t);
			float[] m = new float[p.length];
			for (int j = 0; j < m.length; j++) m[j] = from[j] + (p[j] - from[j]) * k;
			show(m);
			tick(ctx);
		}
	}

	private static void show(float[] m) {
		var turn = new Quaternionf().rotationY(yaw);
		put(HEAD, 0, 1.62F, 0, new Quaternionf(turn).rotateYXZ((float) Math.toRadians(m[12]), (float) -Math.toRadians(m[13]), 0));
		for (int side = 0; side < 2; side++) {
			int k = side * 6, s = side == 0 ? 1 : -1;
			var at = turn.transform(new Vector3f(s * m[k], m[k + 1], m[k + 2]));
			put(side == 0 ? RIGHT : LEFT, at.x, at.y, at.z, new Quaternionf(turn).mul(new Quaternionf().rotationTo(new Vector3f(0, 0, -1), new Vector3f(s * m[k + 3], m[k + 4], m[k + 5]).normalize())));
		}
	}

	private static void tick(ClientGameTestContext ctx) {
		ctx.waitTick();
		FILM.add(ctx.computeOnClient(mc -> {
			var line = new StringBuilder();
			Vec3 at = mc.player.position();
			var vr = dev.jolly.client.VrPlayers.sent;
			line.append(at.x + " " + at.y + " " + at.z + " " + (180 - Math.toDegrees(yaw)) + " " + (vr.legless() ? 1 : 0));
			for (var part : java.util.List.of(vr.head(), vr.main(), vr.off())) {
				line.append(" " + part.at().x() + " " + part.at().y() + " " + part.at().z() + " " + part.turn().x() + " " + part.turn().y() + " " + part.turn().z() + " " + part.turn().w());
			}
			for (BlockPos b : BlockPos.betweenClosed(-3, -60, -18, 4, -56, -10)) {
				var state = mc.level.getBlockState(b);
				var old = blocks.put(b.immutable(), state);
				if (old != null && old != state) line.append(" | setblock " + b.getX() + " " + b.getY() + " " + b.getZ() + " " + net.minecraft.commands.arguments.blocks.BlockStateParser.serialize(state) + (state.isAir() ? " destroy" : ""));
			}
			return line.toString();
		}) + more);
		more = "";
	}

	private static final float UP = 0.28F;

	/** One arm pulls the body forward, the other one swings to the front. */
	private static void stride(ClientGameTestContext ctx, int side, int ticks) {
		float[] pull = {0.3F, GROUND - 0.05F, 0.22F, 0, -1, -0.2F}, swing = {0.3F, GROUND + UP, -0.15F, 0.1F, -0.8F, -0.6F}, front = {0.3F, GROUND - 0.03F, -0.55F, 0, -0.8F, -0.7F};
		float[] a = both(side, mix(front, pull), swing, side * 6, 14), b = both(side, pull, front, side * 3, 14);
		to(ctx, ticks / 2, true, a);
		to(ctx, ticks - ticks / 2, true, b);
	}

	private static float[] mix(float[] a, float[] b) {
		float[] m = new float[a.length];
		for (int i = 0; i < m.length; i++) m[i] = (a[i] + b[i]) / 2;
		return m;
	}

	private static float[] both(int side, float[] one, float[] other, float left, float down) {
		float[] r = side > 0 ? one : other, l = side > 0 ? other : one;
		return pose(r[0], r[1], r[2], r[3], r[4], r[5], l[0], l[1], l[2], l[3], l[4], l[5], left, down);
	}

	private static float[] same(float x, float y, float z, float dx, float dy, float dz, float down) {
		return pose(x, y, z, dx, dy, dz, x, y, z, dx, dy, dz, 0, down);
	}

	private static void runTo(ClientGameTestContext ctx, double z) {
		System.out.println("(winter) runs from " + at(ctx));
		to(ctx, 4, false, both(1, new float[] {0.3F, GROUND - 0.03F, -0.55F, 0, -0.8F, -0.7F}, new float[] {0.3F, GROUND + UP, -0.1F, 0.1F, -0.8F, -0.6F}, 0, 12));
		for (int i = 0; i < 40 && at(ctx).z > z; i++) stride(ctx, i % 2 == 0 ? 1 : -1, 6);
	}

	/** Both hands reach forward to the ground and throw the body up and ahead; then they swing forward for the landing. */
	private static void jump(ClientGameTestContext ctx, float up, float ahead) {
		System.out.println("(winter) jumps at " + at(ctx));
		to(ctx, 6, false, same(0.32F, GROUND + 0.12F, -0.5F, 0, -0.8F, -0.6F, 18));
		to(ctx, 2, true, same(0.32F, GROUND - 0.03F, -0.45F, 0, -0.9F, -0.4F, 14));
		to(ctx, 3, true, same(0.34F, GROUND - up, -0.45F + ahead, 0, -1, 0, 0));
		to(ctx, 6, false, same(0.5F, 1.25F, 0.05F, 0.5F, -0.4F, -0.5F, 8));
		to(ctx, 6, false, same(0.36F, 1.05F, -0.45F, 0.1F, -0.6F, -0.8F, 22));
		for (int i = 0; i < 40 && !ctx.computeOnClient(mc -> mc.player.onGround()); i++) to(ctx, 1, true, now);
	}

	private static void record(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			var server = sp.getServer();
			VrCourse.build(server);
			server.runCommand("gamemode survival @a");
			server.runCommand("clear @a");
			go(ctx, server, 0.5, -60, 15.5);
			ctx.waitTicks(20);
			show(now);
			ctx.waitTicks(5);
			for (int i = 0; i < 10; i++) to(ctx, 1, true, now);
			eye(ctx, "eye_ground");

			runTo(ctx, 10.4);
			jump(ctx, 0.55F, 0.4F); // over the log
			jump(ctx, 0.36F, 0.36F);
			runTo(ctx, -0.4);

			// up the wall
			for (int i = 0; i < 24 && at(ctx).y < -55.5; i++) {
				int side = i % 2 == 0 ? 1 : -1;
				float[] high = {0.24F, 1.95F, -0.62F, 0, 0.7F, -0.7F}, low = {0.26F, 1.2F, -0.42F, 0, 0.7F, -0.7F}, off = {0.3F, 1.6F, -0.15F, 0, 0.8F, -0.5F};
				to(ctx, 1, true, both(side, high, off, side * 5, -25));
				to(ctx, 3, true, both(side, mix(high, low), off, side * 5, -25));
				to(ctx, 2, true, both(side, low, new float[] {0.24F, 1.9F, -0.3F, 0, 0.7F, -0.7F}, 0, -25));
			}
			System.out.println("(winter) up at " + at(ctx));
			for (int i = 0; i < 6 && !(at(ctx).y > -55.05 && at(ctx).z < -2.2); i++) { // over the edge
				to(ctx, 3, false, same(0.3F, 1.3F, -0.62F, 0, -0.3F, -0.9F, 10));
				to(ctx, 4, true, same(0.3F, GROUND - 0.05F, -0.3F, 0, -0.9F, -0.5F, 15));
				to(ctx, 2, true, same(0.3F, GROUND - 0.03F, 0.05F, 0, -1, -0.2F, 15));
			}
			System.out.println("(winter) on top at " + at(ctx));
			for (int i = 0; i < 12; i++) to(ctx, 1, true, now);
			to(ctx, 8, false, pose(0.5F, 1.75F, -0.15F, 0.3F, 1, -0.2F, 0.5F, 1.75F, -0.15F, 0.3F, 1, -0.2F, 0, -10)); // cheers
			for (int i = 0; i < 8; i++) to(ctx, 1, true, now);
			jump(ctx, 0.3F, 0.5F); // and down
			runTo(ctx, -12.9);

			// mines
			more = " | item replace entity VR_Player weapon.mainhand with diamond_pickaxe";
			give(server, "diamond_pickaxe");
			float[] left = {0.3F, 1.1F, -0.25F, 0, -0.4F, -1};
			to(ctx, 10, false, both(1, new float[] {0.25F, 1.35F, -0.1F, 0, 0.5F, -1}, left, 0, 5));
			for (int y = -59; y >= -60; y--) {
				float high = y + 60 + GROUND + 0.35F;
				for (int i = 0; i < 9 && block(ctx, 0, y, -15) != Blocks.AIR; i++) {
					to(ctx, 5, false, both(1, new float[] {0.25F, high + 0.4F, 0, 0, 1, -0.6F}, left, 0, 2));
					to(ctx, 3, true, both(1, new float[] {0.05F, high, -0.72F, -0.1F, -0.2F, -1}, left, 0, 8));
					to(ctx, 1, true, now);
				}
				System.out.println("(winter) mined: " + block(ctx, 0, y, -15) + " from " + at(ctx));
			}
			eye(ctx, "eye_mine");
			to(ctx, 8, false, both(1, new float[] {0.3F, 1.2F, -0.3F, 0, -0.4F, -1}, left, 0, 10));

			// builds
			more = " | item replace entity VR_Player weapon.mainhand with oak_planks 8";
			give(server, "oak_planks 8");
			for (float side : new float[] {0.25F, -0.6F}) {
				to(ctx, 8, false, both(1, new float[] {side, 1.25F, -0.4F, 0, -0.75F, -1}, left, 0, 22));
				ctx.getInput().pressKey(o -> o.keyUse);
				to(ctx, 6, false, both(1, new float[] {side, 1.15F, -0.5F, 0, -0.75F, -1}, left, 0, 22));
			}
			more = " | item replace entity VR_Player weapon.mainhand with air";
			give(server, "air");

			// turns around and waves
			for (int i = 1; i <= 14; i++) {
				yaw = -(float) Math.toRadians(100) * i / 14;
				to(ctx, 1, true, both(1, new float[] {0.3F, 1.2F, -0.3F, 0, -0.4F, -1}, left, 0, 5));
			}
			for (int i = 0; i < 7; i++) {
				float x = i % 2 == 0 ? 0.62F : 0.38F;
				to(ctx, 5, false, both(1, new float[] {x, 1.75F, -0.15F, i % 2 == 0 ? 0.5F : -0.3F, 1, -0.2F}, left, 0, -2));
			}
			to(ctx, 10, false, both(1, left, left, 0, 0));
			java.nio.file.Files.write(java.nio.file.Files.createDirectories(java.nio.file.Path.of("../../film")).resolve("movement.txt"), FILM);
			System.out.println("(winter) " + FILM.size() + " ticks");
		} catch (java.io.IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
	}
}
