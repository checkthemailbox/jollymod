package dev.jolly.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.jolly.JollyMod;
import dev.jolly.entity.Car;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Draws a car from its blocky Blender box model (blender/build_cars.py, exported to jollymodels/car_NAME.json): the body,
 * windows of clear Minecraft-style glass (a translucent window would hide the people sitting behind it), full-bright lights, and four wheels that spin with the speed and, in front, turn with the steering.
 * The body leans out of a slide, the gear lever moves through its H pattern, parts that broke off in a crash are gone,
 * and a flying part (a client-only copy of the car, see CarDebris) draws only itself, tumbling.
 */
public class CarRenderer extends EntityRenderer<Car, CarRenderer.State> {
	private static final int FULL_BRIGHT = 0xF000F0;
	private static final Map<Car.Kind, JollyModel> MODELS = new EnumMap<>(Car.Kind.class);
	private static final Map<Car.Kind, ModelLayerLocation> LAYERS = new EnumMap<>(Car.Kind.class);

	/** Loads every car's model and registers its layer. Call once while the client starts. */
	public static void init() {
		for (Car.Kind kind : Car.Kind.values()) {
			JollyModel model = JollyModel.load("car_" + kind.id);
			ModelLayerLocation layer = new ModelLayerLocation(JollyMod.id("car_" + kind.id), "main");
			MODELS.put(kind, model);
			LAYERS.put(kind, layer);
			ModelLayerRegistry.registerModelLayer(layer, model::createLayer);
		}
	}

	/** Paints the cars' textures. Call on the render thread once the client has started. */
	public static void registerTextures() {
		MODELS.values().forEach(JollyModel::registerTexture);
	}

	/** Which boxes a pass draws: the body (with its glass, clear but for glints) or the lights (full-bright). */
	enum Pass {
		BODY(p -> !p.glow()), LIGHTS(JollyModel.Part::glow);

		final Predicate<JollyModel.Part> show;

		Pass(Predicate<JollyModel.Part> show) {
			this.show = show;
		}
	}

	/**
	 * How to pose and show it: wheel spin (radians), front wheel angle (degrees), the gear (for the lever), the parts that
	 * broke off (bits of Car.PARTS, hidden) and, for a flying part, the only part to draw (-1: the whole car).
	 */
	public record Wheels(float spin, float steer, int gear, int lost, int only) {
		public static final Wheels STILL = new Wheels(0, 0, Car.NEUTRAL, 0, -1);
	}

	/** Where the gear lever leans in each gear, in pixels (x to the left, z forwards): R, N, 1 to 5 in an H. */
	private static final float[][] SHIFT = {{1.2F, 1.2F}, {0, 0}, {-1.2F, -1.2F}, {-1.2F, 1.2F}, {0, -1.2F}, {0, 1.2F}, {1.2F, -1.2F}};

	/** Which of Car.PARTS each box of a model belongs to (-1: the body, which never comes off). */
	private static Map<String, Integer> groups(JollyModel source) {
		Map<String, String> parent = new java.util.HashMap<>();
		for (JollyModel.Part p : source.parts) parent.put(p.name(), p.parent());
		java.util.List<String> names = java.util.List.of(Car.PARTS);
		Map<String, Integer> out = new java.util.HashMap<>();
		for (JollyModel.Part p : source.parts) {
			int group = -1;
			for (String at = p.name(); at != null; at = parent.get(at)) {
				int i = names.indexOf(at);
				if (i >= 0) {
					group = i;
					break;
				}
			}
			out.put(p.name(), group);
		}
		return out;
	}

	/** The middle of each part (Car.PARTS) in model pixels, where a broken-off one tumbles about. */
	public static float[][] centres(Car.Kind kind) {
		JollyModel source = MODELS.get(kind);
		Map<String, JollyModel.Part> byName = new java.util.HashMap<>();
		for (JollyModel.Part p : source.parts) byName.put(p.name(), p);
		Map<String, Integer> groups = groups(source);
		float[][] sum = new float[Car.PARTS.length][4];
		for (JollyModel.Part p : source.parts) {
			int g = groups.get(p.name());
			if (g < 0 || p.size() == null) continue;
			float x = 0, y = 0, z = 0;
			for (JollyModel.Part at = p; at != null; at = at.parent() == null ? null : byName.get(at.parent())) {
				x += at.pivot()[0];
				y += at.pivot()[1];
				z += at.pivot()[2];
			}
			sum[g][0] += x;
			sum[g][1] += y;
			sum[g][2] += z;
			sum[g][3]++;
		}
		for (float[] c : sum) if (c[3] > 0) for (int i = 0; i < 3; i++) c[i] /= c[3];
		return sum;
	}

	/** One car's model for one pass. Wheels: front left (the driver's side), front right, back left, back right. */
	public static final class CarModel extends Model<Wheels> {
		private final JollyModel source;
		private final Pass pass;
		private final ModelPart[] wheels = new ModelPart[4];
		private final @org.jetbrains.annotations.Nullable ModelPart shifter;
		private final float shifterX, shifterZ;
		private final Map<String, Integer> groups;

