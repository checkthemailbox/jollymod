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
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** Walks through every feature in a real client and saves a screenshot of each (run/screenshots). */
public class JollyClientGameTest implements FabricClientGameTest {
	private static final String TEST_IMAGE = java.util.Objects.requireNonNullElse(System.getenv("JOLLY_TEST_IMAGE"), "");

	@Override
	public void runTest(ClientGameTestContext ctx) {
		PhoneState.settings.lockScreen = false;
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

	/** Through a portal to each of the mod's dimensions (one, Calora) and back again, then Krampus. */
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
				if (Double.parseDouble(xyz[1]) > dev.jolly.world.Calora.GROUND + 2) throw new AssertionError("arrived on a roof: " + there);
				sp.getServer().runOnServer(server -> server.getPlayerList().getPlayers().getFirst().getAbilities().flying = false);
				String portal = sp.getServer().computeOnServer(server -> { // they arrive beside it
					var at = net.minecraft.core.BlockPos.containing(Double.parseDouble(xyz[0]), Double.parseDouble(xyz[1]), Double.parseDouble(xyz[2]));
					var level = server.getPlayerList().getPlayers().getFirst().level();
					return net.minecraft.core.BlockPos.betweenClosedStream(at.offset(-1, 0, -1), at.offset(1, 0, 1)).filter(b -> level.getBlockState(b).is(place.portal())).findFirst().map(b -> b.getX() + " " + b.getZ()).orElse(null);
				});
				if (portal == null) throw new AssertionError("no portal beside " + there);
				go(ctx, sp, new net.minecraft.world.phys.Vec3(Integer.parseInt(portal.split(" ")[0]) + 0.5, Double.parseDouble(xyz[1]), Integer.parseInt(portal.split(" ")[1]) + 0.5), place.from());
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
			// and home again
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				var out = dev.jolly.world.Calora.of(p.level()).nearestWayOut(p.blockPosition());
				p.teleportTo(p.level(), out.getX() + 0.5, 64, out.getZ() - 3, java.util.Set.of(), 0, 0, true);
			});
			ctx.waitTicks(40);
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				p.teleportTo(p.level(), p.getX(), 64, p.getZ() + 3.5, java.util.Set.of(), 0, 0, true);
			});
			ctx.waitTicks(30);
			ctx.takeScreenshot("jolly_74_home_a");
			ctx.waitFor(mc -> !dev.jolly.feature.City.in(mc.level) && !(mc.gui.screen() instanceof net.minecraft.client.gui.screens.LevelLoadingScreen), 400);
			ctx.waitTicks(12);
			ctx.takeScreenshot("jolly_74_home_b");
			ctx.waitTicks(60);
			ctx.takeScreenshot("jolly_74_home_c");
			if (ctx.computeOnClient(mc -> dev.jolly.feature.City.in(mc.level) || dev.jolly.client.CityArrival.on())) throw new AssertionError("not home, or the picture stays");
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
			// home through the portal at the gas station
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				var out = dev.jolly.world.Calora.of(p.level()).nearestWayOut(at[0].clerk());
				p.teleportTo(p.level(), out.getX() + 0.5, 64, out.getZ() - 6.5, java.util.Set.of(), 0, 0, true);
			});
			ctx.waitTicks(50);
			ctx.takeScreenshot("jolly_87_way_out");
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				p.teleportTo(p.level(), p.getX(), 64, p.getZ() + 6.5, java.util.Set.of(), 0, 0, true);
			});
			ctx.waitTicks(130);
			boolean home = sp.getServer().computeOnServer(server -> server.getPlayerList().getPlayers().getFirst().level() == server.overworld());
			if (!home) throw new AssertionError("the portal at the gas station does not lead home");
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
			for (int i = 0; i < 20 && !came; i++) {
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

	private static net.minecraft.world.entity.Mob put(ServerPlayer p, String mob, double right, double ahead, boolean ai) {
		var m = (net.minecraft.world.entity.Mob) net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getValue(dev.jolly.JollyMod.id(mob)).create(p.level(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
		m.snapTo(p.getX() - right, p.getY(), p.getZ() + ahead, 180, 0);
		m.setYBodyRot(180);
		m.setYHeadRot(180);
		m.setNoAi(!ai);
		p.level().addFreshEntity(m);
		return m;
	}

	private static void clearMobs(TestSingleplayerContext sp) {
		sp.getServer().runCommand("kill @e[type=!player]"); // once for the mobs, once for what they dropped
		sp.getServer().runCommand("kill @e[type=!player]");
	}

	/** All Christmas mobs: looks by day and night, walking, fighting, and what they drop. */
	private static void christmasMobs(ClientGameTestContext ctx, TestSingleplayerContext sp) {
		var names = java.util.List.copyOf(dev.jolly.JollyRegistry.CHRISTMAS_MOBS.keySet());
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

	private static dev.jolly.entity.Car myCar(net.minecraft.client.Minecraft mc) {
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

	private static dev.jolly.entity.Car putCar(net.minecraft.server.level.ServerLevel level, dev.jolly.entity.Car.Kind kind, double x, double y, double z, float yaw) {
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
			sp.getServer().runCommand("gamerule advance_time false");
			sp.getServer().runCommand("gamerule advance_weather false");
			sp.getServer().runCommand("weather clear");
			sp.getServer().runCommand("time set 1000");
			// a stone runway: 25 wide, from 40 behind to 260 ahead (south), cleared 12 high
			sp.getServer().runOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				p.teleportTo(0.5, 200, 0.5);
			});
			ctx.waitTicks(20);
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
			float[] pitch = new float[60];
			double firstGearTop = dev.jolly.entity.Car.Kind.CIVIC_TYPE_R.gearTop(1), firstGearFastest = 0;
			for (int t = 0; t < 60; t++) {
				ctx.waitTick();
				if (t < 22) firstGearFastest = Math.max(firstGearFastest, ctx.computeOnClient(mc -> myCar(mc).getDeltaMovement().horizontalDistance()));
				if (t == 22 || t == 37 || t == 50) ctx.runOnClient(mc -> dev.jolly.client.CarGears.shift(myCar(mc), myCar(mc).gear() + 1));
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
			for (int t = 0; t < 60; t++) {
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
			System.out.printf(java.util.Locale.ROOT, "CARS civic drove %.1f blocks in 3 s, now %.0f km/h%n", drove, sedanSpeed * dev.jolly.entity.Car.KMH);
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
		if (rolling < 0.1 || braked > rolling * 0.5) throw new AssertionError("the handbrake did not slow the car: " + rolling + " -> " + braked);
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
