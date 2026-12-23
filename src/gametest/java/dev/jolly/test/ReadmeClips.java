package dev.jolly.test;

import java.nio.file.Path;
import java.util.List;
import java.util.function.IntConsumer;
import dev.jolly.client.phone.PhoneScreen;
import dev.jolly.client.phone.PhoneState;
import dev.jolly.entity.Car;
import dev.jolly.entity.SantaSleigh;
import dev.jolly.feature.Guns;
import dev.jolly.feature.Pockets;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.CameraType;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Records the README's clips as single pictures in build/run/clientGameTest/clips; tools/readme_gifs.py makes GIFs of them. JOLLY_CLIPS=phone,parry picks some. */
final class ReadmeClips {
	private ReadmeClips() {}

	private static final String ONLY = System.getenv("JOLLY_CLIPS");

	private static boolean wanted(String... names) {
		for (String n : names) if (ONLY == null || List.of(ONLY.split(",")).contains(n)) return true;
		return false;
	}

	/** One picture a tick; the name says when it was taken, in ticks and in milliseconds. */
	private static void clip(ClientGameTestContext ctx, String name, int ticks, IntConsumer step) {
		ctx.runOnClient(mc -> {
			mc.gui.hud.getChat().clearMessages(false);
			PhoneState.banners.clear();
			mc.gui.toastManager().clear();
		});
		for (int i = 0; i < ticks; i++) {
			step.accept(i);
			frame(ctx, name, i); // takes a tick itself
		}
	}

	private static void frame(ClientGameTestContext ctx, String name, int i) {
		long tick = ctx.computeOnClient(mc -> {
			mc.gui.toastManager().clear();
			mc.gui.hud.getChat().clearMessages(false);
			return mc.level == null ? 0 : mc.level.getGameTime();
		});
		ctx.takeScreenshot(TestScreenshotOptions.of(String.format("%s_%04d_%d_%d", name, i, tick, System.nanoTime() / 1000000)).disableCounterPrefix().withDestinationDir(Path.of("clips").toAbsolutePath()));
	}

	private static ServerPlayer player(net.minecraft.server.MinecraftServer s) {
		return s.getPlayerList().getPlayers().getFirst();
	}

	private static void view(ClientGameTestContext ctx, CameraType type, int fov) {
		ctx.runOnClient(mc -> {
			mc.options.setCameraType(type);
			mc.options.fov().set(fov);
		});
	}

	static void record(ClientGameTestContext ctx) {
		ctx.runOnClient(mc -> mc.getWindow().setWindowed(1280, 720));
		if (wanted("phone", "pockets", "swing", "parry", "bash", "throw", "elytra", "santa", "ducks", "animals", "monsters", "farm", "tv", "blood", "drift", "crash", "gas", "mechanic", "steal"))
			try (TestSingleplayerContext sp = ctx.worldBuilder().adjustSettings(w -> w.setGenerateStructures(false)).create()) {
				var server = sp.getServer();
				for (String c : List.of("gamerule send_command_feedback false", "gamerule show_advancement_messages false", "gamerule spawn_mobs false", "gamerule advance_time false", "time set 3000", "weather clear", "gamemode creative @a", "tp @a 0.5 -60 0.5 0 0")) server.runCommand(c);
				ctx.waitTicks(20);
				// a clearing in a spruce wood, instead of bare flat land
				for (int i = 0; i < 44; i++) {
					double a = i * 2.4, r = 15 + i * 0.35;
					server.runCommand("place feature minecraft:spruce " + (int) (Math.cos(a) * r) + " -60 " + (int) (Math.sin(a) * r));
				}
				ctx.waitTicks(40);
				onFoot(ctx, sp);
				christmas(ctx, sp);
				cars(ctx, sp);
			}
		if (wanted("arrive", "guns", "wheel")) calora(ctx);
	}

