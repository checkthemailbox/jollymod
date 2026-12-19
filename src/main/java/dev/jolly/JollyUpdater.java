package dev.jolly;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.Version;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import sun.misc.Signal;
import sun.misc.SignalHandler;

import java.io.InputStream;
import java.lang.management.ManagementFactory;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Dedicated servers: before Minecraft loads, ask GitHub for the newest release. If it is newer than this jar,
 * download it, put it in place of this jar and start the server again in a child process with the same command line
 * (same console, same exit code, so any start.bat keeps working). The release notes are saved to
 * config/jollymod-update.json and shown in chat during that one launch (see UpdateNotes).
 * <p>
 * This runs from Fabric's preLaunch, so it must not touch any Minecraft class. On Windows the running jar cannot be
 * deleted or renamed, only written over; after that this process may not load another class from it, so the
 * waiting part below uses only JDK classes.
 * <p>
 * Players are asked first (see UpdatePrompt), and their jar is replaced when the game closes.
 */
public final class JollyUpdater implements net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint {
	private static final Logger LOG = LoggerFactory.getLogger("JollyMod/Updater");
	private static final String DEFAULT_REPO = "checkthemailbox/jollymod";
	/** Set on the relaunched server so it never updates twice in a row. */
	private static final String RELAUNCHED = "jollymod.relaunched";
	public static final String NOTES_FILE = "jollymod-update.json";
	private static final long MAX_JAR = 128L << 20;

	@Override
	public void onPreLaunch() {
		FabricLoader fl = FabricLoader.getInstance();
		if (fl.getEnvironmentType() != EnvType.SERVER || fl.isDevelopmentEnvironment() || System.getProperty(RELAUNCHED) != null) return;
		try {
			update(fl);
		} catch (Throwable t) {
			LOG.warn("Update check failed, starting with the installed version: {}", t.toString());
		}
	}

	private static void update(FabricLoader fl) throws Exception {
		Release release = newerRelease(fl);
		if (release != null) installAndRelaunch(fl, release);
	}

	/** A GitHub release newer than the running jar. */
	public record Release(Version version, String tag, String name, String body, String jarUrl) {}

	/**
	 * The latest GitHub release if it is newer than this jar, else null (also when auto-update is off or the mod is
	 * not running from a jar). Only asks GitHub, downloads nothing. Safe to call from any thread.
	 */
	public static Release newerRelease(FabricLoader fl) throws Exception {
		JsonObject cfg = readConfig(fl.getConfigDir().resolve("jollymod-server.json"));
		if (cfg.has("autoUpdate") && !cfg.get("autoUpdate").getAsBoolean()) return null;
		String repo = cfg.has("updateRepo") ? cfg.get("updateRepo").getAsString().trim() : DEFAULT_REPO;
		if (!repo.matches("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")) throw new IllegalArgumentException("bad updateRepo " + repo);
		if (modJar(fl) == null) return null;
		Version current = fl.getModContainer(JollyMod.MOD_ID).orElseThrow().getMetadata().getVersion();

		String api = System.getProperty("jollymod.updateApi", "https://api.github.com");
		HttpResponse<String> res = http().send(HttpRequest.newBuilder(URI.create(api + "/repos/" + repo + "/releases/latest"))
			.header("Accept", "application/vnd.github+json").header("User-Agent", "JollyMod-Updater")
			.timeout(Duration.ofSeconds(10)).build(), HttpResponse.BodyHandlers.ofString());
		if (res.statusCode() != 200) throw new IllegalStateException("GitHub answered " + res.statusCode());
		JsonObject release = JsonParser.parseString(res.body()).getAsJsonObject();
		String tag = release.get("tag_name").getAsString();
		Version latest = Version.parse(tag.replaceFirst("^[vV]", ""));
		if (latest.compareTo(current) <= 0) {
			LOG.info("Jolly Mod {} is up to date", current.getFriendlyString());
			return null;
		}

		String url = null;
		for (JsonElement e : release.getAsJsonArray("assets")) {
			String name = e.getAsJsonObject().get("name").getAsString().toLowerCase(Locale.ROOT);
			if (name.startsWith("jollymod") && name.endsWith(".jar") && !name.contains("sources")) {
				url = e.getAsJsonObject().get("browser_download_url").getAsString();
				break;
			}
		}
		if (url == null) throw new IllegalStateException("release " + tag + " has no jar");
		return new Release(latest, tag,
			release.has("name") && !release.get("name").isJsonNull() ? release.get("name").getAsString() : tag,
			release.has("body") && !release.get("body").isJsonNull() ? release.get("body").getAsString() : "", url);
	}

