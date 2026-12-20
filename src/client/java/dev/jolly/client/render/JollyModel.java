package dev.jolly.client.render;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import dev.jolly.JollyMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * A box model exported from Blender (see blender/export notes in README). Every mesh object is a box with
 * a flat color; empties are bones. Builds a vanilla LayerDefinition plus a generated texture atlas
 * (each box gets its own patch with light per-pixel noise and darker edges so it reads as "Minecraft").
 */
public final class JollyModel {
	/** alpha: 255 unless the colour was given as "#rrggbbaa", which marks glass: clear but for a few glints (see paintGlass). */
	public record Part(String name, String parent, float[] pivot, float[] rot, float[] size, int color, boolean glow, int u, int v, int alpha) {
		public boolean glass() {
			return alpha < 255;
		}
	}

	/** Per animated part: frames of {x, y, z, xRot, yRot, zRot}. */
	public record Animation(int fps, int frames, Map<String, float[][]> tracks) {}

	public final String name;
	public final List<Part> parts = new ArrayList<>();
	public final Map<String, Animation> animations = new HashMap<>();
	public final Identifier texture, glowTexture;
	private int texW = 64, texH = 64;

	private JollyModel(String name) {
		this.name = name;
		this.texture = JollyMod.id("dynamic/" + name);
		this.glowTexture = JollyMod.id("dynamic/" + name + "_glow");
	}

	public static JollyModel load(String name) {
		String path = "/assets/jollymod/jollymodels/" + name + ".json";
		try (InputStream in = JollyModel.class.getResourceAsStream(path)) {
			if (in == null) throw new IllegalStateException("missing " + path);
			JsonObject json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
			JollyModel m = new JollyModel(name);
			m.read(json);
			return m;
		} catch (Exception e) {
			throw new RuntimeException("Could not load Jolly model " + name, e);
		}
	}

	private static float[] floats(JsonArray a) {
		float[] f = new float[a.size()];
		for (int i = 0; i < f.length; i++) f[i] = a.get(i).getAsFloat();
		return f;
	}

	private void read(JsonObject json) {
		// shelf-pack each box's UV patch: box UV layout needs (2d+2w) x (d+h)
		int shelfX = 0, shelfY = 0, shelfH = 0, width = 256;
		List<JsonObject> raw = new ArrayList<>();
		for (JsonElement e : json.getAsJsonArray("parts")) raw.add(e.getAsJsonObject());
		for (JsonObject p : raw) {
			float[] size = p.has("size") ? floats(p.getAsJsonArray("size")) : null;
			int u = 0, v = 0;
			if (size != null) {
				int w = (int) Math.ceil(size[0]), h = (int) Math.ceil(size[1]), d = (int) Math.ceil(size[2]);
				int pw = Math.max(1, 2 * d + 2 * w) + 1, ph = Math.max(1, d + h) + 1;
				if (shelfX + pw > width) { shelfX = 0; shelfY += shelfH; shelfH = 0; }
				u = shelfX; v = shelfY;
				shelfX += pw;
				shelfH = Math.max(shelfH, ph);
			}
			String hex = p.has("color") ? p.get("color").getAsString().substring(1) : "ffffff";
			int color = Integer.parseInt(hex.substring(0, 6), 16);
			int alpha = hex.length() >= 8 ? Integer.parseInt(hex.substring(6, 8), 16) : 255;
			parts.add(new Part(p.get("name").getAsString(), p.get("parent").isJsonNull() ? null : p.get("parent").getAsString(),
				floats(p.getAsJsonArray("pivot")), floats(p.getAsJsonArray("rot")), size, color,
				p.has("glow") && p.get("glow").getAsBoolean(), u, v, alpha));
		}
		texW = width;
		int needH = shelfY + shelfH;
		texH = 16;
		while (texH < needH) texH *= 2;

		JsonObject anims = json.getAsJsonObject("animations");
		if (anims != null) {
			for (Map.Entry<String, JsonElement> a : anims.entrySet()) {
				JsonObject ao = a.getValue().getAsJsonObject();
				Map<String, float[][]> tracks = new LinkedHashMap<>();
				for (Map.Entry<String, JsonElement> t : ao.getAsJsonObject("tracks").entrySet()) {
					JsonArray frames = t.getValue().getAsJsonArray();
					float[][] f = new float[frames.size()][];
					for (int i = 0; i < f.length; i++) f[i] = floats(frames.get(i).getAsJsonArray());
					tracks.put(t.getKey(), f);
				}
				animations.put(a.getKey(), new Animation(ao.get("fps").getAsInt(), ao.get("frames").getAsInt(), tracks));
			}
		}
	}

