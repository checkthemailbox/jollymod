package dev.jolly.feature;

import dev.jolly.JollyMod;
import dev.jolly.mixin.ChunkMapAccessor;
import dev.jolly.mixin.TrackedEntityAccessor;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.network.protocol.status.ServerStatus;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerPlayerConnection;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.PlayerEnderChestContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Anti-invsee: no container may show another player's inventory or ender chest, whether it uses the
 * real container or a wrapper that hands out the same item objects.
 * Anti-vanish: every online player stays in the tab list, in the server list ping, and visible in the world.
 * Both are enforced server-side, so other server mods cannot get around them by being installed.
 */
public final class AntiSnoop {
	private AntiSnoop() {}

	/** player -> server tick until which they count as "caught hiding" (shown on phones). */
	private static final Map<UUID, Long> caughtHiding = new HashMap<>();
	private static final Map<UUID, Long> lastAnnounce = new HashMap<>();

	public static void init() {
		ServerTickEvents.END_SERVER_TICK.register(AntiSnoop::tick);
		ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> caughtHiding.remove(h.player.getUUID()));
	}

	public static boolean wasCaughtHiding(UUID id) {
		Long until = caughtHiding.get(id);
		return until != null && JollyMod.server != null && until > JollyMod.server.getTickCount();
	}

	// ---------------- anti-invsee ----------------

	/** Returns the name of the player whose items this menu exposes to viewer, or null if it is fine. */
	public static @Nullable String snoopVictim(ServerPlayer viewer, AbstractContainerMenu menu) {
		if (!JollyMod.config.antiInvsee || menu == viewer.inventoryMenu) return null;
		MinecraftServer server = viewer.level().getServer();
		Map<ItemStack, ServerPlayer> others = null;
		for (Slot slot : menu.slots) {
			Container c = slot.container;
			if (c instanceof Inventory inv && inv.player != viewer) return inv.player.getGameProfile().name();
			if (c instanceof PlayerEnderChestContainer ec && ec != viewer.getEnderChestInventory()) {
				for (ServerPlayer p : server.getPlayerList().getPlayers()) {
					if (p != viewer && p.getEnderChestInventory() == ec) return p.getGameProfile().name();
				}
			}
			ItemStack stack = slot.getItem();
			if (stack.isEmpty()) continue;
			// wrapper containers that delegate to someone's inventory hand out the very same ItemStack objects
			if (others == null) others = otherPlayersStacks(server, viewer);
			ServerPlayer owner = others.get(stack);
			if (owner != null) return owner.getGameProfile().name();
		}
		return null;
	}

	private static Map<ItemStack, ServerPlayer> otherPlayersStacks(MinecraftServer server, ServerPlayer viewer) {
		Map<ItemStack, ServerPlayer> map = new IdentityHashMap<>();
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			if (p == viewer) continue;
			Inventory inv = p.getInventory();
			for (int i = 0; i < inv.getContainerSize(); i++) {
				ItemStack s = inv.getItem(i);
				if (!s.isEmpty()) map.put(s, p);
			}
			PlayerEnderChestContainer ec = p.getEnderChestInventory();
			for (int i = 0; i < ec.getContainerSize(); i++) {
				ItemStack s = ec.getItem(i);
				if (!s.isEmpty()) map.put(s, p);
			}
		}
		return map;
	}

	public static void blockSnoop(ServerPlayer viewer, String victim) {
		viewer.sendSystemMessage(Component.literal("🔒 Inventory peeking is disabled on this server.").withStyle(ChatFormatting.RED));
		announce(viewer, viewer.getGameProfile().name() + " tried to look inside " + victim + "'s inventory - blocked.");
	}

	private static void announce(ServerPlayer culprit, String text) {
		JollyMod.LOG.warn("[AntiSnoop] {}", text);
		if (!JollyMod.config.announceSnoopAttempts) return;
		long now = System.currentTimeMillis();
		Long last = lastAnnounce.get(culprit.getUUID());
		if (last != null && now - last < 30_000) return;
		lastAnnounce.put(culprit.getUUID(), now);
		culprit.level().getServer().getPlayerList().broadcastSystemMessage(
			Component.literal("[Jolly Guard] " + text).withStyle(ChatFormatting.GOLD), false);
	}

	// ---------------- anti-vanish ----------------

	/** Vanilla visibility rules: spectators only see non-spectating players' camera owners, non-spectators never see spectators. */
	public static boolean vanillaVisible(ServerPlayer target, ServerPlayer viewer) {
		if (viewer.isSpectator()) return target.getCamera() == target;
		return !target.isSpectator();
	}

	/** Called for every outgoing game packet. Returns the packet to send instead, or null to drop it. */
	public static @Nullable Packet<?> filterOutgoing(Packet<?> packet) {
		MinecraftServer server = JollyMod.server;
		if (!JollyMod.config.antiVanish || server == null) return packet;
		if (packet instanceof ClientboundPlayerInfoRemovePacket remove) {
			List<UUID> keep = new ArrayList<>();
			for (UUID id : remove.profileIds()) {
				ServerPlayer online = server.getPlayerList().getPlayer(id);
				if (online == null || online.hasDisconnected()) keep.add(id);
				else markHiding(online, "tab list");
			}
			if (keep.size() == remove.profileIds().size()) return packet;
			return keep.isEmpty() ? null : new ClientboundPlayerInfoRemovePacket(keep);
		}
		return packet;
	}

	/** Server list ping always shows the true online count and names. */
	public static ServerStatus fixStatus(ServerStatus status) {
		MinecraftServer server = JollyMod.server;
		if (!JollyMod.config.antiVanish || server == null) return status;
		List<ServerPlayer> players = server.getPlayerList().getPlayers();
		List<NameAndId> sample = new ArrayList<>();
		for (ServerPlayer p : players) {
			if (p.allowsListing()) sample.add(new NameAndId(p.getGameProfile()));
		}
		Collections.shuffle(sample);
		if (sample.size() > 12) sample = sample.subList(0, 12);
		ServerStatus.Players fixed = new ServerStatus.Players(server.getMaxPlayers(), players.size(), sample);
		return new ServerStatus(status.description(), Optional.of(fixed), status.version(), status.favicon(), status.enforcesSecureChat());
	}

	private static void markHiding(ServerPlayer p, String how) {
		caughtHiding.put(p.getUUID(), (long) p.level().getServer().getTickCount() + 20 * 60);
		announce(p, p.getGameProfile().name() + " tried to vanish (" + how + ") - they stay visible.");
	}

	private static void tick(MinecraftServer server) {
		List<ServerPlayer> players = server.getPlayerList().getPlayers();
		// anti-invsee sweep: catches menus opened any way at all, even without openMenu
		for (ServerPlayer p : players) {
			if (p.containerMenu == p.inventoryMenu) continue;
			String victim = snoopVictim(p, p.containerMenu);
			if (victim != null) {
				p.closeContainer();
				blockSnoop(p, victim);
			}
		}
		if (!JollyMod.config.antiVanish || server.getTickCount() % 40 != 0 || players.isEmpty()) return;

		// keep everyone in everyone's tab list (ADD_PLAYER is idempotent on the client)
		ClientboundPlayerInfoUpdatePacket tab = new ClientboundPlayerInfoUpdatePacket(EnumSet.of(
			ClientboundPlayerInfoUpdatePacket.Action.ADD_PLAYER, ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LISTED,
			ClientboundPlayerInfoUpdatePacket.Action.UPDATE_GAME_MODE, ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME), players);
		for (ServerPlayer p : players) p.connection.send(tab);

		// repair entity tracking: if a player should be visible but is not tracked, force the pairing
		for (ServerPlayer target : players) {
			if (target.isRemoved()) continue;
			ServerLevel level = (ServerLevel) target.level();
			Object tracked = ((ChunkMapAccessor) level.getChunkSource().chunkMap).jolly$entityMap().get(target.getId());
			if (!(tracked instanceof TrackedEntityAccessor te)) continue;
			ChunkMapAccessor chunkMap = (ChunkMapAccessor) level.getChunkSource().chunkMap;
			for (ServerPlayer viewer : level.players()) {
				if (viewer == target || JabbaCam.of(viewer) != null || !vanillaVisible(target, viewer)) continue;
				// the same range vanilla uses: the viewer's own render distance counts, not only the server's,
				// or players with a low render distance make everyone far away look like they are vanishing
				double range = Math.min(te.jolly$getEffectiveRange(), chunkMap.jolly$getPlayerViewDistance(viewer) * 16);
				double dx = viewer.getX() - target.getX(), dz = viewer.getZ() - target.getZ();
				if (dx * dx + dz * dz > range * range) continue;
				if (!level.getChunkSource().chunkMap.isChunkTracked(viewer, target.chunkPosition().x(), target.chunkPosition().z())) continue;
				Set<ServerPlayerConnection> seenBy = te.jolly$seenBy();
				if (!seenBy.contains(viewer.connection)) {
					te.jolly$updatePlayer(viewer);
					if (!seenBy.contains(viewer.connection)) {
						// something blocked the vanilla path: pair them by hand
						seenBy.add(viewer.connection);
						te.jolly$serverEntity().addPairing(viewer);
						markHiding(target, "entity hiding");
					}
				}
			}
		}
	}
}