	/**
	 * Download the release, put it in place of this jar and run the server again with the same command line.
	 * Never returns if it worked. Call it before Minecraft loads, or after the server has fully stopped.
	 */
	public static void installAndRelaunch(FabricLoader fl, Release release) throws Exception {
		Path jar = modJar(fl);
		if (jar == null) return;
		Version current = fl.getModContainer(JollyMod.MOD_ID).orElseThrow().getMetadata().getVersion();
		LOG.info("Updating Jolly Mod {} -> {} ...", current.getFriendlyString(), release.version().getFriendlyString());

		Path tmp = download(fl, release);
		try {
			// notes for the relaunched server to show in chat
			JsonObject notes = new JsonObject();
			notes.addProperty("from", current.getFriendlyString());
			notes.addProperty("to", release.version().getFriendlyString());
			notes.addProperty("name", release.name());
			notes.addProperty("body", release.body());
			Files.writeString(fl.getConfigDir().resolve(NOTES_FILE), notes.toString());

			List<String> command = relaunchCommand();
			install(tmp, jar, newName(release), command);
		} finally {
			Files.deleteIfExists(tmp);
		}
	}

	/** Players: download the release now and put it in place of this jar when the game closes. Blocks while it downloads. */
	public static void installOnExit(FabricLoader fl, Release release) throws Exception {
		Path jar = modJar(fl);
		if (jar == null) throw new IllegalStateException("not running from a jar");
		Path tmp = download(fl, release);
		String newName = newName(release);
		Runtime.getRuntime().addShutdownHook(new Thread(() -> {
			try {
				swap(tmp, jar, newName);
				Files.deleteIfExists(tmp);
			} catch (Exception e) {
				System.err.println("[JollyMod] Could not install the update: " + e);
			}
		}, "JollyMod update"));
	}

	private static String newName(Release release) {
		return "jollymod-" + release.version().getFriendlyString() + ".jar";
	}

	/** Downloads the release's jar next to the game and checks that it is what it should be. */
	private static Path download(FabricLoader fl, Release release) throws Exception {
		Path tmp = fl.getGameDir().resolve("jollymod-update.jar.tmp");
		try {
			HttpResponse<Path> dl = http().send(HttpRequest.newBuilder(URI.create(release.jarUrl())).header("User-Agent", "JollyMod-Updater")
				.timeout(Duration.ofSeconds(180)).build(), HttpResponse.BodyHandlers.ofFile(tmp));
			if (dl.statusCode() != 200) throw new IllegalStateException("download answered " + dl.statusCode());
			if (Files.size(tmp) > MAX_JAR) throw new IllegalStateException("download too large");
			checkJar(tmp, release.version());
			return tmp;
		} catch (Exception e) {
			Files.deleteIfExists(tmp);
			throw e;
		}
	}

	private static Path modJar(FabricLoader fl) {
		List<Path> origin = fl.getModContainer(JollyMod.MOD_ID).orElseThrow().getOrigin().getPaths();
		if (origin.size() != 1 || !Files.isRegularFile(origin.getFirst()) || !origin.getFirst().toString().endsWith(".jar")) return null;
		return origin.getFirst().toAbsolutePath();
	}

