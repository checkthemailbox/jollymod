package dev.jolly.client;

import dev.jolly.JollyMod;
import dev.jolly.JollyUpdater;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;

import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/** Players: asks on the title screen whether to install a newer Jolly Mod. It is put in place when the game closes. */
public final class UpdatePrompt {
	private UpdatePrompt() {}

	/** The question to ask the next time the title screen is open. */
	private static volatile Supplier<Screen> next;

	public static void check() {
		CompletableFuture.runAsync(() -> {
			try {
				JollyUpdater.Release release = JollyUpdater.newerRelease(FabricLoader.getInstance());
				if (release != null) next = () -> offer(release);
			} catch (Exception e) {
				JollyMod.LOG.warn("Update check failed: {}", e.toString());
			}
		});
	}

	public static void clientTick(Minecraft mc) {
		if (next == null || !(mc.gui.screen() instanceof TitleScreen)) return;
		Screen question = next.get();
		next = null;
		mc.gui.setScreen(question);
	}

	public static Screen offer(JollyUpdater.Release release) {
		String version = release.version().getFriendlyString();
		return ask(() -> install(release), "Jolly Mod " + version + " is available",
			"Do you want to install it? It downloads in the background and is put in place when you close the game.\n\nServers update by themselves.",
			"Install", "Not now");
	}

	private static void install(JollyUpdater.Release release) {
		CompletableFuture.runAsync(() -> {
			try {
				JollyUpdater.installOnExit(FabricLoader.getInstance(), release);
				next = () -> ask(Minecraft.getInstance()::stop, "Jolly Mod " + release.version().getFriendlyString() + " is ready",
					"It is installed when you close the game. Start the game again to play with it.", "Quit game", "Later");
			} catch (Exception e) {
				JollyMod.LOG.warn("Update failed", e);
				next = () -> ask(() -> install(release), "Jolly Mod could not be updated", "Your installed version still works.", "Try again", "Not now");
			}
		});
	}

	private static Screen ask(Runnable yes, String title, String message, String yesButton, String noButton) {
		return new ConfirmScreen(accepted -> {
			Minecraft.getInstance().gui.setScreen(new TitleScreen());
			if (accepted) yes.run();
		}, Component.literal(title), Component.literal(message), Component.literal(yesButton), Component.literal(noButton));
	}
}
