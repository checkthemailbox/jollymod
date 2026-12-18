package dev.jolly.client.gore;

import dev.jolly.net.Net;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Client-only body pieces. A dying mob is swapped for copies of itself, each drawing only some model parts
 * (body without head + head, or top half + bottom half), that fly, tumble, bleed and lie on the ground for a while.
 * shortcut: pieces are split along the model's own parts, not by slicing meshes; fine for blocky mobs.
 */
public final class Gibs {
	private Gibs() {}

	public enum Piece { NO_HEAD, HEAD, TOP, BOTTOM }

	/** What a render state needs to draw a piece. */
	public record View(Piece piece, float roll, float spin) {}

	public static final RenderStateDataKey<View> KEY = RenderStateDataKey.create(() -> "jollymod:gib");

	private static final class Gib {
		final Entity entity;
		final Piece piece;
		Vec3 velocity;
		float roll, rollO, spin, spinO, spinSpeed;
		int age;

		Gib(Entity entity, Piece piece, Vec3 velocity, float spinSpeed) {
			this.entity = entity;
			this.piece = piece;
			this.velocity = velocity;
			this.spinSpeed = spinSpeed;
		}
	}

	private static final int LIFETIME = 30 * 20;
	private static final Map<Entity, Gib> GIBS = new IdentityHashMap<>();
	private static int nextId = -1_000_000; // client-only ids, never used by the server

