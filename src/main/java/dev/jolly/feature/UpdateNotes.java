package dev.jolly.feature;

import com.google.gson.JsonObject;
import dev.jolly.JollyMod;
import dev.jolly.JollyUpdater;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * After the auto-updater installed a new version, this launch tells everyone what changed: in the console at start,
 * and in chat to each player the first time they join. Only for this one launch (the notes file is deleted on read).
 */
public final class UpdateNotes {
	private UpdateNotes() {}

	private static final int MAX_LINES = 14;
	private static List<Component> lines = List.of();
	private static final Set<UUID> told = new HashSet<>();

	public static void init() {
		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			if (!server.isDedicatedServer()) return;
			JsonObject notes = JollyUpdater.takeNotes(FabricLoader.getInstance().getConfigDir());
			if (notes == null) return;
			lines = format(notes);
			for (Component c : lines) JollyMod.LOG.info(c.getString());
		});
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> server.execute(() -> tell(handler.player)));
	}

	private static void tell(ServerPlayer player) {
		if (lines.isEmpty() || !told.add(player.getUUID())) return;
		for (Component c : lines) player.sendSystemMessage(c);
	}

	static List<Component> format(JsonObject notes) {
		List<Component> out = new ArrayList<>();
		String to = str(notes, "to"), from = str(notes, "from");
		out.add(Component.literal("❄ Jolly Mod updated to " + to).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
			.append(Component.literal(from.isEmpty() ? "" : "  (was " + from + ")").withStyle(ChatFormatting.GRAY)));
		String body = str(notes, "body").replace("\r", "");
		int shown = 0, skipped = 0;
		for (String raw : body.split("\n")) {
			String line = raw.strip();
			if (line.isEmpty() || line.startsWith("```") || line.startsWith("<!--")) continue;
			if (shown >= MAX_LINES) {
				skipped++;
				continue;
			}
			MutableComponent c;
			if (line.startsWith("#")) {
				c = Component.literal(clean(line.replaceFirst("^#+\\s*", ""))).withStyle(ChatFormatting.YELLOW);
			} else if (line.matches("^[-*+]\\s+.*")) {
				int indent = raw.indexOf(line.charAt(0)) >= 2 ? 1 : 0;
				c = Component.literal((indent > 0 ? "    ◦ " : "  • ") + clean(line.substring(1).strip())).withStyle(ChatFormatting.WHITE);
			} else {
				c = Component.literal("  " + clean(line)).withStyle(ChatFormatting.GRAY);
			}
			out.add(c);
			shown++;
		}
		if (skipped > 0) out.add(Component.literal("  …and " + skipped + " more on GitHub").withStyle(ChatFormatting.DARK_GRAY));
		return out;
	}

	/** Strips the bits of Markdown that look odd in chat. */
	private static String clean(String s) {
		return s.replaceAll("\\*\\*|__|`", "").replaceAll("\\[([^]]*)]\\([^)]*\\)", "$1").strip();
	}

	private static String str(JsonObject o, String key) {
		return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : "";
	}
}
