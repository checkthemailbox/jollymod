package dev.jolly.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.jolly.JollyMod;
import dev.jolly.JollyRegistry;
import dev.jolly.client.render.CarRenderer;
import dev.jolly.client.render.Figure;
import dev.jolly.entity.Car;
import dev.jolly.feature.Clip;
import dev.jolly.feature.Theft;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Plays the animations made in Blender (see Clip) with the people and cars of the game: a car being stolen, and Jensen driving a player
 * home. Whoever is in one is drawn where the animation has them; if that is you, the view follows and your keys do nothing until it
 * is over. The server says when they begin (see Theft and Rides).
 */
public final class Scenes {
	private Scenes() {}

	/** How long somebody takes from how they stood into an animation, in seconds. */
	private static final float BLEND = 0.25F;
	private static final Identifier JENSEN = JollyMod.id("textures/entity/jensen.png");

	private static final class Scene {
		Clip clip;
		int car, who, other, age;
		Vec3 at, shift = Vec3.ZERO;
		float yaw;
		boolean fly;

		boolean ride() {
			return car < 0;
		}

		float time(float partialTicks) {
			return (age + partialTicks) / 20;
		}
	}

	private static final List<Scene> scenes = new ArrayList<>();
	private static List<Vec3> way = List.of();
	private static int walked;
	private static @Nullable ClientLevel world;
	private static @Nullable CameraType before;
	/** Ticks since your view was taken over. */
	private static int since;
	private static @Nullable PlayerModel jensen;

	static void init() {
		ClientPlayNetworking.registerGlobalReceiver(Net.WalkS2C.TYPE, (p, c) -> {
			way = new ArrayList<>(p.way());
			walked = 0;
		});
		ClientPlayNetworking.registerGlobalReceiver(Net.SceneS2C.TYPE, (p, c) -> {
			scenes.removeIf(s -> s.who == p.who());
			if (p.who() == c.player().getId()) way = List.of();
			if (p.clip().isEmpty()) return;
			Scene s = new Scene();
			s.clip = Clip.of(p.clip());
			s.car = p.car();
			s.who = p.who();
			s.other = p.other();
			s.at = p.at();
			s.yaw = p.yaw();
			s.fly = p.fly();
			if (c.player().level().getEntity(s.car) instanceof Car car) s.shift = Theft.shift(car.kind());
			scenes.add(s);
			if (s.who == c.player().getId() && s.clip.name.equals("ride_out")) CityArrival.ride(false);
		});
		ClientTickEvents.START_CLIENT_TICK.register(Scenes::tick);
	}

	private static @Nullable Scene mine() {
		LocalPlayer me = Minecraft.getInstance().player;
		return me == null ? null : scenes.stream().filter(s -> s.who == me.getId() && role(s, me, 0) != null).findFirst().orElse(null);
	}

	/** Whether your keys do nothing, as you are in an animation or on the way into one. */
	public static boolean locked() {
		return !way.isEmpty() || mine() != null;
	}

	/** Which way to walk on the way to a car's door: to the left, and forwards. */
	public static Vec2 steer(LocalPlayer me) {
		while (!way.isEmpty()) {
			Vec3 to = way.getFirst().subtract(me.position()).multiply(1, 0, 1);
			if (to.length() < (way.size() == 1 ? 0.2 : 0.4)) {
				if (way.size() == 1) break; // there; the animation begins any moment
				way.removeFirst();
				continue;
			}
			double fast = Math.min(1, to.length() / 0.5), turn = me.getYRot() * Mth.DEG_TO_RAD;
			to = to.normalize().scale(fast);
			return new Vec2((float) (to.x * Math.cos(turn) + to.z * Math.sin(turn)), (float) (-to.x * Math.sin(turn) + to.z * Math.cos(turn)));
		}
		return Vec2.ZERO;
	}

