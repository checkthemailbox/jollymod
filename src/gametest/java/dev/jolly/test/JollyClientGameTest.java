package dev.jolly.test;

import java.util.List;
import dev.jolly.client.MapArtClient;
import dev.jolly.client.phone.PhoneScreen;
import dev.jolly.client.phone.PhoneState;
import dev.jolly.client.phone.apps.CameraApp;
import dev.jolly.client.phone.apps.MessagesApp;
import dev.jolly.client.phone.apps.PhotosApp;
import dev.jolly.client.phone.apps.SantaApp;
import dev.jolly.client.phone.apps.SettingsApp;
import dev.jolly.client.phone.apps.WeatherApp;
import dev.jolly.entity.SantaSleigh;
import dev.jolly.feature.Pockets;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** Walks through every feature in a real client and saves a screenshot of each (run/screenshots). */
public class JollyClientGameTest implements FabricClientGameTest {
	private static final String TEST_IMAGE = java.util.Objects.requireNonNullElse(System.getenv("JOLLY_TEST_IMAGE"), "");

	@Override
	public void runTest(ClientGameTestContext ctx) {
		PhoneState.settings.lockScreen = false;
		String key = System.getenv("JOLLY_TEST_NEW_ONLY");
		if (WinterTest.run(ctx, key)) return;
		switch (key) {
			case "disc" -> festiveDisc(ctx);
			case "carlook" -> carLook(ctx);
			case "flip" -> carFlips(ctx);
			case "phone" -> phone(ctx);
			case "creatures" -> creatures(ctx);
			case "alpha" -> alpha(ctx, true);
			case "alphasea" -> alpha(ctx, false);
			case "alpharules" -> alphaRules(ctx);
			case "shield" -> shield(ctx);
			case "parry" -> parry(ctx);
			case "steve" -> steve(ctx, false);
			case "steveland" -> steve(ctx, true);
			case "cardamage" -> carDamage(ctx);
			case "cars" -> cars(ctx);
			case "drive" -> handling(ctx);
			case "speed" -> carSpeeds(ctx);
			case "update" -> update(ctx);
			case "hit" -> hitMobs(ctx);
			case "elytra" -> elytraSlot(ctx);
			case "land" -> LandTest.run(ctx);
			case "nether" -> LandTest.nether(ctx);
			case "end" -> LandTest.end(ctx);
			case "oldworld" -> LandTest.old(ctx);
			case "gubby" -> GubbyTest.run(ctx);
			case null, default -> everything(ctx);
		}
	}

