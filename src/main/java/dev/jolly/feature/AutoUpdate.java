package dev.jolly.feature;

import dev.jolly.JollyMod;
import dev.jolly.JollyUpdater;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Dedicated servers, while running: ask GitHub for a newer Jolly Mod every hour. When there is one and nobody is
 * online, restart into it straight away. Otherwise tell the operators and wait until one of them runs
 * /jollyupdate, or until the last player leaves. The install itself is the same as on startup (JollyUpdater).
 */
public final class AutoUpdate {
	private AutoUpdate() {}

	private static volatile JollyUpdater.Release pending;
	private static boolean restarting;
	private static ScheduledExecutorService checker;

	public static void init() {
		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			if (!server.isDedicatedServer() || !JollyMod.config.autoUpdate) return;
			checker = Executors.newSingleThreadScheduledExecutor(r -> {
				Thread t = new Thread(r, "JollyMod update check");
				t.setDaemon(true);
				return t;
			});
			checker.scheduleWithFixedDelay(() -> check(server), 1, 60, TimeUnit.MINUTES);
		});
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
			if (checker != null) checker.shutdownNow();
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			if (!restarting || pending == null) return;
			try {
				JollyUpdater.installAndRelaunch(FabricLoader.getInstance(), pending); // does not return if it worked
			} catch (Throwable t) {
				JollyMod.LOG.error("Jolly Mod update failed, start the server again by hand: {}", t.toString());
			}
		});
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			if (pending != null && isOwner(server, handler.player)) handler.player.sendSystemMessage(notice(pending));
		});
		// the list still holds the leaving player here, so look one tick later
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> server.execute(() -> restartIfEmpty(server)));
		CommandRegistrationCallback.EVENT.register((dispatcher, registry, env) -> dispatcher.register(Commands.literal("jollyupdate")
			.requires(Commands.hasPermission(Commands.LEVEL_OWNERS))
			.executes(c -> {
				if (pending == null) {
					c.getSource().sendSuccess(() -> Component.literal("Jolly Mod is up to date."), false);
					return 0;
				}
				restart(c.getSource().getServer());
				return 1;
			})));
	}

	private static void check(MinecraftServer server) {
		try {
			JollyUpdater.Release found = JollyUpdater.newerRelease(FabricLoader.getInstance());
			if (found != null) server.execute(() -> found(server, found));
		} catch (Throwable t) {
			JollyMod.LOG.warn("Update check failed: {}", t.toString());
		}
	}

	private static void found(MinecraftServer server, JollyUpdater.Release release) {
		boolean isNew = pending == null || release.version().compareTo(pending.version()) > 0;
		pending = release;
		if (restartIfEmpty(server) || !isNew) return;
		JollyMod.LOG.info("Jolly Mod {} is out. Run /jollyupdate to restart into it now; it installs by itself once everyone has left.",
			release.version().getFriendlyString());
		for (ServerPlayer p : server.getPlayerList().getPlayers()) if (isOwner(server, p)) p.sendSystemMessage(notice(release));
	}

	private static boolean restartIfEmpty(MinecraftServer server) {
		if (pending == null || restarting || !server.getPlayerList().getPlayers().isEmpty()) return false;
		restart(server);
		return true;
	}

	private static void restart(MinecraftServer server) {
		restarting = true;
		JollyMod.LOG.info("Restarting to install Jolly Mod {}", pending.version().getFriendlyString());
		server.getPlayerList().broadcastSystemMessage(Component.literal("❄ The server is restarting to install Jolly Mod "
			+ pending.version().getFriendlyString() + ". Rejoin in a minute!").withStyle(ChatFormatting.GOLD), false);
		server.halt(false); // saves the world, then SERVER_STOPPED installs and relaunches
	}

	private static boolean isOwner(MinecraftServer server, ServerPlayer p) {
		return Commands.LEVEL_OWNERS.check(p.permissions()); // the same people who may run /jollyupdate
	}

	private static Component notice(JollyUpdater.Release release) {
		MutableComponent button = Component.literal("[Restart and update now]").withStyle(s -> s.withColor(ChatFormatting.GREEN).withBold(true)
			.withClickEvent(new ClickEvent.RunCommand("/jollyupdate"))
			.withHoverEvent(new HoverEvent.ShowText(Component.literal("Saves the world and restarts the server for everyone"))));
		return Component.literal("❄ Jolly Mod " + release.version().getFriendlyString() + " is available. ").withStyle(ChatFormatting.GOLD)
			.append(button)
			.append(Component.literal("\nOr leave it: it installs by itself once everyone has left.").withStyle(ChatFormatting.GRAY));
	}
}
