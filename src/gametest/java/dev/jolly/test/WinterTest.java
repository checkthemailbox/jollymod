package dev.jolly.test;

import dev.jolly.JollyRegistry;
import dev.jolly.client.phone.PhoneState;
import dev.jolly.client.phone.apps.CityLifeApp;
import dev.jolly.entity.GrappleHook;
import dev.jolly.entity.HugeSnowball;
import dev.jolly.entity.Sled;
import dev.jolly.feature.City;
import dev.jolly.feature.CityLife;
import dev.jolly.feature.Homes;
import dev.jolly.item.SnowballCannon;
import dev.jolly.net.Net;
import dev.jolly.world.Calora;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

import java.util.List;

/** The snowball cannon, the sled, the grappling hook, the Christmas tree and all that came with them. */
final class WinterTest {
	private WinterTest() {}

	static boolean run(ClientGameTestContext ctx, String key) {
		if (key == null) return false;
		switch (key) {
			case "cannon" -> cannon(ctx);
			case "spawner" -> spawner(ctx);
			case "hook" -> hook(ctx);
			case "sled" -> sled(ctx);
			case "flat" -> flat(ctx);
			case "heist" -> heist(ctx);
			case "cityjobs" -> jobs(ctx);
			case "tuning" -> tuning(ctx);
			case "eats" -> eats(ctx);
			case "race" -> race(ctx);
			case "visit" -> visit(ctx);
			case "stranger" -> stranger(ctx);
			case "film_santa", "film_herobrine" -> film(ctx, key.replace("film", "visit"));
			case "vr", "film_vr", "film_movement", "movement", "movement_mods", "movement_guns", "movement_big", "movement_ice", "movement_jabba", "movement_record" -> {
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

	/** Coming home from Calora beside a spawner: the mob inside it is nobody in the animation. */
	private static void spawner(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			var server = sp.getServer();
			floor(ctx, server, "creative");
			server.runCommand("setblock 100 101 104 spawner{SpawnData:{entity:{id:\"minecraft:cave_spider\"}}}");
			ctx.waitTicks(20);
			server.runOnServer(s -> {
				ServerPlayer p = me(s);
				Net.near(p.level(), p.position(), new Net.SceneS2C("ride_out", -1, p.getId(), -1, p.position(), 0, false));
			});
			ctx.waitTicks(10);
			ctx.takeScreenshot("spawner");
			ctx.waitTicks(100);
		}
	}

	private static void cannon(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			var server = sp.getServer();
			floor(ctx, server, "survival");
			server.runCommand("item replace entity @a weapon.mainhand with jollymod:snowball_cannon");
			server.runCommand("give @a snowball 26");
			server.runCommand("summon cow 100.5 101 112.5 {NoAI:1b}");
			server.runCommand("summon cow 103.5 101 112.5 {NoAI:1b}");
			ctx.waitTicks(20);
			ctx.getInput().holdKey(o -> o.keyShift);
			ctx.waitTicks(3);
			ctx.getInput().pressKey(o -> o.keyUse);
			ctx.waitTicks(3);
			ctx.getInput().releaseKey(o -> o.keyShift);
			ctx.waitTicks(14);
			String filled = server.computeOnServer(s -> {
				var p = s.getPlayerList().getPlayers().getFirst();
				return SnowballCannon.loaded(p.getMainHandItem()) + " " + p.getInventory().countItem(Items.SNOWBALL);
			});
			check(filled.equals("26 0"), "after filling: " + filled);
			ctx.takeScreenshot("cannon-1-held");
			ctx.getInput().pressKey(o -> o.keyUse);
			ctx.waitTicks(3);
			ctx.takeScreenshot("cannon-2-fire");
			check(server.computeOnServer(s -> !s.overworld().getEntitiesOfClass(HugeSnowball.class, new AABB(80, 90, 80, 120, 130, 150)).isEmpty()), "no ball flies");
			ctx.waitTicks(2);
			ctx.takeScreenshot("cannon-3-ball");
			ctx.waitTicks(3);
			ctx.takeScreenshot("cannon-4-burst");
			ctx.waitTicks(10);
			String hit = server.computeOnServer(s -> {
				var l = s.overworld();
				var cows = l.getEntitiesOfClass(LivingEntity.class, new AABB(80, 90, 80, 120, 130, 150), e -> e.getType() == EntityTypes.COW);
				long hurt = cows.stream().filter(c -> c.getHealth() < c.getMaxHealth()).count();
				int snow = 0;
				for (var at : net.minecraft.core.BlockPos.betweenClosed(90, 101, 100, 110, 101, 125)) if (l.getBlockState(at).is(Blocks.SNOW)) snow++;
				return cows.size() + " cows, " + hurt + " hurt, snow " + snow + ", loaded " + SnowballCannon.loaded(s.getPlayerList().getPlayers().getFirst().getMainHandItem());
			});
			org.slf4j.LoggerFactory.getLogger("winter").info("CANNON {}", hit);
			check(!hit.contains(" 0 hurt") && !hit.contains("snow 0") && hit.endsWith("loaded 22"), hit);
			look(ctx, CameraType.THIRD_PERSON_FRONT);
			ctx.takeScreenshot("cannon-5-front");
			look(ctx, CameraType.THIRD_PERSON_BACK);
			ctx.getInput().pressKey(o -> o.keyUse);
			ctx.waitTicks(3);
			ctx.takeScreenshot("cannon-6-back");
			look(ctx, CameraType.FIRST_PERSON);
			server.runCommand("item replace entity @a weapon.mainhand with jollymod:snowball_cannon[custom_data={snowballs:2}]");
			ctx.waitTicks(25);
			ctx.getInput().pressKey(o -> o.keyUse);
			ctx.waitTicks(3);
			check(server.computeOnServer(s -> s.overworld().getEntitiesOfClass(HugeSnowball.class, new AABB(80, 90, 80, 120, 130, 150)).isEmpty()), "it fires with two snowballs");
			// everything new in one chest, for a look at the icons
			String[] all = {"snowball_cannon", "grappling_hook", "sled", "christmas_tree", "jabba_santa_hat", "jabba_sunglasses", "jabba_top_hat", "jolly_eats_bag", "loot_bag", "heist_drill", "heist_board", "tuning_sign"};
			for (int i = 0; i < all.length; i++) server.runCommand("item replace entity @a inventory." + i + " with jollymod:" + all[i]);
			server.runCommand("setblock 98 101 104 jollymod:christmas_tree");
			ctx.waitTicks(10);
			ctx.takeScreenshot("cannon-7-tree");
			ctx.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
			ctx.waitTicks(5);
			ctx.takeScreenshot("cannon-8-icons");
		}
	}

	private static void hook(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			var server = sp.getServer();
			floor(ctx, server, "survival");
			for (String c : List.of("item replace entity @a weapon.mainhand with jollymod:grappling_hook", "fill 95 101 112 105 112 114 stone_bricks", "tp @a 100.5 101 103.5 0 -44")) server.runCommand(c);
			ctx.waitTicks(20);
			ctx.takeScreenshot("hook-1-held");
			ctx.getInput().pressKey(o -> o.keyUse);
			ctx.waitTicks(5);
			ctx.takeScreenshot("hook-2-out");
			ctx.waitTicks(8);
			look(ctx, CameraType.THIRD_PERSON_BACK);
			ctx.takeScreenshot("hook-3-pull");
			ctx.waitTicks(45);
			ctx.takeScreenshot("hook-4-up");
			look(ctx, CameraType.FIRST_PERSON);
			String up = server.computeOnServer(s -> {
				var p = s.getPlayerList().getPlayers().getFirst();
				return p.position() + " hook " + (GrappleHook.of(p) != null) + " health " + p.getHealth();
			});
			org.slf4j.LoggerFactory.getLogger("winter").info("HOOK {}", up);
			check(server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().getY() >= 112.9), "not up on the wall: " + up);
			check(up.contains("hook false") && up.endsWith("health 20.0"), up);
			// a pig comes, a ravager does not
			for (String c : List.of("fill 85 101 85 115 118 115 air", "tp @a 100.5 101 100.5 0 8", "summon pig 100.5 101 112.5")) server.runCommand(c);
			ctx.waitTicks(20);
			ctx.getInput().pressKey(o -> o.keyUse);
			ctx.waitTicks(9);
			ctx.takeScreenshot("hook-5-pig");
			ctx.waitTicks(30);
			double pig = server.computeOnServer(s -> s.overworld().getEntitiesOfClass(LivingEntity.class, new AABB(80, 90, 80, 120, 130, 150), e -> e.getType() == EntityTypes.PIG).getFirst().distanceTo(s.getPlayerList().getPlayers().getFirst()));
			check(pig < 4.5, "the pig is still " + pig + " away");
			for (String c : List.of("kill @e[type=pig]", "summon ravager 100.5 101 112.5 {NoAI:1b}")) server.runCommand(c);
			ctx.waitTicks(20);
			ctx.getInput().pressKey(o -> o.keyUse);
			ctx.waitTicks(30);
			String big = server.computeOnServer(s -> s.overworld().getEntitiesOfClass(LivingEntity.class, new AABB(80, 90, 80, 120, 130, 150), e -> e.getType() == EntityTypes.RAVAGER).getFirst().getZ() + " " + GrappleHook.of(s.getPlayerList().getPlayers().getFirst()));
			check(big.equals("112.5 null"), "the ravager: " + big);
		}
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

