package dev.jolly.feature;

import dev.jolly.JollyMod;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringUtil;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Relays JollyPhone messages and keeps every phone's contact list in sync with who is really online. */
public final class PhoneServer {
	private PhoneServer() {}

	private static final Map<UUID, Long> lastMessage = new HashMap<>();

	public static void init() {
		ServerPlayNetworking.registerGlobalReceiver(Net.PhoneMsgC2S.TYPE, (pkt, ctx) -> onMessage(ctx.server(), ctx.player(), pkt.to(), pkt.text()));
		ServerTickEvents.END_SERVER_TICK.register(s -> {
			if (s.getTickCount() % 40 == 0) broadcastRoster(s);
		});
		ServerPlayConnectionEvents.JOIN.register((h, sender, s) -> s.execute(() -> broadcastRoster(s)));
		ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> {
			lastMessage.remove(h.player.getUUID());
			s.execute(() -> broadcastRoster(s));
		});
	}

	private static void onMessage(MinecraftServer server, ServerPlayer from, String to, String rawText) {
		String text = StringUtil.filterText(rawText).strip();
		if (text.isEmpty()) return;
		long now = System.currentTimeMillis();
		Long last = lastMessage.get(from.getUUID());
		if (last != null && now - last < 400) return; // simple spam guard
		lastMessage.put(from.getUUID(), now);

		String fromName = from.getGameProfile().name();
		Net.PhoneMsgS2C msg = new Net.PhoneMsgS2C(fromName, to, text, now);
		if (to.isEmpty()) {
			JollyMod.LOG.info("[Phone] {} -> everyone: {}", fromName, text);
			for (ServerPlayer p : server.getPlayerList().getPlayers()) deliver(p, msg, true);
		} else {
			ServerPlayer target = server.getPlayerList().getPlayerByName(to);
			if (target == null) {
				Christmas.notifyPhone(from, "Messages", "Not delivered", to + " is offline.");
				return;
			}
			JollyMod.LOG.info("[Phone] {} -> {}: {}", fromName, to, text);
			deliver(target, msg, false);
			if (target != from) deliver(from, msg, false);
		}
	}

	private static void deliver(ServerPlayer p, Net.PhoneMsgS2C msg, boolean group) {
		if (ServerPlayNetworking.canSend(p, Net.PhoneMsgS2C.TYPE)) {
			ServerPlayNetworking.send(p, msg);
		} else {
			// players without the mod still get the text in chat
			p.sendSystemMessage(Component.literal("📱 " + msg.from() + (group ? " (Everyone)" : " → you") + ": ")
				.withStyle(ChatFormatting.AQUA).append(Component.literal(msg.text()).withStyle(ChatFormatting.WHITE)));
		}
	}

	public static void broadcastRoster(MinecraftServer server) {
		List<Net.RosterEntry> entries = new ArrayList<>();
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			entries.add(new Net.RosterEntry(p.getUUID(), p.getGameProfile().name(), p.level().dimension().identifier().getPath(),
				p.connection.latency(), AntiSnoop.wasCaughtHiding(p.getUUID())));
		}
		Net.RosterS2C roster = new Net.RosterS2C(entries, Christmas.santaState, Christmas.santaX, Christmas.santaZ);
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			if (ServerPlayNetworking.canSend(p, Net.RosterS2C.TYPE)) ServerPlayNetworking.send(p, roster);
		}
	}
}