		CarModel(ModelPart root, JollyModel source, Pass pass) {
			super(root, RenderTypes::entityCutoutCull); // back faces culled: from inside, the glass shows its clear inner side
			this.source = source;
			this.pass = pass;
			String[] names = {"wheel_fl", "wheel_fr", "wheel_bl", "wheel_br"};
			for (int i = 0; i < 4; i++) wheels[i] = source.find(root, names[i]);
			shifter = source.find(root, "shifter");
			shifterX = shifter == null ? 0 : shifter.x;
			shifterZ = shifter == null ? 0 : shifter.z;
			groups = groups(source);
		}

		@Override
		public void setupAnim(Wheels w) {
			super.setupAnim(w);
			for (int i = 0; i < 4; i++) {
				// the model's front is -z, so rolling forwards turns the wheels backwards about x
				wheels[i].xRot = -w.spin();
				if (i < 2) wheels[i].yRot = w.steer() * Mth.DEG_TO_RAD;
			}
			if (shifter != null) {
				float[] at = SHIFT[Mth.clamp(w.gear() + 1, 0, SHIFT.length - 1)];
				shifter.x = shifterX + at[0];
				shifter.z = shifterZ + at[1];
			}
			source.setPass(root(), p -> {
				if (!pass.show.test(p)) return false;
				int g = groups.get(p.name());
				return w.only() >= 0 ? g == w.only() : g < 0 || (w.lost() & 1 << g) == 0;
			});
		}
	}

	/** Both passes of one car. */
	public record Set(JollyModel source, CarModel body, CarModel lights) {
		public static Set bake(EntityModelSet models, Car.Kind kind) {
			JollyModel source = MODELS.get(kind);
			ModelLayerLocation layer = LAYERS.get(kind);
			return new Set(source, new CarModel(models.bakeLayer(layer), source, Pass.BODY), new CarModel(models.bakeLayer(layer), source, Pass.LIGHTS));
		}

		/** Draws it at the current pose: y up from the ground, the front towards +Z (the way the entity faces at yaw 0). */
		public void submit(PoseStack pose, SubmitNodeCollector collector, Wheels wheels, int light, int overlay, int outline) {
			pose.pushPose();
			pose.rotate(Axis.YP.rotationDegrees(180)); // the Blender model's front is -z
			if (wheels.only() >= 0) { // a flying part: it tumbles about its own middle, where the entity is
				float[] c = CarRenderer.centres.computeIfAbsent(source, s -> centres(kindOf(s)))[wheels.only()];
				pose.translate(-c[0] / 16F, -c[1] / 16F, -c[2] / 16F);
			}
			collector.submitModel(body, wheels, pose, source.texture, light, overlay, outline);
			collector.submitModel(lights, wheels, pose, source.texture, FULL_BRIGHT, overlay, outline);
			pose.popPose();
		}
	}

	private static final Map<JollyModel, float[][]> centres = new java.util.IdentityHashMap<>();

	private static Car.Kind kindOf(JollyModel source) {
		for (var e : MODELS.entrySet()) if (e.getValue() == source) return e.getKey();
		return Car.Kind.values()[0];
	}

	public static class State extends EntityRenderState {
		Car.Kind kind = Car.Kind.values()[0];
		float yaw, spin, steer, roll, hurt, tumbleX, tumbleY;
		int hurtDir, gear, lost, only = -1;
	}

	private final Map<Car.Kind, Set> sets = new EnumMap<>(Car.Kind.class);

	public CarRenderer(EntityRendererProvider.Context ctx) {
		super(ctx);
		for (Car.Kind kind : Car.Kind.values()) sets.put(kind, Set.bake(ctx.getModelSet(), kind));
		this.shadowRadius = 1.3F;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(Car car, State state, float partialTicks) {
		super.extractRenderState(car, state, partialTicks);
		state.kind = car.kind();
		state.yaw = car.getYRot(partialTicks);
		state.spin = Mth.lerp(partialTicks, car.wheelSpinO, car.wheelSpin);
		state.steer = Mth.lerp(partialTicks, car.steerO, car.steer);
		state.roll = Mth.lerp(partialTicks, car.rollO, car.roll);
		state.hurt = car.getHurtTime() - partialTicks;
		state.hurtDir = car.getHurtDir();
		state.gear = car.gear();
		state.lost = car.lost();
		state.only = car.debrisPart;
		if (car.debrisPart >= 0) {
			float[] t = dev.jolly.client.CarDebris.tumble(car, partialTicks);
			state.tumbleX = t[0];
			state.tumbleY = t[1];
		}
	}

	@Override
	protected boolean affectedByCulling(Car car) {
		return true;
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		pose.pushPose();
		pose.rotate(Axis.YP.rotationDegrees(-state.yaw));
		if (state.hurt > 0) pose.rotate(Axis.ZP.rotationDegrees(Mth.sin(state.hurt) * state.hurt * 0.4F * state.hurtDir)); // wobbles when hit, like a boat
		pose.rotate(Axis.ZP.rotationDegrees(-state.roll));
		if (state.only >= 0) {
			pose.rotate(Axis.XP.rotationDegrees(state.tumbleX));
			pose.rotate(Axis.YP.rotationDegrees(state.tumbleY));
		}
		sets.get(state.kind).submit(pose, collector, new Wheels(state.spin, state.steer, state.gear, state.lost, state.only), state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
		pose.popPose();
		super.submit(state, pose, collector, camera);
	}
}
