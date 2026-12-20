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

	private static final Map<UUID, Long> lastMessage = new HashMap<>(), lastImage = new HashMap<>();

	public static void init() {
		ServerPlayNetworking.registerGlobalReceiver(Net.PhoneMsgC2S.TYPE, (pkt, ctx) -> onMessage(ctx.server(), ctx.player(), pkt.to(), pkt.text()));
		ServerPlayNetworking.registerGlobalReceiver(Net.JabbaFetchC2S.TYPE, (pkt, ctx) -> {
			if (ctx.player().containerMenu instanceof dev.jolly.entity.JabbaMenu menu && menu.containerId == pkt.menu()) menu.fetch(ctx.player(), pkt.item(), pkt.count());
		});
		ServerPlayNetworking.registerGlobalReceiver(Net.JabbaBuildC2S.TYPE, (pkt, ctx) -> {
			if (ctx.player().containerMenu instanceof dev.jolly.entity.JabbaMenu menu && menu.containerId == pkt.menu()) menu.build(ctx.player(), pkt.name(), pkt.file());
		});
		ServerPlayNetworking.registerGlobalReceiver(Net.JabbaDestroyC2S.TYPE, (pkt, ctx) -> {
			if (ctx.player().containerMenu instanceof dev.jolly.entity.JabbaMenu menu && menu.containerId == pkt.menu()) menu.destroy(ctx.player(), pkt.build());
		});
		ServerPlayNetworking.registerGlobalReceiver(Net.JabbaPlaceC2S.TYPE, (pkt, ctx) -> {
			if (!(ctx.player().level().getEntity(pkt.jabba()) instanceof dev.jolly.entity.Jabba jabba) || !jabba.isAlive() || !jabba.isOwnedBy(ctx.player())) return;
			String problem = jabba.job.place(ctx.player(), pkt.corner(), pkt.turn());
			if (problem != null) ctx.player().sendSystemMessage(net.minecraft.network.chat.Component.literal(problem));
		});
		ServerPlayNetworking.registerGlobalReceiver(Net.JabbaSummonC2S.TYPE, (pkt, ctx) -> dev.jolly.entity.JabbaTrips.get(ctx.server()).summon(ctx.player()));
		ServerPlayNetworking.registerGlobalReceiver(Net.JabbaBagC2S.TYPE, (pkt, ctx) -> ctx.responseSender().sendPacket(dev.jolly.entity.JabbaTrips.get(ctx.server()).bag(ctx.player(), pkt.jabba())));
		ServerPlayNetworking.registerGlobalReceiver(Net.PhoneImageC2S.TYPE, (pkt, ctx) -> onImage(ctx.server(), ctx.player(), pkt.to(), pkt.jpeg()));
		ServerTickEvents.END_SERVER_TICK.register(s -> {
			if (s.getTickCount() % 40 == 0) broadcastRoster(s);
		});
		ServerPlayConnectionEvents.JOIN.register((h, sender, s) -> s.execute(() -> broadcastRoster(s)));
		ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> {
			lastMessage.remove(h.player.getUUID());
			lastImage.remove(h.player.getUUID());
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

	/** Photos are only relayed, never decoded here; phones check the size before they decode one. */
	private static void onImage(MinecraftServer server, ServerPlayer from, String to, byte[] jpeg) {
		boolean isJpeg = jpeg.length > 3 && (jpeg[0] & 0xFF) == 0xFF && (jpeg[1] & 0xFF) == 0xD8 && (jpeg[2] & 0xFF) == 0xFF;
		if (!isJpeg || jpeg.length > Net.MAX_PHONE_IMAGE) return;
		long now = System.currentTimeMillis();
		Long last = lastImage.get(from.getUUID());
		if (last != null && now - last < 3000) {
			Christmas.notifyPhone(from, "Messages", "Not delivered", "Wait a few seconds between photos.");
			return;
		}
		lastImage.put(from.getUUID(), now);

		String fromName = from.getGameProfile().name();
		Net.PhoneImageS2C msg = new Net.PhoneImageS2C(fromName, to, jpeg, now);
		if (to.isEmpty()) {
			JollyMod.LOG.info("[Phone] {} -> everyone: photo ({} KB)", fromName, jpeg.length / 1024);
			for (ServerPlayer p : server.getPlayerList().getPlayers()) deliverImage(p, msg, true);
		} else {
			ServerPlayer target = server.getPlayerList().getPlayerByName(to);
			if (target == null) {
				Christmas.notifyPhone(from, "Messages", "Not delivered", to + " is offline.");
				return;
			}
			JollyMod.LOG.info("[Phone] {} -> {}: photo ({} KB)", fromName, to, jpeg.length / 1024);
			deliverImage(target, msg, false);
			if (target != from) deliverImage(from, msg, false);
		}
	}

	private static void deliverImage(ServerPlayer p, Net.PhoneImageS2C msg, boolean group) {
		if (ServerPlayNetworking.canSend(p, Net.PhoneImageS2C.TYPE)) {
			ServerPlayNetworking.send(p, msg);
		} else {
			p.sendSystemMessage(Component.literal("📱 " + msg.from() + (group ? " (Everyone)" : " → you") + ": ")
				.withStyle(ChatFormatting.AQUA).append(Component.literal("sent a photo (get Jolly Mod to see it)").withStyle(ChatFormatting.GRAY)));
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
			if (ServerPlayNetworking.canSend(p, Net.JabbasS2C.TYPE)) ServerPlayNetworking.send(p, new Net.JabbasS2C(dev.jolly.entity.JabbaTrips.get(server).of(p)));
		}
	}
}