	private static void tick(Minecraft mc) {
		if (mc.level != world) {
			world = mc.level;
			scenes.clear();
			way = List.of();
		}
		LocalPlayer me = mc.player;
		if (me == null || mc.isPaused()) return;
		if (!way.isEmpty() && ++walked > 100) way = List.of();
		scenes.removeIf(s -> s.age > s.clip.seconds * 20 + (s.clip.name.equals("ride_in") ? 100 : 0) || !s.ride() && !(world.getEntity(s.car) instanceof Car));
		for (Scene s : List.copyOf(scenes)) {
			s.clip.marks.forEach((name, t) -> {
				if (s.age == Math.round(t * 20)) moment(s, name, s.who == me.getId());
			});
			s.age++;
			if (s.who == me.getId() && mine() == s) look(me, s);
		}
		boolean on = locked();
		since = on ? since + 1 : 0;
		if (on && before == null) {
			before = mc.options.getCameraType();
			if (!VrPlayers.on()) mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
		} else if (!on && before != null) {
			mc.options.setCameraType(before);
			before = null;
		}
	}

	/** At the beginning the view turns by itself to where there is something to see. */
	private static void look(LocalPlayer me, Scene s) {
		if (s.age > 45 || s.clip.name.equals("ride_out")) return;
		float to = anchorYaw(s, 1) + (s.ride() ? -40 : 48), by = 0.1F * Math.min(1, s.age / 8F);
		me.setYRot(me.getYRot() + Mth.wrapDegrees(to - me.getYRot()) * by);
		me.setXRot(me.getXRot() + (16 - me.getXRot()) * by);
	}

