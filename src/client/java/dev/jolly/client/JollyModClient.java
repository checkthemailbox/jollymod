package dev.jolly.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import dev.jolly.JollyMod;
import dev.jolly.JollyRegistry;
import dev.jolly.client.phone.PhoneScreen;
import dev.jolly.client.phone.PhoneState;
import dev.jolly.client.phone.Canvas;
import dev.jolly.client.phone.CanvasTexture;
import dev.jolly.client.phone.Ui;
import dev.jolly.client.phone.apps.BrowserApp;
import dev.jolly.client.render.JollyEntityModel;
import dev.jolly.client.render.JollyModel;
import dev.jolly.client.render.JollyPlayerLayer;
import dev.jolly.client.render.SantaSleighRenderer;
import dev.jolly.feature.Pockets;
import dev.jolly.net.Net;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.resources.Identifier;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityTypes;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

public class JollyModClient implements ClientModInitializer {
	private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(JollyMod.id("jolly"));
	public static final KeyMapping PHONE_KEY = new KeyMapping("key.jollymod.phone", InputConstants.KEY_J, CATEGORY);
	public static final KeyMapping WHISTLE_KEY = new KeyMapping("key.jollymod.whistle", InputConstants.KEY_Z, CATEGORY);
	/** Was "left_pocket" on Z. The new name makes saved options let go of Z, which is the whistle now. */
	public static final KeyMapping LEFT_POCKET_KEY = new KeyMapping("key.jollymod.pocket_left", InputConstants.KEY_V, CATEGORY);
	public static final KeyMapping RIGHT_POCKET_KEY = new KeyMapping("key.jollymod.right_pocket", InputConstants.KEY_X, CATEGORY);
	public static final ModelLayerLocation PHONE_LAYER = new ModelLayerLocation(JollyMod.id("phone"), "main");