	private static HttpClient http() {
		return HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(5)).build();
	}

	private static JsonObject readConfig(Path file) {
		try {
			if (Files.exists(file)) return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
		} catch (Exception e) {
			LOG.warn("Could not read {}: {}", file, e.toString());
		}
		return new JsonObject();
	}

	/** The download must be a Jolly Mod jar of exactly the advertised version. */
	private static void checkJar(Path file, Version expected) throws Exception {
		try (ZipFile zip = new ZipFile(file.toFile())) {
			ZipEntry entry = zip.getEntry("fabric.mod.json");
			if (entry == null) throw new IllegalStateException("download is not a Fabric mod");
			JsonObject meta;
			try (InputStream in = zip.getInputStream(entry)) {
				meta = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
			}
			if (!JollyMod.MOD_ID.equals(meta.get("id").getAsString())) throw new IllegalStateException("download is not Jolly Mod");
			if (Version.parse(meta.get("version").getAsString()).compareTo(expected) != 0)
				throw new IllegalStateException("download is version " + meta.get("version").getAsString());
		}
	}

	/** The command line this JVM was started with, plus the flag that stops a second update. */
	private static List<String> relaunchCommand() {
		List<String> cmd = new ArrayList<>();
		Optional<String> exe = ProcessHandle.current().info().command();
		cmd.add(exe.orElse(Path.of(System.getProperty("java.home"), "bin", "java").toString()));
		cmd.addAll(ManagementFactory.getRuntimeMXBean().getInputArguments());
		cmd.add("-D" + RELAUNCHED + "=true");
		String main = System.getProperty("sun.java.command", "").trim();
		String cp = System.getProperty("java.class.path", "");
		if (main.isEmpty()) throw new IllegalStateException("unknown launch command");
		String rest;
		if (!cp.isEmpty() && main.startsWith(cp) && cp.toLowerCase(Locale.ROOT).endsWith(".jar")) { // java -jar launcher.jar ...
			cmd.add("-jar");
			cmd.add(cp);
			rest = main.substring(cp.length());
		} else {
			int sp = main.indexOf(' ');
			String first = sp < 0 ? main : main.substring(0, sp);
			rest = sp < 0 ? "" : main.substring(sp);
			if (first.toLowerCase(Locale.ROOT).endsWith(".jar")) {
				cmd.add("-jar");
			} else {
				cmd.add("-cp");
				cmd.add(cp);
			}
			cmd.add(first);
		}
		for (String a : rest.trim().split(" +")) if (!a.isEmpty()) cmd.add(a);
		return cmd;
	}

	/**
	 * Swap the jar and run the server again. Everything from here on uses only JDK classes and objects made before
	 * the jar is written, because the old jar's classes can no longer be read from disk afterwards.
	 */
	private static void install(Path download, Path jar, String newName, List<String> command) throws Exception {
		ProcessBuilder pb = new ProcessBuilder(command).inheritIO();
		boolean windows = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
		Process[] child = new Process[1];
		Thread hook = new Thread(new Forwarder(child, windows), "JollyMod relaunch forwarder");
		String doneMsg = "[JollyMod] Updated, restarting the server with the new version...";
		String failMsg = "[JollyMod] Updated, but could not restart by itself. Start the server again: ";

		Path target = swap(download, jar, newName);
		LOG.info("Installed {}", target.getFileName());

		// ----- no classes of this mod may be loaded below this line -----
		System.out.println(doneMsg);
		System.out.flush();
		try {
			Signal.handle(new Signal("INT"), SignalHandler.SIG_IGN); // Ctrl+C reaches the child too: let it stop properly
		} catch (Throwable ignored) {
		}
		System.gc(); // after a live update this JVM still holds the old server's heap while it waits; let it shrink
		try {
			child[0] = pb.start();
		} catch (Throwable t) {
			System.err.println(failMsg + t);
			Runtime.getRuntime().halt(1);
		}
		Runtime.getRuntime().addShutdownHook(hook);
		int code;
		while (true) {
			try {
				code = child[0].waitFor();
				break;
			} catch (InterruptedException ignored) {
			}
		}
		Runtime.getRuntime().halt(code);
	}

	/** Puts the download in place of the jar and returns where it is now. Uses only JDK classes, like install. */
	private static Path swap(Path download, Path jar, String newName) throws Exception {
		// Linux/macOS: the open jar can be deleted and the new one saved under its own name.
		// Windows locks a running jar against delete and rename, but not against writing, so it is written over in place.
		byte[] backup = Files.readAllBytes(jar);
		Path target = jar;
		boolean deleted;
		try {
			Files.delete(jar);
			deleted = true;
		} catch (Exception locked) {
			deleted = false;
		}
		if (deleted) {
			try {
				target = jar.resolveSibling(newName);
				Files.copy(download, target, StandardCopyOption.REPLACE_EXISTING);
			} catch (Exception e) {
				Files.write(jar, backup);
				throw e;
			}
		} else {
			try {
				overwrite(jar, Files.readAllBytes(download));
			} catch (Exception e) {
				try {
					overwrite(jar, backup);
				} catch (Exception ignored) {
				}
				throw e;
			}
		}
		return target;
	}

	private static void overwrite(Path file, byte[] bytes) throws Exception {
		try (FileChannel out = FileChannel.open(file, StandardOpenOption.WRITE)) {
			java.nio.ByteBuffer buf = java.nio.ByteBuffer.wrap(bytes);
			while (buf.hasRemaining()) out.write(buf, buf.position());
			out.truncate(bytes.length);
			out.force(true);
		}
	}

	/** If this wrapper is told to stop (e.g. SIGTERM from a panel or docker), stop the real server gracefully. */
	private record Forwarder(Process[] child, boolean windows) implements Runnable {
		@Override
		public void run() {
			Process p = child[0];
			if (p == null) return;
			try {
				if (!windows) p.destroy(); // SIGTERM: the server saves and stops; on Windows it gets the console event itself
				p.waitFor();
			} catch (Throwable ignored) {
			}
		}
	}

	/** Used by the relaunched server: the saved notes, or null if this launch did not just update. Deletes the file. */
	public static JsonObject takeNotes(Path configDir) {
		Path file = configDir.resolve(NOTES_FILE);
		try {
			if (!Files.exists(file)) return null;
			JsonObject o = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
			Files.delete(file);
			return o;
		} catch (Exception e) {
			LOG.warn("Could not read update notes: {}", e.toString());
			return null;
		}
	}

}
