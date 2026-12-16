package dev.jolly.feature;

import dev.jolly.JollyMod;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.decoration.GlowItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.Prediction;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Server half of /png2map. The client picks and converts the image, then uploads a blob:
 * int magic, int cols, int rows, boolean wall, then per tile (row-major): 16384 vanilla map color
 * bytes + int pngLength + HD PNG bytes. Vanilla colors make the maps work for everyone; the HD PNG
 * is served to modded clients so they see the picture in full color and full resolution.
 */
public final class MapArt {
	private MapArt() {}

	public static final int MAGIC = 0x4A4D4150; // "JMAP"
	public static final int HD_SIZE = 512;
	private static final int MAX_PARTS = 64;

	private static final class Upload {
		final int id;
		final byte[][] parts;
		int received;
		Upload(int id, int count) { this.id = id; this.parts = new byte[count][]; }
	}

	private static final Map<UUID, Upload> uploads = new HashMap<>();
	private static final Map<UUID, Long> lastUpload = new HashMap<>();
	private static final Map<UUID, java.util.Set<Integer>> served = new HashMap<>();

	public static void init() {
		ServerPlayNetworking.registerGlobalReceiver(Net.MapUploadC2S.TYPE, (pkt, ctx) -> onPart(ctx.player(), pkt));
		ServerPlayNetworking.registerGlobalReceiver(Net.HdMapRequestC2S.TYPE, (pkt, ctx) -> {
			// each picture is sent at most once per connection, so a client cannot loop requests to flood the server
			if (!served.computeIfAbsent(ctx.player().getUUID(), k -> new java.util.HashSet<>()).add(pkt.mapId())) return;
			byte[] png = readHd(ctx.server(), pkt.mapId());
			if (png != null) ServerPlayNetworking.send(ctx.player(), new Net.HdMapS2C(pkt.mapId(), png));
		});
		ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> {
			uploads.remove(h.player.getUUID());
			served.remove(h.player.getUUID());
		});
	}

	private static Path hdDir(MinecraftServer server) {
		return server.getWorldPath(new LevelResource("jollymod_hdmaps"));
	}

	private static byte[] readHd(MinecraftServer server, int mapId) {
		try {
			Path f = hdDir(server).resolve("map_" + mapId + ".png");
			return Files.exists(f) ? Files.readAllBytes(f) : null;
		} catch (IOException e) {
			return null;
		}
	}

	private static void fail(ServerPlayer p, String why) {
		uploads.remove(p.getUUID());
		p.sendSystemMessage(Component.literal("[png2map] " + why).withStyle(ChatFormatting.RED));
	}

	private static void onPart(ServerPlayer p, Net.MapUploadC2S pkt) {
		if (pkt.parts() < 1 || pkt.parts() > MAX_PARTS || pkt.part() < 0 || pkt.part() >= pkt.parts()) {
			fail(p, "Bad upload.");
			return;
		}
		Upload u = uploads.get(p.getUUID());
		if (u == null || u.id != pkt.uploadId()) {
			if (pkt.part() != 0) return;
			long now = System.currentTimeMillis();
			Long last = lastUpload.get(p.getUUID());
			if (last != null && now - last < JollyMod.config.mapArtCooldownSeconds * 1000L) {
				fail(p, "Slow down! Wait a few seconds between uploads.");
				return;
			}
			lastUpload.put(p.getUUID(), now);
			u = new Upload(pkt.uploadId(), pkt.parts());
			uploads.put(p.getUUID(), u);
		}
		if (pkt.parts() != u.parts.length || u.parts[pkt.part()] != null) {
			fail(p, "Upload got mixed up, try again.");
			return;
		}
		u.parts[pkt.part()] = pkt.data();
		if (++u.received < u.parts.length) return;

		uploads.remove(p.getUUID());
		ByteArrayOutputStream all = new ByteArrayOutputStream();
		for (byte[] part : u.parts) all.writeBytes(part);
		try {
			build(p, all.toByteArray());
		} catch (Exception e) {
			JollyMod.LOG.warn("png2map upload from {} failed", p.getGameProfile().name(), e);
			fail(p, "Could not read that image upload.");
		}
	}

	private static void build(ServerPlayer p, byte[] blob) throws IOException {
		DataInputStream in = new DataInputStream(new ByteArrayInputStream(blob));
		if (in.readInt() != MAGIC) throw new IOException("magic");
		int cols = in.readInt(), rows = in.readInt();
		boolean wall = in.readBoolean();
		int max = JollyMod.config.mapArtMaxSide;
		if (cols < 1 || rows < 1 || cols > max || rows > max) throw new IOException("size");

		ServerLevel level = (ServerLevel) p.level();
		MinecraftServer server = level.getServer();
		Path dir = hdDir(server);
		Files.createDirectories(dir);
		List<ItemStack> maps = new ArrayList<>();
		for (int i = 0; i < cols * rows; i++) {
			byte[] colors = new byte[128 * 128];
			in.readFully(colors);
			int len = in.readInt();
			if (len < 0 || len > Net.MAX_HD_PNG) throw new IOException("png size");
			byte[] png = new byte[len];
			in.readFully(png);
			// validate: must be a real PNG of the expected size (never trust client bytes)
			BufferedImage img = ImageIO.read(new ByteArrayInputStream(png));
			if (img == null || img.getWidth() != HD_SIZE || img.getHeight() != HD_SIZE) throw new IOException("bad png");

			MapId id = level.getFreeMapId();
			MapItemSavedData data = MapItemSavedData.createFresh(p.getX(), p.getZ(), (byte) 0, false, false, level.dimension()).locked();
			for (int y = 0; y < 128; y++) {
				for (int x = 0; x < 128; x++) {
					int c = colors[y * 128 + x] & 0xFF;
					data.setColor(x, y, (byte) ((c >> 2) < 64 ? c : 0));
				}
			}
			level.setMapData(id, data);
			Files.write(dir.resolve("map_" + id.id() + ".png"), png);
			ItemStack stack = new ItemStack(Items.FILLED_MAP);
			stack.set(DataComponents.MAP_ID, id);
			stack.set(DataComponents.CUSTOM_NAME, Component.literal("Picture " + (i % cols + 1) + "," + (i / cols + 1)).withStyle(ChatFormatting.AQUA));
			maps.add(stack);
		}

		boolean placed = wall && placeOnWall(p, level, maps, cols, rows);
		if (!placed) {
			for (ItemStack m : maps) {
				if (!p.getInventory().add(m)) p.drop(m, false, Prediction.SERVER_ONLY);
			}
		}
		level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, SoundSource.PLAYERS, 1F, 1F);
		p.sendSystemMessage(Component.literal("[png2map] ").withStyle(ChatFormatting.GOLD).append(Component.literal(
			"Made " + maps.size() + " HD map" + (maps.size() == 1 ? "" : "s") + " (" + cols + "x" + rows + ")" +
				(placed ? " and hung them on the wall!" : wall ? ". No room on that wall, so they're in your inventory." : ". Check your inventory!"))
			.withStyle(ChatFormatting.GREEN)));
	}

	/** Hangs the grid on the wall the player looks at. The looked-at block becomes the bottom-left tile. */
	private static boolean placeOnWall(ServerPlayer p, ServerLevel level, List<ItemStack> maps, int cols, int rows) {
		Vec3 eye = p.getEyePosition();
		Vec3 end = eye.add(p.getLookAngle().scale(8));
		BlockHitResult hit = level.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
		if (hit.getType() != HitResult.Type.BLOCK || hit.getDirection().getAxis().isVertical()) return false;
		Direction face = hit.getDirection();
		Direction right = face.getCounterClockWise();
		BlockPos base = hit.getBlockPos();
		List<GlowItemFrame> frames = new ArrayList<>();
		for (int r = 0; r < rows; r++) {
			for (int c = 0; c < cols; c++) {
				BlockPos support = base.relative(right, c).above(rows - 1 - r);
				BlockPos at = support.relative(face);
				if (!level.getBlockState(support).isSolid() || !level.getBlockState(at).canBeReplaced()) return false;
				GlowItemFrame frame = new GlowItemFrame(level, at, face);
				if (!frame.survives()) return false;
				frame.setItem(maps.get(r * cols + c));
				frame.setInvisible(true);
				frames.add(frame);
			}
		}
		frames.forEach(level::addFreshEntity);
		return true;
	}
}