	@Override
	public void onInitializeClient() {
		dev.jolly.client.alpha.AlphaPack.init();
		KeyMappingHelper.registerKeyMapping(PHONE_KEY);
		KeyMappingHelper.registerKeyMapping(WHISTLE_KEY);
		KeyMappingHelper.registerKeyMapping(LEFT_POCKET_KEY);
		KeyMappingHelper.registerKeyMapping(RIGHT_POCKET_KEY);

		// models built in Blender, exported as JSON boxes
		SantaSleighRenderer.MODEL = JollyModel.load("santa_sleigh");
		JollyPlayerLayer.PHONE = JollyModel.load("phone");
		ModelLayerRegistry.registerModelLayer(SantaSleighRenderer.LAYER, SantaSleighRenderer.MODEL::createLayer);
		ModelLayerRegistry.registerModelLayer(PHONE_LAYER, JollyPlayerLayer.PHONE::createLayer);
		EntityRendererRegistry.register(JollyRegistry.SANTA_SLEIGH, SantaSleighRenderer::new);
		dev.jolly.block.TvBlock.openMenu = dev.jolly.client.tv.TvScreen::open;
		EntityRendererRegistry.register(JollyRegistry.NUKE, dev.jolly.client.render.NukeRenderer::new);
		EntityRendererRegistry.register(JollyRegistry.SHIELD, dev.jolly.client.render.ThrownShieldRenderer::new);
		dev.jolly.client.render.ThingRenderer.init();
		CannonKick.init();
		VrPlayers.init();
		dev.jolly.entity.Sled.clientSounds = SledSound::tick;
		EntityRendererRegistry.register(JollyRegistry.KRAMPUS, dev.jolly.client.krampus.KrampusRenderer::new);
		dev.jolly.client.world.WorldsClient.init();
		EntityRendererRegistry.register(JollyRegistry.JABBA, dev.jolly.client.render.JabbaRenderer::new);
		// working Jabbas at gas stations and garages: Jabba in his job's cap
		for (int i = 0; i < dev.jolly.client.render.JabbaRenderer.CAP_LAYERS.length; i++)
			ModelLayerRegistry.registerModelLayer(dev.jolly.client.render.JabbaRenderer.CAP_LAYERS[i], dev.jolly.client.render.JabbaRenderer.CAP_MODELS[i]::createLayer);
		EntityRendererRegistry.register(JollyRegistry.JABBA_WORKER, dev.jolly.client.render.JabbaRenderer::new);
		ClientPlayNetworking.registerGlobalReceiver(Net.WorkerS2C.TYPE, (p, c) -> WorkerScreen.open(p));
		// crashes the driver's game feels go to the server; parts that break off fly away here
		dev.jolly.entity.Car.clientCrash = (car, impact, dir, hit, victim) -> ClientPlayNetworking.send(
			new Net.CarCrashC2S(car.getId(), (float) impact, (float) dir.x, (float) dir.z, (float) hit.x, (float) hit.z, victim == null ? -1 : victim.getId()));
		dev.jolly.entity.Car.clientDebris = CarDebris::breakOff;
		dev.jolly.entity.Car.clientTilt = car -> ClientPlayNetworking.send(new Net.CarTiltC2S(car.getId(), car.tumbling(), car.flip, car.nose));
		ClientPlayNetworking.registerGlobalReceiver(Net.CarShoveS2C.TYPE, (p, c) -> {
			if (c.player().getVehicle() instanceof dev.jolly.entity.Car car && car.getId() == p.car()) car.shove(new net.minecraft.world.phys.Vec3(p.x(), p.y(), p.z()), p.spin(), p.roll());
		});
		ModelLayerRegistry.registerModelLayer(dev.jolly.client.alpha.SteveRenderer.LAYER, dev.jolly.client.alpha.SteveRenderer.Model::create);
		EntityRendererRegistry.register(JollyRegistry.STEVE, dev.jolly.client.alpha.SteveRenderer::new);
		dev.jolly.client.alpha.Glimpse.init();
		ClientPlayNetworking.registerGlobalReceiver(Net.GlimpseS2C.TYPE, (p, c) -> dev.jolly.client.alpha.Glimpse.begin(p));
		ClientPlayNetworking.registerGlobalReceiver(Net.GlimpseChunkS2C.TYPE, (p, c) -> dev.jolly.client.alpha.Glimpse.chunk(p));
		ClientPlayNetworking.registerGlobalReceiver(Net.GlimpseThingsS2C.TYPE, (p, c) -> dev.jolly.client.alpha.Glimpse.things(p));
		ClientPlayNetworking.registerGlobalReceiver(Net.GlimpseOpenS2C.TYPE, (p, c) -> dev.jolly.client.alpha.Glimpse.open(p));
		ClientTickEvents.END_CLIENT_TICK.register(dev.jolly.client.alpha.Glimpse::tick);
		ModelLayerRegistry.registerModelLayer(dev.jolly.client.render.MotoristRenderer.LAYER, dev.jolly.client.render.MotoristRenderer.Model::create);
		EntityRendererRegistry.register(JollyRegistry.MOTORIST, dev.jolly.client.render.MotoristRenderer::new);
		net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry.getInstance().register(JollyRegistry.BLOOD, sprites -> (options, level, x, y, z, xd, yd, zd, random) ->
			new dev.jolly.client.render.BloodParticle(level, x, y, z, xd, yd, zd, sprites, random));
		HudElementRegistry.addFirst(JollyMod.id("void"), dev.jolly.client.alpha.AlphaFall::draw);
		ClientTickEvents.END_CLIENT_TICK.register(dev.jolly.client.alpha.AlphaFall::tick);
		HudElementRegistry.addLast(JollyMod.id("parry"), (g, delta) -> ParryFlash.draw(g));
		HudElementRegistry.addLast(JollyMod.id("car_dashboard"), (g, delta) -> CarHud.draw(g));
		HudElementRegistry.addLast(JollyMod.id("shop_price"), (g, delta) -> ShopHud.draw(g));
		EntityRendererRegistry.register(JollyRegistry.CAR, dev.jolly.client.render.CarRenderer::new);
		dev.jolly.entity.Car.clientSounds = car -> {
			CarEngineSound.tick(car);
			CarScreechSound.tick(car);
		};
		dev.jolly.client.render.CarGpu.init();
		dev.jolly.client.render.CaloraLook.init();
		CityClient.init();
		PhoneScreen.register();
		dev.jolly.client.world.SlopeOutline.init();
		Scenes.init();
		Visit.init();
		WeaponWheel.init();
		dev.jolly.client.render.CarItemRenderer.register();
		dev.jolly.client.render.GunItemRenderer.register();
		// the driver's own game moves the car, from the keys it reads here
		dev.jolly.entity.Car.clientInput = p -> p instanceof net.minecraft.client.player.LocalPlayer lp ? lp.input.keyPresses : net.minecraft.world.entity.player.Input.EMPTY;
		net.minecraft.client.gui.screens.MenuScreens.register(JollyRegistry.JABBA_MENU, JabbaScreen::new);
		ClientTickEvents.END_CLIENT_TICK.register(dev.jolly.client.krampus.KrampusMusic::clientTick);
		ClientTickEvents.END_CLIENT_TICK.register(MechanicMusic::clientTick);
		ClientPlayNetworking.registerGlobalReceiver(Net.ParryS2C.TYPE, (p, c) -> ParryFlash.start());
		ClientPlayNetworking.registerGlobalReceiver(Net.DarkS2C.TYPE, (p, c) -> CityArrival.ride(p.on()));
		ClientTickEvents.END_CLIENT_TICK.register(dev.jolly.client.phone.JabbaCam::tick);
		JabbaPlacing.init();
		dev.jolly.client.render.DuckRenderer.MODEL = JollyModel.load("duck");
		dev.jolly.client.render.ElfRenderer.MODEL = JollyModel.load("elf");
		dev.jolly.client.render.GpuItemRenderer.MODEL = JollyModel.load("gpu");
		ModelLayerRegistry.registerModelLayer(dev.jolly.client.render.GpuItemRenderer.LAYER, dev.jolly.client.render.GpuItemRenderer.MODEL::createLayer);
		dev.jolly.client.render.GpuItemRenderer.register();
		ModelLayerRegistry.registerModelLayer(dev.jolly.client.render.DuckRenderer.LAYER, () -> dev.jolly.client.render.DuckRenderer.MODEL.createLayer(true));
		ModelLayerRegistry.registerModelLayer(dev.jolly.client.render.ElfRenderer.LAYER, () -> dev.jolly.client.render.ElfRenderer.MODEL.createLayer(true));
		EntityRendererRegistry.register(JollyRegistry.DUCK, dev.jolly.client.render.DuckRenderer::new);
		EntityRendererRegistry.register(JollyRegistry.ELF, dev.jolly.client.render.ElfRenderer::new);
		JollyRegistry.CHRISTMAS_MOBS.forEach((name, type) -> {
			JollyModel model = JollyModel.load(name);
			ModelLayerLocation layer = new ModelLayerLocation(JollyMod.id(name), "main");
			ModelLayerRegistry.registerModelLayer(layer, () -> model.createLayer(true));
			EntityRendererRegistry.register(type, ctx -> new dev.jolly.client.render.ChristmasMobRenderer(ctx, layer, model, type.getWidth() * 0.6F));
			ClientLifecycleEvents.CLIENT_STARTED.register(mc -> model.registerTexture());
		});
		if (BrowserApp.AVAILABLE) {
			ClientSendMessageEvents.CHAT.register(GreenAppleScreen::onChat); // only what this player says
			ClientTickEvents.END_CLIENT_TICK.register(GreenAppleScreen::clientTick);
		}
		net.minecraft.client.renderer.blockentity.BlockEntityRenderers.register(JollyRegistry.TV_BLOCK_ENTITY, ctx -> new dev.jolly.client.tv.TvRenderer());
		ClientLifecycleEvents.CLIENT_STARTED.register(mc -> {
			SantaSleighRenderer.MODEL.registerTexture();
			JollyPlayerLayer.PHONE.registerTexture();
			dev.jolly.client.render.DuckRenderer.MODEL.registerTexture();
			dev.jolly.client.render.ElfRenderer.MODEL.registerTexture();
			dev.jolly.client.render.GpuItemRenderer.MODEL.registerTexture();
			for (var cap : dev.jolly.client.render.JabbaRenderer.CAP_MODELS) cap.registerTexture();
			// start MCEF's one-time Chromium download at launch, so the Browser is ready when you first open it
			if (BrowserApp.AVAILABLE) {
				dev.jolly.client.phone.web.McefWebView.status();
				dev.jolly.client.phone.web.AdBlock.init();
			}
		});
		LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, ctx) -> {
			if (type != EntityTypes.PLAYER) return;
			JollyPlayerLayer.phoneBody = new JollyEntityModel(ctx.bakeLayer(PHONE_LAYER), JollyPlayerLayer.PHONE, false);
			JollyPlayerLayer.phoneGlow = new JollyEntityModel(ctx.bakeLayer(PHONE_LAYER), JollyPlayerLayer.PHONE, true);
			@SuppressWarnings("unchecked")
			RenderLayerParent<AvatarRenderState, PlayerModel> parent = (RenderLayerParent<AvatarRenderState, PlayerModel>) renderer;
			helper.register(new JollyPlayerLayer(parent));
		});

		ClientPlayNetworking.registerGlobalReceiver(Net.PhoneMsgS2C.TYPE, (p, c) -> PhoneState.onMessage(p));
		ClientPlayNetworking.registerGlobalReceiver(Net.PhoneImageS2C.TYPE, (p, c) -> PhoneState.onImage(p));
		ClientPlayNetworking.registerGlobalReceiver(Net.RosterS2C.TYPE, (p, c) -> {
			PhoneState.roster = p.players();
			PhoneState.santaState = p.santaState();
			PhoneState.santaX = p.santaX();
			PhoneState.santaZ = p.santaZ();
		});
		ClientPlayNetworking.registerGlobalReceiver(Net.JabbaCamS2C.TYPE, (p, c) -> dev.jolly.client.phone.JabbaCam.onReply(p));
		ClientPlayNetworking.registerGlobalReceiver(Net.JabbaBuildsS2C.TYPE, (p, c) -> {
			if (c.client().gui.screen() instanceof JabbaScreen screen) c.client().gui.setScreen(new JabbaBuildsScreen(screen, p));
		});
		ClientPlayNetworking.registerGlobalReceiver(Net.JabbaBagS2C.TYPE, (p, c) -> PhoneState.jabbaBag = p);
		ClientPlayNetworking.registerGlobalReceiver(Net.JabbasS2C.TYPE, (p, c) -> PhoneState.jabbas = p.jabbas());
		ClientPlayNetworking.registerGlobalReceiver(Net.CityLifeS2C.TYPE, (p, c) -> {
			PhoneState.cityLife = p;
			if (p.open() && c.client().gui.screen() == null) dev.jolly.client.phone.apps.CityLifeApp.show(c.client());
		});
		ClientPlayNetworking.registerGlobalReceiver(Net.RaceS2C.TYPE, (p, c) -> {
			PhoneState.race = p;
			if (p.open() && c.client().gui.screen() == null) dev.jolly.client.phone.apps.RaceApp.show(c.client());
		});
		ClientPlayNetworking.registerGlobalReceiver(Net.RoadsideS2C.TYPE, (p, c) -> PhoneState.roadside = p);
		ClientPlayNetworking.registerGlobalReceiver(Net.HdMapS2C.TYPE, (p, c) -> MapArtClient.onHdMap(p));
		ClientPlayNetworking.registerGlobalReceiver(Net.TpaPromptS2C.TYPE, (p, c) -> {
			PhoneState.pendingTpaFrom = p.from();
			PhoneState.pendingTpaHere = p.here();
			PhoneState.notify("Teleport", p.from(), p.here() ? "wants you to teleport to them" : "wants to teleport to you");
		});
		ClientPlayNetworking.registerGlobalReceiver(Net.NotifyS2C.TYPE, (p, c) -> PhoneState.notify(p.app(), p.title(), p.body()));
		ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> mc.execute(() -> {
			PhoneState.reset();
			MapArtClient.reset();
			PhoneState.roadside = null;
			if (BrowserApp.AVAILABLE) dev.jolly.client.tv.TvVideos.clear();
			BrowserApp.shutdown();
		}));

		ClientLifecycleEvents.CLIENT_STARTED.register(mc -> UpdatePrompt.check());
		ClientTickEvents.END_CLIENT_TICK.register(UpdatePrompt::clientTick);
		ClientTickEvents.END_CLIENT_TICK.register(JollyModClient::tick);
		HudElementRegistry.addLast(JollyMod.id("phone_hud"), (g, delta) -> drawHud(g));
		HudElementRegistry.addLast(JollyMod.id("city_arrival"), (g, delta) -> CityArrival.draw(g, delta.getGameTimeDeltaPartialTick(false)));
		// the phone is held in front of you: hide the hotbar and bars behind it
		for (Identifier hud : List.of(VanillaHudElements.HOTBAR, VanillaHudElements.HEALTH_BAR, VanillaHudElements.FOOD_BAR,
			VanillaHudElements.ARMOR_BAR, VanillaHudElements.AIR_BAR, VanillaHudElements.EXPERIENCE_LEVEL, VanillaHudElements.INFO_BAR,
			VanillaHudElements.MOUNT_HEALTH, VanillaHudElements.HELD_ITEM_TOOLTIP)) {
			HudElementRegistry.replaceElement(hud, original -> (g, delta) -> {
				if (!(Minecraft.getInstance().gui.screen() instanceof PhoneScreen)) original.extractRenderState(g, delta);
			});
		}

		ClientCommandRegistrationCallback.EVENT.register((dispatcher, ctx) -> dispatcher.register(literal("png2map")
			.executes(c -> { MapArtClient.start(0, 0, false, null); return 1; })
			.then(literal("wall").executes(c -> { MapArtClient.start(0, 0, true, null); return 1; }))
			.then(literal("file").then(argument("path", StringArgumentType.greedyString())
				.executes(c -> { MapArtClient.start(0, 0, false, StringArgumentType.getString(c, "path")); return 1; })))
			.then(argument("cols", IntegerArgumentType.integer(1, 8)).then(argument("rows", IntegerArgumentType.integer(1, 8))
				.executes(c -> { MapArtClient.start(IntegerArgumentType.getInteger(c, "cols"), IntegerArgumentType.getInteger(c, "rows"), false, null); return 1; })
				.then(literal("wall").executes(c -> { MapArtClient.start(IntegerArgumentType.getInteger(c, "cols"), IntegerArgumentType.getInteger(c, "rows"), true, null); return 1; }))))));
	}

	private static void tick(Minecraft mc) {
		boolean open = mc.gui.screen() instanceof PhoneScreen;
		BrowserApp.clientTick(open);
		if (BrowserApp.AVAILABLE) dev.jolly.client.tv.TvVideos.tick();
		CarDebris.tick();
		CarHud.tick(mc);
		dev.jolly.client.world.Stride.tick(mc);
		if (!open) PhoneState.tick(false, false);
		if (mc.player == null) return;
		while (PHONE_KEY.consumeClick()) {
			if (mc.gui.screen() == null) mc.gui.setScreen(PhoneScreen.open());
		}
		while (WHISTLE_KEY.consumeClick()) if (!VrPlayers.on() || !jabbaMenu(mc)) mc.player.connection.sendCommand("jabba");
		while (LEFT_POCKET_KEY.consumeClick()) pocket(0);
		while (RIGHT_POCKET_KEY.consumeClick()) pocket(1);
	}

	/** Opens the menu of the player's own Jabba beside them, for whoever can't sneak in VR. False if there is none in reach. */
	private static boolean jabbaMenu(Minecraft mc) {
		var player = mc.player;
		var jabba = mc.level.getEntitiesOfClass(dev.jolly.entity.Jabba.class, player.getBoundingBox().inflate(8), j -> j.isTame() && j.isOwnedBy(player) && player.isWithinEntityInteractionRange(j, 3))
			.stream().min(java.util.Comparator.comparingDouble(player::distanceToSqr));
		if (jabba.isEmpty()) return false;
		// a sneaking right-click, as the server knows it; it takes them to sneak from then on, so tell it how it really is
		player.connection.send(new net.minecraft.network.protocol.game.ServerboundInteractPacket(jabba.get().getId(), net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.phys.Vec3.ZERO, true));
		player.connection.send(new net.minecraft.network.protocol.game.ServerboundPlayerInputPacket(player.getLastSentInput()));
		return true;
	}

	private static void pocket(int which) {
		if (ClientPlayNetworking.canSend(Net.PocketSwapC2S.TYPE)) ClientPlayNetworking.send(new Net.PocketSwapC2S(which));
	}

	/** With the phone away: notification banners drop down from the top, and pocket contents sit beside the hotbar. */
	private static void drawHud(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.gui.screen() instanceof PhoneScreen) return;
		int sw = g.guiWidth(), sh = g.guiHeight();

		PhoneState.Notification n = PhoneState.banners.peek();
		long now = System.currentTimeMillis();
		if (n != null && now - n.shownAt() > 4500) {
			PhoneState.banners.poll();
			n = null;
		}
		if (n != null) {
			float age = (now - n.shownAt()) / 1000F;
			float slide = Mth.clamp(Math.min(age / 0.25F, (4.5F - age) / 0.25F), 0, 1);
			int w = 190, h = 40;
			float x = (sw - w) / 2F, y = Mth.lerp(slide, -h - 6, 6);
			Canvas c = BANNER.begin(w, h, (float) mc.getWindow().getGuiScale());
			Ui.round(c, 0, 0, w, h, 14, 0xEB1C1C1E);
			String[] look = iconFor(n.app());
			Ui.icon(c, look[0], (int) Long.parseLong(look[1], 16), 7, 7, 26);
			Ui.text(c, Ui.ellipsize(n.title(), w - 90, 0.82F), 40, 8, 0xFFFFFFFF, 0.82F);
			Ui.text(c, Ui.ellipsize(n.body(), w - 48, 0.72F), 40, 22, 0xFFB0B0B5, 0.72F);
			Ui.text(c, "now", w - 22, 8, 0xFF8E8E93, 0.62F);
			BANNER.end();
			BANNER.blit(g, x, y);
		}

		if (PhoneState.settings.showPocketsHud) {
			Pockets.Contents pc = mc.player.getAttachedOrElse(Pockets.POCKETS, Pockets.Contents.EMPTY);
			int y = sh - 20;
			slot(g, sw / 2 - 91 - 52, y, pc.left(), LEFT_POCKET_KEY);
			slot(g, sw / 2 + 91 + 30, y, pc.right(), RIGHT_POCKET_KEY);
		}
	}

	private static void slot(GuiGraphicsExtractor g, int x, int y, net.minecraft.world.item.ItemStack stack, KeyMapping key) {
		g.fill(x, y, x + 20, y + 20, 0x90000000);
		if (!stack.isEmpty()) {
			g.item(stack, x + 2, y + 2);
			g.itemDecorations(Minecraft.getInstance().font, stack, x + 2, y + 2);
		}
		g.pose().pushMatrix();
		g.pose().translate(x + 1, y - 6);
		g.pose().scale(0.6F, 0.6F);
		g.text(Minecraft.getInstance().font, key.getTranslatedKeyMessage().getString(), 0, 0, 0xFFE0E0E0, true);
		g.pose().popMatrix();
	}

	private static final CanvasTexture BANNER = new CanvasTexture("banner");

	/** Icon look (glyph, ARGB hex) for a notification's app name. */
	private static String[] iconFor(String app) {
		return switch (app) {
			case "Messages" -> new String[]{"messages", "FF30D158"};
			case "Teleport" -> new String[]{"teleport", "FFBF5AF2"};
			case "Photos" -> new String[]{"photos", "FFFFFFFF"};
			case "Jolly Eats" -> new String[]{"eats", "FFE8442E"};
			case "Jabba Races" -> new String[]{"race", "FF2F7D4F"};
			case "Santa Tracker", "Santa" -> new String[]{"santa", "FFFF453A"};
			default -> new String[]{"settings", "FF8E8E93"};
		};
	}
}