	public static void onGore(Net.GoreS2C p) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null || !(level.getEntity(p.entityId()) instanceof LivingEntity victim)) return;
		RandomSource r = level.getRandom();
		Vec3 push = Vec3.directionFromRotation(0, p.yaw()).scale(0.25);
		boolean head = p.kind() == 0;
		Piece a = head ? Piece.NO_HEAD : Piece.BOTTOM, b = head ? Piece.HEAD : Piece.TOP;
		Entity first = copy(level, victim), second = copy(level, victim);
		if (first == null || second == null) return;
		level.removeEntity(victim.getId(), Entity.RemovalReason.KILLED);
		add(level, first, a, push.scale(0.4).add(0, 0.1, 0), 0);
		add(level, second, b, push.add((r.nextFloat() - 0.5) * 0.2, head ? 0.45 : 0.3, (r.nextFloat() - 0.5) * 0.2), (r.nextFloat() - 0.5F) * 40);
	}

	private static @Nullable Entity copy(ClientLevel level, LivingEntity victim) {
		Entity c = victim.getType().create(level, EntitySpawnReason.LOAD);
		if (!(c instanceof LivingEntity living)) return null;
		try {
			c.restoreFrom(victim); // keeps colour, variant, baby, armour
		} catch (RuntimeException ignored) {
			// some mobs can't load client side; a plain copy still works
		}
		c.setId(nextId--);
		c.setUUID(UUID.randomUUID());
		c.snapTo(victim.getX(), victim.getY(), victim.getZ(), victim.getYRot(), 0);
		living.setYBodyRot(victim.yBodyRot);
		living.setYHeadRot(victim.getYHeadRot());
		living.setHealth(living.getMaxHealth()); // alive, so no vanilla death flip or red tint
		living.hurtTime = 0;
		return c;
	}

	private static void add(ClientLevel level, Entity e, Piece piece, Vec3 velocity, float spinSpeed) {
		level.addEntity(e);
		GIBS.put(e, new Gib(e, piece, velocity, spinSpeed));
	}

	public static @Nullable View view(Entity e, float partialTicks) {
		Gib g = GIBS.get(e);
		return g == null ? null : new View(g.piece, Mth.lerp(partialTicks, g.rollO, g.roll), Mth.lerp(partialTicks, g.spinO, g.spin));
	}

	public static void tick() {
		ClientLevel level = Minecraft.getInstance().level;
		for (Iterator<Gib> it = GIBS.values().iterator(); it.hasNext(); ) {
			Gib g = it.next();
			Entity e = g.entity;
			if (level == null || e.level() != level || e.isRemoved() || ++g.age > LIFETIME) {
				if (level != null && !e.isRemoved()) level.removeEntity(e.getId(), Entity.RemovalReason.DISCARDED);
				it.remove();
				continue;
			}
			g.rollO = g.roll;
			g.spinO = g.spin;
			g.velocity = g.velocity.add(0, -0.04, 0);
			e.move(MoverType.SELF, g.velocity);
			if (e.onGround()) {
				g.velocity = new Vec3(g.velocity.x * 0.6, Math.abs(g.velocity.y) > 0.12 ? -g.velocity.y * 0.3 : 0, g.velocity.z * 0.6);
				g.spinSpeed *= 0.6F;
			}
			g.spin += g.spinSpeed;
			g.roll = Math.min(90, g.roll + 9); // topple onto its side
			if (g.age < 60 && g.age % 2 == 0 && g.piece != Piece.HEAD || g.age < 30 && g.piece == Piece.HEAD) {
				double y = e.getY() + (g.piece == Piece.BOTTOM ? e.getBbHeight() * 0.5 : 0.2);
				level.addParticle(new DustParticleOptions(0x8A0303, 1.2F), e.getX(), y, e.getZ(), 0, -0.1, 0);
			}
		}
	}

	/** Parts to hide for a piece; the model is restored with {@link #restore} right after it is drawn. */
	public static List<ModelPart> hide(ModelPart root, Piece piece) {
		List<ModelPart> changed = new ArrayList<>();
		ModelPart head = root.createPartLookup().apply("head"); // anywhere in the tree (Blender mobs nest it)
		switch (piece) {
			case NO_HEAD -> {
				if (head != null) hideOne(head, changed);
			}
			case HEAD -> {
				// draw only the head (and anything attached to it, like ears or a hat)
				Map<ModelPart, Boolean> keep = new IdentityHashMap<>();
				if (head != null) for (ModelPart p : head.getAllParts()) keep.put(p, true);
				for (ModelPart p : root.getAllParts())
					if (!keep.containsKey(p) && !p.skipDraw) {
						p.skipDraw = true;
						changed.add(p);
					}
			}
			case TOP, BOTTOM -> {
				// split the model's top-level parts at their middle height (model y points down)
				List<ModelPart> parts = rootChildren(root);
				float min = Float.MAX_VALUE, max = -Float.MAX_VALUE;
				for (ModelPart p : parts) {
					min = Math.min(min, p.y);
					max = Math.max(max, p.y);
				}
				float cut = (min + max) / 2;
				for (ModelPart p : parts)
					if ((p.y > cut) == (piece == Piece.TOP)) hideOne(p, changed);
			}
		}
		return changed;
	}

	/** The root's direct children: every part below the root that is not inside another one. */
	private static List<ModelPart> rootChildren(ModelPart root) {
		List<ModelPart> all = root.getAllParts();
		Map<ModelPart, Boolean> nested = new IdentityHashMap<>();
		for (ModelPart p : all) if (p != root) for (ModelPart sub : p.getAllParts()) if (sub != p) nested.put(sub, true);
		List<ModelPart> out = new ArrayList<>();
		for (ModelPart p : all) if (p != root && !nested.containsKey(p)) out.add(p);
		// a lone wrapper part (vanilla "root", or the Blender mobs' upright/body root) holds the real parts
		return out.size() == 1 && !out.getFirst().getAllParts().isEmpty() && out.getFirst().getAllParts().size() > 1 ? rootChildren(out.getFirst()) : out;
	}

	private static void hideOne(ModelPart p, List<ModelPart> changed) {
		if (p.visible) {
			p.visible = false;
			changed.add(p);
		}
	}

	public static void restore(List<ModelPart> changed) {
		for (ModelPart p : changed) {
			p.visible = true;
			p.skipDraw = false;
		}
	}

	public static void clear() {
		GIBS.clear();
	}
}
