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
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** Walks through every feature in a real client and saves a screenshot of each (run/screenshots). */
public class JollyClientGameTest implements FabricClientGameTest {
	private static final String TEST_IMAGE = java.util.Objects.requireNonNullElse(System.getenv("JOLLY_TEST_IMAGE"), "");

	@Override
	public void runTest(ClientGameTestContext ctx) {
		PhoneState.settings.lockScreen = false;
		if ("cars".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			cars(ctx);
			return;
		}
		if ("jobs".equals(System.getenv("JOLLY_TEST_NEW_ONLY"))) {
			jabbaJobs(ctx);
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

			tvAndGore(ctx, sp);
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

	private static void tvAndGore(ClientGameTestContext ctx, TestSingleplayerContext sp) {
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

		// gore: a cow and a zombie killed with a sword
		sp.getServer().runOnServer(server -> {
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_SWORD));
			var level = p.level();
			level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(40)).forEach(net.minecraft.world.entity.Entity::discard); // wild animals would be counted too
			int i = 0;
			for (var type : java.util.List.of(net.minecraft.world.entity.EntityTypes.COW, net.minecraft.world.entity.EntityTypes.ZOMBIE)) {
				var mob = type.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				mob.snapTo(p.getX() - 1.5 + 3 * i++, p.getY(), p.getZ() - 4, 0, 0);
				((net.minecraft.world.entity.Mob) mob).setNoAi(true);
				level.addFreshEntity(mob);
			}
		});
		ctx.waitTicks(10);
		sp.getServer().runOnServer(server -> {
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			for (var e : p.level().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, p.getBoundingBox().inflate(8)))
				e.hurtServer(p.level(), p.damageSources().playerAttack(p), 1000);
		});
		ctx.waitTicks(4);
		ctx.runOnClient(mc -> mc.player.setXRot(30));
		ctx.takeScreenshot("jolly_11_gore_hit");
		ctx.waitTicks(30);
		long pieces = ctx.computeOnClient(mc -> java.util.stream.StreamSupport.stream(mc.level.entitiesForRendering().spliterator(), false)
			.filter(e -> e.getId() < -999_000).count());
		if (pieces != 4) throw new AssertionError("gore: expected 4 body pieces, got " + pieces);
		ctx.takeScreenshot("jolly_12_gore_pieces");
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

	/** Krampus stares, charges when looked in the eyes, lifts the player to his face, hands over a gift and vanishes. */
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
		for (int i = 0; i < 200 && state2.get() != dev.jolly.entity.Krampus.GRABBING; i++) ctx.waitTicks(1);
		if (state2.get() != dev.jolly.entity.Krampus.GRABBING) throw new AssertionError("Krampus never grabbed the player");
		double floor = sp.getServer().computeOnServer(server -> server.getPlayerList().getPlayers().getFirst().getY());
		ctx.waitTicks(20);
		if (sp.getServer().computeOnServer(server -> server.getPlayerList().getPlayers().getFirst().getY()) < floor + 0.3) throw new AssertionError("not lifted");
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
		ctx.takeScreenshot("jolly_26_krampus_grab");
		ctx.waitTicks(30);
		ctx.takeScreenshot("jolly_27_krampus_voice");
		ctx.waitTicks(dev.jolly.entity.Krampus.SCARE_TICKS);
		String result = sp.getServer().computeOnServer(server -> {
			ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
			if (server.overworld().getEntity(id[0]) != null) return "Krampus did not vanish";
			if (gifts(p) <= before[0]) return "no gift";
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

	/** All eight Christmas mobs: looks by day and night, walking, fighting, and what they drop. */
	private static void christmasMobs(ClientGameTestContext ctx, TestSingleplayerContext sp) {
		var names = java.util.List.copyOf(dev.jolly.JollyRegistry.CHRISTMAS_MOBS.keySet());
		var hostile = names.subList(4, 8);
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
				for (int i = 0; i < 4; i++) put(p, names.get(from + i), (i - 1.5) * 2.1, 5, false);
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

	private static int damage(ItemStack stack) {
		return stack.getDamageValue();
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
			int worn = damage(j.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST));
			System.out.println("JABBA lost " + lost + " of 10 damage in armor, chestplate worn by " + worn);
			j.setHealth(j.getMaxHealth());
			j.setNoAi(false);
			return lost > 6 || lost <= 0 ? "armor does not protect: " + lost : worn == 0 ? "armor does not wear out" : null;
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
		int left = 3, blows = 0;
		for (int i = 0; i < 600 && left > 0; i++) {
			ctx.waitTicks(1);
			left = sp.getServer().computeOnServer(server -> {
				ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
				return (int) p.level().getEntitiesOfClass(net.minecraft.world.entity.monster.zombie.Zombie.class, p.getBoundingBox().inflate(40)).stream().filter(net.minecraft.world.entity.LivingEntity::isAlive).count();
			});
			int now = sp.getServer().computeOnServer(server -> damage(jabba(server.getPlayerList().getPlayers().getFirst()).getMainHandItem()));
			if (now > 0 && blows == 0) ctx.takeScreenshot("jolly_47_jabba_sword");
			blows = now;
		}
		System.out.println("JABBA left " + left + " zombies, sword worn by " + blows);
		if (left > 0 || blows == 0) throw new AssertionError("Jabba did not fight with his sword: zombies=" + left + " sword=" + blows);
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
		double bouncedZ = ctx.computeOnClient(mc -> myCar(mc).getZ());
		System.out.printf(java.util.Locale.ROOT, "CARS bounced back from z %.1f to %.1f%n", hitZ, bouncedZ);
		if (hitZ - bouncedZ < 0.5) throw new AssertionError("the car did not bounce back off the wall: " + hitZ + " -> " + bouncedZ);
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
		for (var e : server.overworld().getAllEntities()) if (e instanceof dev.jolly.entity.Jabba j && j.isTame() && j.isAlive()) found.add(j);
		return found;
	}

	private static String report(dev.jolly.entity.Jabba j) {
		return j.job.kind() + " " + j.job.phase() + " at " + j.blockPosition().toShortString() + ", " + j.job.distanceFromHome() + " from home, health " + j.getHealth()
			+ ", tool " + j.getOffhandItem() + " worn " + j.getOffhandItem().getDamageValue() + ", target " + j.getTarget() + ", pack " + j.storage.getItems().stream().filter(i -> !i.isEmpty()).toList();
	}

	/** In a world of its own: refuses without a good tool, then one mines, one chops and one digs far away, over a restart. */
	private static void jabbaJobs(ClientGameTestContext ctx) {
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
			for (int round = 0; round < 150; round++) { // 30000 ticks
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