	private static void onFoot(ClientGameTestContext ctx, TestSingleplayerContext sp) {
		var server = sp.getServer();
		if (wanted("phone")) {
			view(ctx, CameraType.FIRST_PERSON, 70);
			clip(ctx, "phone", 78, i -> {
				if (i == 3) ctx.setScreen(PhoneScreen::open);
				if (i == 34) {
					double[] at = ctx.computeOnClient(mc -> {
						var phone = (PhoneScreen) mc.gui.screen();
						double gui = mc.getWindow().getGuiScale();
						return new double[] {(phone.screenLeft() + phone.guiScale() * 171) * gui, (phone.screenTop() + phone.guiScale() * 126) * gui};
					});
					ctx.getInput().setCursorPos(at[0], at[1]);
				}
				if (i == 38) ctx.getInput().holdMouse(0);
				if (i == 42) ctx.getInput().releaseMouse(0);
				if (i == 66) ctx.runOnClient(mc -> ((PhoneScreen) mc.gui.screen()).closePhone());
			});
			ctx.setScreen(() -> null);
		}
		if (wanted("pockets")) {
			view(ctx, CameraType.THIRD_PERSON_FRONT, 45);
			server.runCommand("tp @a 0.5 -60 0.5 0 5");
			server.runCommand("item replace entity @a weapon.mainhand with diamond_sword");
			ctx.waitTicks(20);
			clip(ctx, "pockets", 50, i -> {
				if (i == 10) ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_V);
				if (i == 20) server.runCommand("item replace entity @a weapon.mainhand with torch");
				if (i == 30) ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_X);
			});
			server.runOnServer(s -> player(s).removeAttached(Pockets.POCKETS));
		}
		server.runCommand("clear @a");
		server.runCommand("gamemode survival @a");
		server.runCommand("effect give @a resistance infinite 2 true");
		if (wanted("swing")) {
			server.runCommand("item replace entity @a weapon.mainhand with diamond_sword");
			server.runCommand("tp @a 0.5 -60 0.5 0 50");
			view(ctx, CameraType.FIRST_PERSON, 70);
			ctx.waitTicks(30);
			clip(ctx, "swing", 70, i -> {
				if (i == 5) ctx.getInput().holdKey(o -> o.keyUse);
				if (i == 14) ctx.getInput().holdKey(o -> o.keyAttack);
				if (i == 36) view(ctx, CameraType.THIRD_PERSON_BACK, 35);
			});
			ctx.getInput().releaseKey(o -> o.keyAttack);
			ctx.getInput().releaseKey(o -> o.keyUse);
		}
		if (wanted("parry")) {
			server.runCommand("item replace entity @a weapon.mainhand with diamond_sword");
			server.runCommand("tp @a 0.5 -60 0.5 0 0");
			view(ctx, CameraType.FIRST_PERSON, 70);
			ctx.waitTicks(30);
			int husk = husk(server, 0.5, 6, true);
			int[] hit = {-1};
			clip(ctx, "parry", 75, i -> {
				if (hit[0] >= 0 && i > hit[0] + 26) server.runCommand("kill @e[type=husk]");
				boolean near = hit[0] < 0 && server.computeOnServer(s -> player(s).level().getEntity(husk) instanceof Entity e && e.distanceTo(player(s)) < 2.1);
				if (near) {
					ctx.getInput().holdKey(o -> o.keyUse);
					hit[0] = i + 2;
				}
				if (i == hit[0]) server.runOnServer(s -> {
					ServerPlayer p = player(s);
					if (p.level().getEntity(husk) instanceof net.minecraft.world.entity.Mob z) {
						z.swing(InteractionHand.MAIN_HAND, z.getItemInHand(InteractionHand.MAIN_HAND).getAttackAnimation(), true);
						p.hurtServer(p.level(), p.damageSources().mobAttack(z), 6);
					}
				});
				if (i == hit[0] + 14) ctx.getInput().releaseKey(o -> o.keyUse);
			});
			ctx.getInput().releaseKey(o -> o.keyUse);
			clear(ctx, sp);
			ctx.waitTicks(25);
			int archer = server.computeOnServer(s -> {
				var a = EntityTypes.SKELETON.create(player(s).level(), EntitySpawnReason.COMMAND);
				a.setNoAi(true);
				a.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
				a.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
				a.snapTo(0.5, -60, 9.5, 180, 0);
				a.setYBodyRot(180);
				a.setYHeadRot(180);
				player(s).level().addFreshEntity(a);
				return a.getId();
			});
			ctx.waitTicks(15);
			clip(ctx, "arrow", 40, i -> {
				if (i == 8) server.runOnServer(s -> {
					ServerPlayer p = player(s);
					var arrow = new net.minecraft.world.entity.projectile.arrow.Arrow(p.level(), 0.5, -58.5, 8.6, new ItemStack(Items.ARROW), null);
					arrow.setOwner(p.level().getEntity(archer));
					arrow.shoot(0, 0.03, -1, 1.6F, 0);
					p.level().addFreshEntity(arrow);
				});
				if (i == 10) ctx.getInput().holdKey(o -> o.keyUse);
				if (i == 28) ctx.getInput().releaseKey(o -> o.keyUse);
			});
			ctx.getInput().releaseKey(o -> o.keyUse);
			clear(ctx, sp);
		}
		server.runCommand("clear @a");
		if (wanted("bash", "throw")) {
			server.runCommand("item replace entity @a weapon.offhand with shield[base_color=red,banner_patterns=[{pattern:\"minecraft:creeper\",color:\"black\"}]]");
			view(ctx, CameraType.FIRST_PERSON, 70);
			for (boolean bash : new boolean[] {true, false}) {
				server.runCommand("tp @a 0.5 -60 0.5 0 0");
				ctx.waitTicks(30);
				if (bash) for (double x : new double[] {-0.6, 1.7}) husk(server, x, 6, true);
				else for (double[] at : new double[][] {{0.5, 7}, {4.5, 10}, {-0.5, 13}}) husk(server, at[0], at[1], false);
				ctx.waitTicks(10);
				boolean[] done = {false};
				clip(ctx, bash ? "bash" : "throw", 55, i -> {
					if (i == 2 && !bash) ctx.getInput().holdKey(o -> o.keyShift);
					if (i == 4) ctx.getInput().holdKey(o -> o.keyUse);
					if (done[0] || i < 14) return;
					if (bash && server.computeOnServer(s -> s.overworld().getEntitiesOfClass(net.minecraft.world.entity.monster.zombie.Zombie.class, player(s).getBoundingBox().inflate(3)).size() < 2) && i < 40) return;
					ctx.getInput().pressKey(o -> o.keyAttack);
					done[0] = true;
				});
				ctx.getInput().releaseKey(o -> o.keyUse);
				if (!bash) ctx.getInput().releaseKey(o -> o.keyShift);
				clear(ctx, sp);
			}
			server.runCommand("clear @a");
		}
		if (wanted("blood")) {
			server.runCommand("item replace entity @a weapon.mainhand with diamond_sword");
			server.runCommand("tp @a 0.5 -60 0.5 0 15");
			view(ctx, CameraType.FIRST_PERSON, 70);
			server.runCommand("summon pig 0.5 -60 3 {NoAI:1b,Rotation:[90f,0f],Health:40f,attributes:[{id:\"max_health\",base:40}]}");
			ctx.waitTicks(30);
			clip(ctx, "blood", 45, i -> {
				if (i % 14 == 5) ctx.getInput().pressKey(o -> o.keyAttack);
			});
			clear(ctx, sp);
			server.runCommand("clear @a");
		}
		if (wanted("elytra")) {
			server.runCommand("effect clear @a");
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
				p.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.DIAMOND_LEGGINGS));
				p.getInventory().setItem(9, new ItemStack(Items.ELYTRA));
			});
			ctx.waitTicks(10);
			ctx.setScreen(() -> new net.minecraft.client.gui.screens.inventory.InventoryScreen(net.minecraft.client.Minecraft.getInstance().player));
			clip(ctx, "elytra", 26, i -> {
				if (i == 14) ctx.runOnClient(mc -> mc.gameMode.handleContainerInput(0, 9, 0, net.minecraft.world.inventory.ContainerInput.QUICK_MOVE, mc.player));
			});
			ctx.setScreen(() -> null);
			view(ctx, CameraType.THIRD_PERSON_BACK, 70);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				p.teleportTo(p.level(), 0.5, -30, -50, java.util.Set.of(), 0, 12, true);
				p.setOnGround(false);
				p.tryToStartFallFlying();
			});
			ctx.waitTicks(12);
			clip(ctx, "glide", 45, i -> {});
			view(ctx, CameraType.FIRST_PERSON, 70);
			server.runCommand("clear @a");
			server.runOnServer(s -> player(s).stopFallFlying());
		}
		if (wanted("steal")) {
			server.runCommand("clear @a");
			server.runCommand("tp @a 0.5 -60 0.5 0 0");
			ctx.waitTicks(10);
			view(ctx, CameraType.THIRD_PERSON_BACK, 60);
			int car = server.computeOnServer(s -> {
				ServerPlayer p = player(s);
				var c = JollyClientGameTest.putCar(p.level(), Car.Kind.CIVIC_TYPE_R, 0.5, -60, 3.5, -90);
				var m = dev.jolly.JollyRegistry.MOTORIST.create(p.level(), EntitySpawnReason.COMMAND);
				m.setLook(6);
				m.snapTo(c.getX(), c.getY(), c.getZ(), 0, 0);
				p.level().addFreshEntity(m);
				m.startRiding(c, true, false);
				Vec3 at = dev.jolly.feature.Theft.world(c.position(), -90, new Vec3(2, 0, 0));
				p.teleportTo(p.level(), at.x, at.y, at.z, java.util.Set.of(), 180, 15, true);
				return c.getId();
			});
			ctx.waitTicks(12);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				p.getRandom().setSeed(JollyClientGameTest.seedFor(p, false));
				((Car) p.level().getEntity(car)).interact(p, InteractionHand.MAIN_HAND, Vec3.ZERO);
			});
			clip(ctx, "steal", 110, i -> {});
			server.runOnServer(s -> player(s).stopRiding());
		}
		server.runCommand("gamemode creative @a");
		server.runCommand("effect clear @a");
	}

	/** No creatures, and nothing left of the smoke they leave. */
	private static void clear(ClientGameTestContext ctx, TestSingleplayerContext sp) {
		JollyClientGameTest.clearMobs(sp);
		sp.getServer().runCommand("effect clear @a hunger");
		ctx.waitTicks(60);
	}

	private static int husk(TestServerContext server, double x, double z, boolean ai) {
		return server.computeOnServer(s -> {
			var h = EntityTypes.HUSK.create(player(s).level(), EntitySpawnReason.COMMAND);
			h.setNoAi(!ai);
			h.snapTo(x, -60, z, 180, 0);
			h.setYBodyRot(180);
			h.setYHeadRot(180);
			player(s).level().addFreshEntity(h);
			if (ai) h.setTarget(player(s));
			return h.getId();
		});
	}

	private static void christmas(ClientGameTestContext ctx, TestSingleplayerContext sp) {
		var server = sp.getServer();
		view(ctx, CameraType.FIRST_PERSON, 70);
		if (wanted("santa")) {
			server.runCommand("tp @a 5.5 -60 5.5 -90 -8");
			server.runCommand("jolly decorate 3");
			server.runCommand("time set 13000");
			ctx.runOnClient(mc -> mc.options.gamma().set(1.0));
			view(ctx, CameraType.FIRST_PERSON, 40);
			ctx.waitTicks(60);
			server.runCommand("jolly santa");
			ctx.waitFor(mc -> santa(mc) != null && santa(mc).distanceTo(mc.player) < 45, 600);
			clip(ctx, "santa", 90, i -> ctx.runOnClient(mc -> {
				if (santa(mc) != null) mc.player.lookAt(EntityAnchorArgument.Anchor.EYES, santa(mc).position());
			}));
			server.runCommand("time set 3000");
			clear(ctx, sp);
		}
		if (wanted("ducks", "animals", "monsters")) {
			var names = List.copyOf(dev.jolly.JollyRegistry.CHRISTMAS_MOBS.keySet());
			for (String what : List.of("ducks", "animals", "monsters")) {
				if (!wanted(what)) continue;
				boolean night = what.equals("monsters");
				server.runCommand("tp @a 0.5 -60 0.5 0 " + (what.equals("ducks") ? 18 : 10));
				server.runCommand("time set " + (night ? 12900 : 3000));
				view(ctx, CameraType.FIRST_PERSON, 50);
				ctx.runOnClient(mc -> mc.options.gamma().set(night ? 1.0 : 0.5));
				ctx.waitTicks(20);
				var mobs = what.equals("ducks") ? List.of("duck", "duck", "duck", "elf") : what.equals("animals") ? names.subList(0, 4) : names.subList(4, 7); // the later ones stay a surprise
				int[] ids = server.computeOnServer(s -> {
					int[] out = new int[mobs.size()];
					for (int i = 0; i < out.length; i++) out[i] = JollyClientGameTest.put(player(s), mobs.get(i), -5 - i * 0.7, what.equals("ducks") ? 2.5 + i * 0.7 : 4 + i * 1.3, true).getId();
					return out;
				});
				ctx.waitTicks(8);
				clip(ctx, what, 80, i -> {
					if (i % 10 == 0) server.runOnServer(s -> {
						for (int n = 0; n < ids.length; n++) if (player(s).level().getEntity(ids[n]) instanceof net.minecraft.world.entity.Mob m) m.getNavigation().moveTo(0.5 - 7, -60, m.getZ(), 1);
					});
				});
				clear(ctx, sp);
			}
			server.runCommand("time set 3000");
		}
		if (wanted("farm")) {
			server.runCommand("fill -5 -61 4 6 -61 7 farmland[moisture=7]");
			String[] rows = {"wheat[age=7]", "carrots[age=7]", "potatoes[age=7]", "beetroots[age=3]"};
			for (int i = 0; i < 4; i++) server.runCommand("fill -5 -60 " + (4 + i) + " 6 -60 " + (4 + i) + " " + rows[i]);
			server.runCommand("tp @a 0.5 -58 -1 0 25");
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				p.getAbilities().flying = true;
				p.onUpdateAbilities();
				var j = (dev.jolly.entity.Jabba) JollyClientGameTest.put(p, "jabba", 0, 3.5, true);
				j.snapTo(1, -60, 3, 180, 0);
				j.tame(p);
				String problem = j.job.farm(p);
				if (problem != null) throw new AssertionError(problem);
			});
			ctx.waitTicks(20);
			clip(ctx, "farm", 160, i -> {});
			clear(ctx, sp);
			server.runCommand("fill -8 -60 2 9 -58 10 air");
			server.runCommand("fill -8 -61 2 9 -61 10 grass_block");
			clear(ctx, sp);
		}
		if (wanted("tv")) {
			server.runCommand("tp @a 0.5 -60 0.5 180 0");
			server.runOnServer(s -> {
				var at = new BlockPos(0, -59, -3);
				s.overworld().setBlockAndUpdate(at, dev.jolly.JollyRegistry.TV.defaultBlockState().setValue(dev.jolly.block.TvBlock.FACING, net.minecraft.core.Direction.SOUTH));
				s.overworld().setBlockAndUpdate(at.below(), net.minecraft.world.level.block.Blocks.SPRUCE_PLANKS.defaultBlockState());
			});
			ctx.waitTicks(10);
			server.runCommand("execute as @p at @p rotated 180 0 run tv play https://interactive-examples.mdn.mozilla.net/media/cc0-videos/flower.webm");
			ctx.waitTicks(260);
			clip(ctx, "tv", 60, i -> {});
			server.runCommand("execute as @p at @p rotated 180 0 run tv stop");
			server.runCommand("fill -2 -60 -4 2 -57 -3 air");
		}
	}

	private static SantaSleigh santa(net.minecraft.client.Minecraft mc) {
		for (var e : mc.level.entitiesForRendering()) if (e instanceof SantaSleigh s) return s;
		return null;
	}

	private static void cars(ClientGameTestContext ctx, TestSingleplayerContext sp) {
		var server = sp.getServer();
		for (String what : List.of("drift", "crash")) {
			if (!wanted(what)) continue;
			boolean drift = what.equals("drift");
			int x = drift ? 400 : 800;
			server.runCommand("tp @p " + x + " -60 0");
			ctx.waitTicks(40);
			for (int z = -20; z < 180; z += 20) server.runCommand("fill " + (x - 50) + " -61 " + z + " " + (x + 50) + " -61 " + (z + 19) + " gray_concrete");
			if (!drift) server.runCommand("fill " + (x - 6) + " -60 40 " + (x + 6) + " -56 41 stone_bricks");
			server.runOnServer(s -> player(s).startRiding(JollyClientGameTest.putCar(player(s).level(), drift ? Car.Kind.JESKO : Car.Kind.CIVIC_TYPE_R, x, -60, 0, 0), true, false));
			ctx.waitFor(mc -> JollyClientGameTest.myCar(mc) != null, 60);
			ctx.runOnClient(mc -> {
				mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
				mc.player.setYRot(0);
				mc.player.setXRot(12);
				dev.jolly.client.CarGears.shift(JollyClientGameTest.myCar(mc), 3);
			});
			ctx.waitTicks(70);
			JollyClientGameTest.launch(ctx, drift ? 1.6 : 1.5);
			ctx.getInput().holdKey(o -> o.keyUp);
			clip(ctx, what, drift ? 90 : 60, i -> {
				if (!drift) { // from the side, to see what comes off
					ctx.runOnClient(mc -> mc.player.setYRot(55));
					return;
				}
				if (i == 8) ctx.getInput().holdKey(o -> o.keyLeft);
				if (i == 10 || i == 45) ctx.getInput().holdKey(o -> o.keyJump);
				if (i == 28 || i == 62) ctx.getInput().releaseKey(o -> o.keyJump);
				if (i == 34) ctx.getInput().releaseKey(o -> o.keyLeft);
				if (i == 42) ctx.getInput().holdKey(o -> o.keyRight);
				if (i == 68) ctx.getInput().releaseKey(o -> o.keyRight);
			});
			ctx.getInput().releaseKey(o -> o.keyUp);
			server.runOnServer(s -> player(s).getVehicle().discard());
			ctx.waitTicks(10);
		}
		if (wanted("gas")) {
			server.runCommand("tp @p 1200 -60 0 0 5");
			ctx.waitTicks(40);
			server.runOnServer(s -> {
				dev.jolly.feature.Roadside.build(s.overworld(), new BlockPos(1200, -60, 20), dev.jolly.feature.Roadside.Kind.GAS_STATION);
				JollyClientGameTest.putCar(s.overworld(), Car.Kind.MUSTANG, 1200, -60, 36, 90);
			});
			ctx.waitTicks(40);
			view(ctx, CameraType.FIRST_PERSON, 70);
			clip(ctx, "gas", 90, i -> ctx.runOnClient(mc -> {
				double a = Math.toRadians(-35 + i * 0.8);
				mc.player.getAbilities().flying = true;
				mc.player.setPos(1200 + Math.sin(a) * 24, -54, 22 + Math.cos(a) * 24);
				mc.player.lookAt(EntityAnchorArgument.Anchor.EYES, new Vec3(1200, -58, 22));
			}));
		}
		if (wanted("mechanic")) {
			server.runCommand("tp @p 1600.5 -60 0.5 0 10");
			ctx.waitTicks(40);
			server.runCommand("gamemode survival @a");
			server.runOnServer(s -> {
				dev.jolly.feature.Roadside.build(s.overworld(), new BlockPos(1720, -60, 40), dev.jolly.feature.Roadside.Kind.GARAGE);
				var car = dev.jolly.JollyRegistry.CAR.create(s.overworld(), EntitySpawnReason.COMMAND);
				car.setKind(Car.Kind.CIVIC_TYPE_R);
				car.restore(0.7F, 0.6F, 0b1001, java.util.UUID.randomUUID(), player(s).getUUID());
				car.snapTo(1603.5, -60, 5.5, 70, 0);
				s.overworld().addFreshEntity(car);
			});
			view(ctx, CameraType.FIRST_PERSON, 70);
			ctx.waitTicks(40);
			ctx.setScreen(PhoneScreen::open);
			ctx.waitTicks(5);
			ctx.runOnClient(mc -> {
				PhoneScreen phone = (PhoneScreen) mc.gui.screen();
				phone.launch(phone.find(dev.jolly.client.phone.apps.RoadsideApp.class));
			});
			ctx.waitTicks(15);
			if (!ctx.computeOnClient(mc -> {
				var app = ((PhoneScreen) mc.gui.screen()).find(dev.jolly.client.phone.apps.RoadsideApp.class);
				for (int y = 0; y < 400; y += 5) if (app.click(80, y, 0)) return true;
				return false;
			})) throw new AssertionError("no button in the app");
			ctx.waitTicks(5);
			ctx.setScreen(() -> null);
			ctx.waitFor(mc -> tow(mc) != null && tow(mc).distanceTo(mc.player) < 28, 600);
			clip(ctx, "mechanic", 110, i -> ctx.runOnClient(mc -> {
				if (tow(mc) != null) mc.player.lookAt(EntityAnchorArgument.Anchor.EYES, tow(mc).position().add(0, 1, 0));
			}));
			server.runCommand("gamemode creative @a");
		}
	}

	private static Car tow(net.minecraft.client.Minecraft mc) {
		for (var e : mc.level.entitiesForRendering()) if (e instanceof Car c && c.kind() == Car.Kind.CYBERTRUCK) return c;
		return null;
	}

	private static void calora(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			var server = sp.getServer();
			for (String c : List.of("gamerule send_command_feedback false", "gamerule show_advancement_messages false", "gamerule advance_time false", "gamemode survival @a", "effect give @a resistance infinite 4 true", "time set 3000")) server.runCommand(c);
			ctx.runOnClient(mc -> mc.options.renderDistance().set(12));
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				var level = p.level();
				var frame = net.minecraft.world.level.block.Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.PINK);
				var at = p.blockPosition().south(4);
				for (int x = -1; x <= 2; x++) for (int y = -1; y <= 3; y++) level.setBlockAndUpdate(at.offset(x, y, 0), (x < 0 || x > 1 || y < 0 || y > 2 ? frame : net.minecraft.world.level.block.Blocks.AIR).defaultBlockState());
				if (!dev.jolly.feature.Dimensions.light(level, at, frame)) throw new AssertionError("the portal did not light");
				p.teleportTo(level, at.getX() + 1, at.getY(), at.getZ() - 3.5, java.util.Set.of(), 0, 0, true);
			});
			ctx.waitTicks(20);
			ctx.getInput().holdKey(o -> o.keyUp);
			double inside = server.computeOnServer(s -> player(s).getZ()) + 3.2;
			for (int i = 0; i < 160 && !ctx.computeOnClient(mc -> mc.gui.screen() instanceof net.minecraft.client.gui.screens.LevelLoadingScreen || dev.jolly.feature.City.in(mc.level)); i++) {
				if (ctx.computeOnClient(mc -> mc.player.getZ()) > inside) ctx.getInput().releaseKey(o -> o.keyUp);
				frame(ctx, "arrive", i);
			}
			ctx.waitFor(mc -> dev.jolly.feature.City.in(mc.level) && !(mc.gui.screen() instanceof net.minecraft.client.gui.screens.LevelLoadingScreen), 1200);
			for (int i = 0; i < 300 && (i < 3 || ctx.computeOnClient(mc -> dev.jolly.client.CityArrival.on())); i++) {
				frame(ctx, "arrive2", i);
			}
			ctx.waitTicks(60);
			server.runOnServer(s -> player(s).teleportTo(player(s).level(), player(s).getX(), player(s).getY(), player(s).getZ() - 4, java.util.Set.of(), -118, 0, true)); // look down the street
			ctx.waitTicks(20);
			if (wanted("guns", "wheel")) {
				server.runOnServer(s -> {
					var guns = Guns.Gun.values();
					for (int i = 0; i < guns.length; i++) {
						var stack = new ItemStack(guns[i].item);
						stack.set(Guns.LOADED, guns[i].magazine);
						player(s).getInventory().setItem(i < 3 ? i : 20 + i, stack);
					}
					player(s).getInventory().setItem(30, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(dev.jolly.JollyMod.id("bullets")), 64));
				});
				ctx.waitTicks(20);
				clip(ctx, "wheel", 34, i -> {
					if (i == 4) ctx.getInput().holdKey(com.mojang.blaze3d.platform.InputConstants.KEY_LALT);
					if (i > 8 && i < 17) ctx.runOnClient(mc -> dev.jolly.client.WeaponWheel.move(Math.sin(i * 0.33 - 2.6) * 25, -Math.cos(i * 0.33 - 2.6) * 25));
					if (i == 24) ctx.getInput().releaseKey(com.mojang.blaze3d.platform.InputConstants.KEY_LALT);
				});
				server.runOnServer(s -> {
					var stack = new ItemStack(Guns.Gun.RIFLE.item);
					stack.set(Guns.LOADED, 12);
					player(s).getInventory().setItem(player(s).getInventory().getSelectedSlot(), stack);
				});
				ctx.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
				ctx.waitTicks(20);
				clip(ctx, "guns", 110, i -> {
					if (i == 3) ctx.getInput().holdKey(o -> o.keyUse);
					if (i == 12) ctx.getInput().holdKey(o -> o.keyAttack);
					if (i == 32) ctx.getInput().releaseKey(o -> o.keyAttack);
					if (i == 36) ctx.getInput().releaseKey(o -> o.keyUse);
					if (i == 40) ctx.getInput().pressKey(com.mojang.blaze3d.platform.InputConstants.KEY_R);
				});
			}
		}
	}
}
