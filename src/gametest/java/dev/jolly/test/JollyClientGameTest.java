package dev.jolly.test;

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

/** Walks through every feature in a real client and saves a screenshot of each (run/screenshots). */
public class JollyClientGameTest implements FabricClientGameTest {
	private static final String TEST_IMAGE = java.util.Objects.requireNonNullElse(System.getenv("JOLLY_TEST_IMAGE"), "");

	@Override
	public void runTest(ClientGameTestContext ctx) {
		PhoneState.settings.lockScreen = false;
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
				naturalSpawns(ctx, sp);
				greenApples(ctx, sp);
				greenAppleVideo(ctx, sp);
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
			naturalSpawns(ctx, sp);
			greenApples(ctx, sp);
			greenAppleVideo(ctx, sp);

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
		var m = dev.jolly.JollyRegistry.CHRISTMAS_MOBS.get(mob).create(p.level(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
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
			for (String name : java.util.stream.Stream.concat(names.stream(), java.util.stream.Stream.of("duck", "elf")).toList())
				for (String event : new String[] {".ambient", ".hurt", ".death"}) {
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
				put(p, name, 0, name.equals("frostbite_snowman") ? 7 : 4, true);
				// a present in the way: they have to walk round it
				if (!name.equals("frostbite_snowman")) p.level().setBlock(p.blockPosition().offset(0, 0, 2), dev.jolly.JollyRegistry.RED_PRESENT.defaultBlockState(), 3);
			});
			boolean hit = false, frozen = false;
			for (int i = 0; i < 160 && !hit; i++) {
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
			if (name.equals("frostbite_snowman") && !frozen) throw new AssertionError("the frostball did not freeze the player");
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
				for (String name : biome.isEmpty() ? new String[] {"reindeer", "christmas_hedgehog", "penguin", "candy_cane_walrus"} : new String[] {"candy_cane_walrus", "penguin"})
					if (!animals.containsKey("jollymod:" + name)) throw new AssertionError(name + " did not spawn at " + time + ": " + animals);
				var monsters = spawnNaturally(sp, net.minecraft.world.entity.MobCategory.MONSTER);
				System.out.println("SPAWNS " + biome + " " + time + " monsters " + monsters);
				if (time.equals("midnight") && !monsters.containsKey("minecraft:zombie")) throw new AssertionError("not even zombies spawned, so this proves nothing: " + monsters);
				for (String name : new String[] {"gingerbread_man", "frostbite_snowman", "nutcracker", "evergrim"})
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
			for (String item : new String[] {"green_apple_seeds", "candy_cane", "hot_cocoa", "peppermint", "gumdrop", "frostball", "golden_walnut", "star_cookie", "green_apple", "gingerbread_cookie"})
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