	public LayerDefinition createLayer() {
		return createLayer(false);
	}

	/**
	 * living: for LivingEntityRenderer, which draws models upside down with feet at y = 24. The Blender model is
	 * Y-up with feet at 0, so it hangs under a part turned 180 degrees about Z and moved down to the feet.
	 */
	public LayerDefinition createLayer(boolean living) {
		MeshDefinition mesh = new MeshDefinition();
		Map<String, PartDefinition> defs = new HashMap<>();
		PartDefinition top = living
			? mesh.getRoot().addOrReplaceChild("upright", CubeListBuilder.create(), PartPose.offsetAndRotation(0, 24, 0, 0, 0, (float) Math.PI))
			: mesh.getRoot();
		for (Part p : parts) {
			PartDefinition parent = p.parent == null ? top : defs.get(p.parent);
			CubeListBuilder cubes = CubeListBuilder.create();
			if (p.size != null) {
				cubes.texOffs(p.u, p.v).addBox(-p.size[0] / 2F, -p.size[1] / 2F, -p.size[2] / 2F, p.size[0], p.size[1], p.size[2]);
			}
			defs.put(p.name, parent.addOrReplaceChild(p.name, cubes,
				PartPose.offsetAndRotation(p.pivot[0], p.pivot[1], p.pivot[2], p.rot[0], p.rot[1], p.rot[2])));
		}
		return LayerDefinition.create(mesh, texW, texH);
	}

	/** Paints the atlas and registers it under {@link #texture}, and its glowing boxes alone under {@link #glowTexture}. Call on the render thread. */
	public void registerTexture() {
		NativeImage glow = new NativeImage(texW, texH, true);
		for (Part p : parts) {
			if (p.size == null || !p.glow) continue;
			int w = (int) Math.ceil(p.size[0]), h = (int) Math.ceil(p.size[1]), d = (int) Math.ceil(p.size[2]);
			glow.fillRect(p.u, p.v, 2 * d + 2 * w, d + h, 0xFF000000 | p.color);
		}
		Minecraft.getInstance().getTextureManager().register(glowTexture, new DynamicTexture(() -> "jolly_" + name + "_glow", glow));
		NativeImage img = new NativeImage(texW, texH, true);
		Random rnd = new Random(name.hashCode());
		for (Part p : parts) {
			if (p.size == null) continue;
			int w = (int) Math.ceil(p.size[0]), h = (int) Math.ceil(p.size[1]), d = (int) Math.ceil(p.size[2]);
			int pw = Math.max(1, 2 * d + 2 * w) + 1, ph = Math.max(1, d + h) + 1;
			if (p.glass()) {
				paintGlass(img, p, w, h, d);
				continue;
			}
			for (int y = 0; y < ph; y++) {
				for (int x = 0; x < pw; x++) {
					float shade = p.glow ? 1F : 0.92F + rnd.nextFloat() * 0.12F;
					boolean edge = !p.glow && (y == 0 || y == ph - 1 || x == 0 || x == pw - 1 || y == d);
					if (edge) shade *= 0.82F;
					int r = clamp(((p.color >> 16) & 0xFF) * shade), g = clamp(((p.color >> 8) & 0xFF) * shade), b = clamp((p.color & 0xFF) * shade);
					img.setPixel(p.u + x, p.v + y, 0xFF000000 | r << 16 | g << 8 | b);
				}
			}
		}
		Minecraft.getInstance().getTextureManager().register(texture, new DynamicTexture(() -> "jolly_" + name, img));
	}

