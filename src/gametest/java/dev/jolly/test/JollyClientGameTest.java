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
		dev.jolly.JollyMod.config.naturalCars = java.util.List.of("carspawn", "land", "cars").contains(java.util.Objects.requireNonNullElse(System.getenv("JOLLY_TEST_NEW_ONLY"), "")); // nothing by chance in the way
		if ("gifs".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			ReadmeClips.record(ctx);
			return;
		}
		if (WinterTest.run(ctx, System.getenv("JOLLY_TEST_NEW_ONLY"))) return;
		if ("disc".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			festiveDisc(ctx);
			return;
		}
		if ("rules".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			jabbaRules(ctx);
			return;
		}
		if ("sources".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			jabbaSources(ctx);
			return;
		}
		if ("carspawn".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			carSpawns(ctx);
			return;
		}
		if ("carlook".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			carLook(ctx);
			return;
		}
		if ("flip".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			carFlips(ctx);
			return;
		}
		if ("slopes".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			slopes(ctx);
			return;
		}
		if ("phone".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			phone(ctx);
			return;
		}
		if ("land".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			land(ctx, "jolly");
			return;
		}
		if ("biomes".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			biomes(ctx, 0);
			return;
		}
		if ("cavebiomes".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			biomes(ctx, 1);
			return;
		}
		if ("creatures".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			creatures(ctx);
			return;
		}
		if ("alpha".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			alpha(ctx, true);
			return;
		}
		if ("alpharules".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			alphaRules(ctx);
			return;
		}
		if ("alphasea".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			alpha(ctx, false);
			return;
		}
		if ("shield".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			shield(ctx);
			return;
		}
		if ("parry".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			parry(ctx);
			return;
		}
		if ("steve".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			steve(ctx, false);
			return;
		}
		if ("steveland".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			steve(ctx, true);
			return;
		}
		if ("caves".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			caves(ctx);
			return;
		}
		if ("endless".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			endlessRoads(ctx);
			return;
		}
		if ("roads".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			roads(ctx);
			return;
		}
		if ("cardamage".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			carDamage(ctx);
			return;
		}
		if ("cars".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			cars(ctx);
			return;
		}
		if ("farm".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			jabbaFarm(ctx);
			return;
		}
		if ("jobs".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			jabbaJobs(ctx);
			return;
		}
		if ("build".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			jabbaBuilds(ctx);
			return;
		}
		if ("dims".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			dimensions(ctx);
			return;
		}
		if ("arrive".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			arrive(ctx);
			return;
		}
		if ("offices".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			offices(ctx);
			return;
		}
		if ("stores".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			stores(ctx);
			return;
		}
		if ("drive".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			handling(ctx);
			return;
		}
		if ("speed".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			carSpeeds(ctx);
			return;
		}
		if ("steal".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			steal(ctx);
			return;
		}
		if ("towroad".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			towRoad(ctx);
			return;
		}
		if ("towcity".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			towCity(ctx);
			return;
		}
		if ("tow".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			tow(ctx);
			return;
		}
		if ("ride".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			ride(ctx);
			return;
		}
		if ("fire".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			fire(ctx);
			return;
		}
		if ("guns".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			guns(ctx);
			return;
		}
		if ("calora".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			calora(ctx);
			return;
		}
		if ("goggles".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			jabbaGoggles(ctx);
			return;
		}
		if ("track".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			jabbaTracked(ctx);
			return;
		}
		update(ctx);
		hitMobs(ctx);
		if ("hit".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) return;
		elytraSlot(ctx);
		if ("elytra".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) return;
		jabbaTracked(ctx);
		jabbaJobs(ctx);
		jabbaBuilds(ctx);
		dimensions(ctx);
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
			if (System.getenv("JOLLY_TEST_NEW_ONLY") != null) { // quick run: only the Christmas mobs, green apples and their video
				ctx.runOnClient(mc -> mc.getWindow().setWindowed(1920, 1080));
				christmasMobs(ctx, sp);
				jabba(ctx, sp);
				jabbaGear(ctx, sp);
				jabbaHeals(sp);
				naturalSpawns(ctx, sp);
				greenApples(ctx, sp);
				greenAppleVideo(ctx, sp);
				jabbaInTheWild(ctx, sp);
				return;
			}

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
			tvMenuAndBomb(ctx, sp);
			craterComesBack(ctx, sp);
			krampusScare(ctx, sp);
			christmasMobs(ctx, sp);
			jabba(ctx, sp);
			jabbaGear(ctx, sp);
			jabbaHeals(sp);
			naturalSpawns(ctx, sp);
			greenApples(ctx, sp);
			greenAppleVideo(ctx, sp);
			jabbaInTheWild(ctx, sp);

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

	/** The TV's own menu and browser, casting a video from it, and the joke bomb (one at a time, breaks nothing). */
	private static void tvMenuAndBomb(ClientGameTestContext ctx, TestSingleplayerContext sp) {
		net.minecraft.core.BlockPos tvPos = sp.getServer().computeOnServer(server -> {
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			for (var pos : net.minecraft.core.BlockPos.betweenClosed(p.blockPosition().offset(-8, -4, -8), p.blockPosition().offset(8, 4, 8)))
				if (p.level().getBlockEntity(pos) instanceof dev.jolly.block.TvBlockEntity) return pos.immutable();
			return null;
		});
		if (tvPos == null) throw new AssertionError("no TV near the player");
		ctx.runOnClient(mc -> dev.jolly.client.tv.TvScreen.open(tvPos));
		ctx.waitTicks(10);
		ctx.takeScreenshot("jolly_19_tv_menu");
		ctx.runOnClient(mc -> mc.gui.screen().keyPressed(new net.minecraft.client.input.KeyEvent(40, 0, 0)));
		ctx.waitTicks(200);
		ctx.takeScreenshot("jolly_20_tv_browser");
		ctx.setScreen(() -> null);
		ctx.runOnClient(mc -> net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(
			new dev.jolly.net.Net.TvRemoteC2S(tvPos, "https://www.youtube.com/watch?v=jNQXAC9IVRw")));
		ctx.waitTicks(10);
		String video = sp.getServer().computeOnServer(server -> ((dev.jolly.block.TvBlockEntity) server.getPlayerList().getPlayers().getFirst()
			.level().getBlockEntity(tvPos)).video);
		if (!"jNQXAC9IVRw".equals(video)) throw new AssertionError("Play on TV did not reach the TV: " + video);
		// breaking the TV must stop its video and sound straight away
		ctx.runOnClient(mc -> mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, net.minecraft.world.phys.Vec3.atCenterOf(tvPos)));
		ctx.waitTicks(60);
		int playingBefore = ctx.computeOnClient(mc -> dev.jolly.client.tv.TvVideos.playing());
		if (playingBefore == 0) throw new AssertionError("the TV video never started");
		sp.getServer().runOnServer(server -> server.getPlayerList().getPlayers().getFirst().level().destroyBlock(tvPos, false));
		ctx.waitTicks(5);
		int after = ctx.computeOnClient(mc -> dev.jolly.client.tv.TvVideos.playing());
		if (after != 0) throw new AssertionError("a broken TV kept playing");

		// the bomb: only one at a time, and the world is untouched where it lands
		ctx.runOnClient(mc -> {
			mc.player.setYRot(180);
			mc.player.setXRot(-89);
		});
		ctx.waitTicks(2);
		sp.getServer().runCommand("execute as @p at @p rotated 180 0 run nukeworld");
		ctx.waitTicks(5);
		int[] before = new int[1];
		String problem = sp.getServer().computeOnServer(server -> {
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			var nukes = p.level().getEntitiesOfClass(dev.jolly.entity.Nuke.class, p.getBoundingBox().inflate(80, 300, 80));
			if (nukes.size() != 1) return "expected 1 bomb, found " + nukes.size();
			int ok;
			try {
				ok = server.getCommands().getDispatcher().execute("nukeworld", p.createCommandSourceStack().withSuppressedOutput());
			} catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
				return e.getMessage();
			}
			if (ok != 0) return "a second bomb was allowed";
			var n = nukes.getFirst();
			before[0] = p.level().getBlockState(n.blockPosition().below()).hashCode();
			return null;
		});
		if (problem != null) throw new AssertionError(problem);
		ctx.waitTicks(60);
		ctx.takeScreenshot("jolly_21_bomb_falling");
		sp.getServer().runOnServer(server -> {
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			var n = p.level().getEntitiesOfClass(dev.jolly.entity.Nuke.class, p.getBoundingBox().inflate(80, 300, 80)).getFirst();
			n.setPos(n.getX(), p.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, n.getBlockX(), n.getBlockZ()) + 8, n.getZ());
		});
		ctx.runOnClient(mc -> mc.player.setXRot(-15));
		ctx.waitTicks(5);
		ctx.takeScreenshot("jolly_21b_bomb_low");
		ctx.waitTicks(60);
		ctx.takeScreenshot("jolly_22_bomb_cloud");
		boolean untouched = sp.getServer().computeOnServer(server -> {
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			var n = p.level().getEntitiesOfClass(dev.jolly.entity.Nuke.class, p.getBoundingBox().inflate(80, 300, 80)).getFirst();
			return n.landed() && p.isAlive() && p.getHealth() == p.getMaxHealth();
		});
		if (!untouched) throw new AssertionError("the bomb did not land, or it hurt the player");
	}

	/** The big bomb blows a real crater, and everything, chest contents included, comes back exactly. */
	private static void craterComesBack(ClientGameTestContext ctx, TestSingleplayerContext sp) {
		sp.getServer().runOnServer(server -> server.getPlayerList().getPlayers().getFirst().level()
			.getEntitiesOfClass(dev.jolly.entity.Nuke.class, server.getPlayerList().getPlayers().getFirst().getBoundingBox().inflate(200, 400, 200)).forEach(net.minecraft.world.entity.Entity::discard));
		ctx.waitTicks(2);
		sp.getServer().runCommand("execute as @p at @p rotated 180 0 run nukeworldxtroll");
		ctx.waitTicks(3);
		net.minecraft.core.BlockPos[] at = new net.minecraft.core.BlockPos[2];
		net.minecraft.world.level.block.state.BlockState[] ground = new net.minecraft.world.level.block.state.BlockState[1];
		int[] items = new int[1];
		sp.getServer().runOnServer(server -> {
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			var level = p.level();
			var n = level.getEntitiesOfClass(dev.jolly.entity.Nuke.class, p.getBoundingBox().inflate(200, 400, 200)).getFirst();
			int gy = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, n.getBlockX(), n.getBlockZ());
			at[0] = new net.minecraft.core.BlockPos(n.getBlockX() + 3, gy, n.getBlockZ() + 3);
			at[1] = new net.minecraft.core.BlockPos(n.getBlockX(), gy - 6, n.getBlockZ());
			ground[0] = level.getBlockState(at[1]);
			level.setBlockAndUpdate(at[0], net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState());
			var chest = (net.minecraft.world.level.block.entity.ChestBlockEntity) level.getBlockEntity(at[0]);
			chest.setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 64));
			chest.setItem(5, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.NETHERITE_SWORD));
			items[0] = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(at[0]).inflate(60)).size();
			n.setPos(n.getX(), gy + 2, n.getZ());
		});
		ctx.waitTicks(60);
		ctx.runOnClient(mc -> {
			mc.player.setYRot(180);
			mc.player.setXRot(35);
		});
		ctx.waitTicks(3);
		ctx.takeScreenshot("jolly_23_crater");
		System.out.println("[crater] average tick during the blast: " + sp.getServer().computeOnServer(server -> server.getAverageTickTimeNanos() / 1_000_000) + " ms");
		String hole = sp.getServer().computeOnServer(server -> {
			var level = server.getPlayerList().getPlayers().getFirst().level();
			if (!level.getBlockState(at[0]).isAir() || !level.getBlockState(at[1]).isAir()) return "no crater";
			if (!java.nio.file.Files.exists(dev.jolly.entity.Crater.dir(server).resolve("part_0000.dat"))) return "no copy on disk";
			int drops = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(at[0]).inflate(60)).size();
			return drops == items[0] ? null : (drops - items[0]) + " items dropped";
		});
		if (hole != null) throw new AssertionError(hole);
		while (sp.getServer().computeOnServer(server -> dev.jolly.entity.Crater.busy())) ctx.waitTicks(5);
		ctx.waitTicks(5);
		ctx.takeScreenshot("jolly_24_crater_restored");
		String back = sp.getServer().computeOnServer(server -> {
			var level = server.getPlayerList().getPlayers().getFirst().level();
			if (!(level.getBlockEntity(at[0]) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest)) return "chest not back";
			if (chest.getItem(0).getCount() != 64 || !chest.getItem(0).is(net.minecraft.world.item.Items.DIAMOND)) return "diamonds lost: " + chest.getItem(0);
			if (!chest.getItem(5).is(net.minecraft.world.item.Items.NETHERITE_SWORD)) return "sword lost";
			if (level.getBlockState(at[1]) != ground[0]) return "ground not back: " + level.getBlockState(at[1]);
			if (java.nio.file.Files.exists(dev.jolly.entity.Crater.dir(server))) return "copy not deleted";
			return null;
		});
		if (back != null) throw new AssertionError(back);
	}

	/** Through a portal to each of the mod's dimensions and back again, then Krampus. */
	private static void dimensions(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			sp.getServer().runCommand("gamemode creative @a");
			sp.getServer().runCommand("gamerule spawn_mobs true");
			sp.getServer().runCommand("gamerule spawn_monsters false"); // only a change of this one is noticed
			sp.getServer().runCommand("gamerule spawn_monsters true");
			sp.getServer().runCommand("time set midnight");
			sp.getServer().runCommand("difficulty normal");
			for (var place : dev.jolly.feature.Dimensions.ALL) {
				String problem = sp.getServer().computeOnServer(server -> {
					var from = server.getLevel(place.from());
					ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
					p.teleportTo(from, 100.5, 101, 100.5, java.util.Set.of(), 180, 0, true);
					for (var b : net.minecraft.core.BlockPos.betweenClosed(90, 100, 90, 110, 110, 110)) from.setBlockAndUpdate(b, (b.getY() == 100 ? Blocks.STONE : Blocks.AIR).defaultBlockState());
					for (int x = 0; x < 4; x++) for (int y = 0; y < 5; y++)
						if (x == 0 || x == 3 || y == 0 || y == 4) from.setBlockAndUpdate(new net.minecraft.core.BlockPos(99 + x, 100 + y, 97), place.frame().defaultBlockState());
					p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT_AND_STEEL));
					var floor = new net.minecraft.core.BlockPos(100, 100, 97);
					var hit = new net.minecraft.world.phys.BlockHitResult(new net.minecraft.world.phys.Vec3(100.5, 101, 97.5), net.minecraft.core.Direction.UP, floor, false);
					p.gameMode.useItemOn(p, from, p.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, hit);
					if (!from.getBlockState(floor.above()).is(place.portal()) || !from.getBlockState(floor.offset(1, 3, 0)).is(place.portal())) return "the portal to " + place.name() + " did not light";
					return null;
				});
				if (problem != null) throw new AssertionError(problem);
				ctx.waitTicks(20);
				ctx.takeScreenshot("jolly_80_portal_" + place.name());
				go(ctx, sp, new net.minecraft.world.phys.Vec3(100.5, 101, 97.5), place.level());
				sp.getConnection().waitForChunksRender();
				ctx.waitTicks(20);
				String there = sp.getServer().computeOnServer(server -> {
					ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
					var at = p.position();
					p.getAbilities().flying = true;
					p.onUpdateAbilities();
					boolean roof = false;
					p.teleportTo(p.level(), at.x, at.y + (roof ? 1 : 12), at.z + (roof ? 4 : 14), java.util.Set.of(), 160, roof ? 0 : 25, true);
					return at.x + " " + at.y + " " + at.z;
				});
				ctx.waitTicks(200);
				sp.getConnection().waitForChunksRender();
				ctx.takeScreenshot("jolly_81_" + place.name());
				System.out.println("DIMENSION " + place.name() + " arrived at " + there + ", " + sp.getServer().computeOnServer(server -> {
					var level = server.getPlayerList().getPlayers().getFirst().level();
					var mobs = new java.util.TreeMap<String, Integer>();
					for (var e : level.getAllEntities()) if (e instanceof net.minecraft.world.entity.Mob) mobs.merge(e.getType().toShortString(), 1, Integer::sum);
					var blocks = new java.util.TreeMap<String, Integer>();
					var c = server.getPlayerList().getPlayers().getFirst().blockPosition();
					for (var b : net.minecraft.core.BlockPos.betweenClosed(c.getX() - 48, level.getMinY(), c.getZ() - 48, c.getX() + 48, Math.min(200, level.getMaxY()), c.getZ() + 48)) {
						var name = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(b).getBlock()).getPath();
						if (!name.contains("air") && !name.contains("_rock") && !name.contains("_ground")) blocks.merge(name, 1, Integer::sum);
					}
					return mobs + " " + blocks;
				}));
				String[] xyz = there.split(" ");
				if (place.level() == dev.jolly.feature.City.CALORA && Double.parseDouble(xyz[1]) > dev.jolly.world.Calora.GROUND + 2) throw new AssertionError("arrived on a roof: " + there);
				sp.getServer().runOnServer(server -> server.getPlayerList().getPlayers().getFirst().getAbilities().flying = false);
				String portal = sp.getServer().computeOnServer(server -> { // they arrive beside it
					var at = net.minecraft.core.BlockPos.containing(Double.parseDouble(xyz[0]), Double.parseDouble(xyz[1]), Double.parseDouble(xyz[2]));
					var level = server.getPlayerList().getPlayers().getFirst().level();
					return net.minecraft.core.BlockPos.betweenClosedStream(at.offset(-1, 0, -1), at.offset(1, 0, 1)).filter(b -> level.getBlockState(b).is(place.portal())).findFirst().map(b -> b.getX() + " " + b.getZ()).orElse(null);
				});
				if (portal == null) { // nothing leads back but a ride
					sp.getServer().runOnServer(server -> server.getPlayerList().getPlayers().getFirst().teleport(dev.jolly.feature.Dimensions.home(server.getPlayerList().getPlayers().getFirst())));
					ctx.waitFor(mc -> mc.level != null && mc.level.dimension() == place.from(), 200);
					ctx.waitTicks(10);
				} else go(ctx, sp, new net.minecraft.world.phys.Vec3(Integer.parseInt(portal.split(" ")[0]) + 0.5, Double.parseDouble(xyz[1]), Integer.parseInt(portal.split(" ")[1]) + 0.5), place.from());
				double off = sp.getServer().computeOnServer(server -> server.getPlayerList().getPlayers().getFirst().position().distanceTo(new net.minecraft.world.phys.Vec3(100.5, 101, 97.5)));
				if (off > 4) throw new AssertionError("back from " + place.name() + " " + off + " blocks away from the portal");
			}
			sp.getServer().runCommand("execute in minecraft:overworld run tp @a 0 -59 0");
			ctx.waitTicks(40);
			krampusScare(ctx, sp);
		}
	}

	/** Calora: the land is the same whichever chunk asks, pictures of its zones, shooting, stars, police and waking up in hospital. */
	/** The way into Calora: the picture in the portal, the swoop from the sky, and the view back behind the player after it. */
	private static void arrive(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			sp.getServer().runCommand("gamemode survival @a");
			ctx.runOnClient(mc -> {
				mc.getWindow().setWindowed(1600, 900);
				mc.options.renderDistance().set(12);
			});
			sp.getServer().runCommand("time set 3000");
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				var level = p.level();
				var frame = net.minecraft.world.level.block.Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.PINK);
				var at = p.blockPosition().above(20);
				for (int x = -1; x <= 2; x++) for (int y = -1; y <= 3; y++) level.setBlockAndUpdate(at.offset(x, y, 0), (x < 0 || x > 1 || y < 0 || y > 2 ? frame : net.minecraft.world.level.block.Blocks.AIR).defaultBlockState());
				if (!dev.jolly.feature.Dimensions.light(level, at, frame)) throw new AssertionError("the portal did not light");
				p.teleportTo(level, at.getX() + 1, at.getY(), at.getZ() + 0.5, java.util.Set.of(), 30, 0, true);
			});
			ctx.waitTicks(14);
			ctx.takeScreenshot("jolly_70_portal_a");
			ctx.waitTicks(12);
			ctx.takeScreenshot("jolly_70_portal_b");
			ctx.waitTicks(10);
			ctx.takeScreenshot("jolly_70_portal_c");
			ctx.waitFor(mc -> mc.gui.screen() instanceof net.minecraft.client.gui.screens.LevelLoadingScreen && dev.jolly.feature.City.in(mc.level), 200);
			ctx.takeScreenshot("jolly_71_loading");
			ctx.waitFor(mc -> !(mc.gui.screen() instanceof net.minecraft.client.gui.screens.LevelLoadingScreen), 600);
			double highest = 0;
			int pictures = 0;
			for (int i = 0; i < 60 && (i < 3 || ctx.computeOnClient(mc -> dev.jolly.client.CityArrival.on())); i++) {
				highest = Math.max(highest, ctx.computeOnClient(mc -> mc.gameRenderer.mainCamera().position().y - mc.player.getY()));
				if (i % 2 == 0) ctx.takeScreenshot("jolly_72_swoop" + (char) ('a' + pictures++));
				ctx.waitTicks(5);
			}
			ctx.waitTicks(5);
			ctx.takeScreenshot("jolly_73_there");
			double end = ctx.computeOnClient(mc -> mc.gameRenderer.mainCamera().position().distanceTo(mc.player.getEyePosition()));
			System.out.printf(java.util.Locale.ROOT, "ARRIVED from %.1f blocks up, the view ends %.1f from the player%n", highest, end);
			if (ctx.computeOnClient(mc -> mc.player.portalEffectIntensity) > 0) throw new AssertionError("the game's own portal effect shows");
			if (ctx.computeOnClient(mc -> dev.jolly.client.CityArrival.on()) || highest < 60 || end > 5) throw new AssertionError("the view did not swoop down: from " + highest + " to " + end);
		}
	}

	/** The offices in Calora's towers: desks on every floor, people at them, a break and back, somebody who runs, and a tower from before there were desks. */
	private static void offices(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			sp.getServer().runCommand("gamemode survival @a");
			sp.getServer().runCommand("time set 3000");
			ctx.runOnClient(mc -> {
				mc.getWindow().setWindowed(1600, 900);
				mc.options.renderDistance().set(10);
			});
			sp.getServer().runCommand("execute in jollymod:calora run tp @a 7.5 64 13.5");
			ctx.waitTicks(20);
			dev.jolly.world.Calora.Office[] at = new dev.jolly.world.Calora.Office[1];
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				var land = dev.jolly.world.Calora.of(p.level());
				at[0] = land.offices(land.nearest(dev.jolly.world.Calora.Zone.DOWNTOWN, p.blockPosition()), 60).stream().filter(o -> o.each() == 5).findFirst().orElseThrow();
				p.teleportTo(p.level(), at[0].x() + at[0].w() / 2.0, 64, at[0].z() - 9, java.util.Set.of(), 0, -14, true);
			});
			ctx.waitTicks(120);
			ctx.takeScreenshot("jolly_60_tower");
			System.out.println("OFFICE staff seen from the street " + sp.getServer().computeOnServer(server -> server.getPlayerList().getPlayers().getFirst().level().getEntitiesOfClass(dev.jolly.entity.Motorist.class, at[0].inside(), m -> m.desk != null).size()));
			sp.getServer().runOnServer(server -> { // empty the third floor, as in a world from before; and one with somebody's chest stays as it is
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				var o = at[0];
				p.level().getEntitiesOfClass(dev.jolly.entity.Motorist.class, o.inside()).forEach(net.minecraft.world.entity.Entity::discard);
				for (int s = 3; s <= 4; s++) for (int u = 1; u < o.w() - 1; u++) for (int v = 1; v < o.d() - 1; v++) for (int h = 0; h < 2; h++)
					if (Math.abs(u - o.w() / 2) > 1 || Math.abs(v - o.d() / 2) > 1) p.level().setBlock(new net.minecraft.core.BlockPos(o.x() + u, 64 + s * 5 + h, o.z() + v), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
				p.level().setBlock(new net.minecraft.core.BlockPos(o.x() + 1, 64 + 20, o.z() + 1), net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState(), 2);
				p.level().removeAttached(dev.jolly.feature.Offices.FURNISHED);
				p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				p.teleportTo(p.level(), o.x() + 1.5, 64 + 15, o.z() + 1.6, java.util.Set.of(), -48, 14, true);
			});
			ctx.waitTicks(160);
			ctx.takeScreenshot("jolly_61_office");
			String problem = sp.getServer().computeOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				var land = dev.jolly.world.Calora.of(p.level());
				var chairs = land.chairs(at[0], 3);
				long desks = chairs.stream().filter(c -> p.level().getBlockState(c.north().above()).is(dev.jolly.JollyRegistry.COMPUTER)).count(), touched = land.chairs(at[0], 4).stream().filter(c -> !p.level().getBlockState(c).isAir()).count();
				var staff = p.level().getEntitiesOfClass(dev.jolly.entity.Motorist.class, at[0].inside(), m -> m.desk != null);
				long sit = staff.stream().filter(m -> m.mood() == dev.jolly.entity.Motorist.WORKING).count(), floor = staff.stream().filter(m -> Math.abs(m.getY() - 79) < 1).count();
				System.out.println("OFFICE desks " + desks + " of " + chairs.size() + ", staff " + staff.size() + ", sitting " + sit + ", on this floor " + floor + ", storeys " + at[0].storeys());
				p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(dev.jolly.feature.Guns.Gun.PISTOL.item));
				return desks != chairs.size() || desks < 5 ? "not every desk came back" : touched > 0 ? "a floor with a chest was changed" : sit < 5 || floor < 3 ? "nobody works here" : null;
			});
			if (problem != null) throw new AssertionError(problem);
			int[] hit = sp.getServer().computeOnServer(server -> { // a stray bullet of the police, and a push
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				var staff = p.level().getEntitiesOfClass(dev.jolly.entity.Motorist.class, at[0].inside(), m -> m.desk != null && m.mood() == dev.jolly.entity.Motorist.WORKING);
				staff.get(0).hurtServer(p.level(), p.level().damageSources().mobAttack(staff.get(2)), 1);
				staff.get(0).push(0, 0.5, 0);
				staff.get(1).push(0, 0.5, 0);
				return new int[] {staff.get(0).getId(), staff.get(1).getId(), staff.get(0).getBlockY(), staff.get(1).getBlockY()};
			});
			ctx.waitTicks(40);
			sp.getServer().runOnServer(server -> {
				var level = server.getPlayerList().getPlayers().getFirst().level();
				for (int i = 0; i < 2; i++) if (level.getEntity(hit[i]) == null || level.getEntity(hit[i]).getY() > hit[i + 2] + 1.5) throw new AssertionError("a worker flies away");
			});
			sp.getServer().runOnServer(server -> { // behind a row of desks, to see their screens
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				var c = dev.jolly.world.Calora.of(p.level()).chairs(at[0], 3).stream().filter(x -> x.getZ() > at[0].z() + at[0].d() / 2 && x.getX() < at[0].x() + at[0].w() / 2).findFirst().orElseThrow();
				p.teleportTo(p.level(), c.getX() + 2.6, c.getY(), c.getZ() + 2.4, java.util.Set.of(), 155, 12, true);
			});
			ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
			ctx.waitTicks(20);
			ctx.takeScreenshot("jolly_61b_screens");
			ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
			ctx.waitTicks(100);
			ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
			ctx.waitTicks(3);
			ctx.takeScreenshot("jolly_62_office_own");
			ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
			ctx.getInput().holdKey(o -> o.keyUse);
			ctx.waitTicks(16);
			ctx.takeScreenshot("jolly_63_aimed");
			ctx.waitTicks(20);
			ctx.getInput().releaseKey(o -> o.keyUse);
			String ran = sp.getServer().computeOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				var near = p.level().getEntitiesOfClass(dev.jolly.entity.Motorist.class, p.getBoundingBox().inflate(9, 2, 9), m -> m.desk != null);
				long afraid = p.level().getEntitiesOfClass(dev.jolly.entity.Motorist.class, at[0].inside(), dev.jolly.entity.Motorist::afraid).size();
				System.out.println("OFFICE afraid " + afraid + ", still near " + near.size());
				return afraid == 0 ? "nobody at work minds a gun" : null;
			});
			if (ran != null) throw new AssertionError(ran);
			sp.getServer().runOnServer(server -> { // calm again, and back to their desks
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				p.level().getEntitiesOfClass(dev.jolly.entity.Motorist.class, at[0].inside()).forEach(dev.jolly.entity.Motorist::calmDown);
			});
			ctx.waitTicks(300);
			ctx.takeScreenshot("jolly_64_back");
			String back = sp.getServer().computeOnServer(server -> {
				var staff = server.getPlayerList().getPlayers().getFirst().level().getEntitiesOfClass(dev.jolly.entity.Motorist.class, at[0].inside(), m -> m.desk != null);
				long sit = staff.stream().filter(m -> m.mood() == dev.jolly.entity.Motorist.WORKING).count();
				System.out.println("OFFICE sitting again " + sit + " of " + staff.size());
				return sit * 10 < staff.size() * 7 ? "they do not go back to work" : null;
			});
			if (back != null) throw new AssertionError(back);
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				p.teleportTo(p.level(), at[0].x() + at[0].w() / 2.0, 64, at[0].z() - 7, java.util.Set.of(), 0, -25, true);
			});
			ctx.runOnClient(mc -> {
				mc.options.enableVsync().set(false);
				mc.options.framerateLimit().set(260);
			});
			sp.getServer().runCommand("time set 14500");
			ctx.waitTicks(140);
			ctx.takeScreenshot("jolly_65_night");
			System.out.println("OFFICE fps " + ctx.computeOnClient(mc -> mc.getFps()));
		}
	}

	/** Calora's stores and people: shelves, clerk and customers, buying, a robbery, somebody who is aimed at, reloading, the way home and the sea. */
	private static void stores(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			sp.getServer().runCommand("gamemode survival @a");
			sp.getServer().runCommand("time set 3000");
			ctx.runOnClient(mc -> {
				mc.getWindow().setWindowed(1600, 900);
				mc.options.renderDistance().set(10);
			});
			sp.getServer().runCommand("execute in jollymod:calora run tp @a 7.5 64 13.5");
			ctx.waitTicks(20);
			dev.jolly.world.Calora.Store[] at = new dev.jolly.world.Calora.Store[1];
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				var land = dev.jolly.world.Calora.of(p.level());
				var gas = land.nearest(dev.jolly.world.Calora.Zone.GAS, p.blockPosition());
				at[0] = land.store(Math.floorDiv(gas.getX(), 96), Math.floorDiv(gas.getZ(), 96));
				p.teleportTo(p.level(), at[0].clerk().getX() - 6.5, 64, at[0].clerk().getZ() - 1.5, java.util.Set.of(), -78, 3, true);
			});
			ctx.waitTicks(70);
			// a store from before there was anything in it is furnished when somebody comes
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				for (var b : net.minecraft.core.BlockPos.betweenClosed(at[0].clerk().offset(-21, 0, -5), at[0].clerk().offset(4, 3, 8))) p.level().setBlock(b, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
				p.level().getEntitiesOfClass(net.minecraft.world.entity.decoration.ItemFrame.class, at[0].inside()).forEach(net.minecraft.world.entity.Entity::discard);
				p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				p.getInventory().add(new ItemStack(net.minecraft.world.item.Items.EMERALD, 5));
			});
			ctx.waitTicks(50);
			ctx.takeScreenshot("jolly_80_store");
			String open = sp.getServer().computeOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				var clerk = p.level().getEntitiesOfClass(dev.jolly.entity.Motorist.class, at[0].inside(), dev.jolly.entity.Motorist::isClerk);
				int frames = p.level().getEntitiesOfClass(net.minecraft.world.entity.decoration.ItemFrame.class, at[0].inside()).size();
				System.out.println("STORE clerks " + clerk.size() + ", goods " + frames);
				if (clerk.size() != 1 || frames != at[0].shelves().size()) return "the store is not open: clerks " + clerk.size() + " goods " + frames + " of " + at[0].shelves().size();
				p.teleportTo(p.level(), at[0].clerk().getX() - 1.7, 64, at[0].clerk().getZ() + 0.5, java.util.Set.of(), -90, 5, true);
				p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				p.getInventory().setItem(5, new ItemStack(net.minecraft.world.item.Items.EMERALD, 5));
				clerk.getFirst().interact(p, net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.phys.Vec3.ZERO);
				if (!(p.containerMenu instanceof net.minecraft.world.inventory.ChestMenu)) return "the clerk does not sell";
				return null;
			});
			if (open != null) throw new AssertionError(open);
			ctx.waitTicks(10);
			ctx.takeScreenshot("jolly_81_shop");
			String bought = sp.getServer().computeOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				int before = dev.jolly.feature.Shop.emeralds(p);
				p.containerMenu.clicked(0, 0, net.minecraft.world.inventory.ContainerInput.PICKUP, p);
				int paid = before - dev.jolly.feature.Shop.emeralds(p);
				p.closeContainer();
				p.getInventory().clearContent();
				p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(dev.jolly.feature.Guns.Gun.RIFLE.item));
				p.getMainHandItem().set(dev.jolly.feature.Guns.LOADED, 3);
				p.getInventory().add(new ItemStack(dev.jolly.feature.Guns.BULLETS, 40));
				p.teleportTo(p.level(), at[0].clerk().getX() - 3.5, 64, at[0].clerk().getZ() + 0.5, java.util.Set.of(), -90, 5, true);
				return paid == 1 ? null : "paid " + paid + " emeralds for a good of one";
			});
			if (bought != null) throw new AssertionError(bought);
			// the robbery
			ctx.waitTicks(5);
			ctx.getInput().holdKey(o -> o.keyUse);
			ctx.waitTicks(70);
			ctx.takeScreenshot("jolly_82_robbery");
			ctx.waitTicks(130);
			ctx.getInput().releaseKey(o -> o.keyUse);
			String robbed = sp.getServer().computeOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				int got = dev.jolly.feature.Shop.emeralds(p) + p.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, p.getBoundingBox().inflate(8), e -> e.getItem().is(net.minecraft.world.item.Items.EMERALD)).stream().mapToInt(e -> e.getItem().getCount()).sum();
				int stars = dev.jolly.feature.City.stars(p);
				System.out.println("ROBBED " + got + " emeralds, stars " + stars);
				dev.jolly.feature.City.setStars(p, 0);
				p.level().getEntitiesOfClass(dev.jolly.entity.Motorist.class, p.getBoundingBox().inflate(100), dev.jolly.entity.Motorist::isPolice).forEach(net.minecraft.world.entity.Entity::discard);
				return got < 14 || stars < 2 ? "the till gave " + got + " emeralds and " + stars + " stars" : null;
			});
			if (robbed != null) throw new AssertionError(robbed);
			// somebody in the street, aimed at; then reloading, from the side
			double[] stood = new double[2];
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				p.teleportTo(p.level(), 7.5, 64, 33.5, java.util.Set.of(), 0, 5, true);
				for (int i = 0; i < 4; i++) {
					var m = dev.jolly.JollyRegistry.MOTORIST.create(p.level(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
					m.setLook(6 + i);
					m.snapTo(5.9 + i, 64, 39 + i % 2, 180, 0);
					m.addTag("aimed");
					p.level().addFreshEntity(m);
				}
			});
			ctx.waitTicks(30);
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				stood[0] = p.level().getEntitiesOfClass(dev.jolly.entity.Motorist.class, p.getBoundingBox().inflate(40), m -> m.entityTags().contains("aimed")).stream().mapToDouble(m -> m.distanceTo(p)).average().orElse(-1);
			});
			ctx.getInput().holdKey(o -> o.keyUse);
			ctx.waitTicks(14);
			ctx.takeScreenshot("jolly_83_aimed");
			ctx.waitTicks(50);
			ctx.getInput().releaseKey(o -> o.keyUse);
			String ran = sp.getServer().computeOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				var them = p.level().getEntitiesOfClass(dev.jolly.entity.Motorist.class, p.getBoundingBox().inflate(60), m -> m.entityTags().contains("aimed"));
				double now = them.stream().mapToDouble(m -> m.distanceTo(p)).average().orElse(99);
				long afraid = them.stream().filter(dev.jolly.entity.Motorist::afraid).count();
				System.out.printf(java.util.Locale.ROOT, "AIMED at: %.1f blocks away before, %.1f after, %d of %d afraid%n", stood[0], now, afraid, them.size());
				return afraid < them.size() || now < stood[0] + 4 && them.stream().allMatch(m -> m.mood() == 0) ? "nobody ran" : null;
			});
			if (ran != null) throw new AssertionError(ran);
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				p.level().getEntitiesOfClass(dev.jolly.entity.Motorist.class, p.getBoundingBox().inflate(60)).forEach(net.minecraft.world.entity.Entity::discard);
				p.teleportTo(p.level(), 7.5, 64, 30.5, java.util.Set.of(), 0, 5, true);
			});
			ctx.waitTicks(5);
			ctx.getInput().holdKey(o -> o.keyUse);
			ctx.waitTicks(10);
			ctx.takeScreenshot("jolly_83b_raised");
			ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
			ctx.waitTicks(3);
			ctx.takeScreenshot("jolly_83c_raised_front");
			ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
			ctx.waitTicks(3);
			ctx.takeScreenshot("jolly_83d_own_view");
			ctx.getInput().releaseKey(o -> o.keyUse);
			ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_R);
			for (int i = 0; i < 4; i++) {
				ctx.waitTicks(i == 0 ? 8 : 9);
				if (i == 0) ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
				ctx.waitTicks(1);
				ctx.takeScreenshot("jolly_84_reload" + i);
			}
			ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
			int loaded = sp.getServer().computeOnServer(server -> dev.jolly.feature.Guns.loaded(server.getPlayerList().getPlayers().getFirst().getMainHandItem()));
			if (loaded != 30) throw new AssertionError("reloaded to " + loaded);
			// the sea, twice: it moves; then while walking on a street
			sp.getServer().runCommand("execute in jollymod:calora run tp @a 297 65 40 -75 14");
			ctx.waitTicks(50);
			ctx.takeScreenshot("jolly_85_sea");
			ctx.waitTicks(12);
			ctx.takeScreenshot("jolly_85_sea_later");
			sp.getServer().runCommand("time set 11800");
			sp.getServer().runCommand("execute in jollymod:calora run tp @a 297 68 60 -30 18");
			ctx.waitTicks(6);
			ctx.takeScreenshot("jolly_85_sea_sunset");
			sp.getServer().runCommand("time set 3000");
			sp.getServer().runCommand("execute in jollymod:calora run tp @a 189.5 64 40 0 8");
			ctx.waitTicks(40);
			ctx.getInput().holdKey(o -> o.keyUp);
			for (int i = 0; i < 4; i++) {
				if (i == 1) ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON)); // there the view sways
				ctx.waitTicks(i == 0 ? 10 : 3);
				ctx.takeScreenshot("jolly_86_walk" + i);
			}
			ctx.getInput().releaseKey(o -> o.keyUp);
			ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK));
		}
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

	/** Every gun fired, seen from in front and from your own eyes: it kicks, and the view comes back down. */
	private static void fire(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			var server = sp.getServer();
			ctx.runOnClient(mc -> mc.getWindow().setWindowed(1280, 720));
			for (String c : List.of("gamemode survival @a", "effect give @a minecraft:resistance infinite 4 true", "give @a jollymod:bullets 64", "gamerule advance_time false", "time set 3000", "weather clear", "tp @p 0.5 200 0.5")) server.runCommand(c);
			ctx.waitTicks(20);
			server.runCommand("fill -16 199 -16 16 199 16 smooth_stone");
			server.runCommand("tp @p 0.5 200 0.5 -140 0");
			for (CameraType view : new CameraType[] {CameraType.THIRD_PERSON_FRONT, CameraType.FIRST_PERSON}) for (var gun : dev.jolly.feature.Guns.Gun.values()) {
				ctx.runOnClient(mc -> mc.options.setCameraType(view));
				server.runOnServer(s -> {
					ItemStack stack = new ItemStack(gun.item);
					stack.set(dev.jolly.feature.Guns.LOADED, gun.magazine);
					s.getPlayerList().getPlayers().getFirst().getInventory().setItem(0, stack);
				});
				ctx.waitTicks(view.isFirstPerson() ? 12 : 45);
				float before = ctx.computeOnClient(mc -> mc.player.getXRot());
				ctx.getInput().holdKey(o -> o.keyAttack);
				if (!gun.automatic) ctx.waitTick();
				if (!gun.automatic) ctx.getInput().releaseKey(o -> o.keyAttack);
				double kick = 0;
				int seen = 0, last = 0;
				float hand = 1;
				for (int t = 0; t < 26 && seen < 6; t++) {
					ctx.waitTick();
					int age = ctx.computeOnClient(mc -> dev.jolly.client.CityClient.shots(mc.player));
					hand = Math.min(hand, ctx.computeOnClient(mc -> dev.jolly.client.CityClient.handHeight));
					kick = Math.max(kick, before - ctx.computeOnClient(mc -> mc.player.getXRot()));
					if (age > last && (seen < 3 || t % 3 == 0)) ctx.takeScreenshot("fire_" + (view.isFirstPerson() ? "b_" : "a_") + gun.id() + "_" + seen++);
				}
				ctx.getInput().releaseKey(o -> o.keyAttack);
				ctx.waitTicks(20);
				float after = ctx.computeOnClient(mc -> mc.player.getXRot());
				System.out.printf(java.util.Locale.ROOT, "FIRE %s %s view up %.1f, still %.1f, hand height %.2f%n", view, gun, kick, before - after, hand);
				if (view.isFirstPerson() && hand < 0.99) throw new AssertionError(gun + " drops out of the view with every shot: " + hand);
				if (seen == 0 || kick < 0.3) throw new AssertionError(gun + " did not fire, or does not kick: " + kick);
			}
		}
	}

	/** A driver is dragged out of the car, both ways, from the other side of it and with different cars. */
	private static void steal(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			var server = sp.getServer();
			ctx.runOnClient(mc -> mc.getWindow().setWindowed(1280, 720));
			for (String c : List.of("gamemode survival @a", "gamerule advance_time false", "time set 3000", "weather clear", "tp @p 0.5 200 0.5")) server.runCommand(c);
			ctx.waitTicks(20);
			server.runCommand("fill -16 199 -16 16 199 16 smooth_stone");
			dev.jolly.entity.Car.Kind[] kinds = {dev.jolly.entity.Car.Kind.CIVIC_TYPE_R, dev.jolly.entity.Car.Kind.CIVIC_TYPE_R, dev.jolly.entity.Car.Kind.JESKO, dev.jolly.entity.Car.Kind.CYBERTRUCK};
			for (int n = 0; n < kinds.length; n++) {
				int run = n;
				boolean smash = n % 2 == 1;
				int[] ids = server.computeOnServer(s -> {
					ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
					p.stopRiding();
					p.level().getEntitiesOfClass(dev.jolly.entity.Motorist.class, p.getBoundingBox().inflate(40)).forEach(net.minecraft.world.entity.Entity::discard);
					p.level().getEntitiesOfClass(dev.jolly.entity.Car.class, p.getBoundingBox().inflate(40)).forEach(net.minecraft.world.entity.Entity::discard);
					p.getInventory().clearContent();
					if (smash) p.getInventory().setItem(p.getInventory().getSelectedSlot(), new ItemStack(dev.jolly.feature.Guns.Gun.PISTOL.item));
					var car = dev.jolly.JollyRegistry.CAR.create(p.level(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
					car.setKind(kinds[run]);
					car.snapTo(0.5, 200, 0.5, run * 40, 0);
					p.level().addFreshEntity(car);
					var m = dev.jolly.JollyRegistry.MOTORIST.create(p.level(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
					m.setLook(run + 6);
					m.snapTo(0.5, 200, 0.5, 0, 0);
					p.level().addFreshEntity(m);
					m.startRiding(car, true, false);
					Vec3 at = dev.jolly.feature.Theft.world(car.position(), car.getYRot(), run == 0 ? new Vec3(2, 0, 0) : new Vec3(-2.4, 0, 1.5));
					p.teleportTo(p.level(), at.x, at.y, at.z, java.util.Set.of(), car.getYRot() + (run == 0 ? -90 : 90), 10, true);
					return new int[] {car.getId(), m.getId()};
				});
				ctx.waitTicks(12);
				server.runOnServer(s -> {
					ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
					p.getRandom().setSeed(seedFor(p, false));
					((dev.jolly.entity.Car) p.level().getEntity(ids[0])).interact(p, net.minecraft.world.InteractionHand.MAIN_HAND, Vec3.ZERO);
				});
				int took = 0;
				boolean before = false;
				for (int t = 0; t < 200; t++) {
					ctx.waitTick();
					boolean in = ctx.computeOnClient(mc -> dev.jolly.client.Scenes.locked());
					if (in && (run < 2 ? t % 5 == 0 : t % 12 == 0)) ctx.takeScreenshot("steal_" + run + "_" + (char) ('a' + took++));
					if (before && !in) break;
					before |= in;
				}
				ctx.waitTicks(3);
				ctx.takeScreenshot("steal_" + run + "_z");
				String problem = server.computeOnServer(s -> {
					ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
					var car = (dev.jolly.entity.Car) p.level().getEntity(ids[0]);
					var m = p.level().getEntity(ids[1]);
					System.out.printf(java.util.Locale.ROOT, "STEAL %s smash %b: driver %.2f from the car, window broken %b%n", car.kind(), smash, m.distanceTo(car), (car.lost() & dev.jolly.entity.Car.BROKEN_WINDOW) != 0);
					return p.getVehicle() != car ? "the thief is not in the car" : m.getVehicle() != null || m.distanceTo(car) > 4 ? "the driver is not beside the car" : smash != ((car.lost() & dev.jolly.entity.Car.BROKEN_WINDOW) != 0) ? "wrong window" : null;
				});
				if (problem != null) throw new AssertionError(kinds[run] + ": " + problem);
				if (ctx.computeOnClient(mc -> dev.jolly.client.Scenes.locked())) throw new AssertionError("still locked");
			}
		}
	}

	static long seedFor(ServerPlayer p, boolean first) {
		for (long seed = 0; ; seed++) {
			p.getRandom().setSeed(seed);
			if (p.getRandom().nextBoolean() == first) return seed;
		}
	}

	/** Jensen fetches the player from Calora, and lets them out in the Overworld. */
	/** What the mechanic is doing for the player, waited for; a picture every so many ticks. */
	private static void towed(ClientGameTestContext ctx, net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext server, String part, int ticks, int every) {
		for (int i = 0; i <= ticks; i += 5) {
			String now = server.computeOnServer(s -> "" + dev.jolly.feature.Tow.part(s.getPlayerList().getPlayers().getFirst()));
			if (i >= 20 && now.equals("ARRIVING") && !part.equals("ARRIVING")) { // the dark is going by then
				double off = ctx.computeOnClient(mc -> mc.player.getVehicle() instanceof dev.jolly.entity.Car c ? c.mechanic() == null ? 99.0 : c.mechanic().distanceTo(c) : 0.0);
				if (off > 2) throw new AssertionError("Jabba is not in his seat on the screen: " + off + ctx.computeOnClient(mc -> {
					var w = ((dev.jolly.entity.Car) mc.player.getVehicle()).mechanic();
					return " he: " + w.position() + " tick " + w.tickCount + " id " + w.getId() + " rides " + (w.getVehicle() == mc.player.getVehicle()) + " known " + (mc.level.getEntity(w.getId()) == w) + " removed " + w.isRemoved() + ", car " + mc.player.getVehicle().position() + " tick " + mc.player.getVehicle().tickCount;
				}) + server.computeOnServer(s -> {
					var c = (dev.jolly.entity.Car) s.getPlayerList().getPlayers().getFirst().getVehicle();
					return "; server he " + c.mechanic().position() + " id " + c.mechanic().getId() + " tick " + c.mechanic().tickCount + ", car " + c.position() + ", passengers " + c.getPassengers();
				}));
			}
			if (now.equals(part)) {
				System.out.println("TOW " + part + " after " + i + " ticks, music " + ctx.computeOnClient(mc -> dev.jolly.client.MechanicMusic.on()));
				ctx.takeScreenshot("tow_" + part.toLowerCase(java.util.Locale.ROOT) + "_" + System.nanoTime() / 1000000);
				return;
			}
			ctx.runOnClient(mc -> { // look at his car, or at yours in the garage; from behind on the way
				mc.options.setCameraType(mc.player.isPassenger() ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
				if (mc.player.isPassenger()) {
					mc.player.setXRot(18);
					if (now.equals("ARRIVING")) { // out of your own eyes, at him
						mc.options.setCameraType(CameraType.FIRST_PERSON);
						mc.player.setYRot(mc.player.getVehicle().getYRot() - 75);
					} else mc.player.setYRot(mc.player.getVehicle().getYRot() + 115);
					return;
				}
				for (var e : mc.level.entitiesForRendering()) if (e instanceof dev.jolly.entity.Car c && (c.kind() == dev.jolly.entity.Car.Kind.CYBERTRUCK) != (now.equals("IN") || now.equals("FIXING") || now.equals("OUT"))) mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, c.position().add(0, 0.8, 0));
			});
			ctx.waitTicks(1);
			if (i % every == 0) ctx.takeScreenshot("tow_" + now.toLowerCase(java.util.Locale.ROOT) + "_" + System.nanoTime() / 1000000);
			ctx.waitTicks(5);
		}
		throw new AssertionError("the mechanic never got to " + part);
	}

	private static void hopIn(net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext server) {
		server.runOnServer(s -> {
			ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
			var tow = p.level().getEntities(dev.jolly.JollyRegistry.CAR, c -> c.traffic && c.hauled).getFirst();
			p.teleportTo(p.level(), tow.getX() + 2, tow.getY(), tow.getZ() + 2, java.util.Set.of(), 0, 10, true);
			tow.interact(p, net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.phys.Vec3.ZERO);
			if (p.getVehicle() != tow) throw new AssertionError("could not get into his car");
		});
	}

	/** The mechanic comes when called, tows the player to his garage, fixes the car and drives them back; and what is left when the world is closed on the way. */
	private static void tow(ClientGameTestContext ctx) {
		net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave save;
		java.util.UUID id = java.util.UUID.randomUUID();
		dev.jolly.JollyMod.config.naturalCars = false; // no parked cars and gas stations of the world's own
		try (TestSingleplayerContext sp = ctx.worldBuilder().adjustSettings(w -> w.setGenerateStructures(false)).create()) {
			save = sp.getWorldSave();
			var server = sp.getServer();
			ctx.runOnClient(mc -> {
				mc.getWindow().setWindowed(1280, 720);
				mc.options.renderDistance().set(10);
			});
			for (String c : List.of("gamemode survival @a", "gamerule advance_time false", "gamerule spawn_mobs false", "time set 3000", "weather clear", "tp @a 0.5 -60 0.5 0 10")) server.runCommand(c);
			server.runOnServer(s -> {
				var level = s.overworld();
				dev.jolly.feature.Roadside.build(level, new net.minecraft.core.BlockPos(120, -60, 40), dev.jolly.feature.Roadside.Kind.GARAGE);
				var car = dev.jolly.JollyRegistry.CAR.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				car.setKind(dev.jolly.entity.Car.Kind.CIVIC_TYPE_R);
				car.restore(0.7F, 0.6F, 0b1001, id, s.getPlayerList().getPlayers().getFirst().getUUID());
				car.snapTo(3.5, -60, 5.5, 70, 0);
				level.addFreshEntity(car);
			});
			ctx.waitTicks(40);
			ctx.setScreen(PhoneScreen::open);
			ctx.waitTicks(5);
			ctx.runOnClient(mc -> {
				PhoneScreen phone = (PhoneScreen) mc.gui.screen();
				phone.launch(phone.find(dev.jolly.client.phone.apps.RoadsideApp.class));
			});
			ctx.waitTicks(15);
			ctx.takeScreenshot("tow_00_app");
			boolean pressed = ctx.computeOnClient(mc -> {
				var app = ((PhoneScreen) mc.gui.screen()).find(dev.jolly.client.phone.apps.RoadsideApp.class);
				for (int y = 0; y < 400; y += 5) if (app.click(80, y, 0)) return true;
				return false;
			});
			if (!pressed) throw new AssertionError("no button in the app");
			towed(ctx, server, "COMING", 100, 100);
			int heard = ctx.waitFor(mc -> dev.jolly.client.MechanicMusic.on(), 200);
			System.out.println("TOW heard after " + heard + " ticks, " + ctx.computeOnClient(mc -> {
				String cars = "";
				for (var e : mc.level.entitiesForRendering()) if (e instanceof dev.jolly.entity.Car c) cars += c.kind() + " at " + (int) c.distanceTo(mc.player) + " with " + c.getPassengers().size() + "; ";
				return cars;
			}));
			towed(ctx, server, "WAITING", 300, 20);
			hopIn(server);
			towed(ctx, server, "DARK", 200, 20);
			towed(ctx, server, "ARRIVING", 400, 20);
			ctx.waitTicks(5);
			if (!ctx.computeOnClient(mc -> dev.jolly.client.MechanicMusic.on())) throw new AssertionError("the music stops on the way");
			towed(ctx, server, "IN", 200, 20);
			towed(ctx, server, "FIXING", 100, 20);
			towed(ctx, server, "OUT", 900, 150);
			towed(ctx, server, "WAITING", 400, 20);
			hopIn(server);
			towed(ctx, server, "DARK", 200, 20);
			towed(ctx, server, "ARRIVING", 400, 20);
			towed(ctx, server, "BYE", 200, 20);
			ctx.waitTicks(20);
			ctx.takeScreenshot("tow_end");
			towed(ctx, server, "null", 200, 50);
			String end = server.computeOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				var cars = s.overworld().getEntities(dev.jolly.JollyRegistry.CAR, c -> !c.isRemoved());
				var car = cars.getFirst();
				String all = String.format(java.util.Locale.ROOT, "cars %d, damage %.2f %d, locked %s, %.1f from the crash, player %.1f, workers here %d", cars.size(), car.wear(), car.lost(), car.locked() || car.hauled,
					car.position().distanceTo(new net.minecraft.world.phys.Vec3(3.5, -60, 5.5)), p.position().distanceTo(new net.minecraft.world.phys.Vec3(3.5, -60, 5.5)),
					s.overworld().getEntities(dev.jolly.JollyRegistry.JABBA_WORKER, w -> w.distanceTo(p) < 100 && w.role() == dev.jolly.entity.JabbaWorker.Role.MECHANIC).size());
				boolean ok = cars.size() == 1 && car.wear() == 0 && car.lost() == 0 && !car.locked() && !car.hauled && car.distanceTo(p) < 16 && p.position().length() < 80 && !p.isPassenger() && all.endsWith("here 0");
				return (ok ? "" : "BAD ") + all;
			});
			System.out.println("TOW end: " + end);
			if (end.startsWith("BAD") || !end.contains("from the crash")) throw new AssertionError(end);
			ctx.waitTicks(30);
			if (ctx.computeOnClient(mc -> dev.jolly.client.MechanicMusic.on() || dev.jolly.client.CityArrival.on())) throw new AssertionError("the music or the dark stays");
			// once more, and the world is closed on the way
			server.runOnServer(s -> {
				s.overworld().getEntities(dev.jolly.JollyRegistry.CAR, c -> true).getFirst().setWear(0.4F);
				dev.jolly.feature.Tow.call(s.getPlayerList().getPlayers().getFirst());
			});
			towed(ctx, server, "WAITING", 400, 400);
			hopIn(server);
			ctx.waitTicks(25);
		}
		try (TestSingleplayerContext sp = save.open()) {
			ctx.waitTicks(20);
			for (int i = 0; i < 20 && sp.getServer().computeOnServer(s -> s.overworld().getEntities(dev.jolly.JollyRegistry.CAR, c -> true).isEmpty()); i++) {
				ctx.waitTicks(10); // a saved car is loaded a little after its land
				System.out.println("TOW no car yet " + i);
			}
			String left = sp.getServer().computeOnServer(s -> {
				var cars = s.overworld().getEntities(dev.jolly.JollyRegistry.CAR, c -> true);
				return cars.size() + " cars, locked " + cars.stream().anyMatch(dev.jolly.entity.Car::locked) + ", his " + cars.stream().anyMatch(c -> !id.equals(c.carId())) + ", riding " + s.getPlayerList().getPlayers().getFirst().isPassenger();
			});
			System.out.println("TOW after closing the world: " + left);
			if (!left.equals("1 cars, locked false, his false, riding false")) throw new AssertionError(left);
		}
	}

	/** Every block of the land around a place, to see that it is put back. */
	private static java.util.Map<net.minecraft.core.BlockPos, net.minecraft.world.level.block.state.BlockState> land(net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext server, net.minecraft.world.phys.Vec3 at) {
		return server.computeOnServer(s -> {
			java.util.Map<net.minecraft.core.BlockPos, net.minecraft.world.level.block.state.BlockState> out = new java.util.HashMap<>();
			var level = s.overworld();
			for (int x = -125; x <= 125; x++) for (int z = -125; z <= 125; z++) {
				int bx = (int) at.x + x, bz = (int) at.z + z;
				if (!dev.jolly.entity.JabbaTrips.ready(level, bx, bz)) continue;
				for (int y = 50; y <= 110; y++) {
					var pos = new net.minecraft.core.BlockPos(bx, y, bz);
					var state = level.getBlockState(pos);
					if (!state.isAir()) out.put(pos, state);
				}
			}
			return out;
		});
	}

	/** Broken down on a road in the hills with no garage in the world: one is put up and goes again, he drives smoothly, and the car can be driven afterwards. */
	private static void towRoad(ClientGameTestContext ctx) {
		dev.jolly.JollyMod.config.naturalCars = false;
		dev.jolly.JollyMod.config.trafficPerPlayer = 0;
		try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(w -> w.setSeed("jolly")).create()) {
			var server = sp.getServer();
			ctx.runOnClient(mc -> {
				mc.getWindow().setWindowed(1280, 720);
				mc.options.renderDistance().set(10);
			});
			for (String c : List.of("gamemode survival @a", "gamerule advance_time false", "gamerule spawn_mobs false", "gamerule random_tick_speed 0", "time set 3000", "weather clear")) server.runCommand(c);
			var at = server.computeOnServer(s -> {
				var roads = dev.jolly.world.Roads.of(s.overworld());
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				double z = roads.line(false, 0) + 150, x = roads.centre(true, 0, z) - 2.3;
				var spot = new net.minecraft.world.phys.Vec3(x, roads.height(true, 0, z) + 1.2, z);
				p.teleportTo(s.overworld(), spot.x + 3, spot.y + 1, spot.z, java.util.Set.of(), 90, 10, true);
				return spot;
			});
			ctx.waitTicks(200);
			server.runOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				var car = dev.jolly.JollyRegistry.CAR.create(s.overworld(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				car.setKind(dev.jolly.entity.Car.Kind.TRANS_AM);
				car.restore(0.7F, 0.6F, 0b1001, java.util.UUID.randomUUID(), p.getUUID());
				car.snapTo(at.x, at.y + 0.5, at.z, 20, 0);
				s.overworld().addFreshEntity(car);
				car.refreshRecord();
			});
			ctx.waitTicks(20);
			var before = land(server, at);
			server.runOnServer(s -> dev.jolly.feature.Tow.call(s.getPlayerList().getPlayers().getFirst()));
			towed(ctx, server, "COMING", 100, 100);
			ctx.waitFor(mc -> dev.jolly.client.MechanicMusic.on(), 100);
			ctx.waitTicks(20);
			// how even his car's steps are, and how far he slips in his seat between two ticks
			double[] last = null;
			double uneven = 0, slips = 0, step = 0;
			net.minecraft.world.phys.Vec3 seat = null;
			for (int i = 0; i < 50; i++) {
				ctx.waitTick();
				double[] now = ctx.computeOnClient(mc -> {
					for (var e : mc.level.entitiesForRendering()) if (e instanceof dev.jolly.entity.Car c && c.mechanic() != null) {
						var a = c.getPosition(0.5F);
						var b = c.mechanic().getPosition(0.5F).subtract(a);
						return new double[] {a.x, a.y, a.z, b.x, b.y, b.z};
					}
					return null;
				});
				if (now == null) throw new AssertionError("his car is gone");
				var off = new net.minecraft.world.phys.Vec3(now[3], now[4], now[5]);
				if (last != null) {
					double d = Math.hypot(now[0] - last[0], now[2] - last[2]);
					if (i > 1) uneven = Math.max(uneven, Math.abs(d - step));
					step = d;
					slips = Math.max(slips, off.distanceTo(seat));
				}
				seat = off;
				last = now;
			}
			System.out.printf(java.util.Locale.ROOT, "TOW drive: a step of %.2f, at most %.3f from one to the next, he slips %.3f in his seat%n", step, uneven, slips);
			towed(ctx, server, "WAITING", 400, 20);
			hopIn(server);
			towed(ctx, server, "DARK", 200, 20);
			towed(ctx, server, "ARRIVING", 400, 40);
			towed(ctx, server, "IN", 200, 20);
			if (server.computeOnServer(dev.jolly.feature.PopUp::count) != 1) throw new AssertionError("he put up no garage");
			towed(ctx, server, "FIXING", 200, 40);
			towed(ctx, server, "WAITING", 1200, 100);
			hopIn(server);
			towed(ctx, server, "DARK", 200, 20);
			towed(ctx, server, "ARRIVING", 400, 40);
			towed(ctx, server, "BYE", 200, 20);
			ctx.waitTicks(10);
			ctx.takeScreenshot("tow_end");
			towed(ctx, server, "null", 300, 40);
			ctx.waitTicks(45);
			var after = land(server, at);
			var changed = new java.util.HashSet<net.minecraft.core.BlockPos>();
			before.forEach((pos, state) -> { if (after.get(pos) != state) changed.add(pos); });
			after.forEach((pos, state) -> { if (before.get(pos) != state) changed.add(pos); });
			String end = server.computeOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				var cars = s.overworld().getEntities(dev.jolly.JollyRegistry.CAR, c -> true);
				var car = cars.getFirst();
				boolean ok = cars.size() == 1 && car.wear() == 0 && !car.locked() && s.overworld().noBlockCollision(null, car.getBoundingBox().deflate(0.01)) && s.overworld().getEntities(dev.jolly.JollyRegistry.JABBA_WORKER, w -> true).isEmpty() && dev.jolly.feature.PopUp.count(s) == 0;
				p.teleportTo(s.overworld(), car.getX(), car.getY() + 2, car.getZ(), java.util.Set.of(), car.getYRot(), 10, true);
				p.startRiding(car, true, true);
				return (ok ? "good" : "BAD") + ", " + cars.size() + " cars, garages " + dev.jolly.feature.PopUp.count(s) + String.format(java.util.Locale.ROOT, ", %.1f from the crash", car.position().distanceTo(at));
			});
			System.out.println("TOW road: " + end + ", blocks changed " + changed.size() + " " + changed.stream().limit(6).map(b -> b.toShortString() + " " + before.get(b) + " -> " + after.get(b)).toList());
			ctx.waitTicks(10);
			var from = ctx.computeOnClient(mc -> mc.player.position());
			ctx.getInput().holdKey(o -> o.keyUp);
			ctx.waitTicks(40);
			ctx.takeScreenshot("tow_zz_driving");
			ctx.getInput().releaseKey(o -> o.keyUp);
			double drove = ctx.computeOnClient(mc -> mc.player.position().distanceTo(from));
			System.out.println("TOW road: drove off " + drove);
			if (!end.startsWith("good") || changed.size() > 0 || drove < 8 || uneven > 0.15 || slips > 0.1) throw new AssertionError("see above");
		}
	}

	/** Called to a street in Calora, with no garage in the world: he puts one up in the overworld. */
	private static void towCity(ClientGameTestContext ctx) {
		dev.jolly.JollyMod.config.naturalCars = false;
		try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(w -> w.setSeed("jolly")).create()) {
			var server = sp.getServer();
			ctx.runOnClient(mc -> {
				mc.getWindow().setWindowed(1280, 720);
				mc.options.renderDistance().set(8);
			});
			for (String c : List.of("gamemode survival @a", "gamerule advance_time false", "gamerule spawn_mobs false", "time set 3000", "weather clear")) server.runCommand(c);
			server.runCommand("execute in jollymod:calora run tp @a 7.5 64 40.5 180 0");
			ctx.waitTicks(20);
			ctx.waitFor(mc -> dev.jolly.feature.City.in(mc.level) && !dev.jolly.client.CityArrival.on(), 600);
			ctx.waitTicks(40);
			server.runOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				var car = dev.jolly.JollyRegistry.CAR.create(p.level(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				car.setKind(dev.jolly.entity.Car.Kind.MUSTANG);
				car.restore(0.7F, 0.6F, 0b1001, java.util.UUID.randomUUID(), p.getUUID());
				car.snapTo(p.getX() + 3, p.getY(), p.getZ(), 0, 0);
				p.level().addFreshEntity(car);
				car.refreshRecord();
				dev.jolly.feature.Tow.call(p);
			});
			towed(ctx, server, "WAITING", 400, 20);
			hopIn(server);
			towed(ctx, server, "DARK", 200, 20);
			towed(ctx, server, "ARRIVING", 900, 40);
			towed(ctx, server, "IN", 200, 10);
			System.out.println("TOW city: pop-up garages " + server.computeOnServer(dev.jolly.feature.PopUp::count) + ", in the city " + ctx.computeOnClient(mc -> dev.jolly.feature.City.in(mc.level)));
			towed(ctx, server, "WAITING", 1200, 60);
			hopIn(server);
			towed(ctx, server, "DARK", 200, 20);
			towed(ctx, server, "BYE", 900, 20);
			String end = server.computeOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				return dev.jolly.feature.City.in(p.level()) + " " + (p.position().distanceTo(new net.minecraft.world.phys.Vec3(7.5, 64, 40.5)) < 20) + " " + p.isInWall();
			});
			System.out.println("TOW city: " + end);
			if (!end.equals("true true false")) throw new AssertionError(end);
			ctx.waitTicks(200);
			int left = server.computeOnServer(dev.jolly.feature.PopUp::count);
			System.out.println("TOW city: pop-up garages left " + left);
			if (left != 0) throw new AssertionError("his garage is still there");
		}
	}

	private static void ride(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			var server = sp.getServer();
			ctx.runOnClient(mc -> {
				mc.getWindow().setWindowed(1280, 720);
				mc.options.renderDistance().set(8);
			});
			for (String c : List.of("gamemode survival @a", "gamerule advance_time false", "time set 3000", "weather clear")) server.runCommand(c);
			if (ctx.computeOnClient(mc -> new dev.jolly.client.phone.PhoneScreen().all().stream().anyMatch(a -> a.name.equals("Ride Home")))) throw new AssertionError("the app shows at home");
			server.runCommand("execute in jollymod:calora run tp @a 7.5 64 40.5 180 0");
			ctx.waitTicks(20);
			ctx.waitFor(mc -> dev.jolly.feature.City.in(mc.level) && !dev.jolly.client.CityArrival.on(), 600);
			ctx.waitTicks(20);
			ctx.runOnClient(mc -> mc.gui.setScreen(new dev.jolly.client.phone.PhoneScreen()));
			ctx.waitTicks(10);
			ctx.takeScreenshot("ride_00_phone");
			ctx.runOnClient(mc -> {
				var phone = (dev.jolly.client.phone.PhoneScreen) mc.gui.screen();
				phone.launch(phone.find(dev.jolly.client.phone.apps.RideApp.class));
			});
			ctx.waitTicks(4);
			ctx.takeScreenshot("ride_01_app");
			CameraType view = ctx.computeOnClient(mc -> mc.options.getCameraType());
			ctx.runOnClient(mc -> {
				((dev.jolly.client.phone.PhoneScreen) mc.gui.screen()).find(dev.jolly.client.phone.apps.RideApp.class).click(80, 190, 0);
			});
			ctx.waitFor(mc -> dev.jolly.client.Scenes.locked(), 40);
			for (int i = 0; i < 40 && ctx.computeOnClient(mc -> dev.jolly.feature.City.in(mc.level)); i++) {
				ctx.takeScreenshot(String.format("ride_1%02d", i));
				ctx.waitTicks(5);
			}
			ctx.waitFor(mc -> !dev.jolly.feature.City.in(mc.level), 200);
			ctx.takeScreenshot("ride_20_between");
			ctx.waitFor(mc -> dev.jolly.client.Scenes.locked(), 900);
			for (int i = 0; i < 32; i++) {
				ctx.takeScreenshot(String.format("ride_3%02d", i));
				ctx.waitTicks(5);
			}
			String problem = server.computeOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				return p.level() != s.overworld() ? "not home" : dev.jolly.feature.Rides.on(p) ? "the ride never ends" : p.isInWall() ? "in a wall" : null;
			});
			if (problem == null && ctx.computeOnClient(mc -> dev.jolly.client.Scenes.locked() || dev.jolly.client.CityArrival.on())) problem = "still locked, or the picture stays";
			if (problem != null) throw new AssertionError(problem);
			double z = ctx.computeOnClient(mc -> mc.player.position().length());
			ctx.getInput().holdKey(o -> o.keyUp);
			ctx.waitTicks(15);
			ctx.getInput().releaseKey(o -> o.keyUp);
			System.out.println("RIDE home, view before " + view + ", walked " + Math.abs(ctx.computeOnClient(mc -> mc.player.position().length()) - z));
		}
	}

	/** Every gun held, reloaded and aimed, by players and by the people of Calora; and the wheel. */
	private static void guns(ClientGameTestContext ctx) {
		var guns = dev.jolly.feature.Guns.Gun.values();
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			var server = sp.getServer();
			ctx.runOnClient(mc -> mc.getWindow().setWindowed(1600, 900));
			for (String c : List.of("gamemode creative @a", "gamerule advance_time false", "time set 3000", "weather clear", "tp @p 0.5 200 0.5")) server.runCommand(c);
			ctx.waitTicks(20);
			server.runCommand("fill -16 199 -16 16 199 16 smooth_stone");
			int[] ids = server.computeOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				int[] out = new int[guns.length];
				for (int i = 0; i < guns.length; i++) {
					var m = dev.jolly.JollyRegistry.MOTORIST.create(p.level(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
					m.setLook(new int[] {3, 5, 6, 8, 11}[i]);
					m.setNoAi(true);
					m.snapTo(5 - i * 2.2, 200, 5.2, 90, 0);
					m.yBodyRot = m.yHeadRot = 90;
					m.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(guns[i].item));
					p.level().addFreshEntity(m);
					out[i] = m.getId();
				}
				return out;
			});
			server.runCommand("tp @p 0.6 200 0.2 0 6");
			ctx.waitTicks(40);
			sp.getConnection().waitForChunksRender();
			ctx.takeScreenshot("guns_01_aim");
			server.runOnServer(s -> {
				for (int id : ids) net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(s.getPlayerList().getPlayers().getFirst(), new dev.jolly.net.Net.ReloadS2C(id, 100));
			});
			ctx.waitTicks(10);
			int at = 10;
			for (int t : new int[] {15, 26, 52, 63, 82, 93}) {
				ctx.waitTicks(t - at - 1);
				ctx.takeScreenshot("guns_02_reload_" + t);
				at = t;
			}
			server.runOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				for (int i = 0; i < guns.length; i++) p.getInventory().setItem(i < 3 ? i : 20 + i, new ItemStack(guns[i].item)); // two of them in the backpack
			});
			ctx.waitTicks(20);
			// no wheel in the overworld
			ctx.getInput().holdKey(com.mojang.blaze3d.platform.InputConstants.KEY_LALT);
			ctx.waitTicks(3);
			if (ctx.computeOnClient(mc -> dev.jolly.client.WeaponWheel.open())) throw new AssertionError("the wheel opens outside of Calora");
			ctx.getInput().releaseKey(com.mojang.blaze3d.platform.InputConstants.KEY_LALT);
			server.runCommand("execute in jollymod:calora run tp @p 0.6 200 0.2 0 6");
			ctx.waitTicks(40);
			server.runCommand("execute in jollymod:calora run fill -16 199 -16 16 199 16 smooth_stone");
			server.runCommand("execute in jollymod:calora run tp @p 0.6 200 0.2 0 6");
			ctx.waitTicks(20);
			// in Calora it takes every gun out, wherever it is
			for (int i : new int[] {4, 3, 1, 2, 0}) {
				double angle = new double[] {0, 1, 2, 4, 5}[i] * Math.PI / 3;
				ctx.getInput().holdKey(com.mojang.blaze3d.platform.InputConstants.KEY_LALT);
				ctx.waitTicks(3);
				ctx.runOnClient(mc -> dev.jolly.client.WeaponWheel.move(Math.sin(angle) * 60, -Math.cos(angle) * 60));
				ctx.waitTick();
				if (i == 4 || i == 2) ctx.takeScreenshot("guns_03_wheel_" + guns[i].id());
				ctx.getInput().releaseKey(com.mojang.blaze3d.platform.InputConstants.KEY_LALT);
				ctx.waitTicks(12);
				var held = server.computeOnServer(s -> dev.jolly.feature.Guns.held(s.getPlayerList().getPlayers().getFirst()));
				if (held != guns[i]) throw new AssertionError("the wheel gave " + held + " instead of " + guns[i]);
				ctx.takeScreenshot("guns_04_" + guns[i].id() + "_hip");
				ctx.getInput().holdKey(o -> o.keyUse);
				ctx.waitTicks(8);
				ctx.takeScreenshot("guns_05_" + guns[i].id() + "_sights");
				ctx.getInput().releaseKey(o -> o.keyUse);
				server.runOnServer(s -> s.getPlayerList().getPlayers().getFirst().getMainHandItem().set(dev.jolly.feature.Guns.LOADED, 0));
				ctx.waitTicks(4);
				ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_R);
				ctx.waitTicks(guns[i].reload * 3 / 10);
				ctx.takeScreenshot("guns_06_" + guns[i].id() + "_reload");
				ctx.waitTicks(guns[i].reload * 8 / 10);
				int loaded = server.computeOnServer(s -> dev.jolly.feature.Guns.loaded(s.getPlayerList().getPlayers().getFirst().getMainHandItem()));
				if (loaded != guns[i].magazine) throw new AssertionError(guns[i] + " has " + loaded + " rounds after a reload");
			}
			ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
			server.runCommand("tp @p 0.6 200 0.2 150 0");
			for (int slot : new int[] {0, 2}) {
				ctx.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(slot));
				ctx.waitTicks(20);
				ctx.takeScreenshot("guns_07_low_" + slot);
				ctx.getInput().holdKey(o -> o.keyUse);
				ctx.waitTicks(8);
				ctx.takeScreenshot("guns_08_front_" + slot);
				ctx.getInput().releaseKey(o -> o.keyUse);
				ctx.waitTicks(15);
			}
		}
	}

	private static void calora(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			sp.getServer().runCommand("gamemode creative @a");
			sp.getServer().runCommand("time set 2000");
			ctx.runOnClient(mc -> {
				mc.getWindow().setWindowed(1600, 900);
				mc.options.renderDistance().set(14);
			});
			sp.getServer().runCommand("execute in jollymod:calora run tp @a 13 65 13");
			ctx.waitTicks(60);
			ctx.takeScreenshot("jolly_90_arrive");
			String zones = sp.getServer().computeOnServer(server -> {
				var land = dev.jolly.world.Calora.of(server.getLevel(dev.jolly.feature.City.CALORA));
				var out = new StringBuilder();
				for (var z : dev.jolly.world.Calora.Zone.values()) {
					var at = land.nearest(z, net.minecraft.core.BlockPos.ZERO);
					if (at != null) out.append(z).append(' ').append(at.getX()).append(' ').append(at.getZ()).append(';');
				}
				return out.toString();
			});
			System.out.println("ZONES " + zones);
			if (System.getenv("JOLLY_TEST_ZONES") != null) sp.getServer().runOnServer(server -> {
				var level = server.getLevel(dev.jolly.feature.City.CALORA);
				long t = System.nanoTime();
				for (int x = 0; x < 64; x++) for (int z = 0; z < 64; z++) level.getChunkSource().getGenerator().getBaseHeight(x + 100, z, net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG, level, level.getChunkSource().randomState());
				long columns = System.nanoTime() - t;
				t = System.nanoTime();
				for (int x = 0; x < 6; x++) for (int z = 0; z < 6; z++) level.getChunk(-30 + x, z);
				System.out.println("LAND " + columns / 16e6 + " ms a chunk of columns, " + (System.nanoTime() - t) / 36e6 + " ms a whole chunk");
			});
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				p.getAbilities().flying = true;
				p.onUpdateAbilities();
			});
			String only = System.getenv("JOLLY_TEST_ZONES");
			if (only != null) for (String z : zones.split(";")) {
				String[] at = z.split(" ");
				if (!only.contains(at[0])) continue;
				sp.getServer().runCommand("execute in jollymod:calora run tp @a " + at[1] + " 84 " + (Integer.parseInt(at[2]) - 40) + " 25 22");
				ctx.waitTicks(60);
				ctx.takeScreenshot("jolly_91_" + at[0]);
				for (boolean shaders : new boolean[] {true, false}) {
					dev.jolly.JollyMod.config.caloraShaders = shaders;
					ctx.waitTicks(10);
					var times = new java.util.ArrayList<Long>();
					for (int i = 0; i < 20; i++) {
						ctx.waitTicks(1);
						times.add(ctx.computeOnClient(mc -> mc.getFrameTimeNs()));
					}
					java.util.Collections.sort(times);
					System.out.println("CALORA " + at[0] + (shaders ? " with" : " without") + " shaders " + Math.round(1e9 / times.get(10)) + " fps, cars " + sp.getServer().computeOnServer(server ->
						server.getLevel(dev.jolly.feature.City.CALORA).getEntitiesOfClass(dev.jolly.entity.Car.class, server.getPlayerList().getPlayers().getFirst().getBoundingBox().inflate(150)).size()));
				}
				dev.jolly.JollyMod.config.caloraShaders = true;
			}
			if (only != null) {
				sp.getServer().runCommand("time set 18000");
				ctx.waitTicks(30);
				ctx.takeScreenshot("jolly_92_night");
				// behind the wheel on the beach front, and officers with their guns
				sp.getServer().runOnServer(server -> {
					ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
					p.getAbilities().flying = false;
					p.teleportTo(p.level(), 190, 65, 40, java.util.Set.of(), 0, 8, true);
				});
				ctx.waitTicks(60);
				sp.getServer().runOnServer(server -> {
					ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
					p.startRiding(putCar(p.level(), dev.jolly.entity.Car.Kind.JESKO, 189.7, 64.05, 40, 0), true, false);
				});
				ctx.getInput().holdKey(o -> o.keyUp);
				ctx.waitTicks(50);
				ctx.takeScreenshot("jolly_92_drive");
				ctx.getInput().releaseKey(o -> o.keyUp);
				sp.getServer().runCommand("time set 11500");
				ctx.waitTicks(20);
				ctx.takeScreenshot("jolly_92_sunset");
				sp.getServer().runOnServer(server -> {
					ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
					p.stopRiding();
					p.teleportTo(p.level(), 199.5, 64, 40.5, java.util.Set.of(), 0, 5, true);
					for (int i = 0; i < 5; i++) {
						var m = dev.jolly.JollyRegistry.MOTORIST.create(p.level(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
						m.setLook(new int[] {3, 5, 6, 8, 10}[i]);
						m.setNoAi(true);
						m.snapTo(197.5 + i, 64, 45, 180, 0);
						if (i < 2) m.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(dev.jolly.feature.Guns.Gun.values()[i * 2].item));
						p.level().addFreshEntity(m);
					}
					for (var gun : dev.jolly.feature.Guns.Gun.values()) p.getInventory().setItem(gun.ordinal(), new ItemStack(gun.item));
				});
				ctx.waitTicks(30);
				ctx.takeScreenshot("jolly_92_people");
				return;
			}

			// on foot in the street, with a gun and somebody in front of it
			sp.getServer().runOnServer(server -> server.getPlayerList().getPlayers().getFirst().getAbilities().flying = false);
			sp.getServer().runCommand("gamemode survival @a");
			sp.getServer().runCommand("execute in jollymod:calora run tp @a 7.5 64 13.5 0 0");
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(dev.jolly.feature.Guns.Gun.RIFLE.item));
				var m = dev.jolly.JollyRegistry.MOTORIST.create(p.level(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				m.snapTo(6.85, 64, 20, 180, 0); // under the crosshair: the camera is beside the player
				m.setNoAi(true);
				m.addTag("target");
				p.level().addFreshEntity(m);
			});
			ctx.waitTicks(40);
			ctx.takeScreenshot("jolly_93_street");
			ctx.getInput().holdKey(o -> o.keyUse);
			ctx.waitTicks(8);
			ctx.takeScreenshot("jolly_94_aim");
			ctx.getInput().holdKey(o -> o.keyAttack);
			ctx.waitTicks(24);
			ctx.takeScreenshot("jolly_95_fire");
			ctx.getInput().releaseKey(o -> o.keyAttack);
			ctx.getInput().releaseKey(o -> o.keyUse);
			String shot = sp.getServer().computeOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				boolean lives = p.level().getEntitiesOfClass(dev.jolly.entity.Motorist.class, p.getBoundingBox().inflate(30), m -> m.entityTags().contains("target") && m.isAlive()).size() > 0;
				int left = dev.jolly.feature.Guns.loaded(p.getMainHandItem()), stars = dev.jolly.feature.City.stars(p);
				System.out.println("SHOT " + left + " rounds left, stars " + stars);
				return lives ? "the rifle did not hit" : left >= 30 ? "no rounds used" : null;
			});
			if (shot != null) throw new AssertionError(shot);
			sp.getServer().runOnServer(server -> dev.jolly.feature.City.setStars(server.getPlayerList().getPlayers().getFirst(), 6));
			boolean came = false;
			for (int i = 0; i < 45 && !came; i++) {
				ctx.waitTicks(20);
				if (i == 7) ctx.takeScreenshot("jolly_96_police");
				came = sp.getServer().computeOnServer(server -> server.getPlayerList().getPlayers().getFirst().getHealth() < 20
					|| dev.jolly.feature.City.stars(server.getPlayerList().getPlayers().getFirst()) == 0);
			}
			ctx.takeScreenshot("jolly_97_police");
			if (!came) throw new AssertionError("six stars, and nobody shoots");
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				p.hurtServer(p.level(), p.level().damageSources().fall(), 1000);
			});
			ctx.waitTicks(30);
			ctx.takeScreenshot("jolly_98_hospital");
			String woke = sp.getServer().computeOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				var at = dev.jolly.world.Calora.of(p.level()).nearest(dev.jolly.world.Calora.Zone.HOSPITAL, p.blockPosition());
				return !p.isAlive() || dev.jolly.feature.City.stars(p) != 0 || !p.blockPosition().closerThan(at, 12) || dev.jolly.feature.Guns.held(p) == null ? "did not wake up at the hospital with the gun, but at " + p.position() + " stars " + dev.jolly.feature.City.stars(p) : null;
			});
			if (woke != null) throw new AssertionError(woke);
		}
	}

	/** Stands in a portal until it has led somewhere else. */
	private static void go(ClientGameTestContext ctx, TestSingleplayerContext sp, net.minecraft.world.phys.Vec3 portal, net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> to) {
		sp.getServer().runOnServer(server -> {
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			p.teleportTo(p.level(), portal.x, portal.y + 0.1, portal.z + 5, java.util.Set.of(), 180, 0, true);
		});
		ctx.waitTicks(40); // the portal lets nobody through who has just come out of one
		sp.getServer().runOnServer(server -> {
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			p.setPortalCooldown(0);
			p.teleportTo(p.level(), portal.x, portal.y + 0.1, portal.z, java.util.Set.of(), 180, 0, true);
		});
		for (int i = 0; i < 600; i++) {
			ctx.waitTicks(1);
			if (sp.getServer().computeOnServer(server -> server.getPlayerList().getPlayers().getFirst().level().dimension() == to)) return;
		}
		throw new AssertionError("the portal did not lead to " + to.identifier());
	}

	/** A schematic in Litematica's own format goes to Jabba, who gets the materials, comes back, and builds it turned and in a hill. */
	/** Quick: makes a lot of new land and counts the cars in it. */
	private static void carSpawns(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			var made = new java.util.concurrent.atomic.AtomicInteger();
			net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> {
				if (generated) made.incrementAndGet();
			});
			int spots = 10, radius = 10, wanted = spots * (2 * radius + 1) * (2 * radius + 1);
			int pickedBefore = dev.jolly.feature.Cars.picked, parkedBefore = dev.jolly.feature.Cars.parked, picked = 0, parked = 0;
			long end = System.nanoTime() + 40_000_000_000L;
			while ((made.get() < wanted || parked < picked) && System.nanoTime() < end) {
				sp.getServer().runOnServer(server -> {
					for (int i = 0; i < spots; i++) server.overworld().getChunkSource().addTicketWithRadius(net.minecraft.server.level.TicketType.ENDER_PEARL, new net.minecraft.world.level.ChunkPos(200 + i * 60, 0), radius);
				});
				ctx.waitTicks(10);
				picked = dev.jolly.feature.Cars.picked - pickedBefore;
				parked = dev.jolly.feature.Cars.parked - parkedBefore;
			}
			System.out.println("CARSPAWN " + made + " new chunks, " + picked + " picked, " + parked + " cars parked");
			// about 22 are expected; 1 in 22 would be 200
			if (made.get() < wanted || picked < 5 || picked > 50 || parked < picked / 2) throw new AssertionError("wild cars: " + picked + " picked, " + parked + " parked in " + made + " chunks");
		}
	}

	/** A trip in normal land for every block a Jabba can break for what is on his list, eight at a time. */
	private static void jabbaSources(ClientGameTestContext ctx) {
		int far = dev.jolly.entity.JabbaJob.far;
		dev.jolly.entity.JabbaJob.far = 100;
		dev.jolly.entity.JabbaJob.each = 8;
		try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
			s.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
			s.setSeed("jolly");
		}).create()) {
			sp.getServer().runCommand("difficulty peaceful");
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				var level = p.level();
				var ids = net.minecraft.core.registries.BuiltInRegistries.ITEM;
				var uses = new java.util.TreeMap<String, List<Item>>();
				for (Item i : dev.jolly.entity.JabbaFetch.items()) {
					var s = dev.jolly.entity.JabbaFetch.source(i);
					uses.computeIfAbsent(s == null ? "-" : net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.choice().icon()).getPath(), k -> new java.util.ArrayList<>()).add(i);
				}
				uses.forEach((from, items) -> System.out.println("SOURCE " + from + " <- " + items.size() + " " + items.stream().map(i -> ids.getKey(i).getPath()).toList()));
				var gate = p.blockPosition().offset(6, 0, 0);
				for (int x = -1; x <= 2; x++) for (int y = -1; y <= 3; y++)
					if (x < 0 || x > 1 || y < 0 || y > 2) level.setBlockAndUpdate(gate.offset(x, y, 0), Blocks.OBSIDIAN.defaultBlockState());
				for (int x = 0; x <= 1; x++) for (int y = 0; y <= 2; y++) level.setBlock(gate.offset(x, y, 0), Blocks.NETHER_PORTAL.defaultBlockState(), 18);
				level.setBlockAndUpdate(p.blockPosition().offset(-6, 0, 0), Blocks.END_PORTAL.defaultBlockState());
				String only = System.getenv("JOLLY_TEST_SOURCES");
				var todo = new java.util.ArrayDeque<Item>();
				uses.forEach((from, items) -> {
					if (!from.equals("-") && (only == null || (only.equals("grown") ? dev.jolly.entity.JabbaFetch.source(items.getFirst()).choice().kind() == dev.jolly.entity.JabbaJob.Kind.GATHER || ids.getKey(items.getFirst()).getPath().matches("crimson_(fungus|roots)|warped_(fungus|roots)|nether_sprouts|.*_vines|chorus_flower") : List.of(only.split(",")).contains(from)))) todo.add(items.getFirst());
				});
				record Trip(Item item, int from) {}
				var out = new java.util.HashMap<java.util.UUID, Trip>();
				var last = new java.util.HashMap<java.util.UUID, String>();
				var swaps = new java.util.HashSet<java.util.UUID>(); // those who did not find enough
				for (int i = 0; i < 8; i++) ((dev.jolly.entity.Jabba) put(p, "jabba", i - 4, 3, true)).tame(p);
				var failed = new java.util.ArrayList<String>();
				long end = System.nanoTime() + 360_000_000_000L;
				fastForward(server, 25);
				while ((!todo.isEmpty() || !out.isEmpty()) && System.nanoTime() < end) {
					for (var j : workers(server)) {
						Trip trip = out.get(j.getUUID());
						if (j.job.active()) {
							if (doing(j).contains("Crafting 0%") && missing(j)) swaps.add(j.getUUID());
							last.put(j.getUUID(), doing(j) + " " + j.level().dimension().identifier().getPath() + " " + j.blockPosition().toShortString());
							continue;
						}
						if (trip != null) {
							int got = j.storage.countItem(trip.item);
							String line = ids.getKey(trip.item).getPath() + " got " + got + "/4 in " + (server.getTickCount() - trip.from) / 20 + " s, last: " + last.get(j.getUUID());
							System.out.println("TRIP " + line);
							if (got != 4 || swaps.remove(j.getUUID())) failed.add(line);
							out.remove(j.getUUID());
							j.storage.clearContent();
						}
						if (todo.isEmpty()) continue;
						Item next = todo.poll();
						j.teleportTo(p.getX(), p.getY(), p.getZ() + 2);
						String refused = j.job.fetch(next, 4);
						if (refused != null) failed.add(ids.getKey(next) + " refused: " + refused);
						else out.put(j.getUUID(), new Trip(next, server.getTickCount()));
					}
					fastForward(server, 10);
				}
				out.forEach((id, trip) -> failed.add(ids.getKey(trip.item) + " still out after " + (server.getTickCount() - trip.from) / 20 + " s: " + last.get(id)));
				todo.forEach(i -> failed.add(ids.getKey(i) + " never started"));
				failed.forEach(f -> System.out.println("TRIP FAILED " + f));
				if (!failed.isEmpty()) throw new AssertionError(failed.size() + " trips failed");
			});
		} finally {
			dev.jolly.entity.JabbaJob.far = far;
			dev.jolly.entity.JabbaJob.each = 1;
		}
	}

	/** Quick: what a Jabba may get, his trips through portals, one for each player, a build torn down again, and cars that drive over mobs. */
	private static void jabbaRules(ClientGameTestContext ctx) {
		int far = dev.jolly.entity.JabbaJob.far;
		dev.jolly.entity.JabbaJob.far = 48;
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			sp.getServer().runCommand("gamerule spawn_mobs false");
			sp.getServer().runCommand("difficulty peaceful");
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				var level = p.level();
				var names = dev.jolly.entity.JabbaFetch.items().stream().map(i -> net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(i).getPath()).toList();
				System.out.println("RULES " + names.size() + " blocks on the list");
				for (String wanted : new String[] {"oak_planks", "stone_bricks", "glass", "bone_block", "quartz_block", "end_stone", "purpur_block"}) if (!names.contains(wanted)) throw new AssertionError("not on the list: " + wanted);
				for (String name : names) if (name.matches(".*(sword|bow|pickaxe|_axe|shovel|helmet|chestplate|leggings|boots|netherite|diamond|_ore|ingot|apple|seeds).*|trident|mace|shield|elytra|redstone|string|tnt|beacon|anvil|hopper|.*_egg")) throw new AssertionError("on the list: " + name);

				var j = (dev.jolly.entity.Jabba) put(p, "jabba", 0, 3, true);
				j.tame(p);
				fastForward(server, 25); // until he is remembered
				for (Item item : new Item[] {Items.QUARTZ_BLOCK, Items.END_STONE}) {
					String refused = j.job.fetch(item, 1);
					if (refused == null || !refused.contains("portal")) throw new AssertionError("goes for " + item + " without a portal: " + refused);
				}
				// one for each player
				var second = (dev.jolly.entity.Jabba) put(p, "jabba", 2, 3, false);
				p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(dev.jolly.JollyRegistry.GREEN_APPLE, 64));
				for (int i = 0; i < 30; i++) second.mobInteract(p, net.minecraft.world.InteractionHand.MAIN_HAND);
				if (second.isTame()) throw new AssertionError("tamed a second Jabba");
				second.discard();

				// both portals, and a block from behind each
				var gate = p.blockPosition().offset(12, 0, 0);
				for (int x = -1; x <= 2; x++) for (int y = -1; y <= 3; y++)
					if (x < 0 || x > 1 || y < 0 || y > 2) level.setBlockAndUpdate(gate.offset(x, y, 0), Blocks.OBSIDIAN.defaultBlockState());
				for (int x = 0; x <= 1; x++) for (int y = 0; y <= 2; y++) level.setBlock(gate.offset(x, y, 0), Blocks.NETHER_PORTAL.defaultBlockState(), 18);
				level.setBlockAndUpdate(p.blockPosition().offset(-12, 0, 0), Blocks.END_PORTAL.defaultBlockState());
				for (Item item : new Item[] {Items.DIRT, Items.QUARTZ_BLOCK, Items.END_STONE}) {
					j = workers(server).getFirst();
					String refused = j.job.fetch(item, item == Items.DIRT ? 12 : 2);
					if (refused != null) throw new AssertionError(refused);
					var been = new java.util.TreeSet<String>();
					var did = new java.util.TreeSet<String>();
					int from = server.getTickCount();
					long end = System.nanoTime() + 25_000_000_000L; // by the clock: the land over there is made while the ticks fly by
					while (System.nanoTime() < end) {
						fastForward(server, 10);
						java.util.concurrent.locks.LockSupport.parkNanos(5_000_000);
						if (workers(server).isEmpty()) continue;
						j = workers(server).getFirst();
						been.add(j.level().dimension().identifier().getPath());
						did.add(doing(j));
						if (!j.job.active()) break;
					}
					System.out.println("RULES " + item + " in " + (server.getTickCount() - from) / 20 + " s " + been + " " + did + " " + report(j));
					if (j.job.active() || been.size() != (item == Items.DIRT ? 1 : 2) || did.stream().noneMatch(d -> d.contains("Getting ")) || j.level() != level || j.storage.countItem(item) != (item == Items.DIRT ? 12 : 2)) throw new AssertionError("no trip for " + item + ": " + been + " " + report(j));
				}

				// builds four blocks, and takes back those that are still his
				var tag = new net.minecraft.nbt.CompoundTag();
				tag.putInt("DataVersion", net.minecraft.SharedConstants.getCurrentVersion().dataVersion().version());
				tag.put("size", ints(2, 2, 1));
				var state = new net.minecraft.nbt.CompoundTag();
				state.putString("Name", "minecraft:netherrack");
				var palette = new net.minecraft.nbt.ListTag();
				palette.add(state);
				var dirt = new net.minecraft.nbt.CompoundTag();
				dirt.putString("Name", "minecraft:dirt"); // from the Overworld first, then on to the Nether
				palette.add(dirt);
				tag.put("palette", palette);
				var blocks = new net.minecraft.nbt.ListTag();
				for (int i = 0; i < 4; i++) {
					var block = new net.minecraft.nbt.CompoundTag();
					block.put("pos", ints(i % 2, i / 2, 0));
					block.putInt("state", i == 1 ? 1 : 0);
					blocks.add(block);
				}
				tag.put("blocks", blocks);
				try {
					var out = new java.io.ByteArrayOutputStream();
					net.minecraft.nbt.NbtIo.writeCompressed(tag, out);
					String refused = j.job.build(dev.jolly.entity.JabbaPlan.read(out.toByteArray()), "wall", out.toByteArray());
					if (refused != null) throw new AssertionError(refused);
				} catch (java.io.IOException e) {
					throw new AssertionError(e);
				}
				for (long end = System.nanoTime() + 25_000_000_000L; System.nanoTime() < end; ) {
					fastForward(server, 10);
					java.util.concurrent.locks.LockSupport.parkNanos(5_000_000);
					if (!workers(server).isEmpty() && (j = workers(server).getFirst()).job.phase() == dev.jolly.entity.JabbaJob.Phase.READY) break;
				}
				var at = p.blockPosition().offset(0, 0, 8);
				int pack = j.storage.countItem(Items.DIRT);
				level.setBlockAndUpdate(at, Blocks.STONE.defaultBlockState()); // the land before
				level.setBlockAndUpdate(at.above(), Blocks.OAK_LOG.defaultBlockState());
				int from = server.getTickCount();
				String refused = j.job.place(p, at, 0);
				if (refused != null) throw new AssertionError(refused);
				for (int i = 0; i < 100 && j.job.active(); i++) fastForward(server, 10);
				if (!level.getBlockState(at.offset(1, 1, 0)).is(Blocks.NETHERRACK) || j.job.builds().size() != 1 || server.getTickCount() - from < 32) throw new AssertionError("not built or not remembered: " + report(j));
				level.setBlockAndUpdate(at, Blocks.GOLD_BLOCK.defaultBlockState());
				refused = j.job.destroy(p, j.job.builds().getFirst().id());
				if (refused != null) throw new AssertionError(refused);
				for (int i = 0; i < 100 && j.job.active(); i++) fastForward(server, 10);
				if (!level.getBlockState(at).is(Blocks.STONE) || !level.getBlockState(at.east()).isAir() || !level.getBlockState(at.above()).is(Blocks.OAK_LOG) || !j.job.builds().isEmpty() || j.storage.countItem(Items.DIRT) != pack
					|| j.storage.countItem(Items.NETHERRACK) + j.storage.countItem(Items.STONE) + j.storage.countItem(Items.COBBLESTONE) + j.storage.countItem(Items.OAK_LOG) != 0)
					throw new AssertionError("not torn down right: " + report(j));
				System.out.println("RULES built and torn down");

				// at 0.7 blocks a tick, a bit under what the slowest car can do
				var road = p.blockPosition().offset(0, 0, -30);
				var cow = net.minecraft.world.entity.EntityTypes.COW.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				cow.snapTo(road.getX() + 0.5, road.getY(), road.getZ() + 0.5 + 5, 0, 0);
				cow.setNoAi(true);
				level.addFreshEntity(cow);
				var wild = (dev.jolly.entity.Jabba) put(p, "jabba", 0, -30 + 10, false);
				var car = dev.jolly.JollyRegistry.CAR.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				car.snapTo(road.getX() + 0.5, road.getY(), road.getZ() + 0.5, 0, 0);
				level.addFreshEntity(car);
				fastForward(server, 2);
				double start = car.getZ();
				for (int i = 0; i < 24; i++) {
					car.move(net.minecraft.world.entity.MoverType.SELF, new net.minecraft.world.phys.Vec3(0, 0, 0.7));
					fastForward(server, 1);
				}
				System.out.println("RULES car went " + (car.getZ() - start) + ", cow " + cow.getHealth() + ", Jabba " + wild.getHealth());
				if (car.getZ() - start < 16 || cow.isAlive() || wild.getHealth() > 15) throw new AssertionError("the car does not run them over");
			});
			ctx.waitTicks(10);
			ctx.takeScreenshot("rules_end");
		} finally {
			dev.jolly.entity.JabbaJob.far = far;
		}
	}

	private static boolean missing(dev.jolly.entity.Jabba j) {
		try {
			var f = dev.jolly.entity.JabbaJob.class.getDeclaredField("crafted");
			f.setAccessible(true);
			return (int) f.get(j.job) < 0;
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	/** What the tracker on the phone says. */
	private static String doing(dev.jolly.entity.Jabba j) {
		try {
			var m = dev.jolly.entity.JabbaJob.class.getDeclaredMethod("doing");
			m.setAccessible(true);
			return (String) m.invoke(j.job);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private static net.minecraft.nbt.ListTag ints(int... values) {
		var list = new net.minecraft.nbt.ListTag();
		for (int v : values) list.add(net.minecraft.nbt.IntTag.valueOf(v));
		return list;
	}

	private static void jabbaBuilds(ClientGameTestContext ctx) {
		// 3 x 3 x 3 given from its far corner: stone floor, walls with a door, a bed, a torch on the wall, a double slab, water, and a command block that must be left out
		var tag = new net.minecraft.nbt.CompoundTag();
		tag.putInt("MinecraftDataVersion", 3465); // 1.20.1
		String[] names = {"air", "stone", "oak_stairs[facing=east,half=bottom,shape=straight,waterlogged=false]", "oak_door[facing=north,half=lower,hinge=left,open=false,powered=false]",
			"oak_door[facing=north,half=upper,hinge=left,open=false,powered=false]", "wall_torch[facing=south]", "stone_slab[type=double,waterlogged=false]", "water[level=0]", "command_block[conditional=false,facing=north]", "grass", "dirt"};
		var palette = new net.minecraft.nbt.ListTag();
		for (String name : names) {
			var t = new net.minecraft.nbt.CompoundTag();
			t.putString("Name", "minecraft:" + name.split("\\[")[0]);
			if (name.contains("[")) {
				var properties = new net.minecraft.nbt.CompoundTag();
				for (String pair : name.substring(name.indexOf('[') + 1, name.length() - 1).split(",")) properties.putString(pair.split("=")[0], pair.split("=")[1]);
				t.put("Properties", properties);
			}
			palette.add(t);
		}
		int[] cells = {1, 1, 1, 1, 1, 1, 1, 1, 1, /* y 1 */ 1, 0, 2, 3, 7, 6, 8, 0, 9, /* y 2 */ 1, 0, 0, 4, 0, 0, 0, 0, 0};
		cells[8] = 10; // ground for the grass
		cells[9 + 1] = cells[9 + 7] = 1; // so that the water does not wash it away
		long[] bits = new long[(cells.length * 4 + 63) / 64];
		for (int i = 0; i < cells.length; i++) bits[i * 4 / 64] |= (long) cells[i] << i * 4 % 64;
		var region = new net.minecraft.nbt.CompoundTag();
		for (String key : new String[] {"Position", "Size"}) {
			var v = new net.minecraft.nbt.CompoundTag();
			for (String axis : new String[] {"x", "y", "z"}) v.putInt(axis, key.equals("Size") ? axis.equals("y") ? 3 : -3 : 7);
			region.put(key, v);
		}
		region.put("BlockStatePalette", palette);
		region.putLongArray("BlockStates", bits);
		var regions = new net.minecraft.nbt.CompoundTag();
		regions.put("house", region);
		tag.put("Regions", regions);
		var folder = net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("schematics");
		try {
			java.nio.file.Files.createDirectories(folder);
			net.minecraft.nbt.NbtIo.writeCompressed(tag, folder.resolve("Tiny House.litematic"));
		} catch (java.io.IOException e) {
			throw new AssertionError(e);
		}
		dev.jolly.entity.JabbaJob.far = 30;
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			int id = sp.getServer().computeOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
				for (var b : net.minecraft.core.BlockPos.betweenClosed(p.blockPosition().offset(-3, 0, -12), p.blockPosition().offset(3, 2, -6))) p.level().setBlockAndUpdate(b, Blocks.DIRT.defaultBlockState()); // in the way
				var j = (dev.jolly.entity.Jabba) put(p, "jabba", 2, 3, true);
				j.setTarget(p);
				if (j.canAttack(p) || j.getTarget() != null) throw new AssertionError("Jabba attacks players");
				if (server.getWorldData().worldGenSettingsLifecycle() != com.mojang.serialization.Lifecycle.stable()) throw new AssertionError("the game would warn about this world");
				j.tame(p);
				p.openMenu(new net.minecraft.world.SimpleMenuProvider((m, inv, q) -> new dev.jolly.entity.JabbaMenu(m, inv, j), j.getDisplayName()));
				return j.getId();
			});
			ctx.waitForScreen(dev.jolly.client.JabbaScreen.class);
			ctx.clickScreenButton("Build");
			ctx.waitTicks(5);
			ctx.runOnClient(mc -> {
				var s = mc.gui.screen();
				s.mouseClicked(new net.minecraft.client.input.MouseButtonEvent((s.width - 230) / 2 + 30, (s.height - 200) / 2 + 45, new net.minecraft.client.input.MouseButtonInfo(0, 0)), false);
			});
			ctx.takeScreenshot("jolly_70_jabba_build");
			ctx.clickScreenButton("Send");
			java.util.function.Supplier<String> doing = () -> sp.getServer().computeOnServer(server -> {
				var j = (dev.jolly.entity.Jabba) server.overworld().getEntity(id);
				return j.job.kind() + " " + j.job.phase() + " at " + j.blockPosition();
			});
			for (int i = 0; i < 120 && !doing.get().startsWith("BUILD READY"); i++) ctx.waitTicks(20);
			System.out.println("BUILDER " + doing.get());
			if (!doing.get().startsWith("BUILD READY")) throw new AssertionError("no materials: " + doing.get());
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				p.teleportTo(p.level(), p.getX(), p.getY(), p.getZ(), java.util.Set.of(), 180, 8, true);
				var j = (dev.jolly.entity.Jabba) server.overworld().getEntity(id);
				j.setPos(p.position().add(2, 0, 2));
				p.openMenu(new net.minecraft.world.SimpleMenuProvider((m, inv, q) -> new dev.jolly.entity.JabbaMenu(m, inv, j), j.getDisplayName()));
			});
			ctx.waitForScreen(dev.jolly.client.JabbaScreen.class);
			ctx.waitTicks(5);
			ctx.clickScreenButton("Build");
			ctx.waitTicks(20);
			ctx.takeScreenshot("jolly_71_jabba_spot");
			ctx.getInput().pressKey(o -> o.keyAttack); // a quarter turn
			ctx.waitTicks(5);
			ctx.takeScreenshot("jolly_72_jabba_spot_turned");
			var corner = new net.minecraft.core.BlockPos[1];
			ctx.getInput().pressKey(o -> o.keyUse);
			ctx.waitTicks(5);
			System.out.println("BUILDER " + doing.get());
			if (!doing.get().startsWith("BUILD BUILDING")) throw new AssertionError("does not build: " + doing.get());
			for (int i = 0; i < 60 && !doing.get().startsWith("NONE"); i++) ctx.waitTicks(10);
			String built = sp.getServer().computeOnServer(server -> {
				var level = server.overworld();
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				for (var b : net.minecraft.core.BlockPos.betweenClosed(p.blockPosition().offset(-30, -3, -30), p.blockPosition().offset(30, 6, 30)))
					if (level.getBlockState(b).is(Blocks.OAK_DOOR)) corner[0] = corner[0] == null ? b.immutable() : corner[0];
				if (corner[0] == null) return "no door";
				// turned to the right, x 0 z 1 of the plan lies at x 1 z 0
				var at = corner[0].offset(-1, -1, 0);
				var out = new StringBuilder();
				for (int y = 0; y < 3; y++) for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) {
					int want = cells[y * 9 + z * 3 + x];
					var there = level.getBlockState(at.offset(2 - z, y, x));
					String name = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(there.getBlock()).getPath(), wanted = names[want].split("\\[")[0];
					if (wanted.equals("grass")) wanted = "short_grass"; // renamed since
					if (want == 8 ? name.equals("command_block") : !name.equals(wanted) && !(name.equals("water") && want == 0)) out.append(x + "," + y + "," + z + " is " + there + " instead of " + names[want] + "; ");
					if (want == 2 && there.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING) != net.minecraft.core.Direction.SOUTH) out.append("stairs not turned; ");
				}
				return out.toString();
			});
			ctx.takeScreenshot("jolly_73_jabba_built");
			System.out.println("BUILT " + doing.get() + " " + built);
			if (!built.isEmpty()) throw new AssertionError(built);
			// he remembers it: what was changed since stays, the rest goes
			sp.getServer().runOnServer(server -> {
				var j = (dev.jolly.entity.Jabba) server.overworld().getEntity(id);
				server.overworld().setBlockAndUpdate(corner[0].below(), Blocks.GOLD_BLOCK.defaultBlockState());
				String problem = j.job.destroy(server.getPlayerList().getPlayers().getFirst(), j.job.builds().getFirst().id());
				if (problem != null) throw new AssertionError(problem);
			});
			for (int i = 0; i < 60 && !doing.get().startsWith("NONE"); i++) ctx.waitTicks(10);
			String left = sp.getServer().computeOnServer(server -> {
				var out = new StringBuilder();
				for (var b : net.minecraft.core.BlockPos.betweenClosed(corner[0].offset(-1, -1, 0), corner[0].offset(1, 1, 2))) {
					var there = server.overworld().getBlockState(b);
					if (!there.isAir() && there.getFluidState().isEmpty() && !there.is(Blocks.GOLD_BLOCK)) out.append(there).append("; ");
				}
				if (!server.overworld().getBlockState(corner[0].below()).is(Blocks.GOLD_BLOCK)) out.append("took a block that is not his; ");
				if (!((dev.jolly.entity.Jabba) server.overworld().getEntity(id)).job.builds().isEmpty()) out.append("still remembers it");
				return out.toString();
			});
			System.out.println("DESTROYED " + doing.get() + " " + left);
			if (!left.isEmpty()) throw new AssertionError(left);
		} finally {
			dev.jolly.entity.JabbaJob.far = 800;
		}
	}

	/** Krampus runs at the player, screams in their face and vanishes, and gives nothing. */
	private static void krampusScare(ClientGameTestContext ctx, TestSingleplayerContext sp) {
		sp.getServer().runCommand("gamemode survival @a");
		sp.getServer().runCommand("time set midnight");
		// a dark stone hall high above the trees, so the chase does not depend on the terrain
		sp.getServer().runCommand("fill ~-12 200 ~-12 ~12 200 ~20 stone");
		sp.getServer().runCommand("fill ~-12 201 ~-12 ~12 206 ~20 air");
		sp.getServer().runCommand("tp @a ~ 201 ~ 0 0");
		ctx.waitTicks(10);
		int[] id = new int[1];
		int[] before = new int[1];
		sp.getServer().runOnServer(server -> {
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			var level = p.level();
			p.setYRot(0);
			p.setXRot(0);
			var k = dev.jolly.JollyRegistry.KRAMPUS.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
			k.snapTo(p.getX(), p.getY(), p.getZ() + 9, 180, 0);
			level.addFreshEntity(k);
			id[0] = k.getId();
			before[0] = gifts(p);
		});
		ctx.waitTicks(10);
		ctx.runOnClient(mc -> {
			var k = mc.level.getEntity(id[0]);
			mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, k.getEyePosition());
		});
		ctx.waitTicks(3);
		ctx.takeScreenshot("jolly_25_krampus_eyes");
		int state = sp.getServer().computeOnServer(server -> ((dev.jolly.entity.Krampus) server.overworld().getEntity(id[0])).state());
		if (state == dev.jolly.entity.Krampus.LURKING) throw new AssertionError("Krampus did not notice being looked at");
		java.util.function.Supplier<Integer> state2 = () -> sp.getServer().computeOnServer(server -> {
			var k = server.overworld().getEntity(id[0]);
			return k instanceof dev.jolly.entity.Krampus kr ? kr.state() : -1;
		});
		for (int i = 0; i < 200 && state2.get() != dev.jolly.entity.Krampus.SCARING; i++) ctx.waitTicks(1);
		if (state2.get() != dev.jolly.entity.Krampus.SCARING) throw new AssertionError("Krampus never reached the player");
		ctx.waitTicks(8);
		// he must face the player he holds, on the server and as drawn on the client
		String facing = sp.getServer().computeOnServer(server -> {
			var k = server.overworld().getEntity(id[0]);
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			var to = p.position().subtract(k.position()).normalize();
			var eye = k.position().add(0, 2.1, 0).subtract(p.getEyePosition());
			return "server player yRot=" + p.getYRot() + " xRot=" + p.getXRot() + " wantYaw=" + Math.toDegrees(Math.atan2(-eye.x, eye.z)) + " k=" + k.position() + " p=" + p.position() + " yRot=" + k.getYRot() + " dot=" + net.minecraft.world.phys.Vec3.directionFromRotation(0, k.getYRot()).dot(to);
		});
		String clientFacing = ctx.computeOnClient(mc -> {
			var k = (net.minecraft.world.entity.LivingEntity) mc.level.getEntity(id[0]);
			var to = mc.player.position().subtract(k.position()).normalize();
			return "client player yRot=" + mc.player.getYRot() + " xRot=" + mc.player.getXRot() + " k=" + k.position() + " p=" + mc.player.position() + " yRot=" + k.getYRot() + " body=" + k.yBodyRot + " dot=" + net.minecraft.world.phys.Vec3.directionFromRotation(0, k.getYRot()).dot(to)
				+ " look=" + mc.player.getViewVector(1).dot(k.getEyePosition().subtract(mc.player.getEyePosition()).normalize());
		});
		System.out.println("KRAMPUS FACING " + facing + " | " + clientFacing);
		if (!clientFacing.contains("look=0.9")) throw new AssertionError("the player is not looking Krampus in the face: " + clientFacing);
		ctx.takeScreenshot("jolly_26_krampus_scare");
		ctx.waitTicks(dev.jolly.entity.Krampus.SCARE_TICKS);
		String result = sp.getServer().computeOnServer(server -> {
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			if (server.overworld().getEntity(id[0]) != null) return "Krampus did not vanish";
			if (gifts(p) != before[0]) return "Krampus gave a gift";
			if (p.getHealth() < p.getMaxHealth()) return "Krampus hurt the player";
			return null;
		});
		if (result != null) throw new AssertionError(result);
		sp.getServer().runCommand("gamemode creative @a");
	}

	private static int gifts(ServerPlayer p) {
		int n = 0;
		for (var item : new net.minecraft.world.item.Item[] {net.minecraft.world.item.Items.COAL, net.minecraft.world.item.Items.IRON_INGOT,
			net.minecraft.world.item.Items.GOLD_INGOT, net.minecraft.world.item.Items.DIAMOND}) n += p.getInventory().countItem(item);
		return n;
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

	/** All Christmas mobs: looks by day and night, walking, fighting, and what they drop. */
	private static void christmasMobs(ClientGameTestContext ctx, TestSingleplayerContext sp) {
		var names = java.util.List.copyOf(dev.jolly.JollyRegistry.CHRISTMAS_MOBS.keySet()).subList(0, 7); // the rest are in creatures()
		var hostile = names.subList(4, names.size());
		sp.getServer().runCommand("fill ~-14 260 ~-14 ~14 260 ~14 snow_block");
		sp.getServer().runCommand("tp @a ~ 261 ~ 0 8");
		sp.getServer().runCommand("time set noon");
		sp.getServer().runCommand("gamerule send_command_feedback false");
		sp.getServer().runCommand("clear @a");
		ctx.waitTicks(20);
		for (int row = 0; row < 2; row++) {
			int from = row * 4;
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				for (int i = 0; i < Math.min(4, names.size() - from); i++) put(p, names.get(from + i), (i - 1.5) * 2.1, 5, false);
			});
			ctx.waitTicks(15);
			ctx.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(false));
			ctx.takeScreenshot(row == 0 ? "jolly_30_animals" : "jolly_32_hostiles");
			sp.getServer().runCommand("time set midnight");
			ctx.waitTicks(15);
			ctx.takeScreenshot(row == 0 ? "jolly_31_animals_night" : "jolly_33_hostiles_night");
			sp.getServer().runCommand("time set noon");
			clearMobs(sp);
			ctx.waitTicks(25);
		}

		// walking: every mob walks past, and its model must really move
		int[] ids = new int[names.size()];
		sp.getServer().runOnServer(server -> {
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			for (int i = 0; i < ids.length; i++) {
				var m = put(p, names.get(i), -6, 3 + i * 1.3, true);
				ids[i] = m.getId();
			}
		});
		ctx.waitTicks(5); // mobs only take orders once they stand on the ground
		sp.getServer().runOnServer(server -> {
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			for (int i = 0; i < ids.length; i++)
				((net.minecraft.world.entity.Mob) p.level().getEntity(ids[i])).getNavigation().moveTo(p.getX() - 8, p.getY(), p.getZ() + 3 + i * 1.3, 1);
		});
		ctx.waitTicks(25);
		ctx.takeScreenshot("jolly_34_walking");
		String still = ctx.computeOnClient(mc -> {
			StringBuilder b = new StringBuilder();
			for (int i = 0; i < ids.length; i++)
				if (mc.level.getEntity(ids[i]) instanceof net.minecraft.world.entity.LivingEntity e && e.walkAnimation.position() < 1) b.append(names.get(i)).append(' ');
			return b.toString();
		});
		if (!still.isEmpty()) throw new AssertionError("did not walk: " + still);
		clearMobs(sp);

		String silent = ctx.computeOnClient(mc -> { // every mob has its own recordings, and the game could load them all
			StringBuilder b = new StringBuilder();
			for (String name : java.util.stream.Stream.concat(names.stream(), java.util.stream.Stream.of("duck", "elf", "jabba")).toList())
				for (String event : name.equals("jabba") ? new String[] {".ambient", ".hurt", ".death", ".spit", ".crawl"} : new String[] {".ambient", ".hurt", ".death"}) {
					var sounds = mc.getSoundManager().getSoundEvent(net.minecraft.resources.Identifier.fromNamespaceAndPath("jollymod", name + event));
					if (sounds == null || sounds.getWeight() == 0) b.append(name).append(event).append(' ');
				}
			return b.toString();
		});
		if (!silent.isEmpty()) throw new AssertionError("no sound for: " + silent);

		// fighting: each hostile mob goes for a survival player and hurts them
		sp.getServer().runCommand("gamemode survival @a");
		sp.getServer().runCommand("time set midnight");
		for (String name : hostile) {
			sp.getServer().runCommand("tp @a ~ 261 ~ 0 5");
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				p.setHealth(p.getMaxHealth());
				p.setTicksFrozen(0);
				put(p, name, 0, 4, true);
				// a present in the way: they have to walk round it
				p.level().setBlock(p.blockPosition().offset(0, 0, 2), dev.jolly.JollyRegistry.RED_PRESENT.defaultBlockState(), 3);
			});
			boolean hit = false, frozen = false;
			for (int i = 0; i < 500 && !hit; i++) {
				ctx.waitTicks(1);
				hit = sp.getServer().computeOnServer(server -> {
					ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
					return p.getHealth() < p.getMaxHealth();
				});
			}
			if (!hit) throw new AssertionError(name + " never hurt the player: " + sp.getServer().computeOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				return "player " + p.position() + " health " + p.getHealth() + " mobs " + p.level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(60)).stream()
					.map(m -> m.getType().toShortString() + m.position() + " target=" + m.getTarget() + " path=" + m.getNavigation().getPath() + " below=" + p.level().getBlockState(m.blockPosition())).toList();
			}));
			ctx.waitTicks(3);
			ctx.takeScreenshot("jolly_35_attack_" + name);
			frozen = sp.getServer().computeOnServer(server -> server.getPlayerList().getPlayers().getFirst().isFullyFrozen());
			clearMobs(sp);
			ctx.waitTicks(25);
		}
		sp.getServer().runCommand("gamemode creative @a");
		sp.getServer().runCommand("effect clear @a");

		// drops: ten of each, and only ever their own item
		for (String name : names) {
			String drops = sp.getServer().computeOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				for (int i = 0; i < 10; i++) put(p, name, 0, 3, false).hurtServer(p.level(), p.level().damageSources().playerAttack(p), 1000);
				var found = new java.util.TreeSet<String>();
				for (var item : p.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, p.getBoundingBox().inflate(10)))
					found.add(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item.getItem().getItem()).toString());
				return found.toString();
			});
			System.out.println("DROPS " + name + " " + drops);
			if (!drops.startsWith("[jollymod:") || drops.contains(",") || drops.contains("present")) throw new AssertionError(name + " dropped " + drops);
			clearMobs(sp);
		}
	}

	private static dev.jolly.entity.Jabba jabba(ServerPlayer p) {
		return p.level().getEntitiesOfClass(dev.jolly.entity.Jabba.class, p.getBoundingBox().inflate(30)).getFirst();
	}

	/** Jabba: looks, crawls, lays an egg; the little one from the egg is tamed with green apples and spits a zombie dead. */
	private static void jabba(ClientGameTestContext ctx, TestSingleplayerContext sp) {
		sp.getServer().runCommand("fill ~-14 260 ~-14 ~14 260 ~14 grass_block");
		sp.getServer().runCommand("tp @a ~ 261 ~ 0 12");
		sp.getServer().runCommand("time set noon");
		ctx.waitTicks(10);
		sp.getServer().runCommand("fill ~-14 261 ~-14 ~14 265 ~14 air");
		sp.getServer().runOnServer(server -> put(server.getPlayerList().getPlayers().getFirst(), "jabba", 0, 4, false));
		ctx.waitTicks(60); // until the smoke of the mobs before has gone
		ctx.takeScreenshot("jolly_40_jabba");
		clearMobs(sp);
		ctx.waitTicks(25);

		sp.getServer().runOnServer(server -> put(server.getPlayerList().getPlayers().getFirst(), "jabba", -6, 5, true));
		ctx.waitTicks(5);
		double from = sp.getServer().computeOnServer(server -> {
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			jabba(p).getNavigation().moveTo(p.getX() - 8, p.getY(), p.getZ() + 5, 1);
			return jabba(p).getX();
		});
		for (int i = 0; i < 4; i++) {
			ctx.waitTicks(i == 0 ? 10 : 3);
			ctx.takeScreenshot("jolly_41_jabba_crawl_" + i);
		}
		double crawled = sp.getServer().computeOnServer(server -> Math.abs(jabba(server.getPlayerList().getPlayers().getFirst()).getX() - from));
		System.out.println("JABBA crawled " + crawled + " blocks in 19 ticks");
		if (crawled < 2) throw new AssertionError("Jabba is slow: " + crawled);

		sp.getServer().runOnServer(server -> jabba(server.getPlayerList().getPlayers().getFirst()).eggTime = 1);
		ctx.waitTicks(3);
		String problem = sp.getServer().computeOnServer(server -> {
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			var level = p.level();
			var eggs = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, p.getBoundingBox().inflate(20), e -> e.getItem().is(dev.jolly.JollyRegistry.JABBA_EGG));
			if (eggs.size() != 1) return "laid " + eggs.size() + " eggs";
			jabba(p).discard();
			p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
			p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, eggs.getFirst().getItem().copy());
			eggs.getFirst().discard();
			var ground = p.blockPosition().offset(0, -1, 3);
			p.gameMode.useItemOn(p, level, p.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND,
				new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(ground).add(0, 0.5, 0), net.minecraft.core.Direction.UP, ground, false));
			if (!p.getMainHandItem().isEmpty()) return "the egg was not used up";
			var little = jabba(p);
			if (!little.isBaby() || !little.isAgeLocked()) return "the egg did not hatch a little Jabba that stays little";
			p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(dev.jolly.JollyRegistry.GREEN_APPLE, 64));
			for (int i = 0; i < 60 && !little.isTame(); i++) little.mobInteract(p, net.minecraft.world.InteractionHand.MAIN_HAND);
			if (!little.isOwnedBy(p)) return "64 green apples did not tame it";
			p.getInventory().clearContent();
			little.mobInteract(p, net.minecraft.world.InteractionHand.MAIN_HAND);
			return little.isOrderedToSit() ? null : "it does not sit";
		});
		if (problem != null) throw new AssertionError(problem);
		ctx.waitTicks(15);
		ctx.takeScreenshot("jolly_42_little_jabba_sits");

		sp.getServer().runCommand("time set midnight"); // the zombie must not burn: only spit may kill it
		sp.getServer().runOnServer(server -> {
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			jabba(p).mobInteract(p, net.minecraft.world.InteractionHand.MAIN_HAND);
			p.setGameMode(net.minecraft.world.level.GameType.CREATIVE); // so that the zombie and the pet only mind each other
			var zombie = net.minecraft.world.entity.EntityTypes.ZOMBIE.create(p.level(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
			zombie.snapTo(p.getX() + 3, p.getY(), p.getZ() + 9, 180, 0);
			p.level().addFreshEntity(zombie);
		});
		boolean shot = false, dead = false;
		for (int i = 0; i < 300 && !dead; i++) {
			ctx.waitTicks(1);
			float health = sp.getServer().computeOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				return p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.zombie.Zombie.class, p.getBoundingBox().inflate(40)).stream().map(net.minecraft.world.entity.LivingEntity::getHealth).findFirst().orElse(0F);
			});
			if (!shot && health < 20) {
				shot = true;
				System.out.println("JABBA spit took " + (20 - health) + " health after " + i + " ticks");
				ctx.takeScreenshot("jolly_43_jabba_spits");
			}
			dead = health <= 0;
		}
		if (!dead) throw new AssertionError("the little Jabba did not kill the zombie, hit=" + shot);
		sp.getServer().runCommand("time set noon");
		clearMobs(sp);
	}

	/** Jabba's inventory, armor and sword. Leaves a tame, armed, grown Jabba standing with the player. */
	private static void jabbaGear(ClientGameTestContext ctx, TestSingleplayerContext sp) {
		var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
		sp.getServer().runOnServer(server -> {
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			var j = (dev.jolly.entity.Jabba) put(p, "jabba", 0, 4, true);
			j.tame(p);
			j.setNoAi(true);
			p.getInventory().clearContent();
			int slot = 9;
			for (var item : new net.minecraft.world.item.Item[] {Items.IRON_HELMET, Items.DIAMOND_CHESTPLATE, Items.GOLDEN_LEGGINGS, Items.NETHERITE_BOOTS, Items.DIAMOND_SWORD, Items.IRON_PICKAXE, Items.IRON_AXE, Items.IRON_SHOVEL})
				p.getInventory().setItem(slot++, new ItemStack(item));
			p.setShiftKeyDown(true);
			j.mobInteract(p, hand);
			p.setShiftKeyDown(false);
		});
		ctx.waitFor(mc -> mc.gui.screen() instanceof dev.jolly.client.JabbaScreen, 100);
		ctx.runOnClient(mc -> { // what shift-clicking every item does
			for (int i = dev.jolly.entity.JabbaMenu.SIZE; i < dev.jolly.entity.JabbaMenu.SIZE + 8; i++)
				mc.gameMode.handleContainerInput(mc.player.containerMenu.containerId, i, 0, net.minecraft.world.inventory.ContainerInput.QUICK_MOVE, mc.player);
		});
		ctx.waitTicks(10);
		ctx.takeScreenshot("jolly_44_jabba_inventory");
		for (var block : new net.minecraft.world.level.block.Block[] {Blocks.DIAMOND_ORE, Blocks.CHERRY_LOG, Blocks.MUD, Blocks.COAL_ORE, Blocks.COAL_ORE}) // the last one on and off again
			ctx.runOnClient(mc -> mc.gameMode.handleInventoryButtonClick(mc.player.containerMenu.containerId, dev.jolly.entity.JabbaMenu.PICK + choice(block)));
		ctx.waitTicks(10);
		ctx.runOnClient(mc -> mc.gui.toastManager().clear());
		ctx.takeScreenshot("jolly_44_jabba_picks");
		String picked = sp.getServer().computeOnServer(server -> {
			var j = jabba(server.getPlayerList().getPlayers().getFirst());
			return java.util.stream.IntStream.range(0, dev.jolly.entity.JabbaJob.CHOICES.size()).filter(j.job::picked).mapToObj(i -> dev.jolly.entity.JabbaJob.CHOICES.get(i).icon().toString()).toList().toString();
		});
		System.out.println("JABBA picked " + picked);
		if (!picked.equals("[Block{minecraft:diamond_ore}, Block{minecraft:cherry_log}, Block{minecraft:mud}]")) throw new AssertionError("wrong blocks picked: " + picked);
		String gear = sp.getServer().computeOnServer(server -> {
			var j = jabba(server.getPlayerList().getPlayers().getFirst());
			return java.util.Arrays.stream(net.minecraft.world.entity.EquipmentSlot.values()).map(j::getItemBySlot).filter(i -> !i.isEmpty()).map(i -> i.getItem().toString()).toList() + " pack " + j.storage.getItems().stream().filter(i -> !i.isEmpty()).toList();
		});
		System.out.println("JABBA wears " + gear);
		for (String item : new String[] {"iron_helmet", "diamond_chestplate", "golden_leggings", "netherite_boots", "diamond_sword", "iron_pickaxe", "iron_axe", "iron_shovel"})
			if (!gear.contains(item)) throw new AssertionError(item + " did not go into Jabba's inventory: " + gear);
		ctx.setScreen(() -> null);
		ctx.waitTicks(20);
		ctx.takeScreenshot("jolly_45_jabba_armor");
		sp.getServer().runOnServer(server -> {
			var j = jabba(server.getPlayerList().getPlayers().getFirst());
			j.setYRot(90);
			j.setYBodyRot(90);
			j.setYHeadRot(90);
		});
		ctx.waitTicks(20);
		ctx.takeScreenshot("jolly_46_jabba_armor_side");

		String problem = sp.getServer().computeOnServer(server -> {
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			var j = jabba(p);
			float before = j.getHealth();
			j.hurtServer(p.level(), p.level().damageSources().mobAttack(j), 10);
			float lost = before - j.getHealth();
			System.out.println("JABBA lost " + lost + " of 10 damage in armor");
			j.setHealth(j.getMaxHealth());
			j.setNoAi(false);
			return lost > 6 || lost <= 0 ? "armor does not protect: " + lost : null;
		});
		if (problem != null) throw new AssertionError(problem);

		sp.getServer().runCommand("time set midnight");
		sp.getServer().runOnServer(server -> {
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			for (int i = 0; i < 3; i++) {
				var zombie = net.minecraft.world.entity.EntityTypes.ZOMBIE.create(p.level(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				zombie.snapTo(p.getX() + 3 - i * 3, p.getY(), p.getZ() + 10, 180, 0);
				p.level().addFreshEntity(zombie);
			}
		});
		int left = 3;
		boolean seen = false;
		for (int i = 0; i < 600 && left > 0; i++) {
			ctx.waitTicks(1);
			left = sp.getServer().computeOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				return (int) p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.zombie.Zombie.class, p.getBoundingBox().inflate(40)).stream().filter(net.minecraft.world.entity.LivingEntity::isAlive).count();
			});
			if (left < 3 && !seen) ctx.takeScreenshot("jolly_47_jabba_sword");
			seen |= left < 3;
		}
		System.out.println("JABBA left " + left + " zombies");
		if (left > 0) throw new AssertionError("Jabba did not fight with his sword: zombies=" + left);
		clearMobs(sp);
		sp.getServer().runCommand("time set noon");
	}

	/** Jabba comes in deserts too, and is there by himself in land nobody has seen yet. */
	private static void jabbaInTheWild(ClientGameTestContext ctx, TestSingleplayerContext sp) {
		for (boolean desert : new boolean[] {true, false}) {
			boolean found = sp.getServer().computeOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				var at = p.level().findClosestBiome3d(b -> desert ? b.is(net.minecraft.world.level.biome.Biomes.DESERT) : b.is(net.minecraft.world.level.biome.Biomes.PLAINS), p.blockPosition().offset(desert ? 0 : 3000, 0, 0), 6400, 64, 64);
				if (at == null) return false;
				p.teleportTo(at.getFirst().getX(), 150, at.getFirst().getZ());
				return true;
			});
			if (!found) throw new AssertionError("no " + (desert ? "desert" : "plains") + " to test in");
			ctx.waitTicks(200);
			sp.getConnection().waitForChunksRender();
			System.out.println("JABBA " + (desert ? "desert" : "plains") + ", animals the new land came with: " + sp.getServer().computeOnServer(server -> {
				var counts = new java.util.TreeMap<String, Integer>();
				for (var e : server.overworld().getAllEntities()) if (e instanceof net.minecraft.world.entity.animal.Animal) counts.merge(e.getType().toShortString(), 1, Integer::sum);
				return counts;
			}));
			var spawned = spawnNaturally(sp, net.minecraft.world.entity.MobCategory.CREATURE);
			System.out.println("JABBA " + (desert ? "desert" : "plains") + " spawns " + spawned);
			if (!spawned.containsKey("jollymod:jabba")) throw new AssertionError("no Jabba in the " + (desert ? "desert" : "plains"));
		}
		clearMobs(sp);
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
					for (int h = 0; h * 8 < eighths; h++) level.setBlockAndUpdate(new net.minecraft.core.BlockPos(x, 200 + h, z), (Math.abs(x) < 5 ? dev.jolly.JollyRegistry.ASPHALT : dev.jolly.JollyRegistry.GRASS_SLOPE).defaultBlockState()
						.setValue(net.minecraft.world.level.block.SnowLayerBlock.LAYERS, Math.min(8, eighths - h * 8)).setValue(dev.jolly.world.SlopeBlock.LINE, x == 0 ? dev.jolly.world.SlopeBlock.Line.YELLOW_Z : dev.jolly.world.SlopeBlock.Line.NONE));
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

	/** Walking over a steep round hill in the overworld without jumping: the feet stay on the surface that is drawn, and the view climbs evenly. */
	private static void slopes(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			var server = sp.getServer();
			server.runCommand("time set 2500");
			int ground = server.computeOnServer(s -> {
				var level = s.overworld();
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				int y = p.getBlockY();
				// 3 blocks up in about 6, and down again
				for (int z = 4; z < 18; z++) for (int x = -4; x <= 4; x++) {
					int eighths = (int) Math.round(3 * Math.pow(Math.sin(Math.PI * (z + 0.5 - 4) / 14), 2) * 8);
					for (int h = 0; h * 8 < eighths; h++) level.setBlockAndUpdate(new net.minecraft.core.BlockPos(x, y + h, z), dev.jolly.JollyRegistry.GRASS_SLOPE.defaultBlockState()
						.setValue(net.minecraft.world.level.block.SnowLayerBlock.LAYERS, Math.min(8, eighths - h * 8)));
				}
				p.teleportTo(level, 0.5, y, 0.5, java.util.Set.of(), 0, 35, true);
				return y;
			});
			ctx.waitTicks(40);
			ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
			ctx.getInput().holdKey(o -> o.keyUp);
			double worst = 0, jerk = 0, top = 0, eye = Double.NaN, last = 0;
			int ticks = 0;
			for (; ticks < 200; ticks++) {
				ctx.waitTick();
				double[] now = ctx.computeOnClient(mc -> {
					var p = mc.player;
					double surface = dev.jolly.world.SlopeBlock.surface(mc.level, p.position());
					if (Double.isNaN(surface)) surface = ground;
					return new double[] {p.getZ(), p.getY(), surface, p.getY() + dev.jolly.client.world.Stride.lag(p, 1)};
				});
				worst = Math.max(worst, Math.abs(now[3] - now[2]));
				top = Math.max(top, now[1] - ground);
				if (!Double.isNaN(eye)) jerk = Math.max(jerk, Math.abs(now[3] - eye) / Math.max(1, (now[0] - last) / 0.22)); // the client may have done two ticks
				last = now[0];
				eye = now[3];
				if (ticks % 8 == 0) System.out.printf(java.util.Locale.ROOT, "SLOPES z %.2f feet %.2f surface %.2f view %.2f%n", now[0], now[1] - ground, now[2] - ground, now[3] - ground);
				if (ticks == 32) ctx.takeScreenshot("slopes_up");
				if (now[0] > 19) break;
			}
			ctx.getInput().releaseKey(o -> o.keyUp);
			System.out.printf(java.util.Locale.ROOT, "SLOPES over the hill in %d ticks, top %.2f, view at most %.2f off the surface, moving %.2f in a tick%n", ticks, top, worst, jerk);
			// jumping on it, on the spot and running: the view goes up and down with the feet and is not held to the ground
			double pulled = 0, high = 0;
			for (boolean run : new boolean[] {false, true}) {
				server.runCommand("tp @p 0.5 " + (ground + 1) + " 6.5 0 20");
				ctx.waitTicks(15);
				ctx.getInput().holdKey(o -> o.keyJump);
				if (run) ctx.getInput().holdKey(o -> o.keyUp);
				for (int i = 0; i < 40; i++) {
					ctx.waitTick();
					double[] now = ctx.computeOnClient(mc -> new double[] {mc.player.onGround() ? 0 : dev.jolly.client.world.Stride.lag(mc.player, 1), mc.player.getY() - dev.jolly.world.SlopeBlock.surface(mc.level, mc.player.position())});
					pulled = Math.min(pulled, now[0]);
					if (now[1] > high) high = now[1];
				}
				ctx.getInput().releaseKey(o -> o.keyJump);
				if (run) ctx.getInput().releaseKey(o -> o.keyUp);
			}
			System.out.printf(java.util.Locale.ROOT, "SLOPES jumps %.2f high, view at most %.2f under the feet%n", high, -pulled);
			if (high < 1 || pulled < -0.2) throw new AssertionError("A jump on a slope is pulled down");
			// a garage and a gas station on a field of wheat and tall grass leave no seeds lying about
			int seeds = server.computeOnServer(s -> {
				var level = s.overworld();
				for (int x = 28; x < 84; x++) for (int z = -3; z < 24; z++) {
					var at = new net.minecraft.core.BlockPos(x, ground, z);
					if (x % 2 == 0) level.setBlock(at.below(), Blocks.FARMLAND.defaultBlockState(), 2);
					level.setBlock(at, x % 2 == 0 ? Blocks.WHEAT.defaultBlockState().setValue(net.minecraft.world.level.block.CropBlock.AGE, 7) : Blocks.SHORT_GRASS.defaultBlockState(), 2);
				}
				dev.jolly.feature.Roadside.build(level, new net.minecraft.core.BlockPos(32, ground, 1), dev.jolly.feature.Roadside.Kind.GARAGE);
				dev.jolly.feature.Roadside.build(level, new net.minecraft.core.BlockPos(56, ground, 1), dev.jolly.feature.Roadside.Kind.GAS_STATION);
				return 0;
			});
			ctx.waitTicks(30);
			seeds = server.computeOnServer(s -> s.overworld().getEntities(net.minecraft.world.entity.EntityTypes.ITEM, e -> true).size());
			System.out.println("SLOPES items lying about after building shops on a field: " + seeds);
			if (seeds > 0) throw new AssertionError("Building shops leaves " + seeds + " items lying about");
			// five punches pick a car up, quick or slow
			for (int gap : new int[] {4, 25}) {
				int car = server.computeOnServer(s -> {
					s.getPlayerList().getPlayers().getFirst().setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
					return putCar(s.overworld(), dev.jolly.entity.Car.Kind.MUSTANG, -8.5, ground, 0.5, 0).getId();
				});
				ctx.waitTicks(5);
				int hits = 0;
				while (hits < 20 && server.computeOnServer(s -> s.overworld().getEntity(car) != null)) {
					server.runOnServer(s -> s.getPlayerList().getPlayers().getFirst().attack(s.overworld().getEntity(car)));
					hits++;
					ctx.waitTicks(gap);
				}
				int items = server.computeOnServer(s -> {
					var all = s.overworld().getEntities(net.minecraft.world.entity.EntityTypes.ITEM, e -> true);
					all.forEach(net.minecraft.world.entity.Entity::discard);
					return all.size();
				});
				System.out.println("SLOPES picked a car up with " + hits + " punches, " + items + " item");
				if (hits != 5 || items != 1) throw new AssertionError(hits + " punches to pick a car up, " + items + " items");
			}
			server.runCommand("tp @p 2.5 " + (ground + 1) + " 5.5 60 40");
			ctx.waitTicks(20);
			ctx.takeScreenshot("slopes_outline_a");
			server.runCommand("tp @p 0.5 " + (ground + 3) + " 11.5 180 50");
			ctx.waitTicks(20);
			ctx.takeScreenshot("slopes_outline_b");
			if (ticks >= 200 || top < 2.5) throw new AssertionError("The hill stops who walks up it");
			if (worst > 0.15 || jerk > 0.22) throw new AssertionError("The hill is walked on as steps");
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

	/** The overworld's land: a map of its heights, how much of it is level, and shops and garages beside the roads. */
	private static void land(ClientGameTestContext ctx, String seed) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
			s.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
			s.setSeed(seed);
		}).create()) {
			var server = sp.getServer();
			server.runCommand("gamerule advance_time false");
			server.runCommand("time set 2500");
			server.runCommand("gamemode spectator @p");
			ctx.runOnClient(mc -> mc.options.renderDistance().set(18));
			if (!server.computeOnServer(s -> ((net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator) s.overworld().getChunkSource().getGenerator()).generatorSettings().getRegisteredName()).equals("jollymod:land"))
				throw new AssertionError("A new world does not get the new land");
			int step = 6, size = 340;
			int[] high = new int[3];
			double level = server.computeOnServer(s -> {
				var source = s.overworld().getChunkSource();
				int[][] y = new int[size][size];
				long start = System.nanoTime();
				java.util.stream.IntStream.range(0, size).parallel().forEach(i -> {
					for (int j = 0; j < size; j++) y[i][j] = source.getGenerator().getBaseHeight((i - size / 2) * step, (j - size / 2) * step, net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR_WG, s.overworld(), source.randomState());
				});
				System.out.println("LAND " + size * size + " heights in " + (System.nanoTime() - start) / 1_000_000 + " ms");
				var map = new java.awt.image.BufferedImage(size, size, java.awt.image.BufferedImage.TYPE_INT_RGB);
				var roads = dev.jolly.world.Roads.of(s.overworld());
				int dry = 0, flat = 0;
				for (int i = 0; i < size; i++) for (int j = 0; j < size; j++) {
					int h = y[i][j], x = (i - size / 2) * step, z = (j - size / 2) * step;
					int c = h < 63 ? 0x203060 + Math.max(0, h - 30) * 3 : java.awt.Color.HSBtoRGB(Math.max(0, 0.33F - (h - 63) / 250F), 0.5F, Math.min(1, 0.4F + (h - 63) / 120F));
					map.setRGB(i, j, roads.away(x, z) < 5 ? 0 : c);
					if (h < 63 || i == 0 || j == 0) continue;
					dry++;
					if (Math.abs(h - y[i - 1][j]) <= 1 && Math.abs(h - y[i][j - 1]) <= 1) flat++;
				}
				// where the most of it stands up like the middle of a town
				for (int i = 20; i < size - 20; i += 5) for (int j = 20; j < size - 20; j += 5) {
					int sum = 0;
					for (int a = -18; a <= 18; a += 2) for (int b = -18; b <= 18; b += 2) if (y[i + a][j + b] > 90) sum++;
					if (sum > high[0]) {
						high[0] = sum;
						high[1] = (i - size / 2) * step;
						high[2] = (j - size / 2) * step;
					}
				}
				try {
					javax.imageio.ImageIO.write(map, "png", new java.io.File("land.png"));
				} catch (java.io.IOException e) {
					throw new java.io.UncheckedIOException(e);
				}
				return (double) flat / dry;
			});
			System.out.printf("LAND %.0f%% of the dry land is level, the densest town is %d at %d %d%n", level * 100, high[0], high[1], high[2]);
			server.runCommand(String.format("tp @p %d %d %d 0 22", high[1], 175, high[2] - 170));
			ctx.waitTicks(260);
			ctx.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(false));
			ctx.takeScreenshot("land_towers");
			server.runCommand(String.format("tp @p %d %d %d 0 70", high[1], 270, high[2] - 40));
			ctx.waitTicks(40);
			ctx.takeScreenshot("land_above");
			server.runCommand("gamemode creative @p"); // and from the ground, on a level spot
			server.runCommand(String.format("execute positioned %d 0 %d run spreadplayers ~ ~ 0 8 under 82 false @p", high[1], high[2] - 90));
			server.runCommand("execute as @p at @s run tp @s ~ ~ ~ 0 -12");
			ctx.waitTicks(40);
			ctx.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(false));
			ctx.takeScreenshot("land_street");
			server.runCommand("gamemode spectator @p");
			ctx.runOnClient(mc -> mc.options.renderDistance().set(9));
			if (level < 0.5) throw new AssertionError("Too little level land");
			// along a road, with everything the mod puts there
			int before = 0, shots = 0, last = before;
			for (int x = -900; x <= 900 && shots < 4; x += 100) {
				int at = x;
				double[] place = server.computeOnServer(s -> {
					var roads = dev.jolly.world.Roads.of(s.overworld());
					return new double[] {roads.centre(false, 0, at), roads.height(false, 0, at)};
				});
				server.runCommand(String.format(java.util.Locale.ROOT, "tp @p %d %.1f %.1f -90 30", x, place[1] + 25, place[0]));
				ctx.waitTicks(50);
				if (dev.jolly.feature.Roadside.built == last) continue;
				last = dev.jolly.feature.Roadside.built;
				var shop = dev.jolly.feature.Roadside.lastBuilt;
				server.runCommand(String.format("tp @p %d %d %d 160 22", shop.getX() + 22, shop.getY() + 12, shop.getZ() + 42));
				ctx.waitTicks(50);
				ctx.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(false));
				ctx.takeScreenshot("land_shop_" + shots++);
			}
			System.out.println("LAND " + (last - before) + " shops and garages beside the road");
			if (last - before < 2) throw new AssertionError("Hardly any shops beside the road");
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
					var hole = dev.jolly.feature.Theft.world(w.position(), w.getYRot(), new net.minecraft.world.phys.Vec3(1.75, 1.5, -0.35));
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

	/** Attack with a raised shield bashes, while sneaking it throws the shield: to three enemies and back into the same hand, and it never gets lost. */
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

	private static void shield(ClientGameTestContext ctx) {
		net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave save;
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			var server = sp.getServer();
			server.runCommand("forceload add 85 85 115 125");
			ctx.waitTicks(40);
			for (String c : List.of("gamerule send_command_feedback false", "gamerule spawn_mobs false", "difficulty normal", "gamemode survival @a", "time set noon", "gamerule advance_time false",
				"fill 85 100 85 115 100 125 stone", "fill 85 101 85 115 108 125 air", "tp @a 100.5 101 100.5 0 0", "effect give @a night_vision infinite 0 true", "effect give @a slow_falling infinite 0 true",
				"item replace entity @a weapon.offhand with shield[base_color=red,banner_patterns=[{pattern:\"minecraft:creeper\",color:\"black\"}]]")) server.runCommand(c);
			ctx.waitTicks(40);
			var wrong = new StringBuilder();
			for (String what : List.of("bash", "throw", "pet", "wall", "away", "full")) {
				boolean bash = what.equals("bash");
				server.runCommand("tp @a 100.5 101 100.5 0 0");
				server.runOnServer(s -> {
					ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
					p.setHealth(20);
					double[][] at = switch (what) {
						case "bash" -> new double[][]{{100.5, 103}, {100.5, 98}};
						case "throw" -> new double[][]{{100.5, 107}, {104.5, 110}, {99.5, 113}, {104.5, 115}};
						default -> new double[0][];
					};
					for (double[] a : at) {
						var z = net.minecraft.world.entity.EntityTypes.HUSK.create(p.level(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
						z.setNoAi(!bash);
						z.setPos(a[0], 101, a[1]);
						p.level().addFreshEntity(z);
					}
					if (what.equals("pet")) {
						var w = net.minecraft.world.entity.EntityTypes.WOLF.create(p.level(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
						w.setNoAi(true);
						w.tame(p);
						w.setPos(100.5, 101, 106);
						w.setHealth(40);
						p.level().addFreshEntity(w);
					}
				});
				if (what.equals("wall")) server.runCommand("fill 95 101 106 105 105 106 oak_planks");
				if (!bash) ctx.getInput().holdKey(o -> o.keyShift);
				ctx.getInput().holdKey(o -> o.keyUse);
				ctx.waitTicks(9);
				if (bash) ctx.takeScreenshot("shield_up");
				ctx.getInput().pressKey(o -> o.keyAttack);
				ctx.waitTick();
				boolean flew = server.computeOnServer(s -> !s.getPlayerList().getPlayers().getFirst().level().getEntities(dev.jolly.JollyRegistry.SHIELD, e -> true).isEmpty());
				if (what.equals("away")) {
					ctx.waitTicks(3);
					server.runCommand("execute in minecraft:the_nether run tp @a 0 200 0");
				}
				if (what.equals("full")) {
					ctx.waitTicks(2);
					server.runOnServer(s -> {
						ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
						for (int i = 0; i < 36; i++) p.getInventory().setItem(i, new net.minecraft.world.item.ItemStack(Items.STICK, 64));
						p.getInventory().setItem(40, new net.minecraft.world.item.ItemStack(Items.STICK, 64));
					});
				}
				for (int i = 0; i < 8; i++) {
					if (bash || what.equals("throw")) ctx.takeScreenshot("shield_" + what + i);
					ctx.waitTick();
				}
				ctx.getInput().releaseKey(o -> o.keyUse);
				ctx.getInput().releaseKey(o -> o.keyShift);
				ctx.waitTicks(bash ? 2 : what.equals("away") ? 40 : 60);
				String got = server.computeOnServer(s -> {
					ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
					var mobs = p.level().getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, p.getBoundingBox().inflate(40), m -> m != p);
					mobs.sort(java.util.Comparator.comparingInt(net.minecraft.world.entity.Entity::getId));
					var out = new StringBuilder();
					for (var m : mobs) out.append(Math.round(m.getHealth())).append(m.getZ() > 104 || !bash ? " " : "(near) ");
					var hand = p.getOffhandItem();
					boolean lies = !p.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, p.getBoundingBox().inflate(4), i -> i.getItem().is(Items.SHIELD)).isEmpty();
					out.append(hand.is(Items.SHIELD) && hand.has(net.minecraft.core.component.DataComponents.BASE_COLOR) ? "in hand" : lies ? "on the ground" : "GONE").append(' ').append(countShields(p)).append(" worn ").append(hand.getDamageValue());
					mobs.forEach(net.minecraft.world.entity.Entity::discard);
					return out.toString();
				});
				String want = switch (what) {
					case "bash" -> "17 20(near) in hand 1 worn 1";
					case "throw" -> "13 13 20 13 in hand 1 worn 4";
					case "pet" -> "40 in hand 1 worn 4";
					case "full" -> "on the ground 0 worn 0";
					default -> "in hand 1 worn 4";
				};
				boolean good = got.equals(want) && flew != bash;
				System.out.println("SHIELD " + what + ": " + got + ", flew " + flew + (good ? "" : " WRONG, not " + want));
				if (!good) wrong.append(what).append(": ").append(got).append("; ");
				if (what.equals("wall")) server.runCommand("fill 95 101 106 105 105 106 air");
				if (what.equals("away")) {
					server.runCommand("execute in minecraft:overworld run tp @a 100.5 101 100.5 0 0");
					ctx.waitTicks(40);
				}
			}
			// who dies while it flies finds it on the ground, and who leaves the game has it back
			for (String what : List.of("dead", "quit")) {
				server.runCommand("kill @e[type=item]");
				server.runCommand("tp @a 100.5 101 100.5 0 0");
				server.runCommand("clear @a");
				server.runCommand("item replace entity @a weapon.offhand with shield");
				ctx.waitTicks(20);
				ctx.getInput().holdKey(o -> o.keyShift);
				ctx.getInput().holdKey(o -> o.keyUse);
				ctx.waitTicks(9);
				ctx.getInput().pressKey(o -> o.keyAttack);
				ctx.waitTicks(4);
				if (server.computeOnServer(s -> countShields(s.getPlayerList().getPlayers().getFirst())) != 0) wrong.append(what).append(": not thrown; ");
				ctx.getInput().releaseKey(o -> o.keyUse);
				ctx.getInput().releaseKey(o -> o.keyShift);
				if (what.equals("quit")) break;
				server.runCommand("gamerule immediate_respawn true");
				server.runCommand("kill @a");
				ctx.waitTicks(40);
				int lying = server.computeOnServer(s -> s.overworld().getEntities(net.minecraft.world.entity.EntityTypes.ITEM, i -> i.getItem().is(Items.SHIELD)).size());
				int held = server.computeOnServer(s -> countShields(s.getPlayerList().getPlayers().getFirst()));
				System.out.println("SHIELD dead: lying " + lying + ", held " + held);
				if (lying + held != 1) wrong.append("dead: ").append(lying).append(' ').append(held).append("; ");
			}
			if (!wrong.isEmpty()) throw new AssertionError(wrong.toString());
			save = sp.getWorldSave();
		}
		try (TestSingleplayerContext sp = save.open()) {
			int held = sp.getServer().computeOnServer(s -> countShields(s.getPlayerList().getPlayers().getFirst()));
			System.out.println("SHIELD quit: held " + held);
			if (held != 1) throw new AssertionError("quit: " + held);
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
		var names = all.subList(7, all.size());
		var hostile = names.subList(9, names.size());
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
					if (kind.equals("attack") && !hostile.contains(name) && !name.equals("grizzly_bear")) continue;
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
			var fighters = new java.util.ArrayList<>(hostile);
			fighters.add("grizzly_bear"); // once somebody hits it
			for (String name : fighters) {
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

	/** Every biome of the mod is found not too far away: above ground (0) or in the caves (1). */
	private static void biomes(ClientGameTestContext ctx, int kind) {
		String[] names = kind == 0 ? new String[] {"redwood_forest", "lavender_fields", "glow_grove", "ash_wastes", "tropics", "frost_spires"}
			: new String[] {"mushroom_caverns", "crystal_caverns", "frozen_caverns", "magma_caverns", "glowworm_grotto"};
		try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
			s.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
			s.setSeed("jolly");
		}).create()) {
			var server = sp.getServer();
			server.runCommand("gamerule advance_time false");
			server.runCommand("time set 2500");
			server.runCommand("gamemode spectator @p");
			ctx.runOnClient(mc -> mc.options.renderDistance().set(12));
			java.util.Map<String, int[]> views = server.computeOnServer(s -> {
				var source = s.overworld().getChunkSource();
				var generator = source.getGenerator();
				var biomes = generator.getBiomeSource().createCachingResolver(source.randomState());
				java.util.Map<String, int[]> found = new java.util.TreeMap<>();
				java.util.Map<String, Integer> all = new java.util.TreeMap<>();
				int total = 0;
				for (int r = 0; r < 60; r++) for (int i = -r; i <= r; i++) for (int j = -r; j <= r; j++) { // from the middle outwards
					if (Math.max(Math.abs(i), Math.abs(j)) != r) continue;
					if (kind == 0) {
						String name = biomes.getNoiseBiome(i * 12, 20, j * 12).unwrapKey().orElseThrow().identifier().getPath();
						all.merge(name, 1, Integer::sum);
						total++;
						// well inside it
						boolean inside = true;
						for (int d = 0; d < 4; d++) inside &= biomes.getNoiseBiome(i * 12 + (d < 2 ? 14 : -14), 20, j * 12 + (d % 2 == 0 ? 14 : -14)).unwrapKey().orElseThrow().identifier().getPath().equals(name);
						if (inside && !found.containsKey(name)) found.put(name, new int[] {i * 48, generator.getBaseHeight(i * 48, j * 48 + 25, net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG, s.overworld(), source.randomState()) + 16, j * 48 + 25, 180, 18});
					} else if (r < 14) {
						for (var hall : dev.jolly.world.CaveFunction.plan(i, j, (x, z) -> generator.getBaseHeight(x, z, net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR_WG, s.overworld(), source.randomState())).halls()) {
							if (hall.pit() > 0 || hall.wide() < 22) continue;
							String name = biomes.getNoiseBiome((int) hall.x() / 4, (int) (hall.floor() + 5) / 4, (int) hall.z() / 4).unwrapKey().orElseThrow().identifier().getPath();
							all.merge(name, 1, Integer::sum);
							total++;
							if (found.containsKey(name)) continue;
							for (int side = 0; side < 8; side++) { // a spot by the wall with air on the way to the middle
								double a = side * Math.PI / 4;
								int y = (int) (hall.floor() + hall.tall() * 0.35F);
								boolean clear = true;
								for (float far = 0; far < 0.8F; far += 0.1F) clear &= generator.getBaseColumn((int) (hall.x() + Math.cos(a) * hall.wide() * far), (int) (hall.z() + Math.sin(a) * hall.wide() * far), s.overworld(), source.randomState()).getBlock(y).isAir();
								if (!clear) continue;
								found.put(name, new int[] {(int) (hall.x() + Math.cos(a) * hall.wide() * 0.7F), y, (int) (hall.z() + Math.sin(a) * hall.wide() * 0.7F), 90 + side * 45, 10});
								break;
							}
						}
					}
				}
				int of = total;
				all.forEach((name, n) -> System.out.printf("BIOMES %s %.1f%%%n", name, 100.0 * n / of));
				return found;
			});
			for (String name : names) {
				int[] v = views.get(name);
				if (v == null) throw new AssertionError("No " + name + " anywhere near");
				server.runCommand(String.format("tp @p %d %d %d %d %d", v[0], v[1], v[2], v[3], v[4]));
				ctx.waitTicks(kind == 0 ? 130 : 100);
				ctx.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(false));
				ctx.takeScreenshot("biome_" + name);
				if (kind == 0) {
					System.out.println("BIOMES lives in " + name + ": " + server.computeOnServer(s -> {
						java.util.Map<String, Integer> who = new java.util.TreeMap<>();
						for (var e : s.overworld().getAllEntities()) if (e instanceof net.minecraft.world.entity.Mob && s.overworld().getBiome(e.blockPosition()).is(dev.jolly.JollyMod.id(name))) who.merge(e.getType().toShortString(), 1, Integer::sum);
						return who;
					}));
					continue;
				}
				server.runCommand("effect give @p night_vision infinite 0 true");
				ctx.waitTicks(10);
				ctx.takeScreenshot("biome_" + name + "_lit");
				server.runCommand("effect clear @p");
				server.runCommand("gamemode creative @p"); // nothing comes to a spectator
				ctx.waitTicks(160);
				System.out.println("BIOMES lives in " + name + ": " + server.computeOnServer(s -> {
					java.util.Map<String, Integer> who = new java.util.TreeMap<>();
					for (var e : s.overworld().getAllEntities()) if (e instanceof net.minecraft.world.entity.Mob) who.merge(e.getType().toShortString(), 1, Integer::sum);
					return who;
				}));
				server.runCommand("kill @e[type=!player]");
				server.runCommand("gamemode spectator @p");
			}
		}
	}

	/** The caves are big, hang together and can be walked into from the surface; no road falls into one. */
	private static void caves(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
			s.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
			s.setSeed("jolly");
		}).create()) {
			var server = sp.getServer();
			server.runCommand("gamerule advance_time false");
			server.runCommand("time set 2500");
			server.runCommand("gamemode spectator @p");
			server.runCommand("effect give @p night_vision infinite 0 true");
			int size = 280, low = -60, tall = 170, step = 2; // a block of land 560 blocks wide, every other block of it
			java.util.List<int[]> views = server.computeOnServer(s -> {
				var source = s.overworld().getChunkSource();
				var generator = source.getGenerator();
				var middle = s.overworld().getRespawnData().pos();
				int mx = middle.getX(), mz = middle.getZ();
				byte[] open = new byte[size * size * tall]; // 0 rock, 1 air, 2 water or lava, 3 reached from above
				long start = System.nanoTime();
				java.util.stream.IntStream.range(0, size).parallel().forEach(i -> {
					for (int j = 0; j < size; j++) {
						var column = generator.getBaseColumn(mx + (i - size / 2) * step, mz + (j - size / 2) * step, s.overworld(), source.randomState());
						for (int y = 0; y < tall; y++) {
							var state = column.getBlock(low + y);
							open[(i * size + j) * tall + y] = (byte) (state.isAir() ? 1 : state.getFluidState().isEmpty() ? 0 : 2);
						}
					}
				});
				System.out.println("CAVES looked at in " + (System.nanoTime() - start) / 1_000_000 + " ms");
				var queue = new it.unimi.dsi.fastutil.ints.IntArrayFIFOQueue();
				for (int c = 0; c < size * size; c++) if (open[c * tall + tall - 1] == 1) {
					open[c * tall + tall - 1] = 3;
					queue.enqueue(c * tall + tall - 1);
				}
				while (!queue.isEmpty()) {
					int at = queue.dequeueInt(), y = at % tall, j = at / tall % size, i = at / tall / size;
					for (int d = 0; d < 6; d++) {
						int a = i + (d == 0 ? 1 : d == 1 ? -1 : 0), b = j + (d == 2 ? 1 : d == 3 ? -1 : 0), c = y + (d == 4 ? 1 : d == 5 ? -1 : 0);
						if (a < 0 || b < 0 || c < 0 || a >= size || b >= size || c >= tall) continue;
						int n = (a * size + b) * tall + c;
						if (open[n] != 1) continue;
						open[n] = 3;
						queue.enqueue(n);
					}
				}
				long rock = 0, air = 0, wet = 0, reached = 0;
				for (int c = 0; c < size * size; c++) for (int y = 0; y < 100; y++) { // up to y = 40, under all land
					byte o = open[c * tall + y];
					rock++;
					if (o == 1 || o == 3) air++;
					if (o == 2) wet++;
					if (o == 3) reached++;
				}
				System.out.printf("CAVES %.1f%% of the rock is open, %.1f%% under water or lava, %.0f%% of the open part can be reached from the grass%n", 100.0 * air / rock, 100.0 * wet / rock, 100.0 * reached / air);
				int[] slices = {-43, -16, 24, 50};
				var map = new java.awt.image.BufferedImage(size * 2, size * 2 + tall * 2, java.awt.image.BufferedImage.TYPE_INT_RGB);
				int[] colours = {0x404048, 0xc04040, 0x3060d0, 0xe8e0c0};
				for (int k = 0; k < 4; k++) for (int i = 0; i < size; i++) for (int j = 0; j < size; j++) map.setRGB(i + k % 2 * size, j + k / 2 * size, colours[open[(i * size + j) * tall + slices[k] - low]]);
				for (int k = 0; k < 4; k++) for (int i = 0; i < size; i++) for (int y = 0; y < tall; y++)
					map.setRGB(i + k % 2 * size, size * 2 + k / 2 * tall + tall - 1 - y, colours[open[(i * size + size * (k + 1) / 5) * tall + y]]);
				try {
					javax.imageio.ImageIO.write(map, "png", new java.io.File("caves.png"));
				} catch (java.io.IOException e) {
					throw new java.io.UncheckedIOException(e);
				}
				if (air < rock * 0.06) throw new AssertionError("The caves are small");
				if (reached < air * 0.8) throw new AssertionError("Much of the caves cannot be reached");
				// one of each: the widest hall of each storey, a pit, a way out
				java.util.List<int[]> places = new java.util.ArrayList<>();
				dev.jolly.world.CaveFunction.Hall[] best = new dev.jolly.world.CaveFunction.Hall[4];
				int ways = 0;
				for (int i = mx / 112 - 4; i < mx / 112 + 4; i++) for (int j = mz / 112 - 4; j < mz / 112 + 4; j++) {
					var cell = dev.jolly.world.CaveFunction.plan(i, j, (x, z) -> generator.getBaseHeight(x, z, net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR_WG, s.overworld(), source.randomState()));
					for (var hall : cell.halls()) {
						int kind = hall.pit() > 0 ? 3 : hall.storey();
						if (best[kind] == null || hall.wide() * hall.tall() > best[kind].wide() * best[kind].tall()) best[kind] = hall;
					}
					for (var tunnel : cell.tunnels()) if (tunnel.mouth()) {
						if (ways++ > 1) continue;
						double dx = (tunnel.x1() - tunnel.x0()) / 108, dz = (tunnel.z1() - tunnel.z0()) / 108;
						places.add(new int[] {(int) (tunnel.x1() + dx * 20), (int) tunnel.y1() + 9, (int) (tunnel.z1() + dz * 20), (int) Math.toDegrees(Math.atan2(dx, -dz)), 28});
						places.add(new int[] {(int) (tunnel.x1() - dx * 35), (int) (tunnel.y1() - (tunnel.y1() - tunnel.y0()) * 35 / 108) + 4, (int) (tunnel.z1() - dz * 35), (int) Math.toDegrees(Math.atan2(dx, -dz)) + 180, -15});
					}
				}
				System.out.println("CAVES " + ways + " ways out in 64 cells");
				if (ways < 12) throw new AssertionError("Hardly any way into the caves");
				for (var hall : best) places.add(new int[] {(int) (hall.x() + hall.wide() * 0.7F), (int) (hall.floor() + hall.tall() * 0.45F), (int) hall.z(), 90, hall.pit() > 0 ? 55 : 15});
				return places;
			});
			for (int i = 0; i < views.size(); i++) {
				int[] v = views.get(i);
				server.runCommand(String.format("tp @p %d %d %d %d %d", v[0], v[1], v[2], v[3], v[4]));
				ctx.waitTicks(i < 4 ? 80 : 60);
				ctx.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(false));
				ctx.takeScreenshot("caves_" + i);
			}
		}
	}

	/** Follows roads over the sea and past villages: asphalt everywhere, and nothing and no water in the way. */
	private static void endlessRoads(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
			s.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
			s.setSeed("jolly");
		}).create()) {
			var server = sp.getServer();
			server.runCommand("time set 2500");
			server.runCommand("gamemode spectator @p");
			// the stretches between two crossings: three on end over the sea, and the nearest that swing out around something
			List<int[]> stretches = new java.util.ArrayList<>(List.of(new int[] {0, -1}, new int[] {0, 0}, new int[] {0, 1}));
			stretches.addAll(server.computeOnServer(s -> {
				var roads = dev.jolly.world.Roads.of(s.overworld());
				List<int[]> out = new java.util.ArrayList<>();
				int all = 0, swing = 0;
				long start = System.nanoTime();
				for (int k = -6; k <= 6; k++) for (int j = -6; j <= 6; j++) {
					all++;
					if (Math.abs(roads.bend(true, k, j)) <= 45) continue;
					swing++;
					if (out.size() < 3) out.add(new int[] {k, j});
				}
				System.out.println("ENDLESS " + swing + " of " + all + " stretches swing out, worked out in " + (System.nanoTime() - start) / 1_000_000 + " ms");
				return out;
			}));
			int bad = 0, shot = 0;
			for (int[] at : stretches) {
				String found = server.computeOnServer(s -> {
					var level = s.overworld();
					var roads = dev.jolly.world.Roads.of(level);
					int from = (int) roads.line(false, at[1]), to = (int) roads.line(false, at[1] + 1), gaps = 0, blocked = 0, wet = 0, over = 0;
					String first = "";
					java.util.Set<net.minecraft.world.level.levelgen.structure.StructureStart> near = new java.util.HashSet<>();
					for (int z = from; z < to; z++) for (int d = -3; d <= 3; d += 3) {
						int x = (int) Math.floor(roads.centre(true, at[0], z + 0.5) + d), y = Math.floorDiv((int) Math.round(roads.height(true, at[0], z + 0.5) * 8) - 1, 8);
						var pos = new net.minecraft.core.BlockPos(x, y, z);
						if (!level.getBlockState(pos).is(dev.jolly.JollyRegistry.ASPHALT)) {
							gaps++;
							if (first.isEmpty()) first = pos.toShortString() + " is " + level.getBlockState(pos);
						}
						for (int h = 1; h <= 4; h++) {
							var state = level.getBlockState(pos.above(h));
							if (!state.getFluidState().isEmpty()) wet++;
							else if (!state.getCollisionShape(level, pos.above(h)).isEmpty() && !state.is(net.minecraft.tags.BlockTags.LEAVES)) {
								blocked++;
								if (first.isEmpty()) first = pos.above(h).toShortString() + " is " + state;
							}
						}
						if (level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR, x + 12, z) < 60) over++;
						near.addAll(level.structureManager().startsForStructure(net.minecraft.world.level.ChunkPos.containing(pos).x(), net.minecraft.world.level.ChunkPos.containing(pos).z(), t -> t.step() == net.minecraft.world.level.levelgen.GenerationStep.Decoration.SURFACE_STRUCTURES));
						for (var start : near) for (var piece : start.getPieces()) if (piece.getBoundingBox().isInside(pos.above(2))) blocked++;
					}
					return String.format("road %d stretch %d bend %.0f: %d gaps, %d blocked, %d wet, %d of %d over water, near %s %s", at[0], at[1], roads.bend(true, at[0], at[1]), gaps, blocked, wet, over, (to - from) * 3,
						near.stream().map(t -> t.getStructure().getClass().getSimpleName()).toList(), first);
				});
				System.out.println("ENDLESS " + found);
				if (!found.contains(" 0 gaps, 0 blocked, 0 wet")) bad++;
				double[] look = server.computeOnServer(s -> {
					var roads = dev.jolly.world.Roads.of(s.overworld());
					double z = roads.line(false, at[1]) + 150;
					return new double[] {roads.centre(true, at[0], z), roads.height(true, at[0], z) + 28, z};
				});
				server.runCommand(String.format(java.util.Locale.ROOT, "tp @p %.1f %.1f %.1f 0 25", look[0], look[1], look[2]));
				ctx.waitTicks(80);
				ctx.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(false));
				ctx.takeScreenshot("endless_" + shot++);
			}
			if (bad > 0) throw new AssertionError(bad + " stretches of road can't be driven");
		}
	}

	/** The crossing the road test looks at: the numbers of the roads along z and along x. */
	private static final int[] SITE = new int[2];

	/** Roads in a new world, the villagers that drive on them, a road rager, the police, and blood. */
	private static void roads(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
			s.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
			s.setSeed("jolly");
		}).create()) {
			var server = sp.getServer();
			server.runCommand("gamerule advance_time false");
			server.runCommand("time set 2500");
			ctx.runOnClient(mc -> mc.options.renderDistance().set(9));
			// how the land and the road compare along one road, and its steepest place
			server.runOnServer(s -> {
				var roads = dev.jolly.world.Roads.of(s.overworld());
				var source = s.overworld().getChunkSource();
				double best = -1;
				for (int k = -3; k <= 3; k++) for (int j = -3; j <= 3; j++) {
					double x = roads.line(true, k), z = roads.line(false, j), low = 999, high = 0;
					int dry = 0;
					for (int d = -240; d <= 240; d += 40) {
						if (source.getGenerator().getBaseHeight((int) x, (int) z + d, net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR_WG, s.overworld(), source.randomState()) > 63) dry++;
						if (source.getGenerator().getBaseHeight((int) x + d, (int) z, net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR_WG, s.overworld(), source.randomState()) > 63) dry++;
						low = Math.min(low, roads.height(true, k, z + d));
						high = Math.max(high, roads.height(true, k, z + d));
					}
					if (dry * 10 + high - low > best) {
						best = dry * 10 + high - low;
						SITE[0] = k;
						SITE[1] = j;
					}
				}
				System.out.println("ROADS site " + SITE[0] + " " + SITE[1] + " score " + best);
			});
			System.out.println("ROADS " + server.computeOnServer(s -> {
				var roads = dev.jolly.world.Roads.of(s.overworld());
				double steep = 0, low = 999, high = 0;
				long start = System.nanoTime();
				for (int i = -1500; i < 1500; i++) {
					double h = roads.height(true, SITE[0], i), g = Math.abs(roads.height(true, SITE[0], i + 1) - h);
					steep = Math.max(steep, g);
					low = Math.min(low, h);
					high = Math.max(high, h);
				}
				return String.format("3000 blocks in %d ms, heights %.1f to %.1f, steepest %.2f; crossing at %.1f %.1f, both %.2f and %.2f", (System.nanoTime() - start) / 1_000_000, low, high, steep,
					roads.line(true, SITE[0]), roads.line(false, SITE[1]), roads.height(true, SITE[0], roads.line(false, SITE[1])), roads.height(false, SITE[1], roads.line(true, SITE[0])));
			}));
			server.runCommand("gamemode spectator @p");
			for (int i = 0; i < 6; i++) {
				int at = i * 110 - 240;
				double[] pos = server.computeOnServer(s -> {
					var roads = dev.jolly.world.Roads.of(s.overworld());
					double z = roads.line(false, SITE[1]) + at;
					return new double[] {roads.centre(true, SITE[0], z), roads.height(true, SITE[0], z), z};
				});
				server.runCommand(String.format(java.util.Locale.ROOT, "tp @p %.1f %.1f %.1f 0 %d", pos[0] + (i % 2 == 0 ? 0 : 14), pos[1] + (i % 2 == 0 ? 5 : 22), pos[2], i % 2 == 0 ? 12 : 35));
				ctx.waitTicks(i == 0 ? 160 : 90);
				ctx.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(false));
				ctx.takeScreenshot("roads_" + i);
			}
			// traffic comes by itself
			server.runCommand("gamemode creative @p");
			double[] cross = server.computeOnServer(s -> {
				var roads = dev.jolly.world.Roads.of(s.overworld());
				double x = roads.line(true, SITE[0]), z = roads.line(false, SITE[1]);
				return new double[] {roads.centre(true, SITE[0], z + 26), roads.height(true, SITE[0], z + 26), z + 26};
			});
			server.runCommand(String.format(java.util.Locale.ROOT, "tp @p %.1f %.1f %.1f 165 12", cross[0] + 6, cross[1] + 3, cross[2]));
			for (int i = 0; i < 5; i++) {
				ctx.waitTicks(100);
				int n = i;
				System.out.println("ROADS traffic " + n + ": " + server.computeOnServer(s -> {
					StringBuilder out = new StringBuilder(String.format("%.1f ms a tick;", s.getAverageTickTimeNanos() / 1e6));
					for (var m : s.overworld().getEntities(dev.jolly.JollyRegistry.MOTORIST, m -> true)) {
						var roads = dev.jolly.world.Roads.of(s.overworld());
						var car = m.getVehicle() instanceof dev.jolly.entity.Car c ? c : null;
						out.append(String.format(" [look %d %s %.0f km/h, %.1f across, flip %.0f]", m.look(), car == null ? "on foot" : car.kind().id, car == null ? 0 : car.moved().length() * 72, roads.across(m.alongZ, m.road, m.getX(), m.getZ()), car == null ? 0 : car.flip));
					}
					return out.toString();
				}));
				ctx.takeScreenshot("roads_traffic_" + i);
			}
			if (server.computeOnServer(s -> s.overworld().getEntities(dev.jolly.JollyRegistry.MOTORIST, m -> m.getVehicle() instanceof dev.jolly.entity.Car).size()) < 3) throw new AssertionError("No traffic");
			// a driver, a cop and a rager from close by
			server.runCommand("kill @e[type=jollymod:motorist]");
			server.runCommand("kill @e[type=jollymod:car]");
			server.runOnServer(s -> {
				dev.jolly.JollyMod.config.trafficPerPlayer = 0;
				var level = s.overworld();
				var roads = dev.jolly.world.Roads.of(level);
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				double z = roads.line(false, SITE[1]) + 40;
				for (int look = 0; look < 5; look++) {
					var m = dev.jolly.feature.Traffic.put(level, roads, true, SITE[0], z + look * 9, -1, look, look == 3 ? null : dev.jolly.entity.Car.Kind.values()[look]);
					if (m == null) System.out.println("ROADS no room for " + look);
					else {
						m.setNoAi(true);
						if (look == 3 && m.getVehicle() instanceof dev.jolly.entity.Car c) c.setPolice(2);
					}
				}
				double x = roads.centre(true, SITE[0], z + 18);
				p.teleportTo(x + 7, roads.height(true, SITE[0], z + 18) + 1.5, z + 12);
			});
			ctx.waitTicks(20);
			for (int look = 0; look < 5; look++) {
				int l = look;
				ctx.runOnClient(mc -> mc.level.entitiesForRendering().forEach(e -> {
					if (e instanceof dev.jolly.entity.Motorist m && m.look() == l) mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, e.position().add(0, 1, 0));
				}));
				ctx.waitTicks(2);
				ctx.takeScreenshot("roads_driver_" + look);
			}
			// a rager after the player's car
			server.runCommand("kill @e[type=jollymod:motorist]");
			server.runCommand("kill @e[type=jollymod:car]");
			server.runOnServer(s -> {
				var level = s.overworld();
				var roads = dev.jolly.world.Roads.of(level);
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				double z = roads.line(false, SITE[1]) + 60, x = roads.centre(true, SITE[0], z) + 2.3;
				p.startRiding(putCar(level, dev.jolly.entity.Car.Kind.TRANS_AM, x, roads.height(true, SITE[0], z) + 1, z, 180), true, true);
				var rager = dev.jolly.feature.Traffic.put(level, roads, true, SITE[0], z + 45, -1, dev.jolly.entity.Motorist.RAGER, dev.jolly.entity.Car.Kind.MUSTANG);
				if (rager != null) {
					rager.prey = p;
					rager.chase = 700;
				}
				var cop = dev.jolly.feature.Traffic.put(level, roads, true, SITE[0], z - 60, 1, dev.jolly.entity.Motorist.COP, null);
				System.out.println("ROADS rager " + (rager != null) + ", cop " + (cop != null));
			});
			ctx.waitFor(mc -> myCar(mc) != null, 40);
			ctx.runOnClient(mc -> {
				mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
				mc.player.setYRot(180);
				mc.player.setXRot(-12);
			});
			for (int i = 0; i < 8; i++) {
				ctx.waitTicks(25);
				System.out.println("ROADS chase " + i + ": " + server.computeOnServer(s -> {
					ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
					StringBuilder out = new StringBuilder();
					for (var m : s.overworld().getEntities(dev.jolly.JollyRegistry.MOTORIST, m -> true))
						out.append(String.format("look %d %.0f away, hits %d, after %s; ", m.look(), m.distanceTo(p), m.hits, m.prey == null ? "nobody" : m.prey.getType().toShortString()));
					return out + (p.getVehicle() instanceof dev.jolly.entity.Car c ? "my car flip " + Math.round(c.flip) + " wear " + c.wear() + " parts " + parts(c.lost()) : "on foot");
				}));
				ctx.takeScreenshot("roads_chase_" + i);
			}
			if (server.computeOnServer(s -> s.overworld().getEntities(dev.jolly.JollyRegistry.MOTORIST, dev.jolly.entity.Motorist::isPolice).size()) > 0) throw new AssertionError("Police outside of Calora");
			if (server.computeOnServer(s -> !(s.getPlayerList().getPlayers().getFirst().getVehicle() instanceof dev.jolly.entity.Car c) || c.wear() == 0)) throw new AssertionError("The road rager never hit the player's car");
			// blood
			ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
			server.runCommand("kill @e[type=jollymod:motorist]");
			server.runOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				p.stopRiding();
				var level = s.overworld();
				level.getEntities(dev.jolly.JollyRegistry.CAR, c -> true).forEach(net.minecraft.world.entity.Entity::discard);
				var roads = dev.jolly.world.Roads.of(level);
				double z = roads.line(false, SITE[1]) + 90;
				p.teleportTo(level, roads.centre(true, SITE[0], z), roads.height(true, SITE[0], z) + 2.5, z + 1, java.util.Set.of(), 0, 40, false);
				p.getAbilities().flying = true;
				p.onUpdateAbilities();
				for (int i = -1; i <= 1; i++) {
					var cow = net.minecraft.world.entity.EntityTypes.COW.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
					cow.snapTo(roads.centre(true, SITE[0], z + 5) + i * 2.2, roads.height(true, SITE[0], z + 5) + 0.3, z + 5, 90, 0);
					level.addFreshEntity(cow);
				}
			});
			ctx.waitTicks(15);
			server.runOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				for (var cow : s.overworld().getEntities(net.minecraft.world.entity.EntityTypes.COW, c -> c.distanceTo(p) < 9)) cow.hurtServer(s.overworld(), s.overworld().damageSources().playerAttack(p), 8);
			});
			ctx.waitTicks(3);
			ctx.takeScreenshot("roads_blood_0");
			server.runOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				for (var cow : s.overworld().getEntities(net.minecraft.world.entity.EntityTypes.COW, c -> c.distanceTo(p) < 12)) {
					cow.hurtServer(s.overworld(), s.overworld().damageSources().playerAttack(p), 30);
				}
			});
			ctx.waitTicks(40);
			ctx.takeScreenshot("roads_blood_1");
		}
	}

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

	/** Every car parked in a row, driving with W, a handbrake drift, top speed, the recipes, cars in new land and the Jabba bar. */
	private static void cars(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
			s.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
			s.setSeed("jolly");
		}).create()) {
			ctx.runOnClient(mc -> mc.getWindow().setWindowed(1920, 1080));
			sp.getConnection().waitForChunksRender();
			dev.jolly.JollyMod.config.trafficPerPlayer = 0; // or the test may get into a passing car of the same kind
			sp.getServer().runCommand("kill @e[type=jollymod:motorist]");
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

			// cars parked in new land
			int before = sp.getServer().computeOnServer(server -> server.overworld().getEntities(dev.jolly.JollyRegistry.CAR, c -> true).size());
			for (int far = 1; far <= 3; far++) {
				int x = far * 2000;
				sp.getServer().runOnServer(server -> server.getPlayerList().getPlayers().getFirst().teleportTo(x, 180, 0));
				ctx.waitTicks(200);
			}
			String found = sp.getServer().computeOnServer(server -> {
				var counts = new java.util.TreeMap<String, Integer>();
				for (var c : server.overworld().getEntities(dev.jolly.JollyRegistry.CAR, c -> true)) counts.merge(c.kind().id, 1, Integer::sum);
				return counts.toString();
			});
			int after = sp.getServer().computeOnServer(server -> server.overworld().getEntities(dev.jolly.JollyRegistry.CAR, c -> true).size());
			System.out.println("CARS new chunks picked: " + dev.jolly.feature.Cars.picked + ", cars parked: " + dev.jolly.feature.Cars.parked + ", loaded cars now " + found);
			if (dev.jolly.feature.Cars.parked == 0) throw new AssertionError("no car was parked in new land");
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				var at = dev.jolly.feature.Cars.lastParked;
				p.teleportTo(server.overworld(), at.getX() + 5.5, at.getY() + 3, at.getZ() + 5.5, java.util.Set.of(), 135, 25, true);
			});
			ctx.waitTicks(60);
			sp.getConnection().waitForChunksRender();
			ctx.takeScreenshot("cars_07_found_in_the_wild");
			carsMore(ctx, sp);
		}
	}

	/** Fuel and coal, plants it breaks, a crash with parts flying off, a gas station and a garage with their Jabbas. */
	/** The car carsMore drives (wild ones may park nearby). */
	private static final java.util.UUID[] TEST_CAR = new java.util.UUID[1];

	private static void carsMore(ClientGameTestContext ctx, TestSingleplayerContext sp) {
		// a test strip high up in the air: a stone road, bamboo and flowers on it, and a wall at the end (no wild cars here)
		dev.jolly.JollyMod.config.naturalCars = false;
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
			TEST_CAR[0] = c.carId();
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
			p.startRiding(server.overworld().getEntities(dev.jolly.JollyRegistry.CAR, c -> c.carId().equals(TEST_CAR[0])).getFirst(), true, true);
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
			crashed = sp.getServer().computeOnServer(server -> server.overworld().getEntities(dev.jolly.JollyRegistry.CAR, c -> c.carId().equals(TEST_CAR[0])).getFirst().lost() != 0);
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
			var c = level.getEntities(dev.jolly.JollyRegistry.CAR, k -> k.carId().equals(TEST_CAR[0])).getFirst();
			int bamboo = 0;
			for (int x = 8997; x <= 9003; x++) for (int y = 200; y <= 201; y++) if (level.getBlockState(new net.minecraft.core.BlockPos(x, y, 15)).is(net.minecraft.world.level.block.Blocks.BAMBOO)) bamboo++;
			return String.format(java.util.Locale.ROOT, "z %.1f wear %.2f lost %s bamboo left %d fuel %.3f owner %s", c.getZ(), c.wear(), Integer.toBinaryString(c.lost()), bamboo, c.fuel(), c.owner() != null);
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

		// a gas station and a garage, built next to each other on the road
		sp.getServer().runCommand("fill 8960 199 60 9040 199 120 minecraft:grass_block");
		sp.getServer().runCommand("fill 8960 200 60 9040 215 120 minecraft:air");
		// the gas station by the op command, which builds it just north of you: from here its corner is 8970 200 70
		sp.getServer().runOnServer(server -> server.getPlayerList().getPlayers().getFirst().teleportTo(server.overworld(), 8980.5, 200, 89.5, java.util.Set.of(), 180, 0, true));
		ctx.waitTicks(5);
		ctx.runOnClient(mc -> mc.player.connection.sendCommand("jolly spawn gas_station"));
		ctx.waitTicks(10);
		sp.getServer().runOnServer(server -> {
			var level = server.overworld();
			dev.jolly.feature.Roadside.build(level, new net.minecraft.core.BlockPos(9000, 200, 70), dev.jolly.feature.Roadside.Kind.GARAGE);
			server.getPlayerList().getPlayers().getFirst().teleportTo(level, 8988, 209, 100, java.util.Set.of(), 160, 28, true);
		});
		ctx.waitTicks(40);
		sp.getConnection().waitForChunksRender();
		ctx.takeScreenshot("cars_11_gas_station_and_garage");
		String workers = sp.getServer().computeOnServer(server -> {
			StringBuilder b = new StringBuilder();
			for (var w : server.overworld().getEntities(dev.jolly.JollyRegistry.JABBA_WORKER, w -> true)) b.append(w.role()).append(' ');
			return b.toString();
		});
		System.out.println("CARS workers: " + workers);
		if (!workers.contains("ATTENDANT") || !workers.contains("MECHANIC")) throw new AssertionError("workers missing: " + workers);
		// close up on the attendant in his cap, by the counter
		sp.getServer().runOnServer(server -> server.getPlayerList().getPlayers().getFirst().teleportTo(server.overworld(), 8976.5, 200, 74.5, java.util.Set.of(), 140, 15, true));
		ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
		ctx.waitTicks(30);
		ctx.takeScreenshot("cars_12_attendant");
		// his screen, and the shop
		sp.getServer().runOnServer(server -> {
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			var w = server.overworld().getEntities(dev.jolly.JollyRegistry.JABBA_WORKER, k -> k.role() == dev.jolly.entity.JabbaWorker.Role.ATTENDANT).getFirst();
			w.mobInteract(p, net.minecraft.world.InteractionHand.MAIN_HAND);
		});
		ctx.waitFor(mc -> mc.gui.screen() instanceof dev.jolly.client.WorkerScreen, 40);
		ctx.takeScreenshot("cars_13_attendant_screen");
		ctx.runOnClient(mc -> mc.gui.setScreen(null));
		sp.getServer().runOnServer(server -> {
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			var w = server.overworld().getEntities(dev.jolly.JollyRegistry.JABBA_WORKER, k -> k.role() == dev.jolly.entity.JabbaWorker.Role.ATTENDANT).getFirst();
			w.act(p, dev.jolly.net.Net.SHOP, "");
		});
		ctx.waitFor(mc -> mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.MerchantScreen, 40);
		ctx.takeScreenshot("cars_14_shop");
		ctx.runOnClient(mc -> mc.player.closeContainer());
		// he fills up the player's car: the Mustang, parked by the pumps
		sp.getServer().runOnServer(server -> {
			var level = server.overworld();
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			var c = level.getEntities(dev.jolly.JollyRegistry.CAR, k -> k.carId().equals(TEST_CAR[0])).getFirst();
			c.snapTo(8985.5, 200, 81.5, 90, 0);
			c.setFuel(0.1);
			var w = level.getEntities(dev.jolly.JollyRegistry.JABBA_WORKER, k -> k.role() == dev.jolly.entity.JabbaWorker.Role.ATTENDANT).getFirst();
			w.act(p, dev.jolly.net.Net.FILL_UP, "");
		});
		float filled = 0;
		for (int t = 0; t < 400 && filled < 0.99F; t += 20) {
			ctx.waitTicks(20);
			if (t == 60) ctx.takeScreenshot("cars_15_filling_up");
			filled = sp.getServer().computeOnServer(server -> server.overworld().getEntities(dev.jolly.JollyRegistry.CAR, k -> k.carId().equals(TEST_CAR[0])).getFirst().fuel());
		}
		System.out.println("CARS the attendant filled it to " + filled);
		if (filled < 0.99F) throw new AssertionError("the attendant did not fill up the car: " + filled);

		// the store's aisle: every good twice, in fixed glow frames. Left-click one: no emeralds, no candy; 3 emeralds buy 4 candy canes
		String frames = sp.getServer().computeOnServer(server -> {
			var level = server.overworld();
			var all = level.getEntitiesOfClass(net.minecraft.world.entity.decoration.ItemFrame.class, new net.minecraft.world.phys.AABB(8968, 198, 68, 8980, 206, 84), f -> dev.jolly.feature.Shop.good(f.getItem()) != null);
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			p.getInventory().clearContent();
			p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
			p.teleportTo(level, 8971.5, 200, 75.5, java.util.Set.of(), -90, 8, true);
			return all.size() + "";
		});
		System.out.println("CARS shop frames: " + frames);
		if (!frames.equals("20")) throw new AssertionError("the store shelves should hold 20 goods: " + frames);
		ctx.waitTicks(20);
		String looking = ctx.computeOnClient(mc -> mc.hitResult instanceof net.minecraft.world.phys.EntityHitResult h && h.getEntity() instanceof net.minecraft.world.entity.decoration.ItemFrame f
			? f.getItem().getHoverName().getString() : String.valueOf(mc.hitResult));
		System.out.println("CARS looking at: " + looking);
		ctx.takeScreenshot("cars_15b_aisle_too_poor");
		java.util.function.Supplier<String> click = () -> {
			ctx.runOnClient(mc -> {
				if (mc.hitResult instanceof net.minecraft.world.phys.EntityHitResult h) mc.gameMode.attack(mc.player, h.getEntity());
			});
			ctx.waitTicks(8);
			return sp.getServer().computeOnServer(server -> {
				var inv = server.getPlayerList().getPlayers().getFirst().getInventory();
				int candy = 0, em = 0;
				for (int i = 0; i < inv.getContainerSize(); i++) {
					if (inv.getItem(i).is(net.minecraft.world.item.Items.EMERALD)) em += inv.getItem(i).getCount();
					else if (!inv.getItem(i).isEmpty()) candy += inv.getItem(i).getCount();
				}
				return candy + " bought, " + em + " emeralds left";
			});
		};
		String poor = click.get();
		sp.getServer().runOnServer(server -> server.getPlayerList().getPlayers().getFirst().getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD, 3)));
		ctx.waitTicks(5);
		ctx.takeScreenshot("cars_15c_aisle_can_buy");
		String rich = click.get();
		System.out.println("CARS shop: with none: " + poor + "; with 3: " + rich);
		if (!poor.equals("0 bought, 0 emeralds left") || !rich.equals("4 bought, 2 emeralds left")) throw new AssertionError("shopping went wrong: " + poor + " / " + rich);
		sp.getServer().runOnServer(server -> {
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			p.getInventory().clearContent();
			p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
		});

		// the mechanic: his list, then he fetches the crashed Mustang into his bay and fixes it in 20 s
		sp.getServer().runOnServer(server -> {
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			p.teleportTo(server.overworld(), 9004.5, 200, 81.5, java.util.Set.of(), 160, 15, true);
			var w = server.overworld().getEntities(dev.jolly.JollyRegistry.JABBA_WORKER, k -> k.role() == dev.jolly.entity.JabbaWorker.Role.MECHANIC).getFirst();
			w.mobInteract(p, net.minecraft.world.InteractionHand.MAIN_HAND);
		});
		ctx.waitFor(mc -> mc.gui.screen() instanceof dev.jolly.client.WorkerScreen, 40);
		ctx.waitTicks(5);
		ctx.takeScreenshot("cars_16_mechanic_screen");
		ctx.runOnClient(mc -> mc.gui.setScreen(null));
		String fetched = sp.getServer().computeOnServer(server -> {
			var level = server.overworld();
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			var c = level.getEntities(dev.jolly.JollyRegistry.CAR, k -> k.carId().equals(TEST_CAR[0])).getFirst();
			var w = level.getEntities(dev.jolly.JollyRegistry.JABBA_WORKER, k -> k.role() == dev.jolly.entity.JabbaWorker.Role.MECHANIC).getFirst();
			w.act(p, dev.jolly.net.Net.REPAIR, c.carId().toString());
			var all = level.getEntities(dev.jolly.JollyRegistry.CAR, k -> k.carId().equals(TEST_CAR[0]) && !k.isRemoved());
			var now = all.getFirst();
			return all.size() + " " + now.blockPosition().toShortString() + " locked " + now.locked() + " bay " + w.bay().toShortString();
		});
		System.out.println("CARS the mechanic fetched it: " + fetched);
		if (!fetched.startsWith("1 ") || !fetched.contains("locked true")) throw new AssertionError("the mechanic did not take the car: " + fetched);
		ctx.waitTicks(80);
		ctx.takeScreenshot("cars_17_mechanic_at_work");
		String fixed = "";
		for (int t = 0; t < 900; t += 20) {
			ctx.waitTicks(20);
			fixed = sp.getServer().computeOnServer(server -> {
				var c = server.overworld().getEntities(dev.jolly.JollyRegistry.CAR, k -> k.carId().equals(TEST_CAR[0])).getFirst();
				return String.format(java.util.Locale.ROOT, "wear %.2f lost %d locked %s", c.wear(), c.lost(), c.locked());
			});
			if (fixed.equals("wear 0.00 lost 0 locked false")) break;
		}
		System.out.println("CARS after the mechanic: " + fixed);
		if (!fixed.equals("wear 0.00 lost 0 locked false")) throw new AssertionError("the mechanic did not fix the car: " + fixed);
		ctx.waitTicks(5);
		ctx.takeScreenshot("cars_18_fixed_in_the_bay");
		// the player gets in and drives it out
		sp.getServer().runOnServer(server -> {
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			p.startRiding(server.overworld().getEntities(dev.jolly.JollyRegistry.CAR, k -> k.carId().equals(TEST_CAR[0])).getFirst(), true, true);
		});
		ctx.waitFor(mc -> myCar(mc) != null, 40);
		ctx.runOnClient(mc -> {
			mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
			dev.jolly.client.CarGears.shift(myCar(mc), 1);
		});
		ctx.waitTicks(3);
		ctx.getInput().holdKey(o -> o.keyUp);
		ctx.waitTicks(50);
		ctx.getInput().releaseKey(o -> o.keyUp);
		double outZ = ctx.computeOnClient(mc -> myCar(mc).getZ());
		ctx.takeScreenshot("cars_19_driven_out");
		// the handbrake: rolling in neutral, holding Space stops the car much sooner than rolling would
		ctx.runOnClient(mc -> dev.jolly.client.CarGears.shift(myCar(mc), 0));
		ctx.waitTicks(2);
		double rolling = ctx.computeOnClient(mc -> myCar(mc).getDeltaMovement().horizontalDistance());
		ctx.getInput().holdKey(o -> o.keyJump);
		ctx.waitTicks(10);
		ctx.getInput().releaseKey(o -> o.keyJump);
		double braked = ctx.computeOnClient(mc -> myCar(mc).getDeltaMovement().horizontalDistance());
		System.out.printf(java.util.Locale.ROOT, "CARS handbrake: %.0f km/h -> %.0f km/h in half a second%n", rolling * dev.jolly.entity.Car.KMH, braked * dev.jolly.entity.Car.KMH);
		if (rolling < 0.1 || braked > rolling - Math.min(0.3, rolling * 0.5)) throw new AssertionError("the handbrake did not slow the car: " + rolling + " -> " + braked);
		// the phone's Roadside app: the nearest gas station and garage (the ones just built)
		ctx.getInput().holdKey(o -> o.keyShift);
		ctx.waitTicks(5);
		ctx.getInput().releaseKey(o -> o.keyShift);
		ctx.waitTicks(25);
		String roadside = ctx.computeOnClient(mc -> {
			var r = dev.jolly.client.phone.PhoneState.roadside;
			return r == null ? "none" : r.gas() + " " + r.gasX() + "," + r.gasZ() + " " + r.garage() + " " + r.garageX() + "," + r.garageZ();
		});
		System.out.println("CARS phone Roadside: " + roadside);
		if (!roadside.equals("true 8980,78 true 9007,77")) throw new AssertionError("the phone does not know the nearest stations: " + roadside);
		ctx.setScreen(PhoneScreen::open);
		ctx.waitTicks(5);
		ctx.runOnClient(mc -> {
			PhoneScreen phone = (PhoneScreen) mc.gui.screen();
			phone.launch(phone.find(dev.jolly.client.phone.apps.RoadsideApp.class));
		});
		ctx.waitTicks(15);
		ctx.takeScreenshot("cars_20_phone_roadside");
		ctx.runOnClient(mc -> mc.gui.setScreen(null));
		System.out.printf(java.util.Locale.ROOT, "CARS drove out of the garage to z %.1f%n", outZ);
		if (outZ < 84) throw new AssertionError("the car did not get out of the garage: z " + outZ);
	}

	private static int choice(net.minecraft.world.level.block.Block block) {
		for (int i = 0; i < dev.jolly.entity.JabbaJob.CHOICES.size(); i++) if (dev.jolly.entity.JabbaJob.CHOICES.get(i).icon() == block) return i;
		throw new AssertionError(block + " cannot be picked");
	}

	/** Picks these blocks and no others. */
	private static void pick(dev.jolly.entity.Jabba j, net.minecraft.world.level.block.Block... blocks) {
		for (int i = 0; i < dev.jolly.entity.JabbaJob.CHOICES.size(); i++) if (j.job.picked(i)) j.job.toggle(i);
		for (var block : blocks) j.job.toggle(choice(block));
	}

	/** Climbs over a wall of 40 blocks, shows on his owner's phone, and leaves one body when killed with a sword. */
	private static void jabbaTracked(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			for (String wall : new String[] {"~-10 ~ ~-10 ~10 ~39 ~-8", "~-10 ~ ~8 ~10 ~39 ~10", "~-10 ~ ~-10 ~-8 ~39 ~10", "~8 ~ ~-10 ~10 ~39 ~10"})
				sp.getServer().runCommand("execute at @p run fill " + wall + " stone");
			int away = sp.getServer().computeOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				int least = Integer.MAX_VALUE;
				for (int i = 0; i < 12; i++) { // each goes another way
					var j = (dev.jolly.entity.Jabba) put(p, "jabba", 0, 3, true);
					j.tame(p);
					j.storage.addItem(new ItemStack(Items.IRON_PICKAXE));
					String refused = j.job.begin(dev.jolly.entity.JabbaJob.Kind.MINE);
					if (refused != null) throw new AssertionError(refused);
					fastForward(server, 900);
					System.out.println("JABBA after 45 seconds in a walled yard: " + report(j));
					least = Math.min(least, j.job.distanceFromHome());
					if (i < 11) j.discard();
				}
				return least;
			});
			if (away < 20) throw new AssertionError("Jabba is stuck behind a wall, " + away + " blocks from home");
			String late = sp.getServer().computeOnServer(server -> { // called, but something keeps him from coming
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				var j = workers(server).getFirst();
				var stuck = p.position().add(40, 0, 0); // far enough out, and on land that is loaded for sure
				j.setPos(stuck);
				j.job.recall("heard you.");
				int limit = 1200 + (int) (j.distanceTo(p) * 6), ticks = 0;
				for (; j.job.active() && ticks < limit + 200; ticks += 20) {
					j.setPos(stuck);
					fastForward(server, 20);
				}
				System.out.println("JABBA called from " + (int) stuck.distanceTo(p.position()) + " blocks, teleported after " + ticks + " ticks of " + limit + ", now " + j.distanceTo(p) + " from his owner");
				boolean sitting = j.isOrderedToSit();
				boolean wrong = j.job.active() || sitting || j.distanceTo(p) > 8 || ticks < limit - 20;
				j.setOrderedToSit(true);
				j.setPos(p.getX() + 20, p.getY(), p.getZ()); // out of the way
				if (!knowsGoggles(p)) return "the owner of a Jabba did not get the recipe for goggles";
				return wrong ? "a Jabba who was called and got stuck was not teleported in time" : null;
			});
			if (late != null) throw new AssertionError(late);
			ctx.waitTicks(5);
			if (sp.getServer().computeOnServer(server -> !workers(server).getFirst().isOrderedToSit())) throw new AssertionError("Jabba came home twice and got up again");
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				((dev.jolly.entity.Jabba) put(p, "jabba", 2, 4, true)).tame(p);
			});
			ctx.waitTicks(80);
			ctx.setScreen(PhoneScreen::open);
			ctx.waitTicks(40);
			ctx.takeScreenshot("jolly_60_phone_home");
			ctx.runOnClient(mc -> {
				PhoneScreen s = (PhoneScreen) mc.gui.screen();
				s.launch(s.find(dev.jolly.client.phone.apps.JabbaApp.class));
			});
			ctx.waitTicks(15);
			ctx.takeScreenshot("jolly_61_jabba_tracker");
			int tracked = ctx.computeOnClient(mc -> dev.jolly.client.phone.PhoneState.jabbas.size());
			if (tracked != 2) throw new AssertionError("the phone knows " + tracked + " of 2 Jabbas");
			ctx.setScreen(() -> null);
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
				var near = p.level().getEntitiesOfClass(dev.jolly.entity.Jabba.class, p.getBoundingBox().inflate(7)).getFirst();
				near.hurtServer(p.level(), p.damageSources().playerAttack(p), 1000);
			});
			ctx.waitTicks(8);
			ctx.takeScreenshot("jolly_62_jabba_killed");
			int bodies = ctx.computeOnClient(mc -> mc.level.getEntitiesOfClass(dev.jolly.entity.Jabba.class, mc.player.getBoundingBox().inflate(7)).size());
			ctx.waitTicks(100);
			tracked = ctx.computeOnClient(mc -> dev.jolly.client.phone.PhoneState.jabbas.size());
			System.out.println("JABBA killed: bodies " + bodies + ", still tracked " + tracked);
			if (bodies != 1 || tracked != 1) throw new AssertionError("bodies " + bodies + ", tracked " + tracked);
		}
	}

	/** Goggles: the recipe unlocks, he wears them, and the phone shows what he sees from near by and from land that is not loaded. */
	private static void jabbaGoggles(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			thaw(sp);
			sp.getServer().runCommand("time set noon");
			sp.getServer().runCommand("execute at @p run fill ~-3 ~-1 ~-3 ~3 ~-1 ~8 stone"); // firm ground
			sp.getServer().runCommand("execute at @p run fill ~-3 ~ ~-3 ~3 ~4 ~8 air");
			int id = sp.getServer().computeOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				var j = (dev.jolly.entity.Jabba) put(p, "jabba", 0, 3, true);
				j.tame(p);
				j.setOrderedToSit(true);
				j.storage.addItem(new ItemStack(Items.DIAMOND, 12));
				var worn = new ItemStack(Items.DIAMOND_PICKAXE);
				for (int i = 0; i < 1600; i++) worn.hurtAndBreak(1, j, net.minecraft.world.entity.EquipmentSlot.OFFHAND);
				System.out.println("WORN " + worn.getDamageValue() + " after 1600 uses");
				if (worn.getDamageValue() != 0) throw new AssertionError("worn " + worn.getDamageValue());
				p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(dev.jolly.JollyRegistry.JABBA_GOGGLES));
				if (knowsGoggles(p)) throw new AssertionError("the recipe is known before meeting a Jabba");
				return j.getId();
			});
			ctx.waitTicks(20);
			ctx.runOnClient(mc -> {
				var j = mc.level.getEntity(id);
				mc.player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, j.getEyePosition());
				mc.gameMode.interact(mc.player, j, new net.minecraft.world.phys.EntityHitResult(j), net.minecraft.world.InteractionHand.MAIN_HAND);
			});
			ctx.waitTicks(60); // the phone hears of his goggles every two seconds
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				if (!((dev.jolly.entity.Jabba) p.level().getEntity(id)).hasGoggles()) throw new AssertionError("he does not wear the goggles");
				if (!p.getMainHandItem().isEmpty()) throw new AssertionError("the goggles are still in hand");
				if (!knowsGoggles(p)) throw new AssertionError("the recipe did not unlock");
			});
			ctx.takeScreenshot("jolly_63_jabba_goggles");
			ctx.setScreen(PhoneScreen::open);
			ctx.waitTicks(40);
			ctx.runOnClient(mc -> {
				PhoneScreen s = (PhoneScreen) mc.gui.screen();
				s.launch(s.find(dev.jolly.client.phone.apps.JabbaBagApp.class));
				s.current().click(60, PhoneScreen.STATUS_H + 40, 0);
			});
			ctx.waitTicks(30);
			ctx.takeScreenshot("jolly_67_jabba_bag");
			if (!ctx.computeOnClient(mc -> dev.jolly.client.phone.PhoneState.jabbaBag.items().getFirst().is(dev.jolly.JollyRegistry.JABBA_GOGGLES))) throw new AssertionError("the bag app does not show his goggles");
			ctx.setScreen(() -> null);
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				var j = (dev.jolly.entity.Jabba) p.level().getEntity(id);
				p.openMenu(new net.minecraft.world.SimpleMenuProvider((m, inv, q) -> new dev.jolly.entity.JabbaMenu(m, inv, j), j.getDisplayName()));
			});
			ctx.waitForScreen(dev.jolly.client.JabbaScreen.class);
			ctx.takeScreenshot("jolly_68_jabba_screen");
			ctx.clickScreenButton("Items");
			ctx.waitTicks(5);
			ctx.runOnClient(mc -> {
				var s = mc.gui.screen();
				var click = new net.minecraft.client.input.MouseButtonEvent((s.width - 190) / 2 + 30, (s.height - 208) / 2 + 50, new net.minecraft.client.input.MouseButtonInfo(0, 0));
				s.mouseClicked(click, false);
			});
			ctx.clickScreenButton("+1");
			ctx.waitTicks(5);
			ctx.takeScreenshot("jolly_69_jabba_fetch");
			dev.jolly.entity.JabbaJob.far = 30;
			ctx.clickScreenButton("Send");
			String fetched = "";
			for (int i = 0; i < 60 && !fetched.startsWith("done"); i++) {
				ctx.waitTicks(20);
				fetched = sp.getServer().computeOnServer(server -> {
					var j = (dev.jolly.entity.Jabba) server.overworld().getEntity(id);
					return (j.job.active() ? "out " : "done ") + j.storage.getItems().stream().filter(x -> !x.isEmpty()).toList();
				});
			}
			dev.jolly.entity.JabbaJob.far = 800;
			System.out.println("FETCHED " + fetched);
			if (!fetched.startsWith("done") || !fetched.contains(",")) throw new AssertionError(fetched);
			sp.getServer().runOnServer(server -> {
				var j = (dev.jolly.entity.Jabba) server.overworld().getEntity(id);
				j.setOrderedToSit(true);
				j.setPos(server.getPlayerList().getPlayers().getFirst().position().add(0, 0, 3)); // so that he does not push the player
			});
			ctx.waitTicks(20);
			watchThroughGoggles(ctx, "near");
			sp.getServer().runCommand("execute at @p run tp @p ~600 ~ ~"); // the test world is flat
			ctx.waitTicks(400);
			if (sp.getServer().computeOnServer(server -> server.overworld().getEntity(id) != null)) throw new AssertionError("he is still loaded, so this tests nothing");
			watchThroughGoggles(ctx, "far");
		}
	}

	/** Snow and ice from older versions melt in warm land, and it snows there one layer deep, without ice. */
	private static void thaw(TestSingleplayerContext sp) {
		sp.getServer().runCommand("execute at @p run fill ~5 ~ ~5 ~7 ~ ~5 snow[layers=3]");
		sp.getServer().runCommand("execute at @p run setblock ~5 ~-2 ~7 water");
		sp.getServer().runCommand("execute at @p run setblock ~5 ~-1 ~7 ice");
		sp.getServer().runOnServer(server -> {
			var p = server.getPlayerList().getPlayers().getFirst();
			var at = p.blockPosition().offset(5, 0, 5);
			dev.jolly.feature.Christmas.thaw(p.level(), p.level().getChunkAt(at));
			dev.jolly.feature.Christmas.thaw(p.level(), p.level().getChunkAt(at.offset(2, 0, 0)));
			String now = p.level().getBlockState(at) + " " + p.level().getBlockState(at.offset(2, 0, 0)) + " " + p.level().getBlockState(at.offset(0, -1, 2)) + " " + p.level().getBiome(at).value().getPrecipitationAt(at, p.level().getSeaLevel());
			System.out.println("THAW " + now);
			p.level().getServer().setWeatherParameters(0, 6000, true, false);
			for (int i = 0; i < 5; i++) p.level().setRainLevel(1);
			p.level().setBlockAndUpdate(at.offset(0, -1, 4), Blocks.WATER.defaultBlockState());
			for (int i = 0; i < 50; i++) for (int z : new int[] {1, 4}) p.level().tickPrecipitation(at.offset(0, 0, z));
			String snowed = p.level().getBlockState(at.offset(0, 0, 1)) + " " + p.level().getBlockState(at.offset(0, -1, 4));
			System.out.println("SNOWED " + snowed);
			if (!snowed.contains("layers=1") || !snowed.contains("water")) throw new AssertionError(snowed);
			p.level().getServer().setWeatherParameters(6000, 0, false, false);
			if (now.contains("snow") || now.contains("ice") || !now.endsWith("SNOW")) throw new AssertionError(now);
		});
	}

	private static boolean knowsGoggles(ServerPlayer p) {
		return p.getRecipeBook().contains(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.RECIPE, dev.jolly.JollyMod.id("jabba_goggles")));
	}

	private static void watchThroughGoggles(ClientGameTestContext ctx, String name) {
		var before = ctx.computeOnClient(mc -> mc.player.position());
		ctx.setScreen(PhoneScreen::open);
		ctx.waitTicks(40);
		ctx.runOnClient(mc -> {
			PhoneScreen s = (PhoneScreen) mc.gui.screen();
			s.launch(s.find(dev.jolly.client.phone.apps.JabbaCamApp.class));
		});
		ctx.waitTicks(10);
		ctx.takeScreenshot("jolly_64_jabba_cam_list_" + name);
		ctx.runOnClient(mc -> ((PhoneScreen) mc.gui.screen()).current().click(60, PhoneScreen.STATUS_H + 40, 0));
		for (int i = 0; i < 40 && !ctx.computeOnClient(mc -> dev.jolly.client.phone.JabbaCam.live()); i++) ctx.waitTicks(10);
		if (!ctx.computeOnClient(mc -> dev.jolly.client.phone.JabbaCam.live())) throw new AssertionError("no picture: " + dev.jolly.client.phone.JabbaCam.status());
		ctx.waitTicks(80);
		ctx.takeScreenshot("jolly_65_jabba_cam_" + name);
		System.out.println("GOGGLES " + name + ": " + ctx.computeOnClient(mc -> "camera " + mc.getCameraEntity() + ", player moved " + mc.player.position().distanceTo(before) + ", chunks " + mc.level.getChunkSource().getLoadedChunksCount()));
		ctx.setScreen(() -> null);
		ctx.waitTicks(100);
		ctx.takeScreenshot("jolly_66_jabba_cam_after_" + name);
		double moved = ctx.computeOnClient(mc -> mc.player.position().distanceTo(before));
		boolean own = ctx.computeOnClient(mc -> mc.getCameraEntity() == mc.player);
		System.out.println("GOGGLES " + name + " after: own view " + own + ", moved " + moved);
		if (!own || moved > 0.2) throw new AssertionError("own view " + own + ", moved " + moved);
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

	/** Runs the server as fast as it can, without waiting for the client: the test framework holds both at 20 ticks a second. */
	private static void fastForward(net.minecraft.server.MinecraftServer server, int ticks) {
		try {
			var tick = net.minecraft.server.MinecraftServer.class.getDeclaredMethod("tickServer", java.util.function.BooleanSupplier.class);
			var poll = net.minecraft.server.MinecraftServer.class.getDeclaredMethod("pollTask");
			tick.setAccessible(true);
			poll.setAccessible(true);
			for (int i = 0; i < ticks; i++) {
				tick.invoke(server, (java.util.function.BooleanSupplier) () -> true);
				long end = System.nanoTime() + 20_000_000L;
				do { // loads land; wait for it when somebody is in a part that is not ready
					while ((boolean) poll.invoke(server));
					for (var level : server.getAllLevels()) while (level.getChunkSource().pollTask()); // the server leaves these for later when it is behind, as it is here
				} while (workers(server).size() < dev.jolly.entity.JabbaTrips.get(server).size() && System.nanoTime() < end);
			}
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	/** Eats from the hand and from his pack, and heals slowly with neither. */
	private static void jabbaHeals(TestSingleplayerContext sp) {
		String problem = sp.getServer().computeOnServer(server -> {
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			var j = (dev.jolly.entity.Jabba) put(p, "jabba", 0, 3, true);
			j.tame(p);
			p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.COOKED_BEEF));
			j.setHealth(5);
			j.mobInteract(p, net.minecraft.world.InteractionHand.MAIN_HAND);
			float hand = j.getHealth();
			j.setHealth(5);
			j.storage.addItem(new ItemStack(Items.MUSHROOM_STEW));
			fastForward(server, 60);
			float pack = j.getHealth();
			boolean bowl = j.storage.countItem(Items.BOWL) == 1 && j.storage.countItem(Items.MUSHROOM_STEW) == 0;
			j.setHealth(5);
			fastForward(server, 600);
			float alone = j.getHealth();
			System.out.println("JABBA health from 5: steak " + hand + ", stew in his pack " + pack + ", half a minute without food " + alone);
			return hand <= 5 ? "he does not eat steak" : pack <= 6 || !bowl ? "he does not eat from his pack" : alone <= 5 ? "he does not heal by himself" : null;
		});
		if (problem != null) throw new AssertionError(problem);
		clearMobs(sp);
	}

	private static List<dev.jolly.entity.Jabba> workers(net.minecraft.server.MinecraftServer server) {
		var found = new java.util.ArrayList<dev.jolly.entity.Jabba>();
		for (var level : server.getAllLevels()) for (var e : level.getAllEntities()) if (e instanceof dev.jolly.entity.Jabba j && j.isTame() && j.isAlive()) found.add(j);
		return found;
	}

	private static String report(dev.jolly.entity.Jabba j) {
		return j.job.kind() + " " + j.job.phase() + " at " + j.blockPosition().toShortString() + ", " + j.job.distanceFromHome() + " from home, health " + j.getHealth()
			+ ", tool " + j.getOffhandItem() + " worn " + j.getOffhandItem().getDamageValue() + ", target " + j.getTarget() + ", pack " + j.storage.getItems().stream().filter(i -> !i.isEmpty()).toList();
	}

	/** A farm with every kind of plant, all ripe: he puts down a chest, harvests and plants again, leaves the owner's things in his pack, goes on after a restart, and comes when whistled for. */
	private static void jabbaFarm(ClientGameTestContext ctx) {
		var wanted = List.of(Items.WHEAT, Items.CARROT, Items.POTATO, Items.BEETROOT, Items.NETHER_WART, Items.COCOA_BEANS, Items.SWEET_BERRIES, dev.jolly.JollyRegistry.GREEN_APPLE, Items.PUMPKIN, Items.MELON_SLICE, Items.SUGAR_CANE, Items.CACTUS, Items.BAMBOO);
		net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave save;
		net.minecraft.core.BlockPos corner;
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			save = sp.getWorldSave();
			ctx.runOnClient(mc -> mc.getWindow().setWindowed(1280, 720));
			var server = sp.getServer();
			for (String c : List.of("gamemode survival @a", "gamerule random_tick_speed 0", "gamerule spawn_mobs false", "gamerule advance_time false", "time set noon")) server.runCommand(c);
			String alone = server.computeOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				var j = (dev.jolly.entity.Jabba) put(p, "jabba", 0, 3, true);
				j.tame(p);
				j.storage.addItem(new ItemStack(Items.DIAMOND, 5));
				return j.job.farm(p);
			});
			if (alone == null) throw new AssertionError("he farms where nothing grows");
			corner = server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().blockPosition().offset(-6, 0, 4));
			int x = corner.getX(), y = corner.getY(), z = corner.getZ();
			server.runCommand("fill " + x + " " + (y - 1) + " " + z + " " + (x + 12) + " " + (y - 1) + " " + (z + 3) + " farmland[moisture=7]");
			String[] rows = {"wheat[age=7]", "carrots[age=7]", "potatoes[age=7]", "beetroots[age=3]"};
			for (int i = 0; i < 4; i++) server.runCommand("fill " + x + " " + y + " " + (z + i) + " " + (x + 12) + " " + y + " " + (z + i) + " " + rows[i]);
			server.runCommand("setblock " + x + " " + y + " " + z + " wheat[age=3]"); // not ripe
			String[][] more = {{"soul_sand", "nether_wart[age=3]"}, {"dirt", "sweet_berry_bush[age=3]"}, {"farmland[moisture=7]", "jollymod:green_apple_plant[age=2]"}, {"sand", "cactus"}, {"dirt", "bamboo"}};
			for (int i = 0; i < more.length; i++) {
				server.runCommand("setblock " + (x + i * 2) + " " + (y - 1) + " " + (z + 6) + " " + more[i][0]);
				for (int h = 0; h < (i > 2 ? 3 : 1); h++) server.runCommand("setblock " + (x + i * 2) + " " + (y + h) + " " + (z + 6) + " " + more[i][1]);
			}
			for (String c : List.of("setblock " + (x + 11) + " " + (y - 1) + " " + (z + 7) + " water", "setblock " + (x + 11) + " " + y + " " + (z + 9) + " jungle_log", "setblock " + (x + 11) + " " + y + " " + (z + 10) + " cocoa[age=2,facing=north]",
				"setblock " + x + " " + (y - 1) + " " + (z + 9) + " farmland[moisture=7]", "setblock " + (x + 1) + " " + y + " " + (z + 9) + " pumpkin", "setblock " + x + " " + y + " " + (z + 9) + " attached_pumpkin_stem[facing=east]",
				"setblock " + (x + 4) + " " + (y - 1) + " " + (z + 9) + " farmland[moisture=7]", "setblock " + (x + 5) + " " + y + " " + (z + 9) + " melon", "setblock " + (x + 4) + " " + y + " " + (z + 9) + " attached_melon_stem[facing=east]",
				"setblock " + (x + 8) + " " + y + " " + (z + 9) + " pumpkin")) server.runCommand(c); // the last one is somebody's own
			for (int h = 0; h < 3; h++) server.runCommand("setblock " + (x + 11) + " " + (y + h) + " " + (z + 6) + " sugar_cane");
			ctx.waitTicks(10);
			server.runOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				var j = workers(s).getFirst();
				j.snapTo(p.getX(), p.getY(), p.getZ() + 2, 0, 0);
				p.openMenu(new net.minecraft.world.SimpleMenuProvider((m, inv, q) -> new dev.jolly.entity.JabbaMenu(m, inv, j), j.getDisplayName()));
			});
			ctx.waitForScreen(dev.jolly.client.JabbaScreen.class);
			ctx.takeScreenshot("farm_0_screen");
			ctx.clickScreenButton("Farm");
			ctx.waitTicks(60);
			ctx.takeScreenshot("farm_1_working");
			String now = "";
			for (int i = 0; i < 60; i++) {
				ctx.waitTicks(20);
				now = farmed(server, corner, wanted);
				if (i == 8) ctx.takeScreenshot("farm_2_working");
				if (now.startsWith("done")) break;
			}
			ctx.waitTicks(40);
			ctx.takeScreenshot("farm_3_done");
			System.out.println("FARM first harvest: " + now);
			if (!now.startsWith("done")) throw new AssertionError(now);
		}
		try (TestSingleplayerContext sp = save.open()) { // he goes on after a restart
			var server = sp.getServer();
			int x = corner.getX(), y = corner.getY(), z = corner.getZ();
			server.runCommand("fill " + x + " " + y + " " + z + " " + (x + 12) + " " + y + " " + z + " wheat[age=7]");
			int before = server.computeOnServer(s -> chested(s, corner, Items.WHEAT)), wheat = before;
			for (int i = 0; i < 30 && wheat < before + 13; i++) {
				ctx.waitTicks(20);
				wheat = server.computeOnServer(s -> chested(s, corner, Items.WHEAT));
			}
			System.out.println("FARM after a restart: wheat " + before + " -> " + wheat);
			if (wheat != before + 13) throw new AssertionError("wheat " + before + " -> " + wheat);
			// all chests full: he puts down more, four at most, and then leaves the plants alone
			server.runOnServer(s -> {
				for (var pos : chestsAt(s, corner)) for (int i = 0; i < 27; i++) ((net.minecraft.world.Container) s.overworld().getBlockEntity(pos)).setItem(i, new ItemStack(Items.STICK, 64));
			});
			server.runCommand("fill " + x + " " + y + " " + z + " " + (x + 12) + " " + y + " " + z + " wheat[age=7]");
			ctx.waitTicks(240);
			int chests = server.computeOnServer(s -> chestsAt(s, corner).size());
			for (int n = 0; n < 4; n++) {
				server.runOnServer(s -> {
					for (var pos : chestsAt(s, corner)) for (int i = 0; i < 27; i++) ((net.minecraft.world.Container) s.overworld().getBlockEntity(pos)).setItem(i, new ItemStack(Items.STICK, 64));
				});
				server.runCommand("fill " + x + " " + y + " " + z + " " + (x + 12) + " " + y + " " + z + " wheat[age=7]");
				ctx.waitTicks(240);
			}
			String end = server.computeOnServer(s -> chestsAt(s, corner).size() + " chests, " + workers(s).getFirst().job.kind());
			System.out.println("FARM full: " + chests + " chests, then " + end);
			if (chests != 2 || !end.equals("4 chests, FARM")) throw new AssertionError(chests + ", " + end);
			ctx.takeScreenshot("farm_4_full");
			server.runCommand("execute as @p run jabba");
			String home = "";
			for (int i = 0; i < 20 && !home.startsWith("NONE"); i++) {
				ctx.waitTicks(20);
				home = server.computeOnServer(s -> workers(s).getFirst().job.kind() + ", trips " + dev.jolly.entity.JabbaTrips.get(s).size() + ", diamonds " + workers(s).getFirst().storage.countItem(Items.DIAMOND));
			}
			System.out.println("FARM whistled: " + home);
			if (!home.equals("NONE, trips 0, diamonds 5")) throw new AssertionError(home);
		}
	}

	private static List<net.minecraft.core.BlockPos> chestsAt(net.minecraft.server.MinecraftServer s, net.minecraft.core.BlockPos corner) {
		return net.minecraft.core.BlockPos.betweenClosedStream(corner.offset(-12, -3, -12), corner.offset(24, 3, 24)).filter(p -> s.overworld().getBlockState(p).is(Blocks.CHEST)).map(net.minecraft.core.BlockPos::immutable).toList();
	}

	private static int chested(net.minecraft.server.MinecraftServer s, net.minecraft.core.BlockPos corner, net.minecraft.world.item.Item item) {
		return chestsAt(s, corner).stream().mapToInt(p -> ((net.minecraft.world.Container) s.overworld().getBlockEntity(p)).countItem(item)).sum();
	}

	/** "done" once everything ripe is in the chest and grows again, or what is missing. */
	private static String farmed(net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext server, net.minecraft.core.BlockPos corner, List<net.minecraft.world.item.Item> wanted) {
		return server.computeOnServer(s -> {
			var level = s.overworld();
			var j = workers(s).getFirst();
			var missing = wanted.stream().filter(i -> chested(s, corner, i) == 0).toList();
			int farmland = 0, young = 0;
			for (int x = 0; x < 13; x++) for (int z = 0; z < 4; z++) {
				if (level.getBlockState(corner.offset(x, -1, z)).is(Blocks.FARMLAND)) farmland++;
				var state = level.getBlockState(corner.offset(x, 0, z));
				if (state.getBlock() instanceof net.minecraft.world.level.block.CropBlock crop && crop.getAge(state) == (x + z == 0 ? 3 : 0)) young++;
			}
			boolean stays = level.getBlockState(corner.offset(8, 0, 9)).is(Blocks.PUMPKIN) && level.getBlockState(corner.offset(6, 0, 6)).is(Blocks.CACTUS) && level.getBlockState(corner.offset(8, 0, 6)).is(Blocks.BAMBOO)
				&& level.getBlockState(corner.offset(11, 0, 6)).is(Blocks.SUGAR_CANE) && level.getBlockState(corner.offset(11, 0, 10)).is(Blocks.COCOA) && level.getBlockState(corner.offset(0, 0, 9)).is(Blocks.PUMPKIN_STEM);
			int items = level.getEntities(net.minecraft.world.entity.EntityTypes.ITEM, e -> true).size();
			boolean pack = j.storage.countItem(Items.DIAMOND) == 5 && j.storage.getItems().stream().filter(i -> !i.isEmpty()).count() == 1;
			return (missing.isEmpty() && young == 52 && farmland == 52 && stays && pack && items == 0 ? "done" : "NOT YET") + ": missing " + missing + ", young " + young + ", farmland " + farmland + ", stays " + stays + ", only his own in the pack " + pack
				+ ", lying about " + items + ", chests " + chestsAt(s, corner).size() + ", wheat " + chested(s, corner, Items.WHEAT) + ", health " + j.getHealth();
		});
	}

	/** In a world of its own: refuses without a good tool, then one mines, one chops and one digs far away, over a restart. */
	private static void jabbaJobs(ClientGameTestContext ctx) {
		dev.jolly.entity.JabbaJob.each = 3;
		var kinds = new dev.jolly.entity.JabbaJob.Kind[] {dev.jolly.entity.JabbaJob.Kind.MINE, dev.jolly.entity.JabbaJob.Kind.CHOP, dev.jolly.entity.JabbaJob.Kind.DIG};
		var tools = new net.minecraft.world.item.Item[] {Items.IRON_PICKAXE, Items.STONE_AXE, Items.STONE_SHOVEL};
		var uses = new int[] {130, 30, 30};
		var picks = new net.minecraft.world.level.block.Block[][] {{Blocks.IRON_ORE, Blocks.COAL_ORE}, {Blocks.BIRCH_LOG}, {Blocks.SAND}};
		var brings = List.of(List.of(Items.COAL, Items.RAW_IRON), List.of(Items.BIRCH_LOG), List.of(Items.SAND));
		int far = dev.jolly.entity.JabbaJob.far;
		dev.jolly.entity.JabbaJob.far = 150;
		net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AFTER_DAMAGE.register((e, source, before, taken, blocked) -> {
			if (e instanceof dev.jolly.entity.Jabba j && j.job.active()) System.out.println("JABBA hurt " + taken + " by " + source + ", " + report(j));
		});
		net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave save;
		try (TestSingleplayerContext sp = ctx.worldBuilder().setUseConsistentSettings(false).adjustSettings(s -> {
			s.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
			s.setSeed("jabba");
		}).create()) {
			save = sp.getWorldSave();
			sp.getServer().runCommand("gamerule advance_time false");
			String problem = sp.getServer().computeOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				for (int i = 0; i < kinds.length; i++) {
					var j = (dev.jolly.entity.Jabba) put(p, "jabba", i * 2 - 2, 2, true);
					j.tame(p);
					if (j.job.begin(kinds[i]) == null) return "he went to work without a tool";
					if (i == 0) {
						j.storage.addItem(new ItemStack(Items.STONE_PICKAXE));
						pick(j, Blocks.DIAMOND_ORE);
						if (j.job.begin(kinds[i]) == null) return "he went for diamonds with a stone pickaxe";
						j.storage.clearContent();
					}
					ItemStack tool = new ItemStack(tools[i]);
					tool.setDamageValue(tool.getMaxDamage() - uses[i]);
					j.storage.addItem(tool);
					pick(j, picks[i]);
					String refused = j.job.begin(kinds[i]);
					if (refused != null) return kinds[i] + ": " + refused;
				}
				fastForward(server, 100);
				return null;
			});
			if (problem != null) throw new AssertionError(problem);
		}
		int[] farthest = new int[kinds.length];
		try (TestSingleplayerContext sp = save.open()) {
			ctx.waitTicks(20);
			boolean seen = false;
			for (int round = 0; round < 220; round++) { // 30000 ticks
				long start = System.nanoTime();
				boolean out = sp.getServer().computeOnServer(server -> {
					for (int i = 0; i < 10; i++) {
						fastForward(server, 20);
						for (var j : workers(server)) if (j.job.active()) farthest[j.job.kind().ordinal() - 1] = Math.max(farthest[j.job.kind().ordinal() - 1], j.job.distanceFromHome());
					}
					return workers(server).size() < kinds.length || workers(server).stream().anyMatch(j -> j.job.active());
				});
				ctx.waitTicks(1);
				if (round % 5 == 0) {
					System.out.println("JABBA " + round * 200 + " ticks, the last 200 in " + (System.nanoTime() - start) / 1000000 + " ms");
					sp.getServer().runOnServer(server -> workers(server).forEach(j -> System.out.println("JABBA   " + report(j))));
				}
				if (!seen && sp.getServer().computeOnServer(server -> { // a look at him at work
					for (var j : workers(server)) {
						if (j.job.kind() != dev.jolly.entity.JabbaJob.Kind.MINE || j.job.phase() != dev.jolly.entity.JabbaJob.Phase.WORK) continue;
						ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
						p.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
						p.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.NIGHT_VISION, 2000));
						p.teleportTo(p.level(), j.getX(), j.getY() + 1, j.getZ() + 4, java.util.Set.of(), 180, 25, true);
						return true;
					}
					return false;
				})) {
					seen = true;
					ctx.waitTicks(60);
					ctx.takeScreenshot("jolly_48_jabba_mining");
					sp.getServer().runOnServer(server -> { // their owner is somewhere else now than when they left
						ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
						p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
						p.level().getChunk(2, 2); // the height of a chunk that is not loaded is the bottom of the world
						p.teleportTo(40, p.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, 40, 40), 40);
					});
				}
				if (!out) break;
			}
			String problem = sp.getServer().computeOnServer(server -> {
				var all = workers(server);
				all.forEach(j -> System.out.println("JABBA in the end " + report(j)));
				if (all.size() != kinds.length) return all.size() + " came home alive";
				boolean[] back = new boolean[kinds.length];
				for (var j : all) {
					if (j.job.active()) return "still out";
					double away = Math.hypot(j.getX() - 40, j.getZ() - 40);
					System.out.println("JABBA is " + away + " from where his owner went");
					if (away > 30) return "he did not come back to his owner";
					for (int i = 0; i < kinds.length; i++) {
						var only = brings.get(i);
						if (!j.storage.isEmpty() && !j.storage.hasAnyMatching(s -> !s.isEmpty() && !only.contains(s.getItem()))) back[i] = true;
					}
				}
				for (int i = 0; i < kinds.length; i++) {
					if (!back[i]) return kinds[i] + " did not bring what was picked";
					if (farthest[i] < 130) return kinds[i] + " went only " + farthest[i] + " blocks far";
				}
				return dev.jolly.entity.JabbaTrips.get(server).size() == 0 ? null : "their land stays loaded";
			});
			System.out.println("JABBA farthest " + java.util.Arrays.toString(farthest));
			if (problem != null) throw new AssertionError(problem);
		}
		dev.jolly.entity.JabbaJob.far = far;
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

	/** Animals come by day and by night; the hostile ones only in the dark. */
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
				for (String name : biome.isEmpty() ? new String[] {"reindeer", "christmas_hedgehog", "penguin", "candy_cane_walrus", "jabba"} : new String[] {"candy_cane_walrus", "penguin"})
					if (!animals.containsKey("jollymod:" + name)) throw new AssertionError(name + " did not spawn at " + time + ": " + animals);
				var monsters = spawnNaturally(sp, net.minecraft.world.entity.MobCategory.MONSTER);
				for (int i = 0; i < 4 && time.equals("midnight") && !monsters.containsKey("jollymod:evergrim"); i++) // the rarest of them
					spawnNaturally(sp, net.minecraft.world.entity.MobCategory.MONSTER).forEach((k, n) -> monsters.merge(k, n, Integer::sum));
				System.out.println("SPAWNS " + biome + " " + time + " monsters " + monsters);
				if (time.equals("midnight") && !monsters.containsKey("minecraft:zombie")) throw new AssertionError("not even zombies spawned, so this proves nothing: " + monsters);
				for (String name : new String[] {"gingerbread_man", "nutcracker", "evergrim"})
					// too few monsters fit by the river to count on the rare ones, so there only noon is checked
					if (monsters.containsKey("jollymod:" + name) != time.equals("midnight") && (time.equals("noon") || biome.isEmpty())) throw new AssertionError(name + " at " + time + ": " + monsters);
			}
		}
		clearMobs(sp);
		sp.getServer().runCommand("time set noon");
	}

	/** Planted on farmland, grown through all three stages, and picked: five apples. */
	private static void greenApples(ClientGameTestContext ctx, TestSingleplayerContext sp) {
		sp.getServer().runCommand("fill ~-8 260 ~-8 ~8 260 ~8 grass_block");
		sp.getServer().runCommand("tp @a ~ 261 ~ 0 35");
		ctx.waitTicks(10);
		sp.getServer().runCommand("fill ~-8 261 ~-8 ~8 265 ~8 air"); // presents left by the player
		String problem = sp.getServer().computeOnServer(server -> {
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			var level = p.level();
			var plant = dev.jolly.JollyRegistry.GREEN_APPLE_PLANT;
			var age = net.minecraft.world.level.block.state.properties.BlockStateProperties.AGE_2;
			var soil = p.blockPosition().offset(0, -1, 2);
			level.setBlockAndUpdate(soil, net.minecraft.world.level.block.Blocks.FARMLAND.defaultBlockState());
			p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(dev.jolly.JollyRegistry.GREEN_APPLE_SEEDS));
			p.gameMode.useItemOn(p, level, p.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND,
				new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(soil).add(0, 0.5, 0), net.minecraft.core.Direction.UP, soil, false));
			var state = level.getBlockState(soil.above());
			if (!state.is(plant) || state.getValue(age) != 0) return "not planted: " + state;
			for (int stage = 1; stage <= 2; stage++) { // it grows by itself, one stage at a time
				for (int i = 0; i < 20000 && level.getBlockState(soil.above()).getValue(age) < stage; i++) level.getBlockState(soil.above()).randomTick(level, soil.above(), level.getRandom());
				if (level.getBlockState(soil.above()).getValue(age) != stage) return "did not grow to stage " + stage;
			}
			level.destroyBlock(soil.above(), true, p);
			int apples = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, p.getBoundingBox().inflate(8)).stream()
				.filter(e -> e.getItem().is(dev.jolly.JollyRegistry.GREEN_APPLE)).mapToInt(e -> e.getItem().getCount()).sum();
			if (apples != 5) return "a grown plant gave " + apples + " green apples";
			// seeds come from leaves, broken or decaying
			var leaf = p.blockPosition().offset(0, 3, 4);
			for (boolean decay : new boolean[] {false, true}) {
				level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, p.getBoundingBox().inflate(12)).forEach(net.minecraft.world.entity.Entity::discard);
				for (int i = 0; i < 400; i++) {
					level.setBlock(leaf, net.minecraft.world.level.block.Blocks.OAK_LEAVES.defaultBlockState(), 2);
					if (decay) level.getBlockState(leaf).randomTick(level, leaf, level.getRandom());
					else level.destroyBlock(leaf, true, p);
					if (!level.getBlockState(leaf).isAir()) return "leaves stayed, decay=" + decay;
				}
				int seeds = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, p.getBoundingBox().inflate(12)).stream()
					.filter(e -> e.getItem().is(dev.jolly.JollyRegistry.GREEN_APPLE_SEEDS)).mapToInt(e -> e.getItem().getCount()).sum();
				System.out.println("SEEDS from 400 leaves, decay=" + decay + ": " + seeds);
				if (seeds == 0) return "no seeds from leaves, decay=" + decay;
			}
			// and whole apples fall out of trees that grew, not out of leaves a player placed
			for (boolean placed : new boolean[] {true, false}) {
				level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, p.getBoundingBox().inflate(30)).forEach(net.minecraft.world.entity.Entity::discard);
				var crown = net.minecraft.world.level.block.Blocks.OAK_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, placed);
				for (var at : net.minecraft.core.BlockPos.betweenClosed(p.blockPosition().offset(-20, 8, -20), p.blockPosition().offset(20, 9, 20))) level.setBlock(at, crown, 2);
				boolean fell = dev.jolly.feature.FallingApples.drop(level, p.blockPosition());
				var apple = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, p.getBoundingBox().inflate(30));
				if (fell == placed || apple.size() != (placed ? 0 : 1)) return "falling apples: placed=" + placed + " fell=" + fell + " " + apple;
				if (fell && (!apple.getFirst().getItem().is(dev.jolly.JollyRegistry.GREEN_APPLE) || apple.getFirst().getBlockY() != p.getBlockY() + 7)) return "wrong apple " + apple;
			}
			for (var at : net.minecraft.core.BlockPos.betweenClosed(p.blockPosition().offset(-20, 8, -20), p.blockPosition().offset(20, 9, 20))) level.setBlock(at, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
			p.getFoodData().setFoodLevel(10);
			new ItemStack(dev.jolly.JollyRegistry.GREEN_APPLE).finishUsingItem(level, p);
			if (p.getFoodData().getFoodLevel() != 14) return "eating a green apple gave food level " + p.getFoodData().getFoodLevel();
			for (int i = 0; i < 3; i++) {
				var at = p.blockPosition().offset(1 - i, -1, 2);
				level.setBlockAndUpdate(at, net.minecraft.world.level.block.Blocks.FARMLAND.defaultBlockState());
				level.setBlockAndUpdate(at.above(), plant.defaultBlockState().setValue(age, i));
			}
			p.getInventory().clearContent();
			int slot = 0;
			for (String item : new String[] {"green_apple_seeds", "jabba_egg", "jabba_spawn_egg", "candy_cane", "hot_cocoa", "peppermint", "gumdrop", "frostball", "golden_walnut", "star_cookie", "green_apple", "gingerbread_cookie"})
				p.getInventory().setItem(slot++, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(dev.jolly.JollyMod.id(item))));
			for (String mob : dev.jolly.JollyRegistry.CHRISTMAS_MOBS.keySet())
				p.getInventory().setItem(slot++, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(dev.jolly.JollyMod.id(mob + "_spawn_egg"))));
			return null;
		});
		if (problem != null) throw new AssertionError(problem);
		ctx.waitTicks(20);
		ctx.takeScreenshot("jolly_36_green_apple_stages");
		ctx.runOnClient(mc -> mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player)));
		ctx.waitTicks(5);
		ctx.takeScreenshot("jolly_37_items");
		ctx.setScreen(() -> null);
	}

	/** "Green Apple" in chat plays the whole video; Enter skips it. Timed by the clock, as test ticks can run fast. */
	private static void greenAppleVideo(ClientGameTestContext ctx, TestSingleplayerContext sp) {
		ctx.runOnClient(mc -> mc.player.connection.sendChat("who wants a GREEN apple?"));
		ctx.waitFor(mc -> mc.gui.screen() instanceof dev.jolly.client.GreenAppleScreen, 100);
		waitSeconds(ctx, 8);
		ctx.runOnClient(mc -> ((dev.jolly.client.GreenAppleScreen) mc.gui.screen()).run(
			"var q=v.getVideoPlaybackQuality();location.hash='size='+v.videoWidth+'x'+v.videoHeight+'&time='+v.currentTime+'&frames='+q.totalVideoFrames+'&dropped='+q.droppedVideoFrames+'&length='+v.duration+'&muted='+v.muted+'&volume='+v.volume"));
		waitSeconds(ctx, 1);
		String stats = ctx.computeOnClient(mc -> ((dev.jolly.client.GreenAppleScreen) mc.gui.screen()).address());
		System.out.println("GREEN APPLE " + stats);
		ctx.takeScreenshot("jolly_38_green_apple_video");
		if (stats == null || !stats.contains("size=1080x1440")) throw new AssertionError("the video is not playing: " + stats);
		ctx.runOnClient(mc -> mc.gui.screen().keyPressed(new net.minecraft.client.input.KeyEvent(40, 0, 0)));
		ctx.waitTicks(2);
		if (ctx.computeOnClient(mc -> mc.gui.screen() != null)) throw new AssertionError("Enter did not skip the video");

		ctx.runOnClient(mc -> mc.player.connection.sendChat("Green Apple"));
		ctx.waitFor(mc -> mc.gui.screen() instanceof dev.jolly.client.GreenAppleScreen, 100);
		var screen = ctx.computeOnClient(mc -> (dev.jolly.client.GreenAppleScreen) mc.gui.screen());
		long start = System.currentTimeMillis();
		while (System.currentTimeMillis() - start < 90_000 && ctx.computeOnClient(mc -> mc.gui.screen() == screen)) waitSeconds(ctx, 1);
		long took = (System.currentTimeMillis() - start) / 1000;
		System.out.println("GREEN APPLE played to the end in " + took + " s");
		if (!screen.finished() || took < 35) throw new AssertionError("the video did not play to its end: finished=" + screen.finished() + " after " + took + " s");
	}

	private static void waitSeconds(ClientGameTestContext ctx, int seconds) {
		long end = System.currentTimeMillis() + seconds * 1000L;
		while (System.currentTimeMillis() < end) ctx.waitTicks(1);
	}
}
