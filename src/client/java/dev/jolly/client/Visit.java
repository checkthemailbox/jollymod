package dev.jolly.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.jolly.JollyMod;
import dev.jolly.JollyRegistry;
import dev.jolly.client.render.Figure;
import dev.jolly.client.render.Puppet;
import dev.jolly.client.render.ThingRenderer;
import dev.jolly.feature.Clip;
import dev.jolly.feature.Visits;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * What somebody sees who sleeps near a Christmas tree (dev.jolly.feature.Visits): their eyes close, and then the animations from
 * blender/build_visits.py play in the room, with their own camera, until it gets dark again.
 */
public final class Visit {
	private Visit() {}

	/** A sound at a moment of an animation. */
	public record Cue(String clip, String mark, SoundEvent sound, float loud, float pitch) {}

	public static final List<Cue> CUES = List.of(
		santa("bells", JollyRegistry.fx("sleigh_bells"), 0.8F, 1), santa("dust", SoundEvents.SNOW_BREAK, 0.8F, 0.8F), santa("land", JollyRegistry.fx("santa_land"), 1, 1),
		santa("hush", JollyRegistry.fx("santa_hush"), 0.6F, 1), santa("tiptoe0", SoundEvents.SNOW_STEP, 0.35F, 1.3F), santa("tiptoe1", SoundEvents.SNOW_STEP, 0.35F, 1.4F),
		santa("tiptoe2", SoundEvents.SNOW_STEP, 0.35F, 1.3F), santa("sack", SoundEvents.WOOL_PLACE, 1, 0.7F), santa("rummage", JollyRegistry.fx("santa_rummage"), 1, 1),
		santa("pull", SoundEvents.WOOL_HIT, 0.8F, 0.8F), santa("pop", JollyRegistry.fx("santa_pop"), 1, 1), santa("put", JollyRegistry.fx("gift_drop"), 0.9F, 0.9F),
		santa("pat0", SoundEvents.WOOL_HIT, 0.5F, 1.3F), santa("pat1", SoundEvents.WOOL_HIT, 0.5F, 1.4F), santa("toss0", SoundEvents.SNOWBALL_THROW, 0.5F, 1.2F),
		santa("toss1", SoundEvents.SNOWBALL_THROW, 0.5F, 1.4F), santa("land0", JollyRegistry.fx("gift_drop"), 0.8F, 1.1F), santa("land1", JollyRegistry.fx("gift_drop"), 0.8F, 1.25F),
		santa("hoho", JollyRegistry.fx("santa_hoho"), 1, 1), santa("off", JollyRegistry.fx("santa_magic"), 1, 1),
		other("bells", JollyRegistry.fx("sleigh_bells"), 0.6F, 0.75F), other("flicker", JollyRegistry.fx("hero_flicker"), 0.7F, 1), other("out", JollyRegistry.fx("hero_drone"), 1, 1),
		other("there", JollyRegistry.fx("hero_sting"), 1, 1), other("flop", JollyRegistry.fx("hat_boing"), 1, 1), other("back", JollyRegistry.fx("hat_boing"), 0.7F, 1.4F),
		other("rattle", JollyRegistry.fx("santa_rummage"), 0.8F, 1.25F), other("put", JollyRegistry.fx("gift_drop"), 0.9F, 0.9F), other("jig", JollyRegistry.fx("hero_jig"), 1, 1),
		other("gone", JollyRegistry.fx("hero_gone"), 1, 1), other("plop", SoundEvents.WOOL_PLACE, 0.8F, 1.3F));

	private static Cue santa(String mark, SoundEvent sound, float loud, float pitch) {
		return new Cue("visit_santa", mark, sound, loud, pitch);
	}

	private static Cue other(String mark, SoundEvent sound, float loud, float pitch) {
		return new Cue("visit_herobrine", mark, sound, loud, pitch);
	}

	private static final ThingRenderer.Shape SANTA = ThingRenderer.Shape.of("santa"), THINGS = ThingRenderer.Shape.of("visit_things");
	public static final ThingRenderer.Shape HAT = ThingRenderer.Shape.of("jolly_hat");
	private static final RenderType EYES = RenderTypes.eyes(JollyMod.id("textures/entity/watcher_eyes.png"));
	/** Seconds in which the picture comes back after it. */
	private static final float WAKE = 1;

	private static @Nullable Clip clip;
	private static Vec3 tree = Vec3.ZERO;
	/** How the animation's space is turned in the world. */
	private static float turn;
	private static int age;
	/** Where the frame that is being drawn is in the animation, in seconds: below 0 while the eyes close. */
	private static float now;
	private static @Nullable Puppet santa, things, hat;
	private static @Nullable PlayerModel body;