	private static void moment(Scene s, String name, boolean me) {
		Vec3 at = s.ride() ? s.at : anchor(s, 1);
		if (s.ride()) {
			Vector3f car = s.clip.at("car", s.age / 20F).at();
			at = place(s, new Vec3(car.x, car.y + 0.6, car.z), 1);
		}
		switch (name) {
			case "open" -> sound(at, SoundEvents.IRON_DOOR_OPEN, 0.7F, 1.35F);
			case "close" -> sound(at, SoundEvents.IRON_DOOR_CLOSE, 0.9F, 1.05F);
			case "unlock" -> sound(at, SoundEvents.TRIPWIRE_CLICK_ON, 0.7F, 1.5F);
			case "grab" -> {
				sound(at, SoundEvents.ARMOR_EQUIP_LEATHER.value(), 1, 0.9F);
				sound(at, SoundEvents.VILLAGER_HURT, 1, 1);
			}
			case "land" -> sound(at, SoundEvents.PLAYER_BIG_FALL, 0.8F, 0.9F);
			case "smash" -> {
				sound(at, SoundEvents.GLASS_BREAK, 1.2F, 0.95F);
				Vec3 window = place(s, new Vec3(-0.75, 1.2, 0), 1), in = place(s, new Vec3(0, 1, 0), 1).subtract(window).normalize();
				for (int i = 0; i < 45; i++) world.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.GLASS.defaultBlockState()), window.x + rnd() * 0.3, window.y + rnd() * 0.18, window.z + rnd() * 0.3,
					in.x * 0.12 + rnd() * 0.12, 0.08 + rnd() * 0.08, in.z * 0.12 + rnd() * 0.12);
			}
			case "brake" -> sound(at, JollyRegistry.CAR_TIRE_SCREECH, 0.5F, 1.15F);
			case "off" -> sound(at, JollyRegistry.CAR_ENGINE_START, 1, 1.15F);
			case "fade" -> {
				if (me) CityArrival.ride(true);
			}
			default -> {}
		}
	}

	private static double rnd() {
		return world.getRandom().nextGaussian();
	}

	private static void sound(Vec3 at, SoundEvent what, float loud, float pitch) {
		world.playLocalSound(at.x, at.y, at.z, what, SoundSource.PLAYERS, loud, pitch, false);
	}

	// ---------- where everything is ----------

	/** Who somebody is in an animation, or null if it does not move them (any more). */
	private static @Nullable String role(Scene s, Entity e, float partialTicks) {
		if (!(e instanceof LivingEntity living) || !living.isAlive() || e.getId() < 0) return null; // the mob in a spawner has the id -1, like nobody in a scene
		float t = s.time(partialTicks);
		if (e.getId() == s.other) return t < s.clip.seconds ? "victim" : null;
		if (e.getId() != s.who) return null;
		if (!s.ride()) return e.isPassenger() && t > s.clip.mark("close") || t > s.clip.mark("seated") + 0.6F ? null : "thief";
		return s.clip.name.equals("ride_out") && t > s.clip.mark("free") ? null : "rider";
	}

	private static Vec3 anchor(Scene s, float partialTicks) {
		return world.getEntity(s.car) instanceof Car car ? car.getPosition(partialTicks) : s.at;
	}

	private static float anchorYaw(Scene s, float partialTicks) {
		return world.getEntity(s.car) instanceof Car car ? car.getYRot(partialTicks) : s.yaw;
	}

	private static Vec3 place(Scene s, Vec3 v, float partialTicks) {
		return Theft.world(anchor(s, partialTicks), anchorYaw(s, partialTicks), v);
	}

	/** A car that comes through the air: how high it is so far from its stop, and how it is tilted. */
	private static float high(Scene s, float z) {
		float d = Math.abs(z);
		return !s.fly || d < 4 ? 0 : d < 14 ? (d - 4) * (d - 4) * 0.02F : 2 + (d - 14) * 0.4F;
	}

	private static float tilt(Scene s, float z) {
		return (float) Math.atan(high(s, z + 0.5F) - high(s, z - 0.5F)) * -1;
	}

	/** Somebody's feet in the animation's space; in a car that flies they go with it. */
	private static Vec3 feet(Scene s, String who, float t) {
		Clip.Key k = s.clip.at(who + ".root", t);
		Vector3f at = k.at();
		if (!s.ride()) return new Vec3(at.x + s.shift.x, at.y + s.shift.y * k.amount(), at.z + s.shift.z);
		float z = s.clip.at("car", t).at().z;
		if (high(s, z) > 0 && k.amount() > 0.5F) at = new Vector3f(at.x, at.y, at.z - z).rotateX(tilt(s, z)).add(0, high(s, z), z);
		return new Vec3(at.x, at.y, at.z);
	}

	private static Quaternionf turn(Scene s, String who, float t, float partialTicks) {
		Clip.Key k = s.clip.at(who + ".root", t);
		Quaternionf q = new Quaternionf().rotationY((180 - anchorYaw(s, partialTicks)) * Mth.DEG_TO_RAD);
		if (s.ride() && k.amount() > 0.5F) q.rotateX(tilt(s, s.clip.at("car", t).at().z));
		return q.mul(k.turn());
	}

	/** Puts somebody who is in an animation where it has them, as they are about to be drawn. */
	public static void extract(LivingEntity e, LivingEntityRenderState state, float partialTicks) {
		state.setData(Figure.KEY, null);
		if (e == Minecraft.getInstance().player && before != null && near(partialTicks) < 0.3F) state.isInvisible = state.isInvisibleToPlayer = true; // the view is about in their head
		for (Scene s : scenes) {
			String who = role(s, e, partialTicks);
			if (who == null) continue;
			float t = s.time(partialTicks), in = Mth.clamp(t / BLEND, 0, 1);
			in = who.equals("victim") || s.clip.name.equals("ride_out") ? 1 : in * in * (3 - 2 * in); // those sit in the car as it begins
			Vec3 at = place(s, feet(s, who, t), partialTicks);
			Quaternionf turn = turn(s, who, t, partialTicks);
			if (in < 1) turn = new Quaternionf().rotationY((180 - state.bodyRot) * Mth.DEG_TO_RAD).slerp(turn, in);
			state.x = Mth.lerp(in, state.x, at.x);
			state.y = Mth.lerp(in, state.y, at.y);
			state.z = Mth.lerp(in, state.z, at.z);
			state.bodyRot = 180;
			state.passengerOffset = null;
			if (state instanceof HumanoidRenderState h) {
				h.isPassenger = h.isCrouching = false;
				h.rightHandItemState.clear();
				h.leftHandItemState.clear();
			}
			state.setData(Figure.KEY, new Figure(s.clip, who, t, turn, in));
			return;
		}
	}

	/** Somebody in an animation may be far from where the game has them. */
	public static boolean covers(Entity e) {
		for (Scene s : scenes) if (role(s, e, 0) != null) return true;
		return false;
	}

	/** Where your eyes are, if you are in an animation. */
	public static @Nullable Vec3 eyes(Vec3 real, float partialTicks) {
		Scene s = mine();
		if (s == null) return null;
		float t = s.time(partialTicks), in = s.clip.name.equals("ride_out") ? 1 : Mth.clamp(t / BLEND, 0, 1);
		String who = s.ride() ? "rider" : "thief";
		// from the head of the car's height, not of theirs: it would nod with every step
		return real.lerp(place(s, feet(s, who, t).add(0, Mth.lerp(s.clip.at(who + ".root", t).amount(), 1.62, 1.55), 0), partialTicks), in * in * (3 - 2 * in));
	}

	/** How far the view goes back for a car you are getting into, 0 to 1. */
	public static float back(float partialTicks) {
		Scene s = mine();
		return s == null ? 0 : s.ride() ? 0.35F + 0.65F * s.clip.at("rider.root", s.time(partialTicks)).amount() : 0.2F + 0.35F * s.clip.at("thief.root", s.time(partialTicks)).amount();
	}

	/** For somebody who plays in first person the view goes out of their head at the beginning, and back into it at the end: 0 to 1. */
	public static float near(float partialTicks) {
		if (before == null || !before.isFirstPerson()) return 1;
		if (!locked()) return 0; // over, and the next tick is first person again
		float out = Math.min(1, (since + partialTicks) / 9);
		Scene s = mine();
		if (s != null && !s.clip.name.equals("ride_in")) out = Math.min(out, Mth.clamp((s.clip.mark(s.ride() ? "free" : "close") - s.time(partialTicks)) / 0.45F, 0, 1));
		return out * out * (3 - 2 * out);
	}

	/** How far a car's driver's door is open, in radians. */
	public static float door(Car car, float partialTicks) {
		for (Scene s : scenes) if (s.car == car.getId()) return s.clip.at("door_l", s.time(partialTicks)).amount();
		return 0;
	}

	// ---------- Jensen and his car ----------

	/** Draws them with the level's entities. */
	public static void submit(SubmitNodeCollector collector, Vec3 camera) {
		if (scenes.isEmpty() || world == null) return;
		Minecraft mc = Minecraft.getInstance();
		float partialTicks = mc.getDeltaTracker().getGameTimeDeltaPartialTick(true);
		for (Scene s : scenes) {
			if (!s.ride()) continue;
			float t = Math.min(s.time(partialTicks), s.clip.seconds);
			Clip.Key car = s.clip.at("car", t);
			float z = car.at().z;
			Vec3 at = place(s, new Vec3(car.at().x, car.at().y + high(s, z), z), partialTicks);
			BlockPos block = BlockPos.containing(at.add(0, 1, 0));
			int light = LightCoordsUtil.pack(world.getBrightness(LightLayer.BLOCK, block), world.getBrightness(LightLayer.SKY, block));
			PoseStack pose = new PoseStack();
			pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
			pose.rotate(Axis.YP.rotationDegrees(180 - s.yaw));
			pose.rotate(new Quaternionf().rotationX(tilt(s, z)).mul(car.turn()));
			CarRenderer.submitRide(pose, collector, z / -0.34F, s.clip.at("door_r", t).amount(), light);
			if (jensen == null) jensen = new PlayerModel(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER), false);
			AvatarRenderState state = new AvatarRenderState();
			state.setData(Figure.KEY, new Figure(s.clip, "jensen", t, new Quaternionf(), 1));
			Vec3 seat = place(s, feet(s, "jensen", t), partialTicks);
			pose = new PoseStack();
			pose.translate(seat.x - camera.x, seat.y - camera.y, seat.z - camera.z);
			pose.rotate(turn(s, "jensen", t, partialTicks));
			pose.scale(-0.9375F, -0.9375F, 0.9375F);
			pose.translate(0, -1.501F, 0);
			collector.submitModel(jensen, state, pose, JENSEN, light, OverlayTexture.NO_OVERLAY, 0);
		}
	}
}
