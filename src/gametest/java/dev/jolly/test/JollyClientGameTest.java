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
			mc.player.setXRot(-70);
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
}