	static void init() {
		ClientPlayNetworking.registerGlobalReceiver(Net.VisitS2C.TYPE, (p, c) -> {
			clip = Clip.of(p.clip());
			tree = Vec3.atBottomCenterOf(p.tree());
			Direction side = Direction.from2DDataValue(p.side());
			turn = (float) Math.atan2(side.getStepX(), side.getStepZ());
			age = -Visits.EYES;
			now = age / 20F;
		});
		ClientTickEvents.START_CLIENT_TICK.register(Visit::tick);
	}

	/** Whether there is a visit, or it is just over: then there is nothing but its picture. */
	public static boolean on() {
		return clip != null;
	}

	/** Whether the view is the animation's. */
	private static boolean plays() {
		return clip != null && now >= 0 && now < clip.seconds;
	}

	private static void tick(Minecraft mc) {
		if (clip == null || mc.isPaused()) return;
		int end = Math.round(clip.seconds * 20);
		if (mc.level == null || mc.player == null || ++age > end + WAKE * 20) {
			clip = null;
			return;
		}
		if (!mc.player.isSleeping() && age > 2 - Visits.EYES && age < end) { // got up
			age = end;
			mc.getSoundManager().stop(null, SoundSource.PLAYERS);
		}
		if (age < 0 || age >= end) return;
		clip.marks.forEach((name, t) -> {
			if (Math.round(t * 20) == age) moment(mc, name);
		});
		if (clip.name.equals("visit_herobrine") && age % 8 == 0 && age > clip.mark("jig") * 20 && age < clip.mark("wave") * 20) puff(mc, "herobrine.root", ParticleTypes.NOTE, 1, 2.2, 0.4, 0.3);
	}

