package dev.jolly;

import dev.jolly.feature.AntiSnoop;
import dev.jolly.feature.Christmas;
import dev.jolly.feature.MapArt;
import dev.jolly.feature.PhoneServer;
import dev.jolly.feature.Pockets;
import dev.jolly.feature.Tpa;
import dev.jolly.feature.Tv;
import dev.jolly.feature.UpdateNotes;
import dev.jolly.net.Net;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class JollyMod implements ModInitializer {
	public static final String MOD_ID = "jollymod";
	public static final Logger LOG = LoggerFactory.getLogger("JollyMod");
	public static @Nullable MinecraftServer server;
	public static JollyConfig config = new JollyConfig();

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		config = JollyConfig.load();
		Net.register();
		JollyRegistry.register();
		Pockets.init();
		dev.jolly.feature.BackElytra.init();
		PhoneServer.init();
		Tpa.init();
		MapArt.init();
		AntiSnoop.init();
		Christmas.init();
		Tv.init();
		dev.jolly.feature.Cars.init();
		dev.jolly.entity.Gubbies.init();
		dev.jolly.feature.Visits.init();
		dev.jolly.feature.Alpha.init();
		dev.jolly.feature.Guide.init();
		dev.jolly.feature.Parry.init();
		dev.jolly.feature.Shields.init();
		dev.jolly.feature.VrRelay.init();
		dev.jolly.feature.Watcher.init();
		UpdateNotes.init();
		dev.jolly.feature.AutoUpdate.init();
		ServerLifecycleEvents.SERVER_STARTED.register(s -> server = s);
		ServerLifecycleEvents.SERVER_STOPPED.register(s -> server = null);
		LOG.info("Jolly Mod loaded - Merry Christmas!");
	}
}