	private static void everything(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
			s.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
			s.setSeed("jolly");
		}).create()) {
			sp.getConnection().waitForChunksRender();
			sp.getServer().runCommand("gamerule advance_time false");
			sp.getServer().runCommand("time set 1000");
			sp.getServer().runCommand("jolly decorate 8");
			ctx.waitTicks(100);
			sp.getConnection().waitForChunksRender();
			ctx.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(false));
			ctx.takeScreenshot("jolly_01_snowy_day");

			sp.getServer().runCommand("time set 14000");
			ctx.waitTicks(20);
			ctx.takeScreenshot("jolly_02_lights_night");

			// Santa flies in from ~110 blocks away; wait until he is close, then look at him
			sp.getServer().runCommand("jolly santa");
			ctx.waitFor(mc -> java.util.stream.StreamSupport.stream(mc.level.entitiesForRendering().spliterator(), false)
				.anyMatch(e -> e instanceof SantaSleigh && e.distanceTo(mc.player) < 28), 400);
			ctx.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(false));
			ctx.runOnClient(mc -> mc.level.entitiesForRendering().forEach(e -> {
				if (e instanceof SantaSleigh) mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, e.position());
			}));
			ctx.waitTicks(2);
			ctx.takeScreenshot("jolly_03_santa");
			sp.getServer().runCommand("kill @e[type=jollymod:santa_sleigh]");

			// pockets + phone in hand, seen from the front
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				p.setAttached(Pockets.POCKETS, new Pockets.Contents(new ItemStack(Items.DIAMOND_SWORD), new ItemStack(Items.TORCH)));
				p.setAttached(Pockets.PHONE_OUT, true);
				p.getAbilities().flying = true;
				p.onUpdateAbilities();
				p.teleportTo(p.getX(), p.getY() + 4, p.getZ());
			});
			sp.getServer().runCommand("time set 1000");
			ctx.runOnClient(mc -> {
				mc.player.setXRot(25);
				PhoneState.banners.clear();
				mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
			});
			ctx.waitTicks(10);
			ctx.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(false));
			ctx.takeScreenshot("jolly_04_pockets_phone");
			ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));

			// the phone itself, held in first person
			ctx.runOnClient(mc -> {
				mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
				mc.player.setXRot(10);
			});
			ctx.runOnClient(mc -> mc.getWindow().setWindowed(1920, 1080)); // phone shots at a real resolution
			ctx.setScreen(PhoneScreen::open);
			ctx.waitTicks(60);
			ctx.takeScreenshot("jolly_05_phone_home");
			for (Class<? extends dev.jolly.client.phone.PhoneApp> app : java.util.List.of(MessagesApp.class, SettingsApp.class, SantaApp.class, WeatherApp.class)) {
				ctx.runOnClient(mc -> {
					PhoneScreen s = (PhoneScreen) mc.gui.screen();
					s.launch(s.find(app));
				});
				ctx.waitTicks(15);
				ctx.takeScreenshot("jolly_06_phone_" + app.getSimpleName());
			}
			// camera: live viewfinder, then a photo, then the Photos app shows it
			ctx.runOnClient(mc -> {
				PhoneScreen s = (PhoneScreen) mc.gui.screen();
				s.launch(s.find(CameraApp.class));
			});
			ctx.waitTicks(15);
			ctx.takeScreenshot("jolly_08_camera");
			ctx.runOnClient(mc -> ((PhoneScreen) mc.gui.screen()).find(CameraApp.class).click(PhoneScreen.W / 2.0, PhoneScreen.H - 46, 0));
			ctx.waitTicks(40);
			ctx.runOnClient(mc -> {
				PhoneScreen s = (PhoneScreen) mc.gui.screen();
				s.launch(s.find(PhotosApp.class));
			});
			ctx.waitTicks(10);
			ctx.takeScreenshot("jolly_09_photos");
			ctx.setScreen(() -> null);

			tv(ctx, sp);
			duckAndElf(ctx, sp);
			gpuEggsAndPhotos(ctx, sp);
			naturalSpawns(ctx, sp);

			// png2map with a fixed file instead of the picker
			if (!TEST_IMAGE.isEmpty()) {
				ctx.runOnClient(mc -> MapArtClient.start(1, 1, false, TEST_IMAGE));
				ctx.waitTicks(80);
				ctx.runOnClient(mc -> mc.player.setXRot(40));
				ctx.waitTicks(40);
				ctx.takeScreenshot("jolly_07_map_art");
			}
		}
	}

	private static void tv(ClientGameTestContext ctx, TestSingleplayerContext sp) {
		// a TV three blocks north of the player, screen towards them, playing a video
		sp.getServer().runOnServer(server -> {
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			p.teleportTo(p.getX(), p.getY() + 3, p.getZ());
			var tv = p.blockPosition().north(3);
			p.level().setBlockAndUpdate(tv, dev.jolly.JollyRegistry.TV.defaultBlockState()
				.setValue(dev.jolly.block.TvBlock.FACING, net.minecraft.core.Direction.SOUTH));
			p.level().setBlockAndUpdate(tv.below(), net.minecraft.world.level.block.Blocks.SPRUCE_PLANKS.defaultBlockState());
		});
		ctx.runOnClient(mc -> {
			mc.player.setYRot(180);
			mc.player.setXRot(5);
		});
		ctx.waitTicks(5);
		sp.getServer().runCommand("execute as @p at @p rotated 180 5 run tv play https://www.youtube.com/watch?v=jNQXAC9IVRw");
		ctx.waitTicks(400); // Chromium start + page load
		ctx.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(false));
		ctx.takeScreenshot("jolly_10_tv");
		// a plain video file from another site (checked by the server first)
		sp.getServer().runCommand("execute as @p at @p rotated 180 5 run tv play https://interactive-examples.mdn.mozilla.net/media/cc0-videos/flower.webm");
		ctx.waitTicks(200);
		ctx.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(false));
		ctx.takeScreenshot("jolly_10b_tv_webm");
		sp.getServer().runCommand("execute as @p at @p rotated 180 5 run tv play https://interactive-examples.mdn.mozilla.net/media/cc0-videos/flower.mp4");
		ctx.waitTicks(200);
		ctx.takeScreenshot("jolly_10d_tv_mp4");
		// a web page with an embedded video
		sp.getServer().runCommand("execute as @p at @p rotated 180 5 run tv play https://developer.mozilla.org/en-US/docs/Web/HTML/Reference/Elements/video");
		ctx.waitTicks(300);
		ctx.takeScreenshot("jolly_10c_tv_page");
		sp.getServer().runCommand("execute as @p at @p rotated 180 5 run tv stop");
	}

	/** A duck hands over its graphics card (which repairs a sword), and an elf gives one present per day. */
	private static void duckAndElf(ClientGameTestContext ctx, TestSingleplayerContext sp) {
		sp.getServer().runOnServer(server -> {
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			var level = p.level();
			var duck = dev.jolly.JollyRegistry.DUCK.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
			duck.snapTo(p.getX() - 1, p.getY(), p.getZ() - 2.5, 20, 0);
			duck.setNoAi(true);
			level.addFreshEntity(duck);
			var duck2 = dev.jolly.JollyRegistry.DUCK.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
			duck2.snapTo(p.getX() - 2.2, p.getY(), p.getZ() - 3.5, -70, 0);
			duck2.setNoAi(true);
			level.addFreshEntity(duck2);
			var elf = dev.jolly.JollyRegistry.ELF.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
			elf.snapTo(p.getX() + 1.2, p.getY(), p.getZ() - 2.5, 160, 0);
			elf.setNoAi(true);
			level.addFreshEntity(elf);
		});
		ctx.runOnClient(mc -> {
			mc.player.setYRot(180);
			mc.player.setXRot(35);
		});
		ctx.waitTicks(10);
		ctx.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(false));
		ctx.takeScreenshot("jolly_13_duck_elf");

		String problem = sp.getServer().computeOnServer(server -> {
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			var area = p.getBoundingBox().inflate(6);
			var duck = p.level().getEntitiesOfClass(dev.jolly.entity.Duck.class, area).getFirst();
			p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			duck.mobInteract(p, net.minecraft.world.InteractionHand.MAIN_HAND);
			if (duck.hasCard() || !p.getMainHandItem().is(dev.jolly.JollyRegistry.GPU)) return "duck did not hand over its card";
			ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
			sword.setDamageValue(500);
			if (!sword.isValidRepairItem(p.getMainHandItem())) return "the card does not repair a sword";
			if (new ItemStack(Items.DIRT).isValidRepairItem(p.getMainHandItem())) return "the card repairs dirt";

			var elf = p.level().getEntitiesOfClass(dev.jolly.entity.Elf.class, area).getFirst();
			p.getInventory().clearContent();
			elf.interact(p, net.minecraft.world.InteractionHand.MAIN_HAND, p.position());
			elf.interact(p, net.minecraft.world.InteractionHand.MAIN_HAND, p.position());
			int presents = p.getInventory().countItem(dev.jolly.JollyRegistry.RED_PRESENT_ITEM)
				+ p.getInventory().countItem(dev.jolly.JollyRegistry.GREEN_PRESENT_ITEM)
				+ p.getInventory().countItem(dev.jolly.JollyRegistry.BLUE_PRESENT_ITEM);
			if (presents != 1) return "elf gave " + presents + " presents instead of 1";

			// the duck still carrying its card: dies, drops raw chicken (like a chicken) and the card
			var carrier = p.level().getEntitiesOfClass(dev.jolly.entity.Duck.class, area, dev.jolly.entity.Duck::hasCard).getFirst();
			var at = carrier.getBoundingBox().inflate(2);
			carrier.kill(p.level());
			var drops = p.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, at);
			if (drops.stream().noneMatch(i -> i.getItem().is(Items.CHICKEN) || i.getItem().is(Items.COOKED_CHICKEN))) return "duck dropped no chicken";
			if (drops.stream().noneMatch(i -> i.getItem().is(dev.jolly.JollyRegistry.GPU))) return "duck did not drop its card";
			return null;
		});
		if (problem != null) throw new AssertionError(problem);
		ctx.waitTicks(5);
		ctx.takeScreenshot("jolly_14_duck_without_card");
	}

	/** The 3D graphics card in hand and in the inventory, duck eggs and ducklings, and a photo sent in Messages. */
	private static void gpuEggsAndPhotos(ClientGameTestContext ctx, TestSingleplayerContext sp) {
		String problem = sp.getServer().computeOnServer(server -> {
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			var level = p.level();
			level.getEntitiesOfClass(dev.jolly.entity.Duck.class, p.getBoundingBox().inflate(16)).forEach(d -> d.discard());
			p.getInventory().clearContent();
			p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(dev.jolly.JollyRegistry.GPU));
			p.getInventory().setItem(1, new ItemStack(dev.jolly.JollyRegistry.GPU, 3));
			var duck = dev.jolly.JollyRegistry.DUCK.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
			duck.snapTo(p.getX() + 0.6, p.getY(), p.getZ() - 1.6, 200, 0);
			duck.setNoAi(true);
			level.addFreshEntity(duck);
			if (!duck.isFood(new ItemStack(Items.WHEAT_SEEDS))) return "ducks don't eat seeds";
			var baby = (dev.jolly.entity.Duck) duck.getBreedOffspring(level, duck);
			if (baby == null || baby.hasCard()) return "duckling missing or born with a card";
			baby.setBaby(true);
			baby.snapTo(p.getX() - 0.7, p.getY(), p.getZ() - 1.4, 160, 0);
			baby.setNoAi(true);
			level.addFreshEntity(baby);
			duck.eggTime = 1;
			return null;
		});
		if (problem != null) throw new AssertionError(problem);
		ctx.runOnClient(mc -> {
			mc.player.setYRot(180);
			mc.player.setXRot(40);
			mc.player.getInventory().setSelectedSlot(0);
		});
		ctx.waitTicks(10);
		int eggs = sp.getServer().computeOnServer(server -> {
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			return p.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, p.getBoundingBox().inflate(4),
				i -> i.getItem().is(Items.EGG)).size();
		});
		if (eggs == 0) throw new AssertionError("the duck laid no egg");
		ctx.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(false));
		ctx.takeScreenshot("jolly_15_gpu_in_hand_duck_egg");
		ctx.setScreen(() -> new net.minecraft.client.gui.screens.inventory.InventoryScreen(net.minecraft.client.Minecraft.getInstance().player));
		ctx.waitTicks(5);
		ctx.takeScreenshot("jolly_16_gpu_inventory");
		ctx.setScreen(() -> null);

		// send the newest camera photo to everyone, then look at it in Messages
		ctx.runOnClient(mc -> {
			java.io.File[] f = dev.jolly.client.phone.CameraFeed.photoDir().listFiles((d, n) -> n.endsWith(".png"));
			if (f == null || f.length == 0) throw new AssertionError("no camera photo to send");
			java.util.Arrays.sort(f, java.util.Comparator.comparingLong(java.io.File::lastModified).reversed());
			try {
				byte[] jpeg = dev.jolly.client.phone.PhoneImages.encode(f[0]);
				if (jpeg == null || jpeg.length > dev.jolly.net.Net.MAX_PHONE_IMAGE) throw new AssertionError("photo did not encode");
				net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new dev.jolly.net.Net.PhoneImageC2S("", jpeg));
			} catch (Exception e) {
				throw new AssertionError(e);
			}
		});
		ctx.waitTicks(20);
		boolean got = ctx.computeOnClient(mc -> {
			var msgs = PhoneState.conversations.get(PhoneState.EVERYONE);
			return msgs != null && !msgs.isEmpty() && msgs.getLast().image() != null;
		});
		if (!got) throw new AssertionError("the photo did not come back through the server");
		if (dev.jolly.client.phone.PhoneImages.decode(new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0, 1, 2}) != null)
			throw new AssertionError("a broken photo decoded");
		ctx.setScreen(PhoneScreen::open);
		ctx.waitTicks(20);
		ctx.runOnClient(mc -> {
			PhoneScreen s = (PhoneScreen) mc.gui.screen();
			MessagesApp app = s.find(MessagesApp.class);
			s.launch(app);
			app.openChat(PhoneState.EVERYONE);
		});
		ctx.waitTicks(15);
		ctx.takeScreenshot("jolly_17_phone_photo");
		ctx.runOnClient(mc -> ((PhoneScreen) mc.gui.screen()).find(MessagesApp.class).click(21, PhoneScreen.H - 25, 0));
		ctx.waitTicks(10);
		ctx.takeScreenshot("jolly_18_phone_photo_picker");
		ctx.setScreen(() -> null);
	}

	/** The slowest and the fastest car reach their top speed on flat land, and the server keeps up with them. */
	private static void carSpeeds(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			for (String c : List.of("gamemode creative @a", "gamerule spawn_mobs false", "time set 3000", "weather clear")) sp.getServer().runCommand(c);
			for (var kind : new dev.jolly.entity.Car.Kind[] {dev.jolly.entity.Car.Kind.TRANS_AM, dev.jolly.entity.Car.Kind.JESKO}) {
				sp.getServer().runCommand("tp @p " + (kind.ordinal() * 40 + 20) + " -60 0");
				ctx.waitTicks(30);
				sp.getServer().runOnServer(server -> {
					ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
					p.startRiding(putCar(p.level(), kind, kind.ordinal() * 40 + 20, -60, 0, 0), true, false);
				});
				ctx.waitTicks(20);
				ctx.getInput().holdKey(o -> o.keyUp);
				String how = driveUntil(ctx, 700, null, car -> car.getDeltaMovement().horizontalDistance() > kind.maxSpeed * 0.95);
				System.out.println("SPEED " + kind + " (" + kind.topSpeedKmh() + " km/h) " + how);
				if (how.startsWith("timed")) throw new AssertionError(kind + " never got fast: " + how);
				ctx.waitTicks(20);
				ctx.takeScreenshot("speed_" + kind.id);
				double client = ctx.computeOnClient(mc -> myCar(mc).getZ()), server = sp.getServer().computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().getVehicle().getZ());
				double fuel = sp.getServer().computeOnServer(s -> (double) ((dev.jolly.entity.Car) s.getPlayerList().getPlayers().getFirst().getVehicle()).fuel());
				System.out.printf(java.util.Locale.ROOT, "SPEED went %.0f blocks, the server says %.0f, fuel left %.2f%n", client, server, fuel);
				ctx.getInput().releaseKey(o -> o.keyUp);
				if (Math.abs(client - server) > 40) throw new AssertionError("the server lost the car");
				sp.getServer().runOnServer(s -> s.getPlayerList().getPlayers().getFirst().getVehicle().discard());
				ctx.waitTicks(10);
			}
		}
	}

	/** How cars drive: they build up a turn, hold a bend with a little slip, straighten out by themselves, slide on the handbrake, roll on and brake. */
	private static void handling(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().adjustSettings(w -> w.setGenerateStructures(false)).create()) {
			for (String c : List.of("gamemode creative @a", "gamerule spawn_mobs false", "time set 3000", "weather clear")) sp.getServer().runCommand(c);
			for (var kind : new dev.jolly.entity.Car.Kind[] {dev.jolly.entity.Car.Kind.CIVIC_TYPE_R, dev.jolly.entity.Car.Kind.MUSTANG, dev.jolly.entity.Car.Kind.JESKO}) {
				int x = kind.ordinal() * 300;
				sp.getServer().runCommand("tp @p " + x + " -60 0");
				ctx.waitTicks(30);
				sp.getServer().runOnServer(server -> {
					ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
					p.startRiding(putCar(p.level(), kind, x, -60, 0, 0), true, false);
				});
				ctx.waitFor(mc -> myCar(mc) != null, 60);
				ctx.runOnClient(mc -> {
					mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
					mc.player.setYRot(0);
					mc.player.setXRot(8);
					dev.jolly.client.CarGears.shift(myCar(mc), 3);
				});
				ctx.waitTicks(5);
				sp.getServer().runOnServer(server -> { // wild ones, parked in the way
					var mine = server.getPlayerList().getPlayers().getFirst().getVehicle();
					server.overworld().getEntities(dev.jolly.JollyRegistry.CAR, c -> c != mine).forEach(net.minecraft.world.entity.Entity::discard);
				});
				double[] bend = bend(ctx, 1, 30, false, "drive_" + kind.id + "_bend"), town = bend(ctx, 0.5, 30, false, null), fast = bend(ctx, 3, 30, false, null), slides = bend(ctx, 1, 14, true, "drive_" + kind.id + "_slide");
				System.out.printf(java.util.Locale.ROOT, "DRIVE %s first tick / most / last degrees a tick, slip, lean, slip a second after, speed left: 36 km/h %s, 72 km/h %s, 216 km/h %s, handbrake %s%n", kind.id, show(town), show(bend), show(fast), show(slides));
				double[] rolls = {roll(ctx, null, 40), roll(ctx, o -> o.keyDown, 40)};
				System.out.printf(java.util.Locale.ROOT, "DRIVE %s two seconds after 72 km/h: rolling %.0f, braking %.0f km/h%n", kind.id, rolls[0] * 72, rolls[1] * 72);
				float wear = ctx.computeOnClient(mc -> myCar(mc).wear());
				if (wear > 0) throw new AssertionError("it ran into something, so this says nothing about how it drives: " + wear + " at " + ctx.computeOnClient(mc -> myCar(mc).position()));
				if (bend[0] > bend[1] * 0.5) throw new AssertionError("it turns at once, like on rails");
				if (bend[1] < 3.5 || town[1] < 4 || fast[1] < 1.8 || bend[3] < 0.5) throw new AssertionError("it hardly turns, or does not lean");
				if (bend[2] > 20 || fast[2] > 20 || bend[4] > 3 || fast[4] > 3 || slides[4] > 12) throw new AssertionError(kind + " spins out in an ordinary bend, or never straightens out");
				if (slides[2] < 15 || slides[2] > 80) throw new AssertionError("no slide on the handbrake, or it goes right round: " + slides[2]);
				if (rolls[0] < 0.6 || rolls[1] > 0.02) throw new AssertionError("it does not roll on, or does not stop");
				double off = ctx.computeOnClient(mc -> myCar(mc).position()).distanceTo(sp.getServer().computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().getVehicle().position()));
				if (off > 4) throw new AssertionError("the server lost the car: " + off);
				sp.getServer().runOnServer(s -> s.getPlayerList().getPlayers().getFirst().getVehicle().discard());
				ctx.waitTicks(10);
			}
		}
	}

	private static String show(double[] v) {
		return String.format(java.util.Locale.ROOT, "%.1f/%.1f/%.1f %.0f %.1f %.0f %.0f", v[0], v[1], v[5], v[2], v[3], v[4], v[6] * 72);
	}

	static void launch(ClientGameTestContext ctx, double speed) {
		ctx.runOnClient(mc -> {
			var car = myCar(mc);
			float yaw = car.getYRot() * net.minecraft.util.Mth.DEG_TO_RAD;
			car.setDeltaMovement(-Math.sin(yaw) * speed, 0, Math.cos(yaw) * speed);
		});
	}

	private static double roll(ClientGameTestContext ctx, java.util.function.Function<net.minecraft.client.Options, net.minecraft.client.KeyMapping> key, int ticks) {
		launch(ctx, 1);
		if (key != null) ctx.getInput().holdKey(key);
		ctx.waitTicks(ticks);
		if (key != null) ctx.getInput().releaseKey(key);
		return ctx.computeOnClient(mc -> myCar(mc).getDeltaMovement().horizontalDistance());
	}

	/** Holds A for so long, then lets go for a second: the turn in the first tick and the most, the most slip and lean (degrees), the slip in the end, the last turn while holding it, and the speed. */
	private static double[] bend(ClientGameTestContext ctx, double speed, int ticks, boolean handbrake, String shot) {
		launch(ctx, speed);
		ctx.waitTicks(2);
		double[] r = new double[7];
		float[] yaw = {ctx.computeOnClient(mc -> myCar(mc).getYRot())};
		ctx.getInput().holdKey(o -> o.keyUp);
		ctx.getInput().holdKey(o -> o.keyLeft);
		if (handbrake) ctx.getInput().holdKey(o -> o.keyJump);
		for (int t = 0; t < ticks + 20; t++) {
			if (t == ticks) {
				ctx.getInput().releaseKey(o -> o.keyLeft);
				if (handbrake) ctx.getInput().releaseKey(o -> o.keyJump);
			}
			ctx.waitTick();
			boolean holds = t < ticks, first = t == 1;
			ctx.runOnClient(mc -> {
				var car = myCar(mc);
				var v = car.getDeltaMovement();
				double turn = Math.abs(net.minecraft.util.Mth.wrapDegrees(car.getYRot() - yaw[0])), slip = v.horizontalDistance() < 0.1 ? 0 : Math.abs(net.minecraft.util.Mth.wrapDegrees(Math.toDegrees(Math.atan2(-v.x, v.z)) - car.getYRot()));
				yaw[0] = car.getYRot();
				if (first) r[0] = turn;
				if (holds) {
					r[1] = Math.max(r[1], turn);
					r[5] = turn;
				}
				r[2] = Math.max(r[2], slip);
				r[3] = Math.max(r[3], Math.abs(car.flip));
				r[4] = slip;
				r[6] = v.horizontalDistance();
			});
			if (shot != null && t == ticks - 3) {
				ctx.takeScreenshot(shot);
				yaw[0] = ctx.computeOnClient(mc -> myCar(mc).getYRot()); // that took a tick or two
			}
		}
		ctx.getInput().releaseKey(o -> o.keyUp);
		return r;
	}

	static net.minecraft.world.entity.Mob put(ServerPlayer p, String mob, double right, double ahead, boolean ai) {
		var m = (net.minecraft.world.entity.Mob) net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getValue(dev.jolly.JollyMod.id(mob)).create(p.level(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
		m.snapTo(p.getX() - right, p.getY(), p.getZ() + ahead, 180, 0);
		m.setYBodyRot(180);
		m.setYHeadRot(180);
		m.setNoAi(!ai);
		p.level().addFreshEntity(m);
		return m;
	}

	static void clearMobs(TestSingleplayerContext sp) {
		sp.getServer().runCommand("kill @e[type=!player]"); // once for the mobs, once for what they dropped
		sp.getServer().runCommand("kill @e[type=!player]");
	}

	static dev.jolly.entity.Car myCar(net.minecraft.client.Minecraft mc) {
		return mc.player.getVehicle() instanceof dev.jolly.entity.Car car ? car : null;
	}

	/** Quick: what every car looks like from outside, from the driver's seat, and with its parts knocked off. */
	private static void carLook(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
			s.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
			s.setSeed("jolly");
		}).create()) {
			var server = sp.getServer();
			server.runCommand("gamerule advance_time false");
			server.runCommand("time set 2500");
			server.runCommand("weather clear");
			server.runCommand("tp @p 0.5 200 0.5");
			ctx.waitTicks(20);
			server.runCommand("fill -24 199 -24 24 199 24 smooth_stone");
			var kinds = dev.jolly.entity.Car.Kind.values();
			for (int i = 0; i < kinds.length; i++) server.runCommand("summon jollymod:car " + ((i % 4) * 5 - 7) + ".5 200 " + (i / 4 * 8) + ".5 {Kind:\"" + kinds[i].id + "\",Rotation:[150f,0f]}");
			server.runCommand("tp @p 0.5 202 -7.5 0 22");
			ctx.waitTicks(30);
			sp.getConnection().waitForChunksRender();
			ctx.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(false));
			ctx.takeScreenshot("carlook_lineup");
			ctx.runOnClient(mc -> { mc.options.enableVsync().set(false); mc.options.framerateLimit().set(260); });
			for (String view : List.of("0.5 202 -7.5 0 22", "0.5 202 -7.5 180 22", "0.5 202 3.5 0 22")) { // cars in sight, none in sight, among them
				server.runCommand("tp @p " + view);
				ctx.waitTicks(50);
				ctx.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(false));
				System.out.println("CARLOOK fps at " + view + ": " + ctx.computeOnClient(mc -> mc.getFps()));
			}
			ctx.takeScreenshot("carlook_close");
			for (var kind : kinds) {
				server.runOnServer(s -> {
					ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
					p.stopRiding();
					p.startRiding(s.overworld().getEntities(dev.jolly.JollyRegistry.CAR, c -> c.kind() == kind).getFirst(), true, true);
				});
				ctx.waitFor(mc -> myCar(mc) != null && myCar(mc).kind() == kind, 40);
				ctx.runOnClient(mc -> {
					mc.options.setCameraType(CameraType.FIRST_PERSON);
					mc.player.setYRot(myCar(mc).getYRot());
					mc.player.setXRot(18);
				});
				ctx.waitTicks(4);
				ctx.takeScreenshot("carlook_" + kind.id + "_driver");
				ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
				ctx.waitTicks(2);
				ctx.takeScreenshot("carlook_" + kind.id + "_outside");
				ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
			}
			server.runOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				p.stopRiding();
				for (int slot = 0; slot < kinds.length; slot++) p.getInventory().setItem(slot, new ItemStack(kinds[slot].item));
			});
			server.runCommand("tp @p 0.5 200 -7.5 0 10");
			ctx.waitTicks(30);
			ctx.takeScreenshot("carlook_items");
		}
	}

	/** Drives flat out (shifting up in time) until something is true, and says how it went: the longest jump, the height reached, the lean. */
	private static String driveUntil(ClientGameTestContext ctx, int ticks, String shotInAir, java.util.function.Predicate<dev.jolly.entity.Car> until) {
		int air = 0, longest = 0, shots = 0;
		double top = -99, fastest = 0;
		float noseUp = 0, noseDown = 0, most = 0;
		for (int t = 0; t < ticks; t++) {
			double[] now = ctx.computeOnClient(mc -> {
				var car = myCar(mc);
				if (car == null) return null;
				double v = Math.hypot(car.getDeltaMovement().x, car.getDeltaMovement().z);
				if (car.gear() < dev.jolly.entity.Car.TOP_GEAR && v > car.kind().gearTop(Math.max(1, car.gear())) * 0.9 || car.gear() < 1) dev.jolly.client.CarGears.shift(car, Math.max(1, car.gear() + 1));
				boolean off = mc.level.noCollision(car, car.getBoundingBox().move(0, -0.15, 0));
				return new double[] {off ? 1 : 0, car.getY(), v, car.nose, car.flip, until.test(car) ? 1 : 0};
			});
			if (now == null) return "no car";
			air = now[0] > 0 ? air + 1 : 0;
			longest = Math.max(longest, air);
			top = Math.max(top, now[1]);
			fastest = Math.max(fastest, now[2]);
			noseUp = Math.max(noseUp, (float) now[3]);
			noseDown = Math.min(noseDown, (float) now[3]);
			if (Math.abs(now[4]) > Math.abs(most)) most = (float) now[4];
			if (shotInAir != null && air == 5 && shots++ == 0) ctx.takeScreenshot(shotInAir);
			if (now[5] > 0) return String.format("after %d ticks: %.0f km/h, %d ticks in the air, top y %.2f, nose %.0f..%.0f, lean %.0f", t, fastest * 72, longest, top, noseDown, noseUp, most);
			ctx.waitTick();
		}
		return String.format("timed out: %.0f km/h, %d ticks in the air, top y %.2f, nose %.0f..%.0f, lean %.0f", fastest * 72, longest, top, noseDown, noseUp, most);
	}

	static dev.jolly.entity.Car putCar(net.minecraft.server.level.ServerLevel level, dev.jolly.entity.Car.Kind kind, double x, double y, double z, float yaw) {
		var car = dev.jolly.JollyRegistry.CAR.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
		car.setKind(kind);
		car.snapTo(x, y, z, yaw, 0);
		level.addFreshEntity(car);
		return car;
	}

	/** Jumping over a crest, landing, hitting a parked car in its side, rolling over and getting back onto the wheels. */
	private static void carFlips(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
			s.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
			s.setSeed("jolly");
		}).create()) {
			var server = sp.getServer();
			server.runCommand("gamerule advance_time false");
			server.runCommand("time set 2500");
			server.runCommand("tp @p 0.5 200 0.5 0 5");
			ctx.waitTicks(20);
			server.runOnServer(s -> {
				var level = s.overworld();
				for (int z = -5; z < 260; z++) for (int x = -12; x <= 12; x++) level.setBlockAndUpdate(new net.minecraft.core.BlockPos(x, 199, z), Blocks.SMOOTH_STONE.defaultBlockState());
				// a crest 3.5 high and 30 long, like the ones on the roads
				for (int z = 60; z < 90; z++) for (int x = -7; x <= 7; x++) {
					int eighths = (int) Math.round(3.5 * Math.pow(Math.sin(Math.PI * (z + 0.5 - 60) / 30), 2) * 8);
					for (int h = 0; h * 8 + 2 < eighths; h++) level.setBlockAndUpdate(new net.minecraft.core.BlockPos(x, 200 + h, z), (eighths - h * 8 > 6 ? Blocks.SMOOTH_STONE : Blocks.SMOOTH_STONE_SLAB).defaultBlockState());
				}
				s.getPlayerList().getPlayers().getFirst().startRiding(putCar(level, dev.jolly.entity.Car.Kind.JESKO, 0.5, 200, 0.5, 0), true, true);
			});
			ctx.waitFor(mc -> myCar(mc) != null, 40);
			ctx.waitTicks(60); // the server catches up with the building
			ctx.runOnClient(mc -> {
				mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
				mc.player.setYRot(-60);
				mc.player.setXRot(8);
			});
			ctx.getInput().holdKey(o -> o.keyUp);
			String slope = driveUntil(ctx, 200, null, c -> c.getZ() > 68);
			ctx.takeScreenshot("flip_1_up_the_slope");
			String jump = driveUntil(ctx, 200, "flip_2_jump", c -> c.getZ() > 125);
			ctx.takeScreenshot("flip_3_landed");
			ctx.getInput().releaseKey(o -> o.keyUp);
			System.out.println("FLIP slope " + slope + "; jump " + jump + "; damage " + server.computeOnServer(s -> s.overworld().getEntities(dev.jolly.JollyRegistry.CAR, c -> true).getFirst().wear()));
			if (slope.contains("timed out") || jump.contains("timed out") || jump.contains(" 0 ticks in the air")) throw new AssertionError("No jump over the crest: " + jump);
			if (server.computeOnServer(s -> s.overworld().getEntities(dev.jolly.JollyRegistry.CAR, c -> true).getFirst().wear()) > 0.15F) throw new AssertionError("A crest wrecks the car");

			// into the side of a parked car
			int victim = server.computeOnServer(s -> {
				var level = s.overworld();
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				p.stopRiding();
				level.getEntities(dev.jolly.JollyRegistry.CAR, c -> true).forEach(net.minecraft.world.entity.Entity::discard);
				p.startRiding(putCar(level, dev.jolly.entity.Car.Kind.MUSTANG, 0.5, 200, 100.5, 0), true, true);
				return putCar(level, dev.jolly.entity.Car.Kind.TRANS_AM, 0.5, 200, 150.5, 90).getId();
			});
			ctx.waitFor(mc -> myCar(mc) != null && myCar(mc).kind() == dev.jolly.entity.Car.Kind.MUSTANG, 40);
			ctx.runOnClient(mc -> mc.player.setYRot(-40));
			ctx.getInput().holdKey(o -> o.keyUp);
			String ram = driveUntil(ctx, 200, null, c -> c.level().getEntity(victim) instanceof dev.jolly.entity.Car o && Math.abs(o.flip) > 20);
			ctx.takeScreenshot("flip_4_rammed");
			ctx.waitTicks(5);
			ctx.takeScreenshot("flip_5_rolling");
			ctx.getInput().releaseKey(o -> o.keyUp);
			ctx.waitTicks(60);
			ctx.takeScreenshot("flip_6_rests");
			String after = server.computeOnServer(s -> {
				var o = (dev.jolly.entity.Car) s.overworld().getEntity(victim);
				return String.format("victim flip %.0f nose %.0f moved to %.1f %.1f %.1f wear %.2f parts %s", o.flip, o.nose, o.getX(), o.getY(), o.getZ(), o.wear(), parts(o.lost()));
			});
			System.out.println("FLIP ram " + ram + "; " + after);
			if (ram.contains("timed out")) throw new AssertionError("A hit in the side didn't roll the car over");

			// the driver's own car goes over; A or D brings it back
			ctx.runOnClient(mc -> {
				var car = myCar(mc);
				mc.options.setCameraType(CameraType.FIRST_PERSON);
				mc.player.setYRot(car.getYRot());
				mc.player.setXRot(5);
				car.shove(new net.minecraft.world.phys.Vec3(0.3, 0.3, 0), 0, -17);
			});
			ctx.waitTicks(6);
			ctx.takeScreenshot("flip_7_inside");
			ctx.waitTicks(60);
			float lies = ctx.computeOnClient(mc -> myCar(mc).flip);
			float server1 = server.computeOnServer(s -> ((dev.jolly.entity.Car) s.getPlayerList().getPlayers().getFirst().getVehicle()).flip);
			ctx.takeScreenshot("flip_8_inside_rests");
			ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
			ctx.waitTicks(2);
			ctx.takeScreenshot("flip_9_outside_rests");
			ctx.getInput().holdKey(lies > 0 ? o -> o.keyLeft : o -> o.keyRight);
			int ticks = 0;
			while (ticks < 200 && ctx.computeOnClient(mc -> myCar(mc).tumbling())) {
				ctx.waitTick();
				ticks++;
			}
			ctx.getInput().releaseKey(lies > 0 ? o -> o.keyLeft : o -> o.keyRight);
			ctx.waitTicks(10);
			System.out.println("FLIP own car lies at " + lies + " (server " + server1 + "), back on its wheels after " + ticks + " ticks at " + ctx.computeOnClient(mc -> myCar(mc).flip));
			if (Math.abs(lies) < 45 || Math.abs(server1 - lies) > 5 || ticks >= 200) throw new AssertionError("Rolling over and back doesn't work");
			ctx.takeScreenshot("flip_10_recovered");

			// somebody outside pushes the other one upright
			server.runOnServer(s -> {
				var level = s.overworld();
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				p.stopRiding();
				var o = (dev.jolly.entity.Car) level.getEntity(victim);
				if (!o.overturned()) o.shove(new net.minecraft.world.phys.Vec3(0, 0.3, 0), 0, 16);
			});
			ctx.waitTicks(60);
			String pushed = server.computeOnServer(s -> {
				var o = (dev.jolly.entity.Car) s.overworld().getEntity(victim);
				boolean over = o.overturned();
				o.interact(s.getPlayerList().getPlayers().getFirst(), net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.phys.Vec3.ZERO);
				return "over " + over + " at " + o.flip;
			});
			ctx.waitTicks(50);
			System.out.println("FLIP push: " + pushed + ", then " + server.computeOnServer(s -> ((dev.jolly.entity.Car) s.overworld().getEntity(victim)).flip));
			if (server.computeOnServer(s -> ((dev.jolly.entity.Car) s.overworld().getEntity(victim)).overturned()) && pushed.contains(" 9")) throw new AssertionError("Nobody can push a car upright");
		}
	}

	/** The phone comes out of the pocket and goes on, a finger opens an app and presses in it, and it goes back; also as others see it. */
	private static void phone(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			sp.getServer().runCommand("time set 2500");
			ctx.waitTicks(60);
			ctx.runOnClient(mc -> {
				mc.gui.hud.getChat().clearMessages(false);
				mc.options.setCameraType(CameraType.FIRST_PERSON);
			});
			long[] start = new long[1];
			ctx.setScreen(PhoneScreen::open);
			ctx.waitTicks(5);
			ctx.setScreen(() -> null);
			ctx.runOnClient(mc -> {
				mc.gui.setScreen(PhoneScreen.open());
				start[0] = System.currentTimeMillis();
			});
			for (int i = 0; i < 9; i++) {
				ctx.takeScreenshot("phone_out_" + i);
				System.out.println("PHONE picture " + i + " after " + (System.currentTimeMillis() - start[0]) + " ms");
				ctx.waitTicks(2);
			}
			ctx.waitTicks(15);
			// a real click on the third icon of the second row
			double[] at = ctx.computeOnClient(mc -> {
				var phone = (PhoneScreen) mc.gui.screen();
				double gui = mc.getWindow().getGuiScale();
				return new double[] {(phone.screenLeft() + phone.guiScale() * 124) * gui, (phone.screenTop() + phone.guiScale() * 184) * gui};
			});
			ctx.getInput().setCursorPos(at[0], at[1]);
			ctx.waitTicks(2);
			ctx.getInput().holdMouse(0);
			String early = ctx.computeOnClient(mc -> String.valueOf(((PhoneScreen) mc.gui.screen()).current()));
			ctx.waitTicks(1);
			ctx.takeScreenshot("phone_tap_0");
			ctx.waitTicks(3);
			ctx.takeScreenshot("phone_tap_1");
			ctx.getInput().releaseMouse(0);
			for (int i = 2; i < 6; i++) {
				ctx.waitTicks(4);
				ctx.takeScreenshot("phone_tap_" + i);
			}
			String app = ctx.computeOnClient(mc -> ((PhoneScreen) mc.gui.screen()).current() == null ? "none" : ((PhoneScreen) mc.gui.screen()).current().name);
			System.out.println("PHONE before the finger is there: " + early + ", after: " + app);
			if (!early.equals("null") || app.equals("none")) throw new AssertionError("The finger does not open apps");
			ctx.runOnClient(mc -> ((PhoneScreen) mc.gui.screen()).closePhone());
			ctx.waitTicks(3);
			ctx.takeScreenshot("phone_in");
			ctx.waitFor(mc -> mc.gui.screen() == null, 20);
			// from outside
			ctx.runOnClient(mc -> {
				mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
				mc.options.fov().set(30);
				mc.player.setXRot(-15);
			});
			ctx.waitTicks(20);
			for (boolean out : new boolean[] {true, false}) {
				sp.getServer().runOnServer(s -> s.getPlayerList().getPlayers().getFirst().setAttached(Pockets.PHONE_OUT, out));
				for (int i = 0; i < (out ? 6 : 3); i++) {
					ctx.waitTicks(out ? 4 : 3);
					ctx.takeScreenshot("phone_body_" + (out ? "out_" : "in_") + i);
					if (i == 4) ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
				}
			}
		}
	}

	/** The animals and monsters of the new biomes: how they look, that they walk and fight, and that each is heard with its own sounds. */
	/** The world under the void: digging through the bedrock, falling into it, and its old rules and looks. */
	private static void alpha(ClientGameTestContext ctx, boolean ground) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			var server = sp.getServer();
			server.runCommand("gamerule send_command_feedback false");
			server.runCommand("time set noon");
			server.runCommand("difficulty normal"); // peaceful heals, which would hide what the landing does
			// solid ground to land on
			server.runCommand("execute in jollymod:alpha run forceload add -20 -20 20 20");
			ctx.waitTicks(60);
			if (ground) server.runCommand("execute in jollymod:alpha run fill -20 90 -20 20 90 20 grass_block");
			server.runCommand("gamemode survival @a");
			server.runCommand("clear @a");
			// a shaft with one block of bedrock left, and the tool for it
			server.runCommand("execute as @a at @s run fill ~-1 -63 ~-1 ~1 -58 ~1 air");
			server.runCommand("execute as @a at @s run fill ~-1 -64 ~-1 ~1 -64 ~1 bedrock");
			server.runCommand("effect give @a haste 30 4 true");
			server.runOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				p.getInventory().setItem(0, new ItemStack(net.minecraft.world.item.Items.DIAMOND_PICKAXE));
				p.getInventory().setItem(1, new ItemStack(net.minecraft.world.item.Items.COOKED_PORKCHOP, 5));
				p.getInventory().setItem(2, new ItemStack(net.minecraft.world.item.Items.GRASS_BLOCK, 5));
				p.getInventory().setItem(3, new ItemStack(net.minecraft.world.item.Items.OAK_DOOR, 5));
				p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(net.minecraft.world.item.Items.IRON_CHESTPLATE));
			});
			server.runCommand("execute as @a at @s run tp @s ~ -63 ~ 0 90");
			ctx.waitTicks(20);
			ctx.getInput().holdKey(o -> o.keyAttack);
			ctx.waitTicks(30);
			ctx.takeScreenshot("alpha_0_bedrock");
			int dug = ctx.waitFor(mc -> mc.player.getY() < -66 || dev.jolly.feature.Alpha.in(mc.level), 200);
			ctx.getInput().releaseKey(o -> o.keyAttack);
			// falling: never a loading screen, never slower than before
			boolean[] screen = {false};
			double[] slowest = {-9}, last = {0};
			int[] change = {-1};
			for (int t = 0; t < 400; t++) {
				int now = t;
				boolean landed = ctx.computeOnClient(mc -> {
					screen[0] |= mc.gui.screen() != null;
					boolean in = dev.jolly.feature.Alpha.in(mc.level);
					if (in && change[0] < 0) change[0] = now;
					if (in && !mc.player.onGround() && !mc.player.isInWater() && mc.player.getY() > 135) slowest[0] = Math.max(slowest[0], mc.player.getDeltaMovement().y);
					boolean down = in && (mc.player.onGround() || mc.player.isInWater());
					if (!down) last[0] = mc.player.getDeltaMovement().y;
					return down;
				});
				if (landed) break;
				if (t % 8 == 0) ctx.takeScreenshot("alpha_1_fall_" + (100 + t));
				ctx.waitTicks(1);
			}
			ctx.waitTicks(15);
			var state = ctx.computeOnClient(mc -> mc.player.getHealth() + " health at " + mc.player.position() + " in " + mc.level.dimension().identifier());
			System.out.println("ALPHA dug " + dug + " ticks, changed after " + change[0] + ", screen " + screen[0] + ", slowest " + slowest[0] + ", landed with " + last[0] + ", " + state);
			if (last[0] < -0.45) throw new AssertionError("Not a soft landing: " + last[0]);
			if (screen[0]) throw new AssertionError("A screen came up on the way into the Alpha world");
			if (change[0] < 0 || slowest[0] > -1) throw new AssertionError("Did not fall into the Alpha world: " + slowest[0]);
			if (!state.startsWith("20.0")) throw new AssertionError("The fall hurt: " + state);
			server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 0 5");
			ctx.waitTicks(40);
			ctx.takeScreenshot("alpha_2_land");
			server.runCommand("effect give @a resistance infinite 4 true"); // the test drops them from high up for its pictures
			// food heals at once
			server.runOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				p.setHealth(6);
				p.getInventory().setSelectedSlot(1);
			});
			ctx.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(1));
			ctx.waitTicks(10);
			ctx.getInput().pressKey(o -> o.keyUse);
			ctx.waitTicks(3);
			float health = ctx.computeOnClient(mc -> mc.player.getHealth());
			int left = ctx.computeOnClient(mc -> mc.player.getInventory().getItem(1).getCount());
			if (health < 14 || health > 15 || left != 4) throw new AssertionError("Eating: health " + health + ", " + left + " left");
			ctx.takeScreenshot("alpha_3_eaten");
			for (int yaw = 0; yaw < 360; yaw += 180) {
				server.runCommand("execute as @a at @s run tp @s ~ ~12 ~ " + yaw + " 15");
				ctx.waitTicks(2);
				ctx.takeScreenshot("alpha_4_view_" + yaw);
				ctx.waitTicks(12);
			}
			// everything that has an old picture, in a row
			String in = "execute in jollymod:alpha run ";
			server.runCommand(in + "fill -14 99 -6 14 99 14 grass_block");
			server.runCommand(in + "tp @a 0.5 100 0.5 0 12");
			ctx.waitTicks(5);
			String[] blocks = {"stone", "cobblestone", "mossy_cobblestone", "bricks", "oak_planks", "oak_log", "oak_leaves", "bookshelf", "crafting_table", "furnace", "tnt", "glass", "white_wool", "iron_block", "gold_block",
				"diamond_block", "diamond_ore", "gold_ore", "iron_ore", "coal_ore", "redstone_ore", "obsidian", "spawner", "snow_block", "ice", "clay", "jukebox", "sand", "gravel", "bedrock", "sponge", "cactus"};
			for (int i = 0; i < blocks.length; i++) server.runCommand(in + "setblock " + (i % 16 - 8) + " " + (100 + i / 16) + " 12 " + blocks[i]);
			for (String b : new String[] {"ladder[facing=north] 5 102 11", "torch 4 102 12", "poppy 3 100 9", "dandelion 2 100 9", "oak_sapling 1 100 9", "red_mushroom 0 100 9", "wheat[age=7] -9 100 9", "rail -2 100 9", "sugar_cane -3 100 9"})
				server.runCommand(in + "setblock " + b.substring(b.indexOf(' ') + 1) + " " + b.substring(0, b.indexOf(' ')) + " strict");
			String[] mobs = {"zombie", "skeleton", "creeper", "spider", "pig", "cow", "chicken", "sheep", "slime"};
			server.runCommand("difficulty normal");
			for (int i = 0; i < mobs.length; i++) server.runCommand(in + "summon " + mobs[i] + " " + (7.5 - i * 1.8) + " 100 7 {NoAI:1b,Size:1,Rotation:[180f,0f],PersistenceRequired:1b,equipment:{" + (i == 0 ? "chest:{id:diamond_chestplate},legs:{id:iron_leggings},head:{id:golden_helmet}" : "head:{id:stone_button}") + "}}");
			ctx.waitTicks(15);
			ctx.takeScreenshot("alpha_5_things");
			// swords and bows are as fast as the clicks
			if (ctx.computeOnClient(mc -> mc.player.getItemSwapScale(1) + mc.player.getAttackStrengthScale(0)) < 1) throw new AssertionError("Hits have to wait");
			server.runCommand("item replace entity @a hotbar.4 with bow");
			server.runCommand("item replace entity @a hotbar.5 with arrow 8");
			ctx.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(4));
			ctx.waitTicks(8);
			for (int i = 0; i < 3; i++) {
				ctx.getInput().pressKey(o -> o.keyUse);
				ctx.waitTicks(3);
			}
			int arrows = ctx.computeOnClient(mc -> mc.player.getInventory().getItem(5).getCount());
			System.out.println("ALPHA arrows left " + arrows);
			if (arrows != 5) throw new AssertionError("A click is not a shot: " + arrows + " arrows left");
			ctx.takeScreenshot("alpha_6_bow");
		}
	}

	/** The watcher, and the way home: Steve comes, waves and opens his hole, and the player walks through it. */
	private static void steve(ClientGameTestContext ctx, boolean land) {
		var world = land ? ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> s.setSeed("5")) : ctx.worldBuilder();
		try (TestSingleplayerContext sp = world.create()) {
			var server = sp.getServer();
			server.runCommand("gamerule send_command_feedback false");
			server.runCommand("time set 2000");
			server.runCommand("difficulty peaceful");
			server.runCommand("gamemode survival @a");
			// home: a gold block to know it by, and a view
			if (!land) {
				server.runCommand("fill -12 -60 -12 -10 -58 -10 gold_block");
				server.runCommand("spawnpoint @a 0 -60 0");
			}
			ctx.waitTicks(5);
			server.runCommand("execute in jollymod:alpha run forceload add 90 90 130 130");
			ctx.waitTicks(60);
			server.runCommand("execute in jollymod:alpha run fill 80 70 80 130 81 130 air");
			server.runCommand("execute in jollymod:alpha run fill 80 69 80 130 69 130 grass_block");
			server.runCommand("execute in jollymod:alpha run tp @a 100 70 100 0 5");
			ctx.waitTicks(60);
			System.out.println("STEVE starts " + ctx.computeOnClient(mc -> mc.player.position() + " " + mc.level.dimension().identifier() + " " + mc.player.getHealth()));
			boolean there = server.computeOnServer(s -> dev.jolly.feature.Watcher.appear(s.getPlayerList().getPlayers().getFirst()));
			if (there) {
				server.runOnServer(s -> {
					ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
					for (var e : p.level().getAllEntities()) if (e instanceof dev.jolly.entity.Steve w) p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, w.getEyePosition());
				});
				ctx.runOnClient(mc -> mc.options.fov().set(30));
				ctx.waitTicks(10);
				ctx.takeScreenshot("steve_0_watcher");
				ctx.runOnClient(mc -> mc.options.fov().set(70));
				ctx.waitTicks(60);
				boolean gone = server.computeOnServer(s -> {
					for (var e : s.getLevel(dev.jolly.feature.Alpha.LEVEL).getAllEntities()) if (e instanceof dev.jolly.entity.Steve) return false;
					return true;
				});
				if (!gone) throw new AssertionError("The watcher stays when he is looked at");
			}
			server.runCommand("execute in jollymod:alpha run tp @a 100 70 100 0 5");
			ctx.waitTicks(5);
			ctx.runOnClient(mc -> {
				PhoneScreen phone = PhoneScreen.open();
				mc.gui.setScreen(phone);
				phone.launch(phone.find(dev.jolly.client.phone.apps.HomeApp.class));
			});
			ctx.waitTicks(40);
			ctx.takeScreenshot("steve_0_phone");
			ctx.runOnClient(mc -> {
				if (!((PhoneScreen) mc.gui.screen()).find(dev.jolly.client.phone.apps.HomeApp.class).click(80, 190, 0)) throw new AssertionError("The button is somewhere else");
			});
			// watch him all the way
			String[] acts = {"WALK", "WAVE", "OPEN", "SHOW"};
			int act = 0, shots = 0;
			for (int t = 0; t < 700 && act < 4; t += 2) {
				if (act == 0) System.out.println("STEVE walks " + ctx.computeOnClient(mc -> {
					for (var e : mc.level.entitiesForRendering()) if (e instanceof dev.jolly.entity.Steve w) return w.act() + " swings " + w.walkAnimation.position() + " speed " + w.walkAnimation.speed() + " at " + w.position() + " age " + w.tickCount;
					return "nobody";
				}));
				server.runOnServer(s -> {
					ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
					for (var e : p.level().getAllEntities()) if (e instanceof dev.jolly.entity.Steve w) p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, w.getEyePosition());
				});
				ctx.waitTicks(2);
				String now = server.computeOnServer(s -> {
					for (var e : s.getLevel(dev.jolly.feature.Alpha.LEVEL).getAllEntities()) if (e instanceof dev.jolly.entity.Steve w) return w.act().name();
					return "";
				});
				if (now.isEmpty() || now.equals("IDLE")) continue;
				while (!acts[act].equals(now)) {
					act++;
					shots = 0;
				}
				if (act == 3) break;
				if (shots++ % (act == 0 ? 45 : 6) == 5) ctx.takeScreenshot("steve_1_" + act + "_" + (100 + shots));
			}
			boolean ready = ctx.computeOnClient(mc -> dev.jolly.client.alpha.Glimpse.ready());
			System.out.println("STEVE act " + act + ", land ready " + ready);
			if (act != 3 || !ready) throw new AssertionError("Steve did not open the way: " + act + " " + ready);
			// look at the hole and walk into it
			server.runOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				for (var e : p.level().getAllEntities()) if (e instanceof dev.jolly.entity.Steve w) {
					var hole = dev.jolly.feature.Guide.world(w.position(), w.getYRot(), new net.minecraft.world.phys.Vec3(1.75, 1.5, -0.35));
					p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, hole);
				}
			});
			ctx.waitTicks(10);
			ctx.takeScreenshot("steve_2_hole");
			// what happens over there is to be seen at once, and what is thrown comes out there
			throughHole(server, true, "diamond");
			ctx.waitTicks(3);
			ctx.takeScreenshot("steve_2_hole_a");
			ctx.waitTicks(25);
			ctx.takeScreenshot("steve_2_hole_b");
			String seen = ctx.computeOnClient(mc -> dev.jolly.client.alpha.Glimpse.seen()), fell = lies(server, net.minecraft.world.level.Level.OVERWORLD, Items.DIAMOND);
			String arrow = server.computeOnServer(s -> {
				for (var e : s.overworld().getAllEntities()) if (e instanceof net.minecraft.world.entity.projectile.arrow.Arrow) return e.position().toString();
				return "";
			});
			System.out.println("STEVE sees " + seen + ", the diamond: " + fell + ", the arrow: " + arrow);
			if (!seen.contains("pig") || !seen.contains("item") || !seen.contains("arrow") || !seen.contains("chest") || fell.isEmpty()) throw new AssertionError("Beyond the hole: " + seen + ", the diamond: " + fell + ", the arrow: " + arrow);
			server.runCommand("execute in jollymod:alpha run kill @e[type=item]"); // picking up flowers lowers the hand
			server.runCommand("item replace entity @a weapon.mainhand with iron_sword");
			ctx.waitTicks(15);
			ctx.getInput().holdKey(o -> o.keyUp);
			boolean screen = false, home = false;
			net.minecraft.world.phys.Vec3 last = null;
			double most = 0, least = 9, hand = 9;
			boolean shot = false;
			int walked = 0;
			for (int t = 0; t < 80 && walked < 14; t++) {
				ctx.waitTicks(1);
				screen |= ctx.computeOnClient(mc -> mc.gui.screen() != null);
				boolean in = ctx.computeOnClient(mc -> mc.level.dimension() == net.minecraft.world.level.Level.OVERWORLD);
				var from = ctx.computeOnClient(mc -> dev.jolly.client.alpha.Glimpse.from(mc.player));
				if (last != null && t > 12 && walked < 7 && from.y == last.y) { // a step down is no jump
					double step = from.subtract(last).horizontalDistance() / (shot ? 2 : 1); // a picture takes a tick
					most = Math.max(most, step);
					least = Math.min(least, step);
				}
				last = from;
				System.out.println("STEVE steps " + t + " " + in + " " + from + " " + ctx.computeOnClient(mc -> mc.player.getYRot() + " hand " + ((dev.jolly.client.mixin.HeldAccessor) mc.player.firstPersonHandsAndItems()).jolly$mainHandHeight() + " swap " + mc.player.getItemSwapScale(1) + " " + mc.player.getMainHandItem() + " seen " + ((dev.jolly.client.mixin.HeldAccessor) mc.player.firstPersonHandsAndItems()).jolly$mainHandItem() + " bob " + mc.player.avatarState().getInterpolatedWalkDistance(1)));
				if (in) walked++;
				home |= in;
				if (in && walked < 7) hand = Math.min(hand, ctx.computeOnClient(mc -> (double) ((dev.jolly.client.mixin.HeldAccessor) mc.player.firstPersonHandsAndItems()).jolly$mainHandHeight()));
				shot = home && walked < 4 || t % 4 == 0;
				if (shot) ctx.takeScreenshot("steve_3_through_" + (100 + t));
			}
			ctx.getInput().releaseKey(o -> o.keyUp);
			System.out.println("STEVE a step is " + least + " to " + most + ", hand " + hand);
			if (most > 0.25 || hand < 0.99 || least < 0.17) throw new AssertionError("The player jumps on the way through: " + least + " to " + most);
			// and look back
			ctx.waitTicks(4);
			ctx.runOnClient(mc -> mc.player.setYRot(mc.player.getYRot() + 180));
			throughHole(server, false, "emerald");
			String then = "";
			for (int t = 0; t < 560; t += 2) {
				ctx.waitTicks(2);
				String now = ctx.computeOnClient(mc -> dev.jolly.client.alpha.Glimpse.goodbye());
				if (!now.equals(then)) System.out.println("STEVE says goodbye: " + now + " after " + t);
				if (now.equals("gone")) {
					then = now;
					break;
				}
				if (!now.equals(then) || t % (now.equals("FIGHT") ? 4 : 14) == 0) ctx.takeScreenshot("steve_5_bye_" + (100 + t));
				then = now;
			}
			String back = lies(server, dev.jolly.feature.Alpha.LEVEL, Items.EMERALD);
			System.out.println("STEVE the emerald went back: " + back);
			if (back.isEmpty()) throw new AssertionError("Nothing can be thrown back");
			if (!then.equals("gone")) throw new AssertionError("The hole stays open: " + then);
			ctx.waitTicks(10);
			ctx.takeScreenshot("steve_4_home");
			var at = ctx.computeOnClient(mc -> mc.player.position().toString() + " " + mc.player.getHealth());
			System.out.println("STEVE home " + home + ", screen " + screen + ", at " + at);
			if (!home || screen) throw new AssertionError("The way home: " + home + ", a screen: " + screen);
		}
	}

	private static net.minecraft.world.phys.Vec3 way;

	/** Throws something and shoots something through the hole; at first there is also a pig, a chest and gold put down at home. */
	private static void throughHole(net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext server, boolean first, String what) {
		server.runOnServer(s -> {
			ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
			var level = p.level();
			if (first) {
				var v = dev.jolly.feature.Guide.hole(p);
				way = v[0].subtract(p.position()).multiply(1, 0, 1).normalize();
				var home = v[1];
				var over = s.overworld();
				var side = way.yRot((float) Math.PI / 2);
				var chest = net.minecraft.core.BlockPos.containing(home.add(way.scale(5)).add(side));
				over.setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
				over.setBlockAndUpdate(chest.above(2), Blocks.GOLD_BLOCK.defaultBlockState());
				var pig = net.minecraft.world.entity.EntityTypes.PIG.create(over, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				pig.setPos(home.add(way.scale(5)).subtract(side));
				over.addFreshEntity(pig);
			}
			var dir = first ? way : way.scale(-1);
			var from = dev.jolly.feature.Guide.hole(p)[first ? 0 : 1].subtract(dir.scale(1.2)).add(0, 1.4, 0);
			var stack = new net.minecraft.world.item.ItemStack(first ? Items.DIAMOND : Items.EMERALD);
			level.addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(level, from.x, from.y, from.z, stack, dir.x * 0.3, 0.1, dir.z * 0.3));
			if (first) {
				var arrow = new net.minecraft.world.entity.projectile.arrow.Arrow(level, from.x, from.y + 0.3, from.z, new net.minecraft.world.item.ItemStack(Items.ARROW), null);
				arrow.shoot(dir.x, 0, dir.z, 1, 0); // slow: only 40 blocks are shown
				level.addFreshEntity(arrow);
			}
			System.out.println("STEVE throws a " + what);
		});
	}

	private static String lies(net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext server, net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> where, net.minecraft.world.item.Item what) {
		return server.computeOnServer(s -> {
			for (var e : s.getLevel(where).getAllEntities()) if (e instanceof net.minecraft.world.entity.item.ItemEntity i && i.getItem().is(what)) return i.position().toString();
			return "";
		});
	}

	private static int countShields(ServerPlayer p) {
		return p.getInventory().countItem(Items.SHIELD);
	}

	/** The Festive Disc comes out of presents, and a jukebox plays its song until the disc is taken out. */
	private static void festiveDisc(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			var server = sp.getServer();
			var heard = new java.util.concurrent.ConcurrentLinkedQueue<String>();
			ctx.runOnClient(mc -> mc.getSoundManager().addListener((sound, set, range) -> heard.add(sound.getIdentifier().toString())));
			server.runCommand("forceload add 85 85 115 125");
			ctx.waitTicks(40);
			for (String c : List.of("gamemode survival @a", "time set noon", "fill 98 100 98 104 100 106 stone", "fill 98 101 98 104 105 106 air", "tp @a 100.5 101 100.5 0 35",
				"setblock 100 101 102 jukebox", "item replace entity @a weapon.mainhand with jollymod:festive_disc")) server.runCommand(c);
			ctx.waitTicks(40);
			var at = new net.minecraft.core.BlockPos(100, 101, 102);
			ctx.takeScreenshot("disc-hand");
			ctx.getInput().pressKey(o -> o.keyUse);
			ctx.waitTicks(30);
			ctx.takeScreenshot("disc-jukebox");
			String wrong = server.computeOnServer(s -> {
				var p = s.getPlayerList().getPlayers().getFirst();
				var box = (net.minecraft.world.level.block.entity.JukeboxBlockEntity) p.level().getBlockEntity(at);
				var song = box.getSongPlayer().getSong();
				if (song == null || !song.description().getString().equals("Last Christmas")) return "the jukebox plays " + song;
				if (!p.getMainHandItem().isEmpty()) return "the disc is still in the hand";
				var r = net.minecraft.util.RandomSource.create(1);
				int discs = 0;
				for (int i = 0; i < 2000; i++) if (dev.jolly.feature.Christmas.rollGift(r).is(dev.jolly.JollyRegistry.FESTIVE_DISC)) discs++;
				return discs == 0 ? "no disc in 2000 presents" : "";
			});
			if (!wrong.isEmpty()) throw new AssertionError(wrong);
			if (!heard.contains("jollymod:music_disc.last_christmas")) throw new AssertionError("the song was not played, only " + heard);
			ctx.getInput().pressKey(o -> o.keyUse);
			ctx.waitTicks(10);
			if (server.computeOnServer(s -> ((net.minecraft.world.level.block.entity.JukeboxBlockEntity) s.overworld().getBlockEntity(at)).getSongPlayer().isPlaying()))
				throw new AssertionError("the song goes on without the disc");
		}
	}

	/** Attack with a raised shield bashes who stands in front, and not who stands behind. */
	private static void shield(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			var server = sp.getServer();
			WinterTest.floor(ctx, server, "survival");
			server.runCommand("item replace entity @a weapon.offhand with shield");
			for (double z : new double[] {103, 98}) server.runOnServer(s -> {
				var husk = net.minecraft.world.entity.EntityTypes.HUSK.create(s.overworld(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				husk.setPos(100.5, 101, z);
				s.overworld().addFreshEntity(husk);
			});
			ctx.getInput().holdKey(o -> o.keyUse);
			ctx.waitTicks(9);
			ctx.getInput().pressKey(o -> o.keyAttack);
			ctx.waitTicks(4);
			ctx.takeScreenshot("shield_bash");
			ctx.getInput().releaseKey(o -> o.keyUse);
			String got = server.computeOnServer(s -> {
				var out = new StringBuilder();
				for (var h : s.overworld().getEntities(net.minecraft.world.entity.EntityTypes.HUSK, e -> true)) out.append(h.getZ() > 100 ? "front " : "behind ").append(Math.round(h.getHealth())).append(' ');
				return out.append("worn ").append(s.getPlayerList().getPlayers().getFirst().getOffhandItem().getDamageValue()).toString();
			});
			System.out.println("(winter) shield " + got);
			WinterTest.check(got.contains("front 17") && got.contains("behind 20"), "shield: " + got);
		}
	}

	/** A sword blocks half of a hit; raised in time it parries hits and arrows, in the Overworld and in the Alpha world. */
	private static void parry(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			var server = sp.getServer();
			server.runCommand("gamerule send_command_feedback false");
			server.runCommand("gamerule spawn_mobs false");
			server.runCommand("gamerule natural_health_regeneration false");
			server.runCommand("difficulty normal");
			server.runCommand("gamemode survival @a");
			var wrong = new StringBuilder();
			for (String where : List.of("minecraft:overworld", "jollymod:alpha")) {
				server.runCommand("execute in " + where + " run forceload add 90 90 110 110");
				ctx.waitTicks(40);
				server.runCommand("execute in " + where + " run fill 90 100 90 110 100 110 stone");
				server.runCommand("execute in " + where + " run fill 90 101 90 110 106 110 air");
				server.runCommand("execute in " + where + " run tp @a 100 101 100 0 0");
				server.runCommand("item replace entity @a weapon.mainhand with diamond_sword");
				ctx.waitTicks(40);
				String name = where.substring(where.indexOf(':') + 1);
				for (String what : List.of("late", "hit", "behind", "arrow", "spam", "offhand")) {
					server.runCommand("effect give @a instant_health 1 20");
					server.runCommand("item replace entity @a weapon.offhand with " + (what.equals("offhand") ? "stick" : "air"));
					ctx.waitTicks(25);
					if (what.equals("spam")) {
						ctx.getInput().holdKeyFor(o -> o.keyUse, 2);
						ctx.waitTicks(2);
					}
					ctx.getInput().holdKey(o -> o.keyUse);
					ctx.waitTicks(what.equals("late") ? 12 : 2);
					float before = server.computeOnServer(s -> {
						ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
						if (!p.isBlocking()) wrong.append(name).append(": the sword is not up; ");
						float health = p.getHealth();
						var z = net.minecraft.world.entity.EntityTypes.HUSK.create(p.level(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
						z.setNoAi(true);
						z.setPos(100.5, 101, what.equals("behind") ? 98 : what.equals("arrow") ? 107 : 102);
						p.level().addFreshEntity(z);
						if (what.equals("arrow")) {
							var a = new net.minecraft.world.entity.projectile.arrow.Arrow(p.level(), 100.5, 102.2, 103, new net.minecraft.world.item.ItemStack(Items.ARROW), null);
							a.setOwner(z);
							a.shoot(0, 0, -1, 1.6F, 0);
							p.level().addFreshEntity(a);
						} else p.hurtServer(p.level(), p.damageSources().mobAttack(z), 6);
						return health;
					});
					boolean froze = false;
					for (int i = 0; i < 40 && !froze; i++) froze = ctx.computeOnClient(mc -> {
						try {
							Thread.sleep(3);
						} catch (InterruptedException e) {
							throw new IllegalStateException(e);
						}
						return dev.jolly.client.ParryFlash.frozen();
					});
					if (!froze) {
						ctx.waitTick();
						froze = ctx.computeOnClient(mc -> dev.jolly.client.ParryFlash.frozen());
					}
					long since = System.nanoTime();
					if (froze) ctx.takeScreenshot("parry_" + name + "_" + what + "_flash");
					ctx.waitTick();
					long stood = (System.nanoTime() - since) / 1000000;
					System.out.println("PARRY " + name + " " + what + " freeze " + froze + ", next tick after " + stood + " ms");
					if (what.equals("hit") && !(froze && stood > 120)) wrong.append(name).append(": no freeze frame; ");
					for (int i = 0; i < 3 && (what.equals("arrow") || what.equals("hit")); i++) {
						ctx.takeScreenshot("parry_" + name + "_" + what + i);
						ctx.waitTick();
					}
					ctx.waitTicks(10);
					String result = server.computeOnServer(s -> {
						ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
						var zombies = p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.zombie.Zombie.class, p.getBoundingBox().inflate(30));
						float left = zombies.isEmpty() ? 0 : zombies.getFirst().getHealth();
						String all = "lost " + (before - p.getHealth()) + ", zombie " + left;
						zombies.forEach(net.minecraft.world.entity.Entity::discard);
						boolean parried = p.getHealth() == before && left < 20;
						boolean good = switch (what) {
							case "hit", "arrow", "offhand" -> parried;
							case "behind" -> before - p.getHealth() == 6 && left == 20;
							default -> before - p.getHealth() == 3 && left == 20;
						};
						return (good ? "" : "WRONG ") + all;
					});
					ctx.getInput().releaseKey(o -> o.keyUse);
					System.out.println("PARRY " + name + " " + what + ": " + result);
					if (result.startsWith("WRONG")) wrong.append(name).append(' ').append(what).append(": ").append(result).append("; ");
				}
			}
			// as in 1.7, the sword keeps hitting the ground while it blocks, for the others too, and breaks nothing
			server.runCommand("execute in minecraft:overworld run tp @a 100 101 100 0 60");
			server.runCommand("execute in minecraft:overworld run setblock 100 100 101 grass_block");
			server.runCommand("time set noon");
			ctx.waitTicks(40);
			ctx.getInput().holdKey(o -> o.keyUse);
			ctx.waitTicks(3);
			ctx.takeScreenshot("swing_still");
			ctx.getInput().holdKey(o -> o.keyAttack);
			int seen = 0;
			for (int i = 0; i < 30; i++) {
				ctx.waitTick();
				if (i > 0 && i < 7) ctx.takeScreenshot("swing_own" + i);
				if (i == 10) ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
				if (i > 11 && i < 19) ctx.takeScreenshot("swing_front" + i);
				if (i == 19) ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
				if (i > 20 && i < 24) ctx.takeScreenshot("swing_back" + i);
				if (server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().isSwinging() && s.getPlayerList().getPlayers().getFirst().isBlocking())) seen++;
			}
			ctx.getInput().releaseKey(o -> o.keyAttack);
			ctx.waitTicks(10);
			ctx.takeScreenshot("swing_back_still");
			ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
			ctx.waitTicks(2);
			ctx.takeScreenshot("swing_front_still");
			ctx.getInput().releaseKey(o -> o.keyUse);
			ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
			boolean whole = server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().level().getBlockState(new BlockPos(100, 100, 101)).is(Blocks.GRASS_BLOCK));
			System.out.println("PARRY swinging while blocking in " + seen + " of 30 ticks, block still there " + whole);
			if (seen < 20 || !whole) wrong.append("swinging while blocking: ").append(seen).append(", ").append(whole);
			if (!wrong.isEmpty()) throw new AssertionError(wrong.toString());
		}
	}

	/** Whatever Minecraft got after Alpha must do nothing there, and what it had must still work. */
	private static void alphaRules(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			var server = sp.getServer();
			server.runCommand("gamerule send_command_feedback false");
			server.runCommand("gamemode survival @a");
			server.runCommand("execute in jollymod:alpha run forceload add 90 90 110 110");
			ctx.waitTicks(40);
			server.runCommand("execute in jollymod:alpha run fill 90 70 90 110 80 110 air");
			server.runCommand("execute in jollymod:alpha run fill 90 69 90 110 69 110 grass_block");
			server.runCommand("execute in jollymod:alpha run tp @a 100 70 100 0 5");
			ctx.waitTicks(30);
			String wrong = server.computeOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				var level = p.level();
				var out = new StringBuilder();
				java.util.function.BiConsumer<String, Boolean> check = (what, good) -> {
					System.out.println("ALPHARULES " + what + ": " + good);
					if (!good) out.append(what).append("; ");
				};
				var at = new net.minecraft.core.BlockPos(102, 70, 102);
				java.util.function.BiFunction<net.minecraft.world.item.ItemStack, net.minecraft.world.level.block.state.BlockState, net.minecraft.world.level.block.state.BlockState> use = (stack, state) -> {
					level.setBlockAndUpdate(at, state);
					level.setBlockAndUpdate(at.above(), Blocks.AIR.defaultBlockState());
					p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack);
					p.gameMode.useItemOn(p, level, stack, net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(at).add(0, 0.5, 0), net.minecraft.core.Direction.UP, at, false));
					return level.getBlockState(at);
				};
				var log = Blocks.OAK_LOG.defaultBlockState();
				var grass = Blocks.GRASS_BLOCK.defaultBlockState();
				check.accept("an axe strips no log", use.apply(new net.minecraft.world.item.ItemStack(Items.DIAMOND_AXE), log).is(Blocks.OAK_LOG));
				check.accept("a shovel makes no path", use.apply(new net.minecraft.world.item.ItemStack(Items.IRON_SHOVEL), grass).is(Blocks.GRASS_BLOCK));
				check.accept("a hoe tills", use.apply(new net.minecraft.world.item.ItemStack(Items.IRON_HOE), grass).is(Blocks.FARMLAND));
				use.apply(new net.minecraft.world.item.ItemStack(Items.CHERRY_PLANKS), grass);
				check.accept("cherry planks can't be placed", level.getBlockState(at.above()).isAir());
				use.apply(new net.minecraft.world.item.ItemStack(Items.COBBLESTONE), grass);
				check.accept("cobblestone can be placed", level.getBlockState(at.above()).is(Blocks.COBBLESTONE));

				// digging
				var stone = Blocks.STONE.defaultBlockState();
				var pick = new net.minecraft.world.item.ItemStack(Items.DIAMOND_PICKAXE);
				p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, pick);
				check.accept("diamond digs", p.getDestroySpeed(stone) > 5 || !p.onGround() && p.getDestroySpeed(stone) > 1);
				p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(Items.NETHERITE_PICKAXE));
				check.accept("netherite digs", (p.getDestroySpeed(stone) > 5 || !p.onGround() && p.getDestroySpeed(stone) > 1) && p.hasCorrectToolForDrops(stone));
				check.accept("a netherite hoe tills", use.apply(new net.minecraft.world.item.ItemStack(Items.NETHERITE_HOE), grass).is(Blocks.FARMLAND));
				check.accept("a netherite axe strips no log", use.apply(new net.minecraft.world.item.ItemStack(Items.NETHERITE_AXE), log).is(Blocks.OAK_LOG));
				var enchantments = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
				pick.enchant(enchantments.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.SILK_TOUCH), 1);
				var drops = net.minecraft.world.level.block.Block.getDrops(stone, level, at, null, p, pick);
				check.accept("no silk touch: " + drops, drops.size() == 1 && drops.getFirst().is(Items.COBBLESTONE));
				drops = net.minecraft.world.level.block.Block.getDrops(Blocks.IRON_ORE.defaultBlockState(), level, at, null, p, pick);
				check.accept("iron ore stays ore: " + drops, drops.size() == 1 && drops.getFirst().is(Items.IRON_ORE));
				boolean leaves = true;
				for (int i = 0; i < 400; i++) for (var d : net.minecraft.world.level.block.Block.getDrops(Blocks.OAK_LEAVES.defaultBlockState(), level, at, null)) leaves &= d.is(Items.OAK_SAPLING);
				check.accept("leaves only leave saplings", leaves);

				// making things
				p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
				var menu = p.inventoryMenu;
				menu.getSlot(1).set(new net.minecraft.world.item.ItemStack(Items.OAK_LOG));
				check.accept("a log makes planks: " + menu.getSlot(0).getItem(), menu.getSlot(0).getItem().is(Items.OAK_PLANKS));
				menu.getSlot(1).set(new net.minecraft.world.item.ItemStack(Items.IRON_INGOT));
				menu.getSlot(4).set(new net.minecraft.world.item.ItemStack(Items.IRON_INGOT));
				check.accept("no shears: " + menu.getSlot(0).getItem(), menu.getSlot(0).getItem().isEmpty());
				menu.getSlot(1).set(net.minecraft.world.item.ItemStack.EMPTY);
				menu.getSlot(4).set(net.minecraft.world.item.ItemStack.EMPTY);

				// what they wear
				p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, new net.minecraft.world.item.ItemStack(Items.SHIELD));
				p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new net.minecraft.world.item.ItemStack(Items.NETHERITE_CHESTPLATE));
				p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new net.minecraft.world.item.ItemStack(Items.TURTLE_HELMET));
				net.minecraft.world.entity.ExperienceOrb.award(level, p.position(), 50);
				check.accept("no experience", level.getEntitiesOfClass(net.minecraft.world.entity.ExperienceOrb.class, p.getBoundingBox().inflate(8)).isEmpty());
				var zombie = new net.minecraft.world.entity.monster.zombie.Zombie(level);
				zombie.setBaby(true);
				zombie.setPos(108, 70, 108);
				zombie.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new net.minecraft.world.item.ItemStack(Items.IRON_HELMET));
				level.addFreshEntity(zombie);
				check.accept("zombies are grown up and wear nothing", !zombie.isBaby() && zombie.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty());
				zombie.discard();
				var cow = net.minecraft.world.entity.EntityTypes.COW.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				cow.setPos(101, 70, 103);
				level.addFreshEntity(cow);
				p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(Items.WHEAT));
				p.interactOn(cow, net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.phys.Vec3.ZERO);
				check.accept("cows can't be bred", !cow.isInLove());
				cow.discard();
				p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(Items.NETHERITE_SWORD));
				return out.toString();
			});
			ctx.waitTicks(15);
			wrong += server.computeOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				boolean good = p.getOffhandItem().isEmpty() && p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).is(Items.NETHERITE_CHESTPLATE) && p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty() && p.getArmorValue() == 8
					&& p.getInventory().countItem(Items.SHIELD) == 1 && p.getInventory().countItem(Items.TURTLE_HELMET) == 1;
				System.out.println("ALPHARULES a turtle helmet and the shield go into the bag, netherite stays on: " + good);
				double hit = p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE);
				System.out.println("ALPHARULES a netherite sword hits: " + hit);
				return (good ? "" : "armor") + (hit == 8 ? "" : "sword");
			});
			ctx.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
			ctx.waitTicks(5);
			ctx.takeScreenshot("alpharules_bag");
			ctx.runOnClient(mc -> mc.gui.setScreen(null));

			// netherite looks like the old diamond in other colours
			wrong += ctx.computeOnClient(mc -> {
				var out = new StringBuilder();
				for (String name : List.of("item/alpha/%s_sword", "item/alpha/%s_shovel", "item/alpha/%s_pickaxe", "item/alpha/%s_axe", "item/alpha/%s_hoe", "item/alpha/%s_helmet", "item/alpha/%s_chestplate", "item/alpha/%s_leggings", "item/alpha/%s_boots", "alpha/%s_1", "alpha/%s_2")) {
					try (var a = mc.getResourceManager().open(dev.jolly.JollyMod.id("textures/" + name.formatted("diamond") + ".png")); var b = mc.getResourceManager().open(dev.jolly.JollyMod.id("textures/" + name.formatted("netherite") + ".png"));
						var old = com.mojang.blaze3d.platform.NativeImage.read(a); var now = com.mojang.blaze3d.platform.NativeImage.read(b)) {
						int other = 0, cyan = 0;
						for (int x = 0; x < old.getWidth(); x++) for (int y = 0; y < old.getHeight(); y++) {
							int n = now.getPixel(x, y);
							if ((n >>> 24) != (old.getPixel(x, y) >>> 24)) other++;
							if ((n >>> 24) != 0 && (n >> 8 & 255) > (n >> 16 & 255) + 20) cyan++;
						}
						System.out.println("ALPHARULES " + name + ": " + other + " pixels of another shape, " + cyan + " still cyan");
						if (other + cyan > 0) out.append(name).append("; ");
					} catch (java.io.IOException e) {
						out.append(e).append("; ");
					}
				}
				return out.toString();
			});
			server.runCommand("clear @a");
			for (String what : List.of("armor.head with netherite_helmet", "armor.chest with netherite_chestplate", "armor.legs with netherite_leggings", "armor.feet with netherite_boots", "weapon.mainhand with netherite_sword",
				"hotbar.1 with netherite_pickaxe", "hotbar.2 with netherite_axe", "hotbar.3 with netherite_shovel", "hotbar.4 with netherite_hoe", "hotbar.5 with diamond_sword", "hotbar.6 with diamond_chestplate")) server.runCommand("item replace entity @a " + what);
			ctx.waitTicks(20);
			ctx.takeScreenshot("alpharules_netherite_hand");
			ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
			ctx.waitTicks(5);
			ctx.takeScreenshot("alpharules_netherite_worn");
			ctx.runOnClient(mc -> {
				mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
				mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
			});
			ctx.waitTicks(5);
			ctx.takeScreenshot("alpharules_netherite_bag");
			ctx.runOnClient(mc -> mc.gui.setScreen(null));
			if (!wrong.isEmpty()) throw new AssertionError("Not like Alpha: " + wrong);
		}
	}

	private static void creatures(ClientGameTestContext ctx) {
		var all = java.util.List.copyOf(dev.jolly.JollyRegistry.CHRISTMAS_MOBS.keySet());
		var names = all.subList(4, all.size()); // the first four are the Christmas animals
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			var server = sp.getServer();
			server.runCommand("gamerule spawn_mobs false");
			server.runCommand("fill ~-14 260 ~-14 ~14 260 ~14 smooth_stone");
			server.runCommand("tp @a ~ 261 ~ 0 8");
			server.runCommand("time set noon");
			server.runCommand("gamerule send_command_feedback false");
			server.runCommand("clear @a");
			ctx.waitTicks(20);
			for (int from = 0; from < names.size(); from += 4) {
				int row = from;
				server.runOnServer(s -> {
					ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
					for (int i = 0; i < Math.min(4, names.size() - row); i++) {
						var mob = put(p, names.get(row + i), (i - 1.5) * 2.3, 5.5, false);
						mob.setYBodyRot(150 + i * 20); // a little from the side
						mob.setYHeadRot(150 + i * 20);
						mob.setYRot(150 + i * 20);
					}
				});
				ctx.waitTicks(15);
				ctx.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(false));
				ctx.takeScreenshot("creatures_" + row / 4);
				if (row == 8 || row == 12) {
					server.runCommand("time set midnight");
					ctx.waitTicks(15);
					ctx.takeScreenshot("creatures_" + row / 4 + "_night");
					server.runCommand("time set noon");
				}
				clearMobs(sp);
				ctx.waitTicks(25);
			}
			server.runOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				for (int i = 0; i < names.size(); i++) p.getInventory().setItem(i, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(dev.jolly.JollyMod.id(names.get(i) + "_spawn_egg"))));
			});
			ctx.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
			ctx.waitTicks(5);
			ctx.takeScreenshot("creatures_eggs");
			ctx.setScreen(() -> null);
			server.runCommand("clear @a");

			// walking past, and heard: idle, hurt and dying
			java.util.Set<String> heard = java.util.concurrent.ConcurrentHashMap.newKeySet();
			net.minecraft.client.sounds.SoundEventListener ear = (sound, event, range) -> heard.add(sound.getIdentifier().toString());
			ctx.runOnClient(mc -> mc.getSoundManager().addListener(ear));
			int[] ids = new int[names.size()];
			server.runOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				for (int i = 0; i < ids.length; i++) ids[i] = put(p, names.get(i), i % 2 == 0 ? -6 : 6, 2 + i * 0.7, true).getId();
			});
			ctx.waitTicks(5);
			server.runOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				for (int i = 0; i < ids.length; i++) ((net.minecraft.world.entity.Mob) p.level().getEntity(ids[i])).getNavigation().moveTo(p.getX() + (i % 2 == 0 ? -8 : 8), p.getY(), p.getZ() + 2 + i * 0.7, 1);
			});
			ctx.waitTicks(30);
			ctx.takeScreenshot("creatures_walking");
			String still = ctx.computeOnClient(mc -> {
				StringBuilder b = new StringBuilder();
				for (int i = 0; i < ids.length; i++) if (mc.level.getEntity(ids[i]) instanceof net.minecraft.world.entity.LivingEntity e && e.walkAnimation.position() < 0.4) b.append(names.get(i)).append(' ');
				return b.toString();
			});
			server.runOnServer(s -> {
				var level = s.getPlayerList().getPlayers().getFirst().level();
				for (int id : ids) if (level.getEntity(id) instanceof net.minecraft.world.entity.Mob e) {
					e.playAmbientSound();
					e.hurtServer(level, e.damageSources().cactus(), 0.5F);
				}
			});
			ctx.waitTicks(30);
			server.runCommand("kill @e[type=!player]");
			ctx.waitTicks(10);
			System.out.println("CREATURES heard " + new java.util.TreeSet<>(heard) + ", did not walk: " + still);
			if (!still.isEmpty()) throw new AssertionError("did not walk: " + still);
			String missing = ctx.computeOnClient(mc -> { // the files are there and can be loaded
				StringBuilder b = new StringBuilder();
				for (String name : names) for (String kind : new String[] {"ambient", "hurt", "death", "attack"}) {
					if (names.indexOf(name) >= 7 && names.indexOf(name) < 9 && !kind.equals("ambient")) continue; // only wings
					if (kind.equals("attack") && !name.equals("grizzly_bear")) continue;
					String event = "jollymod:" + name + "." + kind;
					var sounds = mc.getSoundManager().getSoundEvent(net.minecraft.resources.Identifier.parse(event));
					if (sounds == null || sounds.getWeight() == 0 || !kind.equals("attack") && !heard.contains(event)) b.append(event).append(' ');
				}
				return b.toString();
			});
			if (!missing.isEmpty()) throw new AssertionError("Not heard: " + missing);
			if (heard.stream().anyMatch(name -> name.contains(".bat."))) throw new AssertionError("Sounds like a bat: " + heard);
			clearMobs(sp);

			server.runCommand("gamemode survival @a");
			server.runCommand("time set midnight");
			for (String name : java.util.List.of("grizzly_bear")) { // once somebody hits it
				server.runCommand("tp @a ~ 261 ~ 0 5");
				server.runCommand("effect clear @a");
				server.runOnServer(s -> {
					ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
					p.setHealth(p.getMaxHealth());
					p.clearFire();
					put(p, name, 0, 4, true);
				});
				ctx.waitTicks(5);
				if (name.equals("grizzly_bear")) server.runCommand("execute as @e[type=jollymod:grizzly_bear] run damage @s 1 minecraft:player_attack by @p");
				String how = "";
				for (int i = 0; i < 60 && how.isEmpty(); i++) {
					ctx.waitTicks(4);
					how = server.computeOnServer(s -> {
						ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
						return p.getHealth() >= p.getMaxHealth() ? "" : p.getMaxHealth() - p.getHealth() + " damage, fire " + p.isOnFire() + ", " + p.getActiveEffects();
					});
				}
				if (how.isEmpty()) throw new AssertionError(name + " does not hurt anybody");
				System.out.println("CREATURES " + name + ": " + how);
				ctx.waitTicks(3);
				if (!heard.contains("jollymod:" + name + ".attack")) throw new AssertionError(name + " attacks without a sound");
				ctx.takeScreenshot("creatures_fight_" + name);
				clearMobs(sp);
				ctx.waitTicks(5);
			}
			ctx.runOnClient(mc -> mc.getSoundManager().removeListener(ear));
		}
	}

	/** The crossing the road test looks at: the numbers of the roads along z and along x. */
	private static final int[] SITE = new int[2];

	/** The driver's hands on the wheel, the gear lever, and which parts bend and break off where a car is hit. */
	private static void carDamage(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
			s.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
			s.setSeed("jolly");
		}).create()) {
			var server = sp.getServer();
			server.runCommand("gamerule advance_time false");
			server.runCommand("time set 2500");
			server.runCommand("tp @p 0.5 200 0.5");
			ctx.waitTicks(20);
			server.runCommand("fill -20 199 -20 20 199 20 smooth_stone");
			for (var kind : List.of(dev.jolly.entity.Car.Kind.TRANS_AM, dev.jolly.entity.Car.Kind.JESKO, dev.jolly.entity.Car.Kind.CYBERTRUCK)) {
				server.runOnServer(s -> {
					var level = s.overworld();
					ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
					p.stopRiding();
					level.getEntities(dev.jolly.JollyRegistry.CAR, c -> true).forEach(net.minecraft.world.entity.Entity::discard);
					var car = dev.jolly.JollyRegistry.CAR.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
					car.setKind(kind);
					car.snapTo(0.5, 200, 0.5, 0, 0);
					level.addFreshEntity(car);
					p.startRiding(car, true, true);
				});
				ctx.waitFor(mc -> myCar(mc) != null && myCar(mc).kind() == kind, 40);
				ctx.runOnClient(mc -> {
					mc.options.setCameraType(CameraType.FIRST_PERSON);
					mc.player.setYRot(0);
					mc.player.setXRot(30);
					mc.gui.hud.getChat().clearMessages(false);
				});
				ctx.waitTicks(4);
				ctx.takeScreenshot("cardamage_" + kind.id + "_hands");
				ctx.getInput().holdKey(o -> o.keyLeft);
				ctx.waitTicks(12);
				ctx.takeScreenshot("cardamage_" + kind.id + "_hands_left");
				ctx.runOnClient(mc -> {
					mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
					mc.player.setYRot(-50);
					mc.player.setXRot(-25);
				});
				ctx.waitTicks(2);
				ctx.takeScreenshot("cardamage_" + kind.id + "_hands_outside");
				ctx.getInput().releaseKey(o -> o.keyLeft);
				ctx.runOnClient(mc -> {
					mc.options.setCameraType(CameraType.FIRST_PERSON);
					mc.player.setYRot(35);
					mc.player.setXRot(62);
					dev.jolly.client.CarGears.shift(myCar(mc), 2);
				});
				ctx.waitTicks(10);
				ctx.takeScreenshot("cardamage_" + kind.id + "_gear");
				ctx.runOnClient(mc -> {
					mc.player.setYRot(0);
					mc.player.setXRot(12);
				});
				// a middling knock in the nose, then the left side, then a hard one in the nose
				double[][] knocks = {{0.62, 0, 1}, {0.9, 1, 0}, {1.0, 0, 1}, {0.9, 0, -1}};
				int[] lost = new int[knocks.length];
				for (int i = 0; i < knocks.length; i++) {
					double[] k = knocks[i];
					lost[i] = server.computeOnServer(s -> {
						var car = s.overworld().getEntities(dev.jolly.JollyRegistry.CAR, c -> true).getFirst();
						var at = new net.minecraft.world.phys.Vec3(k[1], 0, k[2]);
						car.crash(s.overworld(), k[0], at, at);
						return car.lost();
					});
					ctx.waitTicks(3);
					ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
					ctx.waitTicks(2);
					ctx.takeScreenshot("cardamage_" + kind.id + "_knock" + i);
				}
				ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
				ctx.waitTicks(30);
				ctx.takeScreenshot("cardamage_" + kind.id + "_behind");
				System.out.println("CARDAMAGE " + kind.id + ": " + java.util.Arrays.stream(lost).mapToObj(JollyClientGameTest::parts).toList());
				int back = 1 << dev.jolly.entity.Car.REAR | 1 << dev.jolly.entity.Car.TRUNK | 1 << dev.jolly.entity.Car.DOOR_R;
				if (((lost[0] | lost[0] >> dev.jolly.entity.Car.PARTS.length) & back) != 0) throw new AssertionError("a knock in the nose damaged the back: " + parts(lost[0]));
				if (!dev.jolly.entity.Car.loose(lost[0], dev.jolly.entity.Car.HOOD)) throw new AssertionError("the hood did not come loose: " + parts(lost[0]));
				if (((lost[1] | lost[1] >> dev.jolly.entity.Car.PARTS.length) & 1 << dev.jolly.entity.Car.DOOR_L) == 0) throw new AssertionError("a knock in the left side left the door alone: " + parts(lost[1]));
				if (!dev.jolly.entity.Car.gone(lost[2], dev.jolly.entity.Car.HOOD)) throw new AssertionError("the hood did not fly off: " + parts(lost[2]));
			}
			// at speed the wind tears off a loose hood, and a bent left front wheel pulls the car to the left
			server.runOnServer(s -> {
				var level = s.overworld();
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				p.stopRiding();
				level.getEntities(dev.jolly.JollyRegistry.CAR, c -> true).forEach(net.minecraft.world.entity.Entity::discard);
				for (var pos : net.minecraft.core.BlockPos.betweenClosed(-8, 199, 21, 24, 199, 420)) level.setBlock(pos, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
				var car = dev.jolly.JollyRegistry.CAR.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				car.setKind(dev.jolly.entity.Car.Kind.JESKO);
				car.snapTo(0.5, 200, 0.5, 0, 0);
				car.setLost(1 << dev.jolly.entity.Car.HOOD + dev.jolly.entity.Car.PARTS.length);
				level.addFreshEntity(car);
				p.startRiding(car, true, true);
			});
			ctx.waitFor(mc -> myCar(mc) != null && dev.jolly.entity.Car.loose(myCar(mc).lost(), dev.jolly.entity.Car.HOOD), 40);
			ctx.getInput().holdKey(o -> o.keyUp);
			int ticks = 0;
			for (; ticks < 320 && !ctx.computeOnClient(mc -> dev.jolly.entity.Car.gone(myCar(mc).lost(), dev.jolly.entity.Car.HOOD)); ticks++) {
				ctx.waitTick();
				if (ticks == 14 || ticks == 28) ctx.runOnClient(mc -> dev.jolly.client.CarGears.shift(myCar(mc), myCar(mc).gear() + 1));
				if (ticks == 45) ctx.takeScreenshot("cardamage_loose_hood_driving");
			}
			float straight = ctx.computeOnClient(mc -> myCar(mc).getYRot());
			server.runOnServer(s -> s.overworld().getEntities(dev.jolly.JollyRegistry.CAR, c -> true).getFirst().setLost(1 << dev.jolly.entity.Car.WHEEL_FL + dev.jolly.entity.Car.PARTS.length));
			ctx.waitTicks(20);
			float pulled = ctx.computeOnClient(mc -> myCar(mc).getYRot());
			ctx.getInput().releaseKey(o -> o.keyUp);
			System.out.println("CARDAMAGE the wind took the hood after " + ticks + " ticks; heading " + straight + ", with a bent left wheel " + pulled);
			if (ticks == 320) throw new AssertionError("the loose hood never came off at speed");
			if (Math.abs(straight) > 1 || pulled > straight - 3) throw new AssertionError("a bent left wheel should pull to the left, and nothing before it");
		}
	}

	private static String parts(int lost) {
		StringBuilder out = new StringBuilder();
		for (int p = 0; p < dev.jolly.entity.Car.PARTS.length; p++)
			if (dev.jolly.entity.Car.gone(lost, p)) out.append(dev.jolly.entity.Car.PARTS[p]).append(" off, ");
			else if (dev.jolly.entity.Car.loose(lost, p)) out.append(dev.jolly.entity.Car.PARTS[p]).append(" bent, ");
		return out.toString();
	}

	/** Every car parked in a row, driving with W, a handbrake drift, top speed and the recipes. */
	private static void cars(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
			s.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
			s.setSeed("jolly");
		}).create()) {
			ctx.runOnClient(mc -> mc.getWindow().setWindowed(1920, 1080));
			sp.getConnection().waitForChunksRender();
			sp.getServer().runCommand("kill @e[type=jollymod:car]");
			sp.getServer().runCommand("gamerule advance_time false");
			sp.getServer().runCommand("gamerule advance_weather false");
			sp.getServer().runCommand("weather clear");
			sp.getServer().runCommand("time set 1000");
			// a stone runway: 25 wide, from 40 behind to 260 ahead (south), cleared 12 high
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				p.teleportTo(0.5, 200, 0.5);
			});
			sp.getServer().runCommand("forceload add -12 -40 12 259"); // or the far end is never built
			ctx.waitTicks(40);
			for (int z = -40; z < 260; z += 20) {
				sp.getServer().runCommand("fill -12 99 " + z + " 12 99 " + (z + 19) + " smooth_stone");
				sp.getServer().runCommand("fill -12 100 " + z + " 12 112 " + (z + 19) + " air");
			}
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				p.teleportTo(server.overworld(), 0.5, 100, -14, java.util.Set.of(), 0, 25, true);
			});
			ctx.waitTicks(40);
			sp.getConnection().waitForChunksRender();

			// recipes: the Civic's pattern crafts a Civic, and every car has one
			String recipes = sp.getServer().computeOnServer(server -> {
				var w = dev.jolly.JollyRegistry.WHEEL.getDefaultInstance();
				var input = net.minecraft.world.item.crafting.CraftingInput.of(3, 3, List.of(
					w, new ItemStack(Items.GLASS_PANE), w.copy(),
					new ItemStack(Items.IRON_INGOT), new ItemStack(dev.jolly.JollyRegistry.ENGINE), new ItemStack(Items.IRON_INGOT),
					w.copy(), new ItemStack(Items.DYE.pick(net.minecraft.world.item.DyeColor.RED)), w.copy()));
				var made = server.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, input, server.overworld())
					.map(r -> r.value().assemble(input).getItem()).orElse(null);
				StringBuilder missing = new StringBuilder();
				for (dev.jolly.entity.Car.Kind k : dev.jolly.entity.Car.Kind.values()) {
					var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.RECIPE, dev.jolly.JollyMod.id(k.id));
					if (server.getRecipeManager().byKey(key).isEmpty()) missing.append(k.id).append(' ');
				}
				return (made == dev.jolly.entity.Car.Kind.CIVIC_TYPE_R.item ? "civic ok" : "civic pattern made " + made) + ", missing: [" + missing + "]";
			});
			System.out.println("CARS recipes: " + recipes);
			if (!recipes.equals("civic ok, missing: []")) throw new AssertionError("car recipes: " + recipes);

			// the lineup, every car parked side by side facing you
			int i = 0;
			for (dev.jolly.entity.Car.Kind k : dev.jolly.entity.Car.Kind.values()) {
				int x = (i % 4) * 5 - 7, z = (i / 4) * 7;
				sp.getServer().runCommand("summon jollymod:car " + x + ".5 100 " + z + ".5 {Kind:\"" + k.id + "\",Rotation:[160f,0f]}");
				i++;
			}
			ctx.waitTicks(30);
			sp.getConnection().waitForChunksRender();
			ctx.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(false));
			ctx.takeScreenshot("cars_01_lineup");
			int parked = sp.getServer().computeOnServer(server -> server.overworld().getEntities(dev.jolly.JollyRegistry.CAR, // (a wild car may have parked nearby)
				c -> Math.abs(c.getX()) < 12 && c.getZ() > -2 && c.getZ() < 10 && Math.abs(c.getY() - 100) < 1).size());
			if (parked != dev.jolly.entity.Car.Kind.values().length) throw new AssertionError(parked + " cars parked");
			// the car items: their own 3D models in the hotbar and in your hand
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				var kinds = dev.jolly.entity.Car.Kind.values();
				for (int slot = 0; slot < kinds.length; slot++) p.getInventory().setItem(slot, new ItemStack(kinds[kinds.length - 1 - slot].item));
				p.getInventory().setSelectedSlot(0);
			});
			ctx.waitTicks(30); // switching to it raises it into your hand
			ctx.takeScreenshot("cars_01b_items");
			sp.getServer().runOnServer(server -> server.getPlayerList().getPlayers().getFirst().getInventory().clearContent());

			// get in the Civic and hold W for 3 seconds
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				server.overworld().getEntities(dev.jolly.JollyRegistry.CAR, c -> c.kind() == dev.jolly.entity.Car.Kind.CIVIC_TYPE_R).getFirst().snapTo(0.5, 100, 30.5, 0, 0);
			});
			ctx.waitTicks(10); // let the move reach the client before it takes the wheel
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				p.startRiding(server.overworld().getEntities(dev.jolly.JollyRegistry.CAR, c -> c.kind() == dev.jolly.entity.Car.Kind.CIVIC_TYPE_R).getFirst(), true, true);
			});
			ctx.waitFor(mc -> myCar(mc) != null, 40);
			ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
			double startZ = ctx.computeOnClient(mc -> myCar(mc).getZ());
			String unheard = ctx.computeOnClient(mc -> { // every engine has a sound event and its file is in the mod
				StringBuilder b = new StringBuilder();
				var names = new java.util.ArrayList<>(List.of("engine_start", "tire_screech"));
				for (var k : dev.jolly.entity.Car.Kind.values()) names.add("engine_" + k.sound);
				for (String name : names) {
					var sounds = mc.getSoundManager().getSoundEvent(net.minecraft.resources.Identifier.fromNamespaceAndPath("jollymod", "car." + name));
					boolean file = mc.getResourceManager().getResource(net.minecraft.resources.Identifier.fromNamespaceAndPath("jollymod", "sounds/car/" + name + ".ogg")).isPresent();
					if (sounds == null || sounds.getWeight() == 0 || !file) b.append(name).append(' ');
				}
				return b.toString();
			});
			if (!unheard.isEmpty()) throw new AssertionError("no engine sound for: " + unheard);
			// it starts in first; scrolling the mouse wheel shifts (and doesn't change the hotbar slot)
			int slot0 = ctx.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot());
			System.out.println("CARS before scrolling: " + ctx.computeOnClient(mc -> "driving " + (dev.jolly.client.CarGears.driving() != null) + " screen " + mc.gui.screen() + " gear " + myCar(mc).gear() + " local " + myCar(mc).localGear));
			ctx.runOnClient(mc -> ((net.minecraft.client.MouseHandler) mc.mouseHandler).onScroll(mc.getWindow().handle(), 0, 1));
			ctx.waitTicks(2);
			int scrolledGear = ctx.computeOnClient(mc -> myCar(mc).gear());
			int slot1 = ctx.computeOnClient(mc -> mc.player.getInventory().getSelectedSlot());
			ctx.runOnClient(mc -> ((net.minecraft.client.MouseHandler) mc.mouseHandler).onScroll(mc.getWindow().handle(), 0, -1));
			ctx.waitTicks(2);
			System.out.println("CARS scroll up: gear " + scrolledGear + ", hotbar slot " + slot0 + " -> " + slot1);
			if (scrolledGear != 2 || slot0 != slot1) throw new AssertionError("the scroll wheel did not shift gears: gear " + scrolledGear + ", slot " + slot0 + " -> " + slot1);
			ctx.getInput().holdKey(o -> o.keyUp);
			// the engine: its pitch climbs in each gear and drops when the driver shifts up
			float[] pitch = new float[200];
			double firstGearTop = dev.jolly.entity.Car.Kind.CIVIC_TYPE_R.gearTop(1), firstGearFastest = 0;
			int ticks = 0;
			for (int t = 0, after = 0; t < pitch.length && after < 8; t++, ticks++) { // up through the gears, to fourth
				ctx.waitTick();
				double v = ctx.computeOnClient(mc -> myCar(mc).getDeltaMovement().horizontalDistance());
				int in = ctx.computeOnClient(mc -> myCar(mc).gear());
				if (in == 1) firstGearFastest = Math.max(firstGearFastest, v);
				if (in == 4) after++;
				else if (v > dev.jolly.entity.Car.Kind.CIVIC_TYPE_R.gearTop(in) * (in < 3 ? 0.8 : 0.5)) ctx.runOnClient(mc -> dev.jolly.client.CarGears.shift(myCar(mc), in + 1));
				pitch[t] = ctx.computeOnClient(mc -> myCar(mc).engineSound instanceof dev.jolly.client.CarEngineSound s ? s.pitch() : -1F);
			}
			int gearNow = ctx.computeOnClient(mc -> myCar(mc).gear());
			int serverGear = sp.getServer().computeOnServer(server -> server.overworld().getEntities(dev.jolly.JollyRegistry.CAR, c -> c.kind() == dev.jolly.entity.Car.Kind.CIVIC_TYPE_R).getFirst().gear());
			System.out.printf(java.util.Locale.ROOT, "CARS first gear held it to %.0f km/h (its top %.0f); now in gear %d (server: %d)%n", firstGearFastest * dev.jolly.entity.Car.KMH, firstGearTop * dev.jolly.entity.Car.KMH, gearNow, serverGear);
			if (firstGearFastest > firstGearTop + 0.01) throw new AssertionError("first gear went faster than its top speed");
			if (gearNow != 4 || serverGear != 4) throw new AssertionError("the gears did not shift: " + gearNow + "/" + serverGear);
			boolean engineOn = ctx.computeOnClient(mc -> myCar(mc).engineSound instanceof dev.jolly.client.CarEngineSound s && mc.getSoundManager().isActive(s));
			int shifts = 0;
			float low = Float.MAX_VALUE, high = 0;
			StringBuilder curve = new StringBuilder();
			for (int t = 0; t < ticks; t++) {
				if (t > 20 && pitch[t] < pitch[t - 1] - 0.04F && pitch[t - 1] >= pitch[t - 2]) shifts++;
				if (t >= 20) { low = Math.min(low, pitch[t]); high = Math.max(high, pitch[t]); } // after the starter (16 ticks)
				if (t % 5 == 4) curve.append(String.format(java.util.Locale.ROOT, "%.2f ", pitch[t]));
			}
			System.out.println("CARS engine playing: " + engineOn + ", pitch every 5 ticks: " + curve + "-> " + shifts + " gear changes");
			if (!engineOn) throw new AssertionError("the Civic's engine is silent");
			if (high - low < 0.1F || shifts < 2) throw new AssertionError("the engine did not rev through the gears: " + curve);
			double sedanSpeed = ctx.computeOnClient(mc -> myCar(mc).getDeltaMovement().horizontalDistance());
			ctx.takeScreenshot("cars_02_driving");
			ctx.runOnClient(mc -> {
				mc.options.setCameraType(CameraType.FIRST_PERSON);
				mc.player.setXRot(8);
			});
			ctx.waitTicks(2);
			ctx.takeScreenshot("cars_02b_driver_view");
			ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
			double drove = ctx.computeOnClient(mc -> myCar(mc).getZ()) - startZ;
			System.out.printf(java.util.Locale.ROOT, "CARS civic drove %.1f blocks, now %.0f km/h%n", drove, sedanSpeed * dev.jolly.entity.Car.KMH);
			if (drove < 10) throw new AssertionError("the Civic only drove " + drove + " blocks");

			// handbrake drift: W + A + Space, the car turns and its motion slides out from where it points
			ctx.getInput().holdKey(o -> o.keyLeft);
			ctx.getInput().holdKey(o -> o.keyJump);
			double maxSlip = 0;
			float screech = 0;
			float yaw0 = ctx.computeOnClient(mc -> myCar(mc).getYRot());
			for (int t = 0; t < 14; t++) {
				ctx.waitTick();
				maxSlip = Math.max(maxSlip, ctx.computeOnClient(mc -> {
					var car = myCar(mc);
					var v = car.getDeltaMovement();
					if (v.horizontalDistance() < 0.05) return 0.0;
					double moving = Math.toDegrees(Math.atan2(-v.x, v.z));
					return (double) Math.abs(net.minecraft.util.Mth.wrapDegrees(moving - car.getYRot()));
				}));
				screech = Math.max(screech, ctx.computeOnClient(mc -> myCar(mc).screechSound instanceof dev.jolly.client.CarScreechSound s && mc.getSoundManager().isActive(s) ? s.volume() : 0F));
				if (t == 9) ctx.takeScreenshot("cars_03_drift");
			}
			float turned = ctx.computeOnClient(mc -> myCar(mc).getYRot()) - yaw0;
			ctx.getInput().releaseKey(o -> o.keyLeft);
			ctx.getInput().releaseKey(o -> o.keyJump);
			ctx.getInput().releaseKey(o -> o.keyUp);
			System.out.printf(java.util.Locale.ROOT, "CARS drift: turned %.0f degrees, slid up to %.0f degrees off its heading, tyres screeching at volume %.2f%n", turned, maxSlip, screech);
			if (screech < 0.2F) throw new AssertionError("the tyres did not screech in the drift: " + screech);
			if (turned > -20) throw new AssertionError("A did not turn left: " + turned);
			if (maxSlip < 10) throw new AssertionError("no drift, slip " + maxSlip);

			// hypercar top speed down the runway
			ctx.getInput().holdKey(o -> o.keyShift);
			ctx.waitTicks(5);
			ctx.getInput().releaseKey(o -> o.keyShift);
			ctx.waitFor(mc -> myCar(mc) == null, 40);
			ctx.waitFor(mc -> { // nobody at the wheel: the engine dies away
				for (var e : mc.level.entitiesForRendering())
					if (e instanceof dev.jolly.entity.Car c && c.kind() == dev.jolly.entity.Car.Kind.CIVIC_TYPE_R) return c.engineSound == null;
				return false;
			}, 40);
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				// the sedan was left wherever the drift ended: park it off the runway first
				server.overworld().getEntities(dev.jolly.JollyRegistry.CAR, c -> c.kind() == dev.jolly.entity.Car.Kind.CIVIC_TYPE_R).getFirst().snapTo(-10.5, 100, -30.5, 0, 0);
				server.overworld().getEntities(dev.jolly.JollyRegistry.CAR, c -> c.kind() == dev.jolly.entity.Car.Kind.JESKO).getFirst().snapTo(0.5, 100, 20.5, 0, 0);
			});
			ctx.waitTicks(10); // let the move reach the client before it takes the wheel
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				p.startRiding(server.overworld().getEntities(dev.jolly.JollyRegistry.CAR, c -> c.kind() == dev.jolly.entity.Car.Kind.JESKO).getFirst(), true, true); // straight after getting out there is a boarding cooldown
			});
			ctx.waitFor(mc -> myCar(mc) != null && myCar(mc).kind() == dev.jolly.entity.Car.Kind.JESKO, 40);
			ctx.waitTicks(3);
			ctx.getInput().holdKey(o -> o.keyUp);
			for (int t = 0; t < 80; t++) { // up through the gears
				ctx.waitTick();
				if (t % 14 == 13 && t < 60) ctx.runOnClient(mc -> dev.jolly.client.CarGears.shift(myCar(mc), myCar(mc).gear() + 1));
			}
			double hyperSpeed = ctx.computeOnClient(mc -> myCar(mc).getDeltaMovement().horizontalDistance());
			ctx.takeScreenshot("cars_04_hypercar");
			ctx.runOnClient(mc -> {
				mc.options.setCameraType(CameraType.FIRST_PERSON);
				mc.player.setXRot(8);
				mc.player.setYRot(myCar(mc).getYRot()); // look where it is going (getting in doesn't turn you)
				mc.player.setYHeadRot(myCar(mc).getYRot());
			});
			ctx.waitTicks(2);
			ctx.takeScreenshot("cars_04b_hypercar_driver_view");
			ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
			ctx.getInput().releaseKey(o -> o.keyUp);
			ctx.getInput().holdKey(o -> o.keyDown);
			ctx.waitTicks(40);
			ctx.getInput().releaseKey(o -> o.keyDown);
			double serverZ = sp.getServer().computeOnServer(server -> server.overworld().getEntities(dev.jolly.JollyRegistry.CAR, c -> c.kind() == dev.jolly.entity.Car.Kind.JESKO).getFirst().getZ());
			System.out.printf(java.util.Locale.ROOT, "CARS Jesko %.0f km/h after 4 s (Civic %.0f), the server has it at z %.0f%n", hyperSpeed * dev.jolly.entity.Car.KMH, sedanSpeed * dev.jolly.entity.Car.KMH, serverZ);
			if (hyperSpeed < sedanSpeed * 1.5) throw new AssertionError("the Jesko is not much faster than the Civic");
			if (serverZ < 80) throw new AssertionError("the server did not follow the hypercar: z " + serverZ);
			ctx.getInput().holdKey(o -> o.keyShift);
			ctx.waitTicks(5);
			ctx.getInput().releaseKey(o -> o.keyShift);
			ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));

			// passengers: the Cybertruck takes five (a driver and four more), the Maybach four; one more is turned away
			sp.getServer().runOnServer(server -> server.getPlayerList().getPlayers().getFirst().teleportTo(server.overworld(), 0.5, 102, -9, java.util.Set.of(), 0, 18, true));
			ctx.waitTicks(40); // back where the cars are parked, so they are loaded again
			String seated = sp.getServer().computeOnServer(server -> {
				var level = server.overworld();
				StringBuilder out = new StringBuilder();
				for (var kind : new dev.jolly.entity.Car.Kind[] {dev.jolly.entity.Car.Kind.CYBERTRUCK, dev.jolly.entity.Car.Kind.MAYBACH}) {
					var car = level.getEntities(dev.jolly.JollyRegistry.CAR, c -> c.kind() == kind).getFirst();
					System.out.println("CARS already in the " + kind.id + ": " + car.getPassengers());
					car.ejectPassengers();
					int got = 0;
					for (int n = 0; n <= kind.seats; n++) {
						var villager = net.minecraft.world.entity.EntityTypes.VILLAGER.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
						villager.setNoAi(true);
						villager.snapTo(car.getX(), car.getY(), car.getZ(), 0, 0);
						level.addFreshEntity(villager);
						if (villager.startRiding(car, false, true)) got++;
						else villager.discard();
					}
					java.util.Set<String> spots = new java.util.HashSet<>();
					for (var e : car.getPassengers()) {
						car.positionRider(e);
						spots.add(String.format(java.util.Locale.ROOT, "%.1f,%.1f", e.getX() - car.getX(), e.getZ() - car.getZ()));
						if (e.distanceTo(car) > 2) out.append(kind.id).append(" passenger outside the car ");
					}
					out.append(kind.id).append(' ').append(got).append('/').append(kind.seats).append(" seats in ").append(spots.size()).append(" places; ");
				}
				return out.toString();
			});
			System.out.println("CARS passengers: " + seated);
			if (!seated.equals("cybertruck 5/5 seats in 5 places; maybach 4/4 seats in 4 places; ")) throw new AssertionError("passengers: " + seated);
			ctx.waitTicks(10);
			sp.getConnection().waitForChunksRender();
			ctx.takeScreenshot("cars_04c_passengers");
			sp.getServer().runCommand("kill @e[type=minecraft:villager]");

			carsMore(ctx, sp);
		}
	}

	/** Fuel from coal, plants it breaks, a crash with parts flying off, and iron ingots that repair it. */
	private static void carsMore(ClientGameTestContext ctx, TestSingleplayerContext sp) {
		// a test strip high up in the air: a stone road, bamboo and flowers on it, and a wall at the end
		sp.getServer().runCommand("kill @e[type=jollymod:car]");
		sp.getServer().runOnServer(server -> {
			var level = server.overworld();
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			p.teleportTo(level, 9000.5, 201, 0.5, java.util.Set.of(), 0, 10, true);
		});
		ctx.waitTicks(60);
		sp.getServer().runCommand("fill 8990 199 -10 9010 199 80 minecraft:stone");
		sp.getServer().runCommand("fill 8990 200 -10 9010 210 80 minecraft:air");
		sp.getServer().runCommand("fill 8997 200 15 9003 200 15 minecraft:bamboo");
		sp.getServer().runCommand("fill 8997 201 15 9003 201 15 minecraft:bamboo");
		sp.getServer().runCommand("fill 8997 200 18 9003 200 18 minecraft:poppy");
		sp.getServer().runCommand("fill 8994 200 45 9006 203 45 minecraft:obsidian");
		String car = sp.getServer().computeOnServer(server -> {
			var level = server.overworld();
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			var c = dev.jolly.JollyRegistry.CAR.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
			c.setKind(dev.jolly.entity.Car.Kind.MUSTANG);
			c.snapTo(9000.5, 200, 2.5, 0, 0);
			level.addFreshEntity(c);
			// out of fuel: coal puts an eighth of a tank in
			c.setFuel(0);
			p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.COAL, 4));
			c.interact(p, net.minecraft.world.InteractionHand.MAIN_HAND, c.position());
			float coal = c.fuel();
			c.interact(p, net.minecraft.world.InteractionHand.MAIN_HAND, c.position());
			p.getInventory().clearContent();
			return String.format(java.util.Locale.ROOT, "%.3f %.3f", coal, c.fuel());
		});
		System.out.println("CARS fuel from coal: " + car);
		if (!car.equals("0.125 0.250")) throw new AssertionError("coal did not fuel the car: " + car);
		sp.getServer().runOnServer(server -> {
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			p.startRiding(server.overworld().getEntities(dev.jolly.JollyRegistry.CAR, c -> true).getFirst(), true, true);
		});
		ctx.waitFor(mc -> myCar(mc) != null, 40);
		ctx.runOnClient(mc -> {
			mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
			dev.jolly.client.CarGears.shift(myCar(mc), 4);
		});
		ctx.waitTicks(3);
		ctx.getInput().holdKey(o -> o.keyUp);
		boolean crashed = false;
		for (int t = 0; t < 140 && !crashed; t++) {
			ctx.waitTick();
			if (t == 22) ctx.takeScreenshot("cars_08_through_the_bamboo");
			crashed = sp.getServer().computeOnServer(server -> server.overworld().getEntities(dev.jolly.JollyRegistry.CAR, c -> true).getFirst().lost() != 0);
		}
		ctx.getInput().releaseKey(o -> o.keyUp);
		double hitZ = ctx.computeOnClient(mc -> myCar(mc).getZ());
		ctx.waitTicks(4);
		ctx.takeScreenshot("cars_09_crash");
		ctx.waitTicks(10);
		double restZ = ctx.computeOnClient(mc -> myCar(mc).getZ());
		System.out.printf(java.util.Locale.ROOT, "CARS after the wall from z %.1f to %.1f%n", hitZ, restZ);
		if (Math.abs(hitZ - restZ) > 0.5) throw new AssertionError("the car bounced off the wall: " + hitZ + " -> " + restZ);
		String after = sp.getServer().computeOnServer(server -> {
			var level = server.overworld();
			var c = level.getEntities(dev.jolly.JollyRegistry.CAR, k -> true).getFirst();
			int bamboo = 0;
			for (int x = 8997; x <= 9003; x++) for (int y = 200; y <= 201; y++) if (level.getBlockState(new net.minecraft.core.BlockPos(x, y, 15)).is(net.minecraft.world.level.block.Blocks.BAMBOO)) bamboo++;
			return String.format(java.util.Locale.ROOT, "z %.1f wear %.2f lost %s bamboo left %d fuel %.3f", c.getZ(), c.wear(), Integer.toBinaryString(c.lost()), bamboo, c.fuel());
		});
		int debris = ctx.computeOnClient(mc -> {
			int n = 0;
			for (var e : mc.level.entitiesForRendering()) if (e instanceof dev.jolly.entity.Car c && c.debrisPart >= 0) n++;
			return n;
		});
		System.out.println("CARS crash: " + after + ", parts flying: " + debris);
		if (!crashed || debris == 0) throw new AssertionError("the crash broke nothing off: " + after + ", " + debris + " flying");
		if (!after.contains("bamboo left 0") && !after.contains("bamboo left 1 ") && !after.contains("bamboo left 2 ")) throw new AssertionError("the car did not drive through the bamboo: " + after);
		ctx.waitTicks(25);
		ctx.takeScreenshot("cars_10_parts_on_the_ground");
		ctx.getInput().holdKey(o -> o.keyShift);
		ctx.waitTicks(5);
		ctx.getInput().releaseKey(o -> o.keyShift);

		String repaired = sp.getServer().computeOnServer(server -> {
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			var c = server.overworld().getEntities(dev.jolly.JollyRegistry.CAR, k -> true).getFirst();
			p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
			p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_INGOT, 8));
			for (int i = 0; i < 4; i++) c.interact(p, net.minecraft.world.InteractionHand.MAIN_HAND, c.position());
			return "wear " + c.wear() + " lost " + c.lost() + " iron " + p.getMainHandItem().getCount();
		});
		System.out.println("CARS after iron ingots: " + repaired);
		if (!repaired.startsWith("wear 0.0 lost 0")) throw new AssertionError("iron did not repair the car: " + repaired);
	}

	/** The question on the title screen, and a real download that replaces a stand-in for the installed jar. */
	private static void update(ClientGameTestContext ctx) {
		try {
			var release = new dev.jolly.JollyUpdater.Release(net.fabricmc.loader.api.Version.parse("1.10.0"), "v1.10.0", "", "",
				"https://github.com/checkthemailbox/jollymod/releases/download/v1.10.0/jollymod-1.10.0.jar");
			ctx.setScreen(() -> dev.jolly.client.UpdatePrompt.offer(release));
			ctx.waitTicks(5);
			ctx.takeScreenshot("jolly_52_update");
			ctx.clickScreenButton("Not now");
			ctx.waitForScreen(net.minecraft.client.gui.screens.TitleScreen.class);

			var updater = dev.jolly.JollyUpdater.class;
			var download = updater.getDeclaredMethod("download", net.fabricmc.loader.api.FabricLoader.class, dev.jolly.JollyUpdater.Release.class);
			var swap = updater.getDeclaredMethod("swap", java.nio.file.Path.class, java.nio.file.Path.class, String.class);
			download.setAccessible(true);
			swap.setAccessible(true);
			var dir = java.nio.file.Files.createTempDirectory("jollyupdate");
			var old = java.nio.file.Files.writeString(dir.resolve("jollymod-1.0.0.jar"), "old");
			var tmp = (java.nio.file.Path) download.invoke(null, net.fabricmc.loader.api.FabricLoader.getInstance(), release);
			var now = (java.nio.file.Path) swap.invoke(null, tmp, old, "jollymod-1.10.0.jar");
			if (java.nio.file.Files.exists(old) || java.nio.file.Files.mismatch(tmp, now) != -1) throw new AssertionError("the new jar is not in place");
			java.nio.file.Files.delete(now);
			java.nio.file.Files.delete(dir);
			java.nio.file.Files.delete(tmp);
			System.out.println("UPDATE ok");
		} catch (Exception e) {
			throw new AssertionError(e);
		}
	}

	/** The first hit on a mob that has not walked yet puts its walk position below 0, which must not crash the drawing. */
	private static void hitMobs(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			int i = 0;
			for (String mob : dev.jolly.JollyRegistry.CHRISTMAS_MOBS.keySet()) {
				sp.getServer().runCommand("execute at @p run summon jollymod:" + mob + " ~" + (i++ * 2 - 7) + " ~ ~6 {NoAI:1b,Tags:[hit]}");
			}
			ctx.waitTicks(20);
			sp.getServer().runCommand("execute as @e[tag=hit] run damage @s 1");
			ctx.waitTicks(20);
			ctx.takeScreenshot("jolly_53_hit_mobs");
			System.out.println("HIT ok, mobs: " + i);
		}
	}

	/** Shift-clicks an elytra into the extra slot over a chestplate, glides with it, and shows both inventories. */
	private static void elytraSlot(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
				p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
				p.getInventory().setItem(9, new ItemStack(Items.ELYTRA));
			});
			ctx.waitTicks(10);
			ctx.setScreen(() -> new net.minecraft.client.gui.screens.inventory.InventoryScreen(net.minecraft.client.Minecraft.getInstance().player));
			ctx.runOnClient(mc -> mc.gameMode.handleContainerInput(0, 9, 0, net.minecraft.world.inventory.ContainerInput.QUICK_MOVE, mc.player));
			ctx.waitTicks(10);
			ctx.takeScreenshot("jolly_49_elytra_slot");
			ctx.setScreen(() -> null);
			ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
			String problem = sp.getServer().computeOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				if (!dev.jolly.feature.BackElytra.get(p).is(Items.ELYTRA)) return "the elytra is not in its slot";
				if (!p.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).is(Items.DIAMOND_CHESTPLATE)) return "the chestplate is gone";
				p.teleportTo(p.getX(), p.getY() + 150, p.getZ());
				p.setOnGround(false);
				return p.tryToStartFallFlying() ? null : "he does not glide";
			});
			if (problem != null) throw new AssertionError(problem);
			ctx.waitTicks(45);
			ctx.takeScreenshot("jolly_50_elytra_glide");
			String glide = sp.getServer().computeOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				return p.isFallFlying() + " " + dev.jolly.feature.BackElytra.get(p).getDamageValue();
			});
			System.out.println("ELYTRA gliding, worn by: " + glide);
			if (!glide.startsWith("true") || glide.endsWith(" 0")) throw new AssertionError("gliding or wear: " + glide);
			sp.getServer().runOnServer(server -> server.getPlayerList().getPlayers().getFirst().setGameMode(net.minecraft.world.level.GameType.CREATIVE));
			ctx.waitTicks(10);
			ctx.setScreen(() -> new net.minecraft.client.gui.screens.inventory.InventoryScreen(net.minecraft.client.Minecraft.getInstance().player));
			ctx.waitTicks(5);
			ctx.runOnClient(mc -> {
				try {
					var tab = net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen.class.getDeclaredMethod("selectTab", net.minecraft.world.item.CreativeModeTab.class);
					tab.setAccessible(true);
					for (var t : net.minecraft.world.item.CreativeModeTabs.tabs()) if (t.getType() == net.minecraft.world.item.CreativeModeTab.Type.INVENTORY) tab.invoke(mc.gui.screen(), t);
				} catch (ReflectiveOperationException e) {
					throw new AssertionError(e);
				}
			});
			ctx.waitTicks(5);
			ctx.takeScreenshot("jolly_51_elytra_creative");
			ctx.setScreen(() -> null);
			ctx.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
		}
	}

	/** Runs the game's own spawner around the player and counts which Christmas mobs it made. */
	private static java.util.Map<String, Integer> spawnNaturally(TestSingleplayerContext sp, net.minecraft.world.entity.MobCategory category) {
		clearMobs(sp);
		return sp.getServer().computeOnServer(server -> {
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			var level = p.level();
			for (int i = 0; i < 3000; i++) {
				double angle = level.getRandom().nextDouble() * Math.PI * 2, r = 30 + level.getRandom().nextDouble() * 35;
				int x = (int) (p.getX() + Math.cos(angle) * r), z = (int) (p.getZ() + Math.sin(angle) * r);
				if (!level.hasChunk(x >> 4, z >> 4)) continue;
				int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
				net.minecraft.world.level.NaturalSpawner.spawnCategoryForPosition(category, level, new net.minecraft.core.BlockPos(x, y, z));
			}
			var counts = new java.util.TreeMap<String, Integer>();
			for (var e : level.getAllEntities())
				if (e instanceof net.minecraft.world.entity.Mob && e.isAlive()) counts.merge(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString(), 1, Integer::sum);
			return counts;
		});
	}

	/** Our animals come by day and by night. */
	private static void naturalSpawns(ClientGameTestContext ctx, TestSingleplayerContext sp) {
		sp.getServer().runCommand("fill ~-14 260 ~-14 ~14 260 ~14 air");
		sp.getServer().runCommand("difficulty normal");
		for (String biome : new String[] {"", "minecraft:river"}) {
			if (!biome.isEmpty()) {
				sp.getServer().runOnServer(server -> {
					ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
					var at = p.level().findClosestBiome3d(b -> b.is(net.minecraft.world.level.biome.Biomes.RIVER) || b.is(net.minecraft.tags.BiomeTags.IS_BEACH), p.blockPosition(), 3000, 32, 64);
					if (at == null) throw new AssertionError("no river or beach near the test world's start");
					p.teleportTo(at.getFirst().getX(), 120, at.getFirst().getZ());
				});
				ctx.waitTicks(200);
				sp.getConnection().waitForChunksRender();
			}
			sp.getServer().runOnServer(server -> { // down to the ground: monsters only spawn within 128 blocks of a player
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				p.teleportTo(p.getX(), p.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, p.getBlockX() + 40, p.getBlockZ()) + 1, p.getZ()); // 40 blocks off: earlier steps left platforms in the sky here
			});
			for (String time : new String[] {"noon", "midnight"}) {
				sp.getServer().runCommand("time set " + time);
				ctx.waitTicks(10);
				var animals = spawnNaturally(sp, net.minecraft.world.entity.MobCategory.CREATURE);
				System.out.println("SPAWNS " + biome + " " + time + " creatures " + animals);
				for (String name : biome.isEmpty() ? new String[] {"reindeer", "christmas_hedgehog", "penguin", "candy_cane_walrus", "gubby"} : new String[] {"candy_cane_walrus", "penguin"})
					if (!animals.containsKey("jollymod:" + name)) throw new AssertionError(name + " did not spawn at " + time + ": " + animals);
				var monsters = spawnNaturally(sp, net.minecraft.world.entity.MobCategory.MONSTER);
				System.out.println("SPAWNS " + biome + " " + time + " monsters " + monsters);
				if (time.equals("midnight") && !monsters.containsKey("minecraft:zombie")) throw new AssertionError("not even zombies spawned, so this proves nothing: " + monsters);
			}
		}
		clearMobs(sp);
		sp.getServer().runCommand("time set noon");
	}

	private static void waitSeconds(ClientGameTestContext ctx, int seconds) {
		long end = System.currentTimeMillis() + seconds * 1000L;
		while (System.currentTimeMillis() < end) ctx.waitTicks(1);
	}
}
