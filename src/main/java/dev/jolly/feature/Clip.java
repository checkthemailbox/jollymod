package dev.jolly.feature;

import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * An animation made in Blender (blender/build_anims.py, assets/jollymod/anims/NAME.bin): where every moving thing is in every
 * frame, and the moments at which something happens. The game shows it; the server only needs the moments and the places.
 */
public final class Clip {
	private static final Map<String, Clip> ALL = new ConcurrentHashMap<>();

	/** Where something is, how it is turned, and a number that goes with it (how far a door is open, how far somebody sits). */
	public record Key(Vector3f at, Quaternionf turn, float amount) {}

	public final String name;
	/** How long it is. */
	public final float seconds;
	/** Moments by name, in seconds, in order. */
	public final Map<String, Float> marks = new LinkedHashMap<>();
	private final Map<String, float[]> tracks = new HashMap<>();
	private final int fps, frames;

	public static Clip of(String name) {
		return ALL.computeIfAbsent(name, Clip::new);
	}

	private Clip(String name) {
		this.name = name;
		try (InputStream in = Clip.class.getResourceAsStream("/assets/jollymod/anims/" + name + ".bin")) {
			ByteBuffer data = ByteBuffer.wrap(in.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN);
			if (data.getInt() != 0x4D4E414A /* "JANM" */) throw new IllegalStateException("not an animation");
			fps = data.getInt();
			frames = data.getInt();
			int count = data.getInt(), moments = data.getInt();
			for (int i = 0; i < moments; i++) marks.put(text(data), data.getFloat());
			for (int i = 0; i < count; i++) {
				String track = text(data);
				float[] keys = new float[frames * 8];
				for (int k = 0; k < keys.length; k++) keys[k] = data.getFloat();
				tracks.put(track, keys);
			}
			seconds = (frames - 1F) / fps;
		} catch (Exception e) {
			throw new IllegalStateException("Could not load the animation " + name, e);
		}
	}

	private static String text(ByteBuffer data) {
		byte[] b = new byte[data.get()];
		data.get(b);
		return new String(b, StandardCharsets.US_ASCII);
	}

	public float mark(String moment) {
		return marks.get(moment);
	}

	public boolean has(String track) {
		return tracks.containsKey(track);
	}

	/** A track at a time in seconds; before the start and after the end it stands still. */
	public Key at(String track, float t) {
		float[] k = tracks.get(track);
		float f = Mth.clamp(t * fps, 0, frames - 1);
		int a = Math.min((int) f, Math.max(0, frames - 2)) * 8, b = Math.min(a + 8, k.length - 8);
		f -= a / 8F;
		return new Key(new Vector3f(k[a], k[a + 1], k[a + 2]).lerp(new Vector3f(k[b], k[b + 1], k[b + 2]), f),
			new Quaternionf(k[a + 3], k[a + 4], k[a + 5], k[a + 6]).nlerp(new Quaternionf(k[b + 3], k[b + 4], k[b + 5], k[b + 6]), f), Mth.lerp(f, k[a + 7], k[b + 7]));
	}
}