	private static void act(ClientGameTestContext ctx, int action, String what) {
		ctx.runOnClient(mc -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new Net.CityLifeC2S(action, what)));
		ctx.waitTicks(5);
	}

	private static void go(TestServerContext server, BlockPos at, float yaw, float pitch) {
		server.runCommand("execute in jollymod:calora run tp @a " + (at.getX() + 0.5) + " " + at.getY() + " " + (at.getZ() + 0.5) + " " + yaw + " " + pitch);
	}

	/** To the first cell of a kind in Calora, in survival and with money. Returns its way in. */
	private static BlockPos calora(ClientGameTestContext ctx, TestServerContext server, Calora.Zone zone) {
		for (String c : List.of("gamerule send_command_feedback false", "time set noon", "gamerule advance_time false", "difficulty normal", "gamemode survival @a", "effect give @a resistance infinite 4 true", "execute in jollymod:calora run tp @a 8 70 8"))
			server.runCommand(c);
		ctx.waitTicks(40);
		BlockPos at = server.computeOnServer(s -> Calora.of(s.getLevel(City.CALORA)).nearest(zone, BlockPos.ZERO));
		go(server, at.atY(64).north(24), 0, 0);
		ctx.waitTicks(80);
		server.runCommand("give @a emerald 256");
		ctx.waitTicks(5);
		return at;
	}

	private static Net.CityLine line(ClientGameTestContext ctx, String title) {
		return ctx.computeOnClient(mc -> PhoneState.cityLife == null ? null : PhoneState.cityLife.lines().stream().filter(l -> l.title().equals(title)).findFirst().orElse(null));
	}

	private static void flat(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			var server = sp.getServer();
			calora(ctx, server, Calora.Zone.STRIP);
			// one stolen car is let go, the third in a row is not
			int[] stars = server.computeOnServer(s -> {
				var p = me(s);
				var m = JollyRegistry.MOTORIST.create(p.level(), net.minecraft.world.entity.EntitySpawnReason.EVENT);
				m.snapTo(p.position());
				p.level().addFreshEntity(m);
				int[] out = new int[3];
				for (int i = 0; i < 3; i++) {
					City.stole(p, m);
					out[i] = City.stars(p);
				}
				City.setStars(p, 0);
				return out;
			});
			check(stars[0] == 0 && stars[1] == 0 && stars[2] == 1, "stars after one, two and three stolen cars: " + java.util.Arrays.toString(stars));
			ctx.runOnClient(CityLifeApp::show);
			ctx.waitTicks(40);
			ctx.takeScreenshot("flat-1-app");
			var sale = line(ctx, "Beach flat");
			check(sale != null && line(ctx, "Hotel safe") == null, "for sale: " + sale);
			ctx.runOnClient(mc -> mc.gui.setScreen(null));
			act(ctx, CityLife.BUY, sale.id());
			ctx.waitTicks(30);
			BlockPos board = server.computeOnServer(s -> Homes.board(me(s)));
			check(board != null, "nothing was bought");
			int left = server.computeOnServer(s -> dev.jolly.feature.Shop.emeralds(me(s)));
			check(left < 256 - 40 && line(ctx, "Hotel safe") != null, "emeralds left " + left);
			go(server, board.offset(-11, -1, 9), -45, 12);
			ctx.waitTicks(80);
			check(server.computeOnServer(s -> me(s).level().getBlockState(board).is(JollyRegistry.HEIST_BOARD)), "the flat is empty");
			ctx.takeScreenshot("flat-2-in");
			go(server, board.offset(1, -1, 3), 60, 10);
			ctx.waitTicks(10);
			ctx.takeScreenshot("flat-3-in");
			go(server, board.offset(0, -1, 2), 180, 0);
			ctx.waitTicks(10);
			ctx.takeScreenshot("flat-4-board");
			ctx.getInput().pressKey(o -> o.keyUse);
			ctx.waitTicks(40);
			ctx.takeScreenshot("flat-5-heists");
			check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof dev.jolly.client.phone.PhoneScreen), "the board opens nothing");
		}
	}

	private static void heist(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			var server = sp.getServer();
			calora(ctx, server, Calora.Zone.DOWNTOWN);
			act(ctx, CityLife.REFRESH, "");
			act(ctx, CityLife.BUY, line(ctx, "Beach flat").id());
			act(ctx, CityLife.HEIST, "BANK");
			ctx.waitTicks(20);
			ctx.takeScreenshot("heist-1-way");
			BlockPos door = server.computeOnServer(s -> dev.jolly.feature.CityLife.vault(me(s)));
			check(door != null, "no heist began");
			go(server, door.offset(0, 0, -5), 0, 5);
			ctx.waitTicks(60);
			ctx.takeScreenshot("heist-2-vault");
			go(server, door.offset(0, 0, -2), 0, 20);
			ctx.waitTicks(10);
			ctx.getInput().pressKey(o -> o.keyUse);
			ctx.waitTicks(5);
			go(server, door.offset(-2, 0, -4), -30, 15);
			ctx.waitTicks(20);
			ctx.takeScreenshot("heist-3-drill");
			check(server.computeOnServer(s -> City.stars(me(s))) >= 2, "no alarm");
			server.runCommand("tick rate 100");
			for (int i = 0; i < 110 && !server.computeOnServer(s -> CityLife.vault(me(s)) == null || me(s).level().getBlockState(door).isAir()); i++) {
				ctx.waitTicks(10);
				server.runOnServer(s -> CityLife.knock(me(s), door.north())); // whenever it is stuck
				if (i == 12) ctx.takeScreenshot("heist-4-police");
			}
			server.runCommand("tick rate 20");
			ctx.waitTicks(10);
			ctx.takeScreenshot("heist-5-open");
			go(server, door.offset(0, 0, 2), 0, 30);
			ctx.waitTicks(30);
			int bags = server.computeOnServer(s -> me(s).getInventory().countItem(JollyRegistry.LOOT_BAG));
			check(bags >= 2, "only " + bags + " bags");
			server.runOnServer(s -> {
				var p = me(s);
				p.getInventory().clearOrCountMatchingItems(i -> i.is(Items.EMERALD), false, 9999, p.inventoryMenu.getCraftSlots());
				JollyRegistry.LOOT_BAG.use(p.level(), p, hand(p));
				check(p.getInventory().countItem(Items.EMERALD) == 0, "a bag opens with the police around");
				City.setStars(p, 0);
				JollyRegistry.LOOT_BAG.use(p.level(), p, hand(p));
				check(p.getInventory().countItem(Items.EMERALD) >= 14, "nothing in the bag");
			});
			go(server, door.offset(0, -5, 90), 0, 0);
			ctx.waitTicks(30);
			check(server.computeOnServer(s -> CityLife.vault(me(s)) == null && !s.getLevel(City.CALORA).getBlockState(door.west()).is(Blocks.REINFORCED_DEEPSLATE)), "the vault is still there");
		}
	}

	/** The hand with a bag of loot in it. */
	private static net.minecraft.world.InteractionHand hand(ServerPlayer p) {
		int slot = p.getInventory().findSlotMatchingItem(new net.minecraft.world.item.ItemStack(JollyRegistry.LOOT_BAG));
		p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, p.getInventory().removeItem(slot, 1));
		return net.minecraft.world.InteractionHand.MAIN_HAND;
	}

	private static void jobs(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			var server = sp.getServer();
			calora(ctx, server, Calora.Zone.CITY);
			server.runCommand("clear @a");
			act(ctx, CityLife.JOB, "courier");
			for (int i = 0; i < 3; i++) {
				BlockPos at = server.computeOnServer(s -> CityLife.goal(me(s)));
				check(at != null, "no address " + i);
				go(server, at.offset(-12, 0, 0), -90, 5);
				ctx.waitTicks(50);
				if (i == 0) ctx.takeScreenshot("jobs-1-customer");
				go(server, at.offset(-2, 0, 0), -90, 5);
				ctx.waitTicks(10);
			}
			int got = server.computeOnServer(s -> dev.jolly.feature.Shop.emeralds(me(s)));
			check(got >= 12 && server.computeOnServer(s -> CityLife.goal(me(s)) == null), "the courier got " + got);
			act(ctx, CityLife.JOB, "taxi");
			for (int i = 0; i < 2; i++) {
				BlockPos at = server.computeOnServer(s -> CityLife.goal(me(s)));
				check(at != null, "no fare " + i);
				if (i == 0) {
					go(server, at.offset(-5, 0, -20), 0, 5);
					ctx.waitTicks(50);
				}
				int leg = i;
				server.runOnServer(s -> {
					var p = me(s);
					if (leg == 1) { // across town, with everybody in it
						p.getVehicle().teleportTo(p.level(), at.getX() - 4, at.getY() + 0.1, at.getZ() + 0.5, java.util.Set.of(), 0, 0, true);
						return;
					}
					var car = JollyRegistry.CAR.create(p.level(), net.minecraft.world.entity.EntitySpawnReason.EVENT);
					car.setKind(dev.jolly.entity.Car.Kind.CIVIC_TYPE_R);
					car.snapTo(at.getX() - 4, at.getY() + 0.1, at.getZ() + 0.5, 0, 0);
					p.level().addFreshEntity(car);
					p.startRiding(car, true, false);
				});
				ctx.waitTicks(25);
				if (i == 0) {
					look(ctx, CameraType.THIRD_PERSON_FRONT);
					ctx.takeScreenshot("jobs-2-fare");
					look(ctx, CameraType.FIRST_PERSON);
				}
			}
			ctx.waitTicks(40);
			int paid = server.computeOnServer(s -> dev.jolly.feature.Shop.emeralds(me(s))) - got;
			check(paid >= 8, "the taxi driver got " + paid);
		}
	}

	/** A tuning shop in the overworld and the ones in Calora; a car is tuned, picked up and put down again; and a Jabba is dressed. */
	private static void tuning(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			var server = sp.getServer();
			floor(ctx, server, "survival");
			server.runCommand("execute as @a at @s run jolly spawn tuning_shop");
			server.runCommand("give @a emerald 128");
			ctx.waitTicks(20);
			server.runCommand("tp @a 100.5 101 96.5 180 0");
			ctx.waitTicks(10);
			ctx.takeScreenshot("tuning-1-shop");
			var worker = dev.jolly.entity.JabbaWorker.Role.TUNER;
			server.runOnServer(s -> {
				var p = me(s);
				var w = p.level().getEntitiesOfClass(dev.jolly.entity.JabbaWorker.class, p.getBoundingBox().inflate(40), j -> j.role() == worker).getFirst();
				var car = JollyRegistry.CAR.create(p.level(), net.minecraft.world.entity.EntitySpawnReason.EVENT);
				car.setKind(dev.jolly.entity.Car.Kind.GR_SUPRA);
				car.restore(1, 0, 0, java.util.UUID.randomUUID(), p.getUUID());
				car.snapTo(w.bay().getX() + 0.5, w.bay().getY(), w.bay().getZ() + 0.5, 0, 0);
				p.level().addFreshEntity(car);
				p.teleportTo(p.level(), w.bay().getX() - 2.2, w.bay().getY(), w.bay().getZ() + 3.8, java.util.Set.of(), 215, 10, true);
			});
			ctx.waitTicks(20);
			server.runOnServer(s -> {
				var p = me(s);
				p.level().getEntitiesOfClass(dev.jolly.entity.JabbaWorker.class, p.getBoundingBox().inflate(40), j -> j.role() == worker).getFirst().mobInteract(p, net.minecraft.world.InteractionHand.MAIN_HAND);
			});
			ctx.waitTicks(10);
			ctx.takeScreenshot("tuning-2-screen");
			var want = new dev.jolly.entity.Tune(2, 1, 15, 11);
			ctx.runOnClient(mc -> {
				for (var e : mc.level.entitiesForRendering()) if (e instanceof dev.jolly.entity.Car c) c.tryOn = want.bits();
			});
			ctx.waitTicks(3);
			ctx.takeScreenshot("tuning-3-preview");
			ctx.runOnClient(mc -> {
				var car = java.util.stream.StreamSupport.stream(mc.level.entitiesForRendering().spliterator(), false).filter(e -> e instanceof dev.jolly.entity.Car).findFirst().orElseThrow();
				var w = java.util.stream.StreamSupport.stream(mc.level.entitiesForRendering().spliterator(), false).filter(e -> e instanceof dev.jolly.entity.JabbaWorker).findFirst().orElseThrow();
				net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new Net.WorkerC2S(w.getId(), Net.TUNE | want.bits() << 4, car.getUUID().toString()));
				mc.gui.setScreen(null);
			});
			ctx.waitTicks(140);
			ctx.takeScreenshot("tuning-4-spray");
			ctx.waitTicks(120);
			ctx.takeScreenshot("tuning-5-done");
			String state = server.computeOnServer(s -> {
				var p = me(s);
				var car = p.level().getEntitiesOfClass(dev.jolly.entity.Car.class, p.getBoundingBox().inflate(40)).getFirst();
				int left = dev.jolly.feature.Shop.emeralds(p);
				check(car.tune().equals(want) && !car.locked(), "it is " + car.tune());
				check(left == 128 - (10 + 20 + 8 + 6 + 10), "emeralds left " + left);
				check(dev.jolly.entity.CarRecords.get(s).get(car.carId()).tune() == want.bits(), "the mechanic does not know");
				var item = new net.minecraft.world.item.ItemStack(car.kind().item);
				dev.jolly.item.CarItem.store(item, car);
				p.getInventory().setItem(3, item);
				return "" + car.tune();
			});
			System.out.println("TUNING " + state);
			// Jabbas in outfits
			server.runCommand("time set midnight");
			server.runOnServer(s -> {
				var p = me(s);
				p.teleportTo(p.level(), p.getX(), p.getY(), p.getZ() + 14, java.util.Set.of(), 0, 8, true);
				for (int i = 0; i < 4; i++) {
					var j = JollyRegistry.JABBA.create(p.level(), net.minecraft.world.entity.EntitySpawnReason.EVENT);
					j.snapTo(p.getX() - 3 + i * 2, p.getY(), p.getZ() + 4, 180, 0);
					j.setNoAi(true);
					j.setYHeadRot(180);
					j.setYBodyRot(180);
					j.tame(p);
					p.level().addFreshEntity(j);
					if (i == 3) continue;
					var hat = new net.minecraft.world.item.ItemStack(i == 0 ? JollyRegistry.JABBA_SANTA_HAT : i == 1 ? JollyRegistry.JABBA_TOP_HAT : JollyRegistry.JABBA_SUNGLASSES);
					p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, hat);
					j.mobInteract(p, net.minecraft.world.InteractionHand.MAIN_HAND);
					check(j.outfit() == (i == 0 ? 1 : i == 1 ? 2 : 4) && p.getMainHandItem().isEmpty(), "outfit " + j.outfit());
					if (i > 0) continue;
					p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(JollyRegistry.JABBA_SUNGLASSES));
					j.mobInteract(p, net.minecraft.world.InteractionHand.MAIN_HAND);
					check(j.outfit() == 5, "hat and glasses " + j.outfit());
				}
			});
			ctx.waitTicks(20);
			ctx.takeScreenshot("tuning-6-outfits");
			// outside at night, with its light on
			server.runOnServer(s -> {
				var p = me(s);
				var car = p.level().getEntitiesOfClass(dev.jolly.entity.Car.class, p.getBoundingBox().inflate(60)).getFirst();
				car.snapTo(p.getX(), p.getY(), p.getZ() - 6, 30, 0);
				p.teleportTo(p.level(), p.getX(), p.getY(), p.getZ() - 1, java.util.Set.of(), 180, 18, true);
			});
			ctx.waitTicks(20);
			ctx.takeScreenshot("tuning-7-night");
			server.runCommand("execute in jollymod:calora run tp @a 8 70 8");
			ctx.waitTicks(30);
			BlockPos gas = server.computeOnServer(s -> Calora.of(s.getLevel(City.CALORA)).nearest(Calora.Zone.GAS, BlockPos.ZERO));
			BlockPos shop = dev.jolly.feature.Roadside.tuningIn(Math.floorDiv(gas.getX(), Calora.CELL), Math.floorDiv(gas.getZ(), Calora.CELL));
			go(server, shop.offset(7, 0, 25), 180, 0);
			ctx.waitTicks(100);
			ctx.takeScreenshot("tuning-8-calora");
			check(server.computeOnServer(s -> s.getLevel(City.CALORA).getEntitiesOfClass(dev.jolly.entity.JabbaWorker.class, new net.minecraft.world.phys.AABB(shop).inflate(20), j -> j.role() == worker).size()) == 1, "no tuner in Calora");
		}
	}

	private static void eats(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			var server = sp.getServer();
			floor(ctx, server, "survival");
			for (String c : List.of("give @a iron_ingot 10", "give @a diamond 5", "give @a deepslate_gold_ore 3", "give @a coal 64")) server.runCommand(c);
			ctx.waitTicks(5);
			ctx.runOnClient(mc -> {
				var phone = new dev.jolly.client.phone.PhoneScreen();
				mc.gui.setScreen(phone);
				ctx2 = phone;
			});
			ctx.waitTicks(20);
			ctx.takeScreenshot("eats-1-home");
			ctx.runOnClient(mc -> ctx2.launch(ctx2.find(dev.jolly.client.phone.apps.EatsApp.class)));
			ctx.waitTicks(20);
			ctx.takeScreenshot("eats-2-app");
			ctx.runOnClient(mc -> {
				mc.gui.setScreen(null);
				net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new Net.EatsC2S(0, "minecraft:iron_ingot"));
				net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new Net.EatsC2S(0, "minecraft:dirt"));
			});
			ctx.waitTicks(10);
			check(server.computeOnServer(s -> me(s).getInventory().countItem(Items.IRON_INGOT)) == 7, "it did not cost 3 iron");
			int[] near = {0};
			for (int i = 0; i < 60 && server.computeOnServer(s -> me(s).getInventory().countItem(JollyRegistry.JOLLY_EATS_BAG)) == 0; i++) {
				ctx.waitTicks(10);
				boolean here = server.computeOnServer(s -> {
					var p = me(s);
					var elves = p.level().getEntitiesOfClass(dev.jolly.entity.Elf.class, p.getBoundingBox().inflate(30));
					if (!elves.isEmpty()) p.connection.teleport(p.getX(), p.getY(), p.getZ(), (float) Math.toDegrees(Math.atan2(-(elves.getFirst().getX() - p.getX()), elves.getFirst().getZ() - p.getZ())), 15);
					return !elves.isEmpty() && elves.getFirst().distanceTo(p) < 7;
				});
				if (here && near[0]++ == 0) {
					ctx.waitTicks(2);
					ctx.takeScreenshot("eats-3-elf");
				}
			}
			ctx.waitTicks(10);
			ctx.takeScreenshot("eats-4-bag");
			server.runOnServer(s -> {
				var p = me(s);
				int slot = p.getInventory().findSlotMatchingItem(new net.minecraft.world.item.ItemStack(JollyRegistry.JOLLY_EATS_BAG));
				for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(JollyRegistry.JOLLY_EATS_BAG)) slot = i;
				check(slot >= 0, "no bag came");
				var bag = p.getInventory().removeItem(slot, 1);
				p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, bag);
				JollyRegistry.JOLLY_EATS_BAG.use(p.level(), p, net.minecraft.world.InteractionHand.MAIN_HAND);
				check(p.getInventory().countItem(Items.COOKED_BEEF) == 4 && p.getInventory().countItem(Items.BAKED_POTATO) == 4 && p.getInventory().countItem(JollyRegistry.JOLLY_EATS_BAG) == 0, "the bag is empty");
			});
			ctx.waitTicks(70);
			check(server.computeOnServer(s -> me(s).level().getEntitiesOfClass(dev.jolly.entity.Elf.class, me(s).getBoundingBox().inflate(30)).isEmpty()), "the elf stays");
		}
	}

	private static dev.jolly.client.phone.PhoneScreen ctx2;

	/** The track comes, a bet on the winner pays by its odds, and the land is put back afterwards. */
	private static void race(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(w -> w.setSeed("jolly")).create()) {
			var server = sp.getServer();
			for (String c : List.of("gamerule send_command_feedback false", "gamerule spawn_mobs false", "gamerule advance_time false", "time set noon", "weather clear", "gamemode survival @a", "give @a deepslate_diamond_ore 20")) server.runCommand(c);
			ctx.runOnClient(mc -> mc.options.renderDistance().set(10));
			ctx.waitTicks(200);
			var send = new Object() {
				void race(int action, int runner, String ore, int n) {
					ctx.runOnClient(mc -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new Net.RaceC2S(action, runner, ore, n)));
					ctx.waitTicks(4);
				}
			};
			send.race(dev.jolly.feature.Races.CALL, 0, "", 0);
			BlockPos track = server.computeOnServer(s -> dev.jolly.feature.Races.trackNear(me(s)));
			check(track != null, "no track");
			server.runCommand("tp @a " + (track.getX() + 9.5) + " " + (track.getY() + 6) + " " + (track.getZ() + 22.5) + " 170 28");
			server.runCommand("effect give @a slow_falling 20 0 true");
			ctx.waitTicks(40);
			ctx.takeScreenshot("race-1-track");
			ctx.runOnClient(dev.jolly.client.phone.apps.RaceApp::show);
			ctx.waitTicks(30);
			ctx.takeScreenshot("race-2-app");
			int winner = server.computeOnServer(s -> dev.jolly.feature.Races.winner(me(s)));
			int odds = ctx.computeOnClient(mc -> PhoneState.race.racers().get(winner).odds());
			String all = ctx.computeOnClient(mc -> PhoneState.race.racers().toString());
			send.race(dev.jolly.feature.Races.BET, winner, "minecraft:deepslate_diamond_ore", 12);
			check(server.computeOnServer(s -> me(s).getInventory().countItem(Items.DEEPSLATE_DIAMOND_ORE)) == 8, "the bet was not taken");
			send.race(dev.jolly.feature.Races.BET, winner, "minecraft:deepslate_diamond_ore", 10); // instead of it
			check(server.computeOnServer(s -> me(s).getInventory().countItem(Items.DEEPSLATE_DIAMOND_ORE)) == 10, "the old bet was not given back");
			ctx.waitTicks(12);
			ctx.takeScreenshot("race-3-bet");
			ctx.runOnClient(mc -> mc.gui.setScreen(null));
			server.runCommand("tp @a " + (track.getX() + 7.5) + " " + (track.getY() + 2) + " " + (track.getZ() + 17.5) + " 160 14");
			send.race(dev.jolly.feature.Races.START, 0, "", 0);
			ctx.waitTicks(130);
			ctx.takeScreenshot("race-4-off");
			ctx.waitTicks(80);
			ctx.takeScreenshot("race-5-back");
			int have = 10;
			for (int i = 0; i < 60 && have == 10; i++) {
				ctx.waitTicks(10);
				have = server.computeOnServer(s -> me(s).getInventory().countItem(Items.DEEPSLATE_DIAMOND_ORE));
			}
			ctx.waitTicks(8);
			ctx.takeScreenshot("race-6-won");
			org.slf4j.LoggerFactory.getLogger("winter").info("RACE {} winner {} odds {} now {}", all, winner, odds, have);
			check(have == 10 + odds, "won " + (have - 10) + " at odds " + odds);
			// everybody goes home
			server.runCommand("tp @a " + (track.getX() + 400) + " " + (track.getY() + 2) + " " + track.getZ());
			server.runCommand("tick rate 200");
			boolean clean = false;
			for (int i = 0; i < 60 && !clean; i++) {
				ctx.waitTicks(20);
				clean = server.computeOnServer(s -> dev.jolly.feature.PopUp.count(s)) == 0;
			}
			check(clean, "the track is still there");
		}
	}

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

	/** Asleep beside a tree: Santa comes, the night waits for him, his presents are there; only once a night. Then somebody else. */
	private static void visit(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			var server = sp.getServer();
			floor(ctx, server, "survival");
			bedroom(server);
			server.runCommand("effect clear @a");
			server.runCommand("gamerule advance_time true");
			for (String who : List.of("visit_santa", "visit_herobrine")) {
				boolean santa = who.equals("visit_santa");
				server.runCommand(santa ? "time set 18000" : "time set 42000"); // the night after
				server.runCommand("tp @a 98.5 100 101.5 0 20");
				ctx.waitTicks(30);
				server.runOnServer(s -> {
					dev.jolly.feature.Visits.next = who;
					sleep(me(s));
				});
				var clip = dev.jolly.feature.Clip.of(who);
				int at = -dev.jolly.feature.Visits.EYES;
				var marks = santa ? List.of("land", "hush", "tiptoe1", "rummage", "pop", "put", "land1", "hoho", "off") : List.of("flicker", "there", "face", "flop", "back", "rattle", "put", "jig", "wave", "plop");
				for (String m : marks) {
					int to = Math.round(clip.mark(m) * 20) + 5;
					if (to > at) ctx.waitTicks(to - at);
					at = Math.max(at, to) + 1;
					ctx.takeScreenshot("visit-" + (santa ? "1-" : "2-") + (char) ('a' + marks.indexOf(m)) + "-" + m);
					check(server.computeOnServer(s -> me(s).isSleeping()), "awake at " + m);
				}
				ctx.waitTicks(Math.round(clip.seconds * 20) - at + 45);
				server.runOnServer(s -> check(!me(s).isSleeping(), "the night does not end"));
				check(ctx.computeOnClient(mc -> !dev.jolly.client.Visit.on()), "the picture stays");
				server.runCommand("tp @a 100.5 100 103.8 180 30");
				ctx.waitTicks(5);
				ctx.takeScreenshot("visit-" + (santa ? "1" : "2") + "-z-presents");
				server.runOnServer(s -> {
					int n = 0;
					for (BlockPos b : BlockPos.betweenClosed(97, 100, 98, 103, 100, 104)) if (me(s).level().getBlockState(b).getBlock() instanceof dev.jolly.block.PresentBlock) {
						n++;
						check(me(s).level().getBlockState(b).getValue(dev.jolly.block.PresentBlock.RARE) != santa, "the wrong kind of present");
						me(s).level().removeBlock(b, false);
					}
					check(n == (santa ? 3 : 1), n + " presents");
				});
			}
		}
	}

	/** He appears, waves, dances, and is gone when somebody gets close. */
	private static void stranger(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(w -> w.setSeed("jolly")).create()) {
			var server = sp.getServer();
			for (String c : List.of("gamerule send_command_feedback false", "gamerule spawn_mobs false", "gamerule advance_time false", "time set noon", "weather clear", "gamemode survival @a")) server.runCommand(c);
			server.runOnServer(s -> { // on a road, where one can see far
				var roads = dev.jolly.world.Roads.of(s.overworld());
				double z = roads.line(false, 0) + 150;
				me(s).teleportTo(s.overworld(), roads.centre(true, 0, z), roads.height(true, 0, z) + 1.2, z, java.util.Set.of(), 0, 0, true);
			});
			ctx.waitTicks(160);
			boolean came = false;
			for (int i = 0; i < 20 && !came; i++) {
				came = server.computeOnServer(s -> dev.jolly.feature.JollyStranger.come(me(s)));
				ctx.waitTicks(2);
			}
			if (!came) ctx.takeScreenshot("stranger-0-nobody");
			check(came, "he found no place");
			ctx.runOnClient(mc -> mc.options.fov().set(30));
			ctx.waitTicks(10);
			server.runOnServer(s -> {
				var p = me(s);
				var to = him(s).getEyePosition().subtract(p.getEyePosition());
				p.connection.teleport(p.getX(), p.getY(), p.getZ(), (float) Math.toDegrees(Math.atan2(-to.x, to.z)), (float) -Math.toDegrees(Math.atan2(to.y, to.horizontalDistance())));
			});
			ctx.waitTicks(20);
			ctx.takeScreenshot("stranger-1-wave");
			for (int i = 0; i < 2; i++) {
				ctx.waitTicks(i == 0 ? 80 : 25);
				ctx.takeScreenshot("stranger-" + (i + 2) + "-dance");
			}
			check(server.computeOnServer(s -> him(s).act() == dev.jolly.entity.Steve.Act.DANCE), "he does not dance");
			BlockPos at = server.computeOnServer(s -> {
				var h = him(s);
				me(s).teleportTo(h.level() instanceof net.minecraft.server.level.ServerLevel l ? l : s.overworld(), h.getX() + 3, h.getY() + 1, h.getZ(), java.util.Set.of(), 90, 35, true);
				return h.blockPosition();
			});
			ctx.waitTicks(10);
			ctx.takeScreenshot("stranger-4-present");
			check(server.computeOnServer(s -> him(s) == null && s.overworld().getBlockState(at).is(JollyRegistry.GREEN_PRESENT)), "no present");
		}
	}

	private static dev.jolly.entity.Steve him(net.minecraft.server.MinecraftServer s) {
		var all = s.overworld().getEntities(JollyRegistry.STEVE, e -> true);
		return all.isEmpty() ? null : (dev.jolly.entity.Steve) all.getFirst();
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
			dev.jolly.feature.Visits.next = who;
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
