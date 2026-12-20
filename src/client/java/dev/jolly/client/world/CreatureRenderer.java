package dev.jolly.client.world;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.jolly.JollyMod;
import dev.jolly.client.render.JollySkinnedMesh;
import dev.jolly.world.Fiend;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import org.joml.Matrix4f;

/** Draws the creatures of the dimensions: a skinned mesh, and a second one for the parts that glow. */
public class CreatureRenderer extends EntityRenderer<Mob, CreatureRenderer.State> {
	/** From this many blocks on the simpler mesh does. */
	private static final double FAR = 18;
	private static final Identifier WHITE = JollyMod.id("textures/entity/white.png");
	private final JollySkinnedMesh mesh, far, glow;
	private final Identifier texture;
	private final CreaturePose.Kind kind;
	private final float heavy;
	/** Lit a little by its own crystals: it lives where no other light is. */
	private final boolean shimmers;

	public static class State extends EntityRenderState {
		float yaw, walk, speed, headYaw, headPitch, swing, death, scale, moveTime, flinch;
		Fiend.Move move;
		boolean hurt;
	}

	public CreatureRenderer(EntityRendererProvider.Context ctx, String name, float shadow) {
		super(ctx);
		shadowRadius = shadow;
		mesh = JollySkinnedMesh.load(name);
		far = JollySkinnedMesh.load(name + "_far");
		glow = JollySkinnedMesh.load(name + "_glow");
		shimmers = name.startsWith("crystal") || name.equals("glow_beetle");
		heavy = shadow > 0.7F ? 1 : 0;
		texture = JollyMod.id("textures/entity/skin_" + switch (name) {
			case "flayed_one", "flesh_crawler", "bone_hog", "great_maw" -> "flesh";
			case "bark_walker", "thorn_stalker", "elder_root" -> "bark";
			case "crystal_golem", "crystal_spider", "crystal_titan", "glow_beetle" -> "rock";
			case "hollow_knight", "frozen_king", "ash_knight", "lord_of_ash" -> "iron";
			default -> "fur";
		} + ".png");
		kind = switch (name) {
			case "ash_wraith" -> CreaturePose.Kind.FLOATING;
			case "frost_wolf", "snow_elk", "bone_hog", "lantern_deer", "cinder_ram" -> CreaturePose.Kind.FOUR_LEGS;
			case "flesh_crawler", "great_maw", "thorn_stalker", "crystal_spider", "glow_beetle" -> CreaturePose.Kind.MANY_LEGS;
			default -> CreaturePose.Kind.BIPED;
		};
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(Mob m, State s, float partialTicks) {
		super.extractRenderState(m, s, partialTicks);
		if (shimmers) s.lightCoords = LightCoordsUtil.withBlock(s.lightCoords, Math.max(13, LightCoordsUtil.block(s.lightCoords)));
		s.yaw = m.getPreciseBodyRotation(partialTicks);
		s.walk = m.walkAnimation.position(partialTicks) / (1 + heavy * 0.8F);
		s.speed = Math.min(1, m.walkAnimation.speed(partialTicks) * 1.6F);
		s.headYaw = Mth.clamp(Mth.wrapDegrees(m.getYHeadRot() - s.yaw), -55, 55) * Mth.DEG_TO_RAD;
		s.headPitch = Mth.clamp(m.getXRot(partialTicks), -35, 35) * Mth.DEG_TO_RAD;
		s.move = m instanceof Fiend f ? f.move() : Fiend.Move.NONE;
		s.moveTime = m instanceof Fiend f ? f.moveTime(partialTicks) : 0;
		s.swing = m instanceof Fiend ? 0 : m.getSwingAnimation(partialTicks);
		s.flinch = m.deathTime > 0 ? 0 : Math.max(0, m.hurtTime - partialTicks) / 10 * (1 - heavy * 0.6F);
		s.death = m.deathTime > 0 ? Math.min(1, (m.deathTime + partialTicks) / 16) : 0;
		s.hurt = m.hurtTime > 0 || m.deathTime > 0;
		s.scale = m.isBaby() ? 0.5F : 1;
	}

	@Override
	public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (!s.isInvisible) {
			pose.pushPose();
			pose.rotate(Axis.YP.rotationDegrees(-s.yaw));
			if (kind == CreaturePose.Kind.FLOATING) pose.translate(0, 0.22F + Mth.sin(s.ageInTicks * 0.08F) * 0.08F, 0);
			else if (kind == CreaturePose.Kind.BIPED) pose.translate(0, -Math.abs(Mth.sin(s.walk * 0.62F)) * 0.05F * s.speed, 0);
			pose.translate(0, CreaturePose.leap(s.move, s.moveTime, heavy), 0);
			if (s.death > 0) { // people fall on their face, beasts and crawlers on their side or back
				float fall = s.death * s.death * 88;
				pose.rotate((kind == CreaturePose.Kind.BIPED || kind == CreaturePose.Kind.FLOATING ? Axis.XP : Axis.ZP).rotationDegrees(fall));
			}
			pose.scale(s.scale, s.scale, s.scale);
			Matrix4f[] bones = mesh.matrices(CreaturePose.pose(kind, mesh.bones(), s.walk, s.speed, s.ageInTicks, s.swing, s.headYaw, s.headPitch, heavy, s.move, s.moveTime, s.flinch, s.death));
			double away = FAR * (1 + heavy);
			(s.distanceToCameraSq > away * away ? far : mesh).submit(pose, collector, RenderTypes.entityCutout(texture), s.lightCoords, OverlayTexture.pack(OverlayTexture.u(0), OverlayTexture.v(s.hurt)), bones);
			glow.submit(pose, collector, RenderTypes.eyes(WHITE), s.lightCoords, OverlayTexture.NO_OVERLAY, bones);
			pose.popPose();
		}
		super.submit(s, pose, collector, camera);
	}

	@Override
	protected float getShadowRadius(State s) {
		return shadowRadius * s.scale;
	}

	@Override
	protected net.minecraft.world.phys.AABB getBoundingBoxForCulling(Mob m, float partialTicks) {
		return super.getBoundingBoxForCulling(m, partialTicks).inflate(1.5 + m.getBbWidth());
	}
}