	private static void moment(Minecraft mc, String name) {
		Vec3 at = place(clip.at(clip.name.equals("visit_santa") ? "santa.root" : "herobrine.root", age / 20F).at());
		for (Cue c : CUES) if (c.clip.equals(clip.name) && c.mark.equals(name)) mc.level.playLocalSound(at.x, tree.y + 1, at.z, c.sound, SoundSource.PLAYERS, c.loud, c.pitch, false);
		ParticleOptions snow = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SNOW_BLOCK.defaultBlockState());
		switch (name) {
			case "dust" -> puff(mc, "santa.root", snow, 50, 2.6 - clip.at("santa.root", age / 20F).at().y, 0.35, 0);
			case "land" -> {
				puff(mc, "santa.root", ParticleTypes.POOF, 18, 0.1, 0.45, 0.04);
				puff(mc, "santa.root", snow, 60, 0.3, 0.5, 0.1);
			}
			case "pop" -> puff(mc, "gift1", ParticleTypes.FIREWORK, 25, 0.3, 0.15, 0.12);
			case "put", "land0", "land1" -> puff(mc, name.equals("put") ? "gift1" : name.equals("land0") ? "gift2" : "gift3", ParticleTypes.SNOWFLAKE, 10, 0.1, 0.25, 0.03);
			case "off" -> puff(mc, "santa.root", ParticleTypes.FIREWORK, 35, 0.9, 0.35, 0.07);
			case "gone" -> {
				puff(mc, "herobrine.root", ParticleTypes.LARGE_SMOKE, 25, 1, 0.35, 0.02);
				puff(mc, "herobrine.root", ParticleTypes.SNOWFLAKE, 30, 1, 0.4, 0.06);
			}
			default -> {}
		}
	}

	private static void puff(Minecraft mc, String where, ParticleOptions what, int n, double up, double wide, double fast) {
		Vec3 at = place(clip.at(where, age / 20F).at());
		var r = mc.level.getRandom();
		for (int i = 0; i < n; i++) mc.level.addParticle(what, at.x + r.nextGaussian() * wide, at.y + up + r.nextGaussian() * wide * 0.5, at.z + r.nextGaussian() * wide,
			r.nextGaussian() * fast, r.nextGaussian() * fast, r.nextGaussian() * fast);
	}

	private static Vec3 place(Vector3f v) {
		return tree.add(new Vec3(new Vector3f(v).rotateY(turn)));
	}

	// ---------- the view ----------

	/** The camera of this frame. */
	public record View(Vec3 eye, float yaw, float pitch, float roll) {}

	/** Once a frame, before anything of it is made: where it is seen from, or null if from where it always is. */
	public static @Nullable View view(float partialTicks) {
		if (clip == null) return null;
		now = (age + partialTicks) / 20;
		if (!plays() || VrPlayers.on()) return null;
		Minecraft mc = Minecraft.getInstance();
		Clip.Key to = clip.at("aim", now);
		Vec3 eye = place(clip.at("eye", now).at()), aim = place(to.at()), stage = place(new Vector3f(0, 1.2F, 1.5F));
		// in a small room it comes closer, to stay on this side of the wall
		var hit = mc.level.clip(new ClipContext(stage, stage.add(eye.subtract(stage).scale(1.1)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
		if (hit.getType() != HitResult.Type.MISS) eye = stage.add(eye.subtract(stage).normalize().scale(Math.max(0.3, hit.getLocation().distanceTo(stage) - 0.25)));
		Vec3 d = aim.subtract(eye);
		return new View(eye, (float) Math.toDegrees(Math.atan2(-d.x, d.z)), (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())), to.amount());
	}

	/** How wide the view is, whatever the options say. */
	public static float fov(float fov) {
		return plays() ? (float) Math.toDegrees(2 * Math.atan(Math.tan(Math.toRadians(35)) / clip.at("eye", now).amount())) : fov;
	}

	/** Instead of the hotbar and everything around it: black bars, and how dark it is. */
	public static void draw(GuiGraphicsExtractor g) {
		float shut = now < 0 ? Mth.clamp(1 + now / 1.6F, 0, 1) : now >= clip.seconds ? 1 - Math.min(1, (now - clip.seconds) / WAKE) : clip.at("dark", now).amount();
		int w = g.guiWidth(), h = g.guiHeight(), bar = plays() ? Math.round(h * 0.09F) : 0;
		g.fill(0, 0, w, bar, 0xFF000000);
		g.fill(0, h - bar, w, h, 0xFF000000);
		g.fill(0, 0, w, h, Math.round(255 * Mth.clamp(shut, 0, 1)) << 24);
	}

	// ---------- who comes ----------

	/** Draws them with the level's entities. */
	public static void submit(SubmitNodeCollector collector, Vec3 camera) {
		if (!plays()) return;
		var models = Minecraft.getInstance().getEntityModels();
		if (santa == null) {
			santa = new Puppet(models.bakeLayer(SANTA.layer()), SANTA.model());
			things = new Puppet(models.bakeLayer(THINGS.layer()), THINGS.model());
			hat = new Puppet(models.bakeLayer(HAT.layer()), HAT.model());
			body = new PlayerModel(models.bakeLayer(ModelLayers.PLAYER), false);
		}
		var level = Minecraft.getInstance().level;
		BlockPos b = BlockPos.containing(place(new Vector3f(0, 1.2F, 1.5F)));
		int light = LightCoordsUtil.pack(Math.max(12, level.getBrightness(LightLayer.BLOCK, b)), level.getBrightness(LightLayer.SKY, b));
		PoseStack pose = new PoseStack();
		pose.translate(tree.x - camera.x, tree.y - camera.y, tree.z - camera.z);
		pose.rotate(new Quaternionf().rotationY(turn));
		Clip c = clip;
		float t = now;
		collector.submitModel(things, bone -> {
			Clip.Key k = c.has(bone) ? c.at(bone, t) : null;
			return k == null || k.amount() < 0.5F ? null : new Clip.Key(k.at().mul(16), k.turn(), 1);
		}, pose, THINGS.model().texture, light, OverlayTexture.NO_OVERLAY, 0);
		if (person(pose, "santa")) {
			collector.submitModel(santa, bone -> c.at("santa." + bone, t), pose, SANTA.model().texture, light, OverlayTexture.NO_OVERLAY, 0);
			pose.popPose();
		}
		if (person(pose, "hat")) {
			collector.submitModel(hat, bone -> c.at("hat." + bone, t), pose, HAT.model().texture, light, OverlayTexture.NO_OVERLAY, 0);
			pose.popPose();
		}
		if (person(pose, "herobrine")) {
			collector.submitModel(hat, bone -> c.at("herobrine." + bone, t), pose, HAT.model().texture, light, OverlayTexture.NO_OVERLAY, 0);
			pose.scale(-1, -1, 1);
			pose.translate(0, -1.501F, 0);
			AvatarRenderState state = new AvatarRenderState();
			state.setData(Figure.KEY, new Figure(c, "herobrine", t, new Quaternionf(), 1));
			collector.submitModel(body, state, pose, net.minecraft.resources.Identifier.withDefaultNamespace("textures/entity/player/wide/steve.png"), light, OverlayTexture.NO_OVERLAY, 0);
			collector.submitModel(body, state, pose, EYES, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);
			pose.popPose();
		}
	}

	/** Moves on to where somebody stands and turns as they do; false, and nothing done, if they are not there. */
	private static boolean person(PoseStack pose, String who) {
		Clip.Key root = clip.has(who + ".root") ? clip.at(who + ".root", now) : null;
		if (root == null || root.amount() < 0.5F) return false;
		pose.pushPose();
		pose.translate(root.at().x, root.at().y, root.at().z);
		pose.rotate(root.turn());
		pose.scale(0.9375F, 0.9375F, 0.9375F);
		return true;
	}
}
