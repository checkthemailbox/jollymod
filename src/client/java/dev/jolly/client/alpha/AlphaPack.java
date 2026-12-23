package dev.jolly.client.alpha;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import dev.jolly.JollyMod;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackMetadataResources;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.util.ARGB;
import net.minecraft.world.flag.FeatureFlagSet;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * The textures of the Alpha world. They are Mojang's, so this mod does not contain them: the first time the game starts it fetches
 * the old game file from Mojang's own server, where launchers get it too, and cuts the pictures out of its sheets into a folder of
 * the player's game. Without a connection the Alpha world has today's textures, until a later start.
 */
public final class AlphaPack {
	private AlphaPack() {}

	private static final String SHA1 = "daa4b9f192d2c260837d3b98c39432324da28e86"; // a1.1.2_01, the last version before the grass got its colours from the climate
	private static final URI FILE = URI.create("https://launcher.mojang.com/v1/objects/" + SHA1 + "/client.jar");
	private static final int SIZE = 897164;
	private static final Path DIR = FabricLoader.getInstance().getGameDir().resolve("jollymod/alpha_2");

	/** The colours of netherite from dark to light, made with GPT Image 2.6 Sunburst through ElevenLabs. */
	private static final int[] NETHERITE = {0x1c0f16, 0x2b1e25, 0x40333a, 0x58494e, 0x776169, 0x8f7e84, 0xb5a6ab, 0xd5c9cd};

	private static CompletableFuture<Boolean> ready;

	/** Starts to get them, when the game starts. */
	public static void init() {
		ready = CompletableFuture.supplyAsync(() -> {
			if (Files.isDirectory(DIR)) return true;
			try {
				make(fetch());
				return true;
			} catch (Exception e) {
				JollyMod.LOG.warn("Could not get the textures of the Alpha world: {}", e.toString());
				return false;
			}
		}, task -> Thread.ofVirtual().name("JollyMod alpha textures").start(task));
	}

	private static byte[] fetch() throws Exception {
		try (HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()) {
			byte[] jar = client.send(HttpRequest.newBuilder(FILE).timeout(Duration.ofSeconds(20)).build(), HttpResponse.BodyHandlers.ofInputStream()).body().readNBytes(SIZE + 1);
			if (!HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(jar)).equals(SHA1)) throw new IOException("that is not the file");
			return jar;
		}
	}

	private static void make(byte[] jar) throws IOException {
		Map<String, byte[]> files = new HashMap<>();
		try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(jar))) {
			for (ZipEntry e; (e = zip.getNextEntry()) != null; ) if (e.getName().endsWith(".png")) files.put(e.getName(), zip.readAllBytes());
		}
		Path part = DIR.resolveSibling("alpha_part");
		Path textures = part.resolve("assets/jollymod/textures");
		JsonObject sheets;
		try (InputStream in = AlphaPack.class.getResourceAsStream("/assets/jollymod/alpha_sheets.json")) {
			sheets = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		}
		for (String kind : List.of("block", "item")) {
			Path to = Files.createDirectories(textures.resolve(kind + "/alpha"));
			try (NativeImage sheet = NativeImage.read(files.get(kind.equals("block") ? "terrain.png" : "gui/items.png"))) {
				for (var e : sheets.getAsJsonObject(kind).entrySet()) {
					int i = e.getValue().getAsInt();
					cut(sheet, i % 16 * 16, i / 16 * 16, 16, 16, 16, to.resolve(e.getKey() + ".png"));
					if (e.getKey().startsWith("diamond_")) netherite(to.resolve(e.getKey() + ".png"), 37, 0, 3.6F);
				}
				if (kind.equals("block")) try (NativeImage none = new NativeImage(16, 16, true)) {
					none.writeToFile(to.resolve("none.png"));
				}
			}
		}
		Path mobs = Files.createDirectories(textures.resolve("alpha"));
		for (var e : AlphaLook.OLD.entrySet()) {
			try (NativeImage skin = NativeImage.read(files.get(e.getKey()))) {
				cut(skin, 0, 0, 64, 32, AlphaLook.SQUARE.contains(e.getKey()) ? 64 : 32, mobs.resolve(AlphaLook.name(e.getKey()) + ".png"));
			}
		}
		for (int i = 1; i <= 2; i++) netherite(mobs.resolve("diamond_" + i + ".png"), 176, 1, 3.4F); // worn armor has no outline, and fewer shades
		Files.move(part, DIR, StandardCopyOption.ATOMIC_MOVE);
	}

	/** Saves a part of a sheet; today's models want some of the old pictures twice as high, with nothing in the lower half. */
	private static void cut(NativeImage sheet, int x, int y, int w, int h, int high, Path to) throws IOException {
		try (NativeImage out = new NativeImage(w, high, true)) {
			sheet.copyRect(out, x, y, 0, 0, w, h, false, false);
			out.writeToFile(to);
		}
	}

	/**
	 * There was no netherite in Alpha: it is the old diamond, pixel by pixel, in other colours. Handles, outlines and glints stay.
	 * The darkest green among the diamond's colours becomes one place on the scale of {@link #NETHERITE}, the lightest the other.
	 */
	private static void netherite(Path diamond, int darkest, float from, float to) throws IOException {
		try (InputStream in = Files.newInputStream(diamond); NativeImage image = NativeImage.read(in)) {
			for (int x = 0; x < image.getWidth(); x++) for (int y = 0; y < image.getHeight(); y++) {
				int old = image.getPixel(x, y), green = ARGB.green(old);
				if (ARGB.alpha(old) == 0 || green < 2 * ARGB.red(old)) continue;
				float at = Math.max(0, from + (to - from) * (green - darkest) / (255 - darkest));
				image.setPixel(x, y, ARGB.color(ARGB.alpha(old), ARGB.srgbLerp(at % 1, NETHERITE[(int) at], NETHERITE[(int) at + 1])));
			}
			image.writeToFile(diamond.resolveSibling(diamond.getFileName().toString().replace("diamond", "netherite")));
		}
	}

	/** They come after the mod's own files, always and without a place in the list of resource packs. */
	public static Pack pack() {
		PackLocationInfo info = new PackLocationInfo("jollymod_alpha", Component.literal("Jolly Mod: Alpha textures"), PackSource.BUILT_IN, Optional.empty());
		return new Pack(info, new Pack.ResourcesSupplier() {
			@Override
			public PackMetadataResources openMetadata(PackLocationInfo location) {
				return new PathPackResources(location, DIR);
			}

			@Override
			public Stream<PackResources> openResources(PackLocationInfo location, Pack.Metadata metadata) {
				boolean there = false;
				try {
					there = ready.get(25, TimeUnit.SECONDS);
				} catch (Exception e) {
					JollyMod.LOG.warn("The textures of the Alpha world are not there yet");
				}
				return there ? Stream.of(new PathPackResources(location, DIR)) : Stream.empty();
			}
		}, new Pack.Metadata(info.title(), PackCompatibility.COMPATIBLE, FeatureFlagSet.of(), List.of()), new PackSelectionConfig(true, Pack.Position.BOTTOM, true));
	}
}