	/**
	 * Glass like Minecraft's own glass block: clear, with one short white glint on its outer side only (so the people
	 * inside look out through clear glass). The outer side is the pane's face that points away from the model's middle,
	 * along the pane's thin side. Drawn as cutout, so the clear part is a hole: anything behind it shows.
	 */
	private void paintGlass(NativeImage img, Part p, int w, int h, int d) {
		int glint = 0xFF000000 | (lighten(p.color >> 16 & 0xFF) << 16) | (lighten(p.color >> 8 & 0xFF) << 8) | lighten(p.color & 0xFF);
		float[] at = new float[3]; // where the pane is in the model (rotations ignored: glass boxes aren't turned)
		for (Part q = p; q != null; q = q.parent == null ? null : byName(q.parent))
			for (int i = 0; i < 3; i++) at[i] += q.pivot[i];
		// a box's sides in its UV patch: west (-x), north (-z), east (+x), south (+z)
		int[] face = p.size[0] <= p.size[2]
			? (at[0] < 0 ? new int[] {0, d, d, h} : new int[] {d + w, d, d, h})
			: (at[2] < 0 ? new int[] {d, d, w, h} : new int[] {2 * d + w, d, w, h});
		int fw = face[2], fh = face[3];
		if (fw < 6 || fh < 4) return;
		int x0 = fw / 3; // a long and a short streak, a third of the way across
		for (int j = 1; j <= 3; j++) {
			int i = x0 - j;
			if (i >= 0) img.setPixel(p.u + face[0] + i, p.v + face[1] + j, glint);
			if (j <= 2 && i + 2 < fw) img.setPixel(p.u + face[0] + i + 2, p.v + face[1] + j, glint);
		}
	}

	private Part byName(String name) {
		for (Part q : parts) if (q.name.equals(name)) return q;
		return null;
	}

	private static int lighten(int c) {
		return c + (255 - c) * 3 / 4;
	}

	private static int clamp(float v) {
		return Math.max(0, Math.min(255, (int) v));
	}

	public void animate(ModelPart root, String anim, float timeTicks) {
		animate(root, anim, timeTicks, 1);
	}

	/** Applies an animation sample (linear between baked frames). weight 1 replaces the animated parts' pose, less blends towards it. */
	public void animate(ModelPart root, String anim, float timeTicks, float weight) {
		Animation a = animations.get(anim);
		if (a == null) return;
		float frame = Mth.positiveModulo(timeTicks * a.fps / 20F, a.frames); // a mob's walk position is below 0 just after its first hit
		int f0 = (int) frame, f1 = (f0 + 1) % a.frames;
		float t = frame - f0;
		for (Map.Entry<String, float[][]> track : a.tracks.entrySet()) {
			ModelPart part = find(root, track.getKey());
			if (part == null) continue;
			float[] x = track.getValue()[f0], y = track.getValue()[f1];
			part.x = lerp(part.x, lerp(x[0], y[0], t), weight);
			part.y = lerp(part.y, lerp(x[1], y[1], t), weight);
			part.z = lerp(part.z, lerp(x[2], y[2], t), weight);
			part.xRot = lerpAngle(part.xRot, lerpAngle(x[3], y[3], t), weight);
			part.yRot = lerpAngle(part.yRot, lerpAngle(x[4], y[4], t), weight);
			part.zRot = lerpAngle(part.zRot, lerpAngle(x[5], y[5], t), weight);
		}
	}

	private final Map<ModelPart, Map<String, ModelPart>> lookup = new HashMap<>();

	public ModelPart find(ModelPart root, String name) {
		Map<String, ModelPart> byName = lookup.computeIfAbsent(root, r -> {
			Map<String, ModelPart> m = new HashMap<>();
			index(r, m);
			return m;
		});
		return byName.get(name);
	}

	private void index(ModelPart part, Map<String, ModelPart> out) {
		if (part.hasChild("upright")) index(part.getChild("upright"), out);
		for (Part p : parts) {
			if (part.hasChild(p.name)) {
				ModelPart child = part.getChild(p.name);
				out.put(p.name, child);
				index(child, out);
			}
		}
	}

	/** Shows only the boxes {@code show} accepts (bones are never drawn anyway). */
	public void setPass(ModelPart root, java.util.function.Predicate<Part> show) {
		for (Part p : parts) {
			ModelPart mp = find(root, p.name);
			if (mp != null && p.size != null) mp.skipDraw = !show.test(p);
		}
	}

	/** Shows only glowing boxes (glowPass) or only the rest, so glowing bits can be drawn full-bright. */
	public void setGlowPass(ModelPart root, boolean glowPass) {
		for (Part p : parts) {
			ModelPart mp = find(root, p.name);
			if (mp != null && p.size != null) mp.skipDraw = p.glow != glowPass;
		}
	}

	private static float lerp(float a, float b, float t) {
		return a + (b - a) * t;
	}

	private static float lerpAngle(float a, float b, float t) {
		float d = b - a;
		while (d > Math.PI) d -= (float) (Math.PI * 2);
		while (d < -Math.PI) d += (float) (Math.PI * 2);
		return a + d * t;
	}
}
