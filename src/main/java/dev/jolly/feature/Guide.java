package dev.jolly.feature;

import dev.jolly.JollyRegistry;
import dev.jolly.entity.Steve;
import dev.jolly.entity.Steve.Act;
import dev.jolly.net.Net;
import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import com.mojang.datafixers.util.Pair;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The way home from the Alpha world, called with an app on the phone: Steve walks up out of the fog, waves, and pulls a hole open in
 * the air. Through it the player sees the place where they respawn, because their game gets a copy of the land there, and they walk
 * into it without a loading screen (dev.jolly.client.alpha.Glimpse). Only they see the hole and can go through. As long as it is open they
 * see all that happens on the other side, and what is thrown into it comes out there.
 */
public final class Guide {
	private Guide() {}

	/** Where the hole is, from Steve's feet, and how wide and high (AT, WIDE and HIGH in blender/build_steve.py). */
	public static final Vec3 AT = new Vec3(1.75, 0, -0.35);
	public static final float WIDE = 2, HIGH = 3;
	/** How many chunks around the place the player's game gets to see, and how many sections below and above it. */
	public static final int VIEW = 6, DOWN = 2, UP = 4, SECTIONS = DOWN + 1 + UP;
	/** And how many they see when they look back from home; how far away creatures are shown, and how many. */
	public static final int BACK = 5, NEAR = 40, MOST = 48;
	private static final float PACE = 0.2F;

	private enum Part { LOOK, COME, HELLO, WAIT, OPEN, STAY, LEAVE, OVER }

	private static final class Visit {
		Part part = Part.LOOK;
		int age;
		ServerLevel to;
		Vec3 home;
		/** The chunks the player's game still needs, the nearest last. */
		final List<ChunkPos> chunks = new ArrayList<>();
		Steve steve;
		float yaw;
		Vec3 hole;
		List<Vec3> path;
		double walked, step;
		/** Where the player was a tick ago, from the hole. */
		Vec3 before;
		/** The sections that have changed since the player's game got them, at home and here, and whether it is more than their light; and what it knows of the creatures there. */
		final Map<Long, Boolean> changedThere = new ConcurrentHashMap<>(), changedHere = new ConcurrentHashMap<>();
		final Map<Integer, Look> known = new HashMap<>();

		void go(Part next) {
			part = next;
			age = 0;
		}
	}

	private record Look(List<SynchedEntityData.DataValue<?>> data, List<ItemStack> worn) {}

	private static final Map<UUID, Visit> visits = new ConcurrentHashMap<>(); // the light asks from its own thread

	public static void init() {
		ServerPlayNetworking.registerGlobalReceiver(Net.HomeC2S.TYPE, (p, c) -> call(c.player()));
		ServerTickEvents.END_SERVER_TICK.register(server -> visits.entrySet().removeIf(e -> {
			ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
			Visit v = e.getValue();
			v.age++;
			if (p != null && p.isAlive() && (v.part == Part.OVER ? p.level() == v.to : Alpha.in(p.level())) && !tick(p, v)) return false;
			if (v.steve != null) v.steve.discard();
			return true;
		}));
		ServerLifecycleEvents.SERVER_STOPPED.register(s -> visits.clear());
	}

	public static void call(ServerPlayer p) {
		Visit old = visits.get(p.getUUID());
		if (old != null && old.part == Part.OVER) visits.remove(p.getUUID()); // the hole is shut
		if (!Alpha.in(p.level()) || !p.isAlive() || p.isSpectator()) return;
		if (visits.containsKey(p.getUUID())) {
			p.sendOverlayMessage(Component.literal("He is already on his way"));
			return;
		}
		TeleportTransition home = p.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING);
		// without a bed it is some place near the world's spawn, another one each time: not one on a ledge or in a bush
		for (int i = 0, least = narrow(p, home); i < 12 && least > 0 && p.getRespawnConfig() == null; i++) {
			TeleportTransition other = p.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING);
			int n = narrow(p, other);
			if (n >= least) continue;
			least = n;
			home = other;
		}
		Visit v = new Visit();
		v.to = home.newLevel();
		v.home = home.position();
		if (v.to.noCollision(p, p.getDimensions(p.getPose()).makeBoundingBox(v.home.add(0, -0.1, 0)).deflate(0.01))) v.home = new Vec3(v.home.x, Math.round((v.home.y - 0.1) * 1e4) / 1e4, v.home.z); // the game puts people down a little above the ground
		ChunkPos middle = ChunkPos.containing(BlockPos.containing(v.home));
		for (int x = -VIEW; x <= VIEW; x++) for (int z = -VIEW; z <= VIEW; z++) if (x * x + z * z <= VIEW * VIEW + 1) v.chunks.add(new ChunkPos(middle.x() + x, middle.z() + z));
		v.chunks.sort(Comparator.comparingInt(c -> -Mth.square(c.x() - middle.x()) - Mth.square(c.z() - middle.z())));
		visits.put(p.getUUID(), v);
		Vec3 at = v.home;
		var air = v.to.environmentAttributes();
		var sky = air.getValue(EnvironmentAttributes.SKY_COLOR, at);
		var fog = air.getValue(EnvironmentAttributes.FOG_COLOR, at);
		ServerPlayNetworking.send(p, new Net.GlimpseS2C(at, ARGB.colorFromFloat(1, sky.x(), sky.y(), sky.z()), ARGB.colorFromFloat(1, fog.x(), fog.y(), fog.z()),
			v.to.dimensionType().hasSkyLight() ? air.getValue(EnvironmentAttributes.SKY_LIGHT_FACTOR, at) : 0, v.chunks.size()));
	}

	/** Where a player's hole is, and where it leads: for tests. */
	public static Vec3[] hole(ServerPlayer p) {
		Visit v = visits.get(p.getUUID());
		return new Vec3[] {v.hole, v.home};
	}

	/** In how many directions one can't walk away from a place. */
	private static int narrow(ServerPlayer p, TeleportTransition home) {
		int n = 0;
		for (int i = 0; i < 8; i++) if (bad(p, home.newLevel(), home.position(), new Vec3(Math.cos(i * Math.PI / 4), 0, Math.sin(i * Math.PI / 4))) > 0) n++;
		return n;
	}

	/** How much of the first steps away from a place leads into a wall or over a drop. */
	private static int bad(ServerPlayer p, ServerLevel level, Vec3 from, Vec3 dir) {
		int n = 0;
		for (double d = 0.4; d < 4.2; d += 0.6) {
			AABB box = p.getDimensions(p.getPose()).makeBoundingBox(from.add(dir.scale(d)).add(0, 0.05, 0));
			if (!level.noCollision(p, box.inflate(0.2, 0, 0.2)) || level.noCollision(p, box.expandTowards(0, -1.2, 0))) n++;
		}
		return n;
	}

	/** True when the visit is over. */
	private static boolean tick(ServerPlayer p, Visit v) {
		ServerLevel here = p.level().getServer().getLevel(Alpha.LEVEL);
		if (v.age % 100 == 1) {
			v.to.getChunkSource().addTicketWithRadius(TicketType.PORTAL, ChunkPos.containing(BlockPos.containing(v.home)), VIEW + 1);
			if (v.hole != null) here.getChunkSource().addTicketWithRadius(TicketType.PORTAL, ChunkPos.containing(BlockPos.containing(v.hole)), BACK + 1);
		}
		for (int i = 0, sent = 0; i < 40 && sent < 8 && i < v.chunks.size(); i++) {
			ChunkPos c = v.chunks.get(v.chunks.size() - 1 - i);
			LevelChunk chunk = v.to.getChunkSource().getChunkNow(c.x(), c.z());
			if (chunk == null) continue;
			ServerPlayNetworking.send(p, copy(v.to, chunk, v.home.y, null));
			v.chunks.remove(c);
			sent++;
			i--;
		}
		if (v.part == Part.OVER || v.part == Part.STAY || v.part == Part.OPEN) {
			boolean over = v.part == Part.OVER;
			show(p, v, over ? here : v.to, over ? v.hole : v.home);
			if (over || v.part == Part.STAY || v.age >= moment("open")) {
				pass(v, here, v.hole, v.to, v.home, true);
				pass(v, v.to, v.home, here, v.hole, false);
			}
		}
		Steve steve = v.steve;
		switch (v.part) {
			case LOOK -> {
				if (v.chunks.size() > 60 && v.age < 100) return false; // the way he comes from depends on what is to be seen
				plan(p, v);
				v.go(Part.COME);
			}
			case COME, LEAVE -> {
				boolean leaves = v.part == Part.LEAVE;
				v.walked += PACE;
				double all = (v.path.size() - 1) * 0.5, at = leaves ? v.walked : all - v.walked;
				if (at < 0 || at > all) {
					if (leaves) return true;
					if (p.position().distanceTo(v.hole) > 11) { // they went on; he comes again, to where they are now
						steve.discard();
						plan(p, v);
						return false;
					}
					steve.setPos(v.path.getFirst());
					v.go(Part.HELLO);
					steve.act(Act.WAVE);
					return false;
				}
				int i = Math.min((int) (at * 2), v.path.size() - 2);
				Vec3 now = v.path.get(i).lerp(v.path.get(i + 1), at * 2 - i), way = now.subtract(steve.position());
				if (way.horizontalDistance() > 0.01) steve.face(Mth.approachDegrees(steve.getYRot(), (float) Math.toDegrees(Math.atan2(-way.x, way.z)), 14));
				steve.setPos(now);
				if (!leaves) steve.stare(p.getEyePosition());
				if (v.walked - v.step > 1.6) {
					v.step = v.walked;
					BlockState ground = steve.level().getBlockState(BlockPos.containing(now.add(0, -0.3, 0)));
					sound(steve, ground.getSoundType().getStepSound(), 0.45F, 0.9F);
				}
			}
			case HELLO -> {
				turn(p, v, true);
				if (v.age >= Act.WAVE.ticks()) {
					steve.act(Act.IDLE);
					v.go(Part.WAIT);
				}
			}
			case WAIT -> {
				turn(p, v, false);
				if (v.age < 10 || !v.chunks.isEmpty() && v.age < 400) return false;
				steve.face(v.yaw);
				steve.act(Act.OPEN);
				v.go(Part.OPEN);
				ServerPlayNetworking.send(p, new Net.GlimpseOpenS2C(v.hole, v.yaw, true));
			}
			case OPEN -> {
				if (v.age == moment("cut")) sound(steve, SoundEvents.AMETHYST_BLOCK_RESONATE, 1, 0.6F);
				if (v.age == moment("pull")) sound(steve, SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), 0.8F, 0.55F);
				if (v.age >= moment("open") && cross(p, v)) return false;
				if (v.age >= Act.OPEN.ticks()) {
					steve.act(Act.SHOW);
					v.go(Part.STAY);
				}
			}
			case STAY -> {
				if (cross(p, v)) return false;
				if (v.age % 90 == 20) sound(steve, SoundEvents.PORTAL_AMBIENT, 0.12F, 0.6F);
				if (v.age < 1800 && p.position().distanceTo(v.hole) < 40) return false;
				ServerPlayNetworking.send(p, new Net.GlimpseOpenS2C(v.hole, v.yaw, false));
				steve.act(Act.WALK);
				v.walked = 0;
				v.go(Part.LEAVE);
			}
			case OVER -> {
				return v.age > 1200; // their game says when it is shut, but who knows
			}
		}
		return false;
	}

	private static int moment(String name) {
		return Math.round(Clip.of(Act.OPEN.clip).mark(name) * 20);
	}

	private static void sound(Steve steve, SoundEvent sound, float loud, float pitch) {
		steve.level().playSound(null, steve.getX(), steve.getY(), steve.getZ(), sound, SoundSource.NEUTRAL, loud, pitch);
	}

	/** Turns him to the player, or to how he has to stand for the hole. */
	private static void turn(ServerPlayer p, Visit v, boolean player) {
		Vec3 d = p.position().subtract(v.steve.position());
		v.steve.face(Mth.approachDegrees(v.steve.getYRot(), player ? (float) Math.toDegrees(Math.atan2(-d.x, d.z)) : v.yaw, 12));
		v.steve.stare(p.getEyePosition());
	}

	/** Takes the player over when they have gone through the hole, just as they stand and move. */
	private static boolean cross(ServerPlayer p, Visit v) {
		Vec3 now = seen(v, p.position().subtract(v.hole)), before = v.before;
		v.before = now;
		if (before == null || before.z >= 0 || now.z < 0 || now.z > 3 || Math.abs(now.x) > WIDE / 2 + 0.2 || now.y < -1.6 || now.y > HIGH) return false;
		Vec3 at = v.home.add(p.position().subtract(v.hole).multiply(1, 0, 1)).add(0, Math.max(0, now.y), 0);
		if (!v.to.noCollision(p, p.getDimensions(p.getPose()).makeBoundingBox(at).deflate(0.01))) at = v.home;
		p.stopRiding();
		p.setPortalCooldown();
		p.resetFallDistance();
		p.teleport(new TeleportTransition(v.to, at, p.getKnownMovement(), p.getYRot(), p.getXRot(), TeleportTransition.DO_NOTHING));
		v.steve.discard();
		v.known.clear();
		v.go(Part.OVER);
		return true;
	}

	/** A place next to the hole's foot, as one sees it who stands in front of the hole: to the side, up, and behind it. */
	private static Vec3 seen(Visit v, Vec3 from) {
		return from.yRot(v.yaw * Mth.DEG_TO_RAD).multiply(-1, 1, -1);
	}

	/** Takes over what was thrown or shot through the hole in this tick, with its speed. home: from the Alpha world to there. */
	private static void pass(Visit v, ServerLevel from, Vec3 at, ServerLevel to, Vec3 out, boolean home) {
		for (Entity e : from.getEntities((Entity) null, new AABB(at, at.add(0, HIGH, 0)).inflate(6), e -> (e instanceof ItemEntity || e instanceof Projectile) && e.tickCount > 0)) {
			Vec3 was = seen(v, new Vec3(e.xOld, e.yOld, e.zOld).subtract(at)), now = seen(v, e.position().subtract(at));
			if (home ? was.z >= 0 || now.z < 0 : was.z <= 0 || now.z > 0) continue;
			Vec3 middle = was.lerp(now, was.z / (was.z - now.z));
			if (Math.abs(middle.x) > WIDE / 2 || middle.y < -0.3 || middle.y > HIGH) continue;
			Vec3 there = e.position().subtract(at).add(out);
			for (int i = 0; i < 4 && !to.noCollision(e, e.getDimensions(e.getPose()).makeBoundingBox(there)); i++) there = there.add(0, 0.4, 0); // the ground may be higher there
			e.teleport(new TeleportTransition(to, there, e.getDeltaMovement(), e.getYRot(), e.getXRot(), TeleportTransition.DO_NOTHING));
		}
	}

	/** A section of a world has changed: the blocks in it, or the light. */
	public static void changed(ServerLevel level, SectionPos at, boolean blocks) {
		for (Visit v : visits.values()) {
			if (level == v.to) note(v.changedThere, at, blocks, v.home, VIEW);
			if (v.hole != null && Alpha.in(level)) note(v.changedHere, at, blocks, v.hole, BACK);
		}
	}

	private static void note(Map<Long, Boolean> changed, SectionPos at, boolean blocks, Vec3 middle, int far) {
		SectionPos m = SectionPos.of(BlockPos.containing(middle));
		if (Math.abs(at.x() - m.x()) <= far && Math.abs(at.z() - m.z()) <= far && at.y() >= m.y() - DOWN && at.y() <= m.y() + UP) changed.merge(at.asLong(), blocks, Boolean::logicalOr);
	}

	/** Sends the player's game what goes on beyond the hole: a few of the changed sections, and all creatures and things near it. */
	private static void show(ServerPlayer p, Visit v, ServerLevel level, Vec3 at) {
		Map<Long, Boolean> changed = v.part == Part.OVER ? v.changedHere : v.changedThere;
		if (v.age % 3 == 0) {
			// blocks before light, which changes a lot while land is loaded, and what is near first
			for (var e : changed.entrySet().stream().sorted(Comparator.comparingDouble(e -> (e.getValue() ? 0 : 1e9) + SectionPos.of(e.getKey()).center().distToCenterSqr(at))).limit(6).toList()) {
				SectionPos pos = SectionPos.of(e.getKey());
				changed.remove(e.getKey());
				LevelChunk chunk = level.getChunkSource().getChunkNow(pos.x(), pos.z());
				if (chunk != null && !(v.part != Part.OVER && v.chunks.contains(chunk.getPos()))) ServerPlayNetworking.send(p, copy(level, chunk, at.y, pos.y()));
			}
		}
		List<ClientboundAddEntityPacket> added = new ArrayList<>();
		List<ClientboundSetEntityDataPacket> looks = new ArrayList<>();
		List<ClientboundSetEquipmentPacket> worn = new ArrayList<>();
		List<Net.GlimpseThingsS2C.Spot> spots = new ArrayList<>();
		List<Entity> all = level.getEntities(p, new AABB(at, at).inflate(NEAR, 24, NEAR), e -> !(e instanceof Steve) && !e.isSpectator() && e.broadcastToPlayer(p));
		all.sort(Comparator.comparingDouble(e -> e.distanceToSqr(at)));
		if (all.size() > MOST) all = all.subList(0, MOST);
		Set<Integer> ids = new HashSet<>();
		for (Entity e : all) {
			ids.add(e.getId());
			spots.add(new Net.GlimpseThingsS2C.Spot(e.getId(), e.position(), e.getYRot(), e.getXRot(), e.getYHeadRot()));
			Look old = v.known.get(e.getId());
			if (old == null) added.add((ClientboundAddEntityPacket) e.getAddEntityPacket(new ServerEntity(level, e, net.minecraft.world.entity.UpdateInterval.NEVER, false, null)));
			else if (v.age % 4 != 0) continue;
			List<SynchedEntityData.DataValue<?>> data = Objects.requireNonNullElse(e.getEntityData().getNonDefaultValues(), List.of());
			List<ItemStack> wears = e instanceof LivingEntity l ? Arrays.stream(EquipmentSlot.values()).map(slot -> l.getItemBySlot(slot).copy()).toList() : List.of();
			if (old == null || !old.data.equals(data)) looks.add(new ClientboundSetEntityDataPacket(e.getId(), data));
			if (!wears.isEmpty() && (old == null || !ItemStack.listMatches(old.worn, wears)))
				worn.add(new ClientboundSetEquipmentPacket(e.getId(), Arrays.stream(EquipmentSlot.values()).map(slot -> Pair.of(slot, wears.get(slot.ordinal()))).toList()));
			v.known.put(e.getId(), new Look(data, wears));
		}
		v.known.keySet().retainAll(ids);
		ServerPlayNetworking.send(p, new Net.GlimpseThingsS2C(added, looks, worn, spots));
	}

	/** Finds a place for the hole near the player, with a view behind it, and a way for him to walk there from far away. */
	private static void plan(ServerPlayer p, Visit v) {
		ServerLevel level = p.level();
		double best = -1e9;
		v.hole = null;
		Vec3 look = p.getLookAngle();
		for (double far = 3.5; far <= 6; far += 1.25) for (int i = 0; i < 24; i++) {
			double a = i * Math.PI / 12;
			Vec3 dir = new Vec3(Math.cos(a), 0, Math.sin(a));
			float yaw = (float) Math.toDegrees(Math.atan2(dir.x, -dir.z)); // back at the player
			Vec3 hole = ground(level, p.position().add(dir.scale(far)));
			if (hole == null || !level.noCollision(new AABB(hole, hole).inflate(1, 0, 1).expandTowards(0, HIGH, 0).move(0, 0.05, 0))) continue;
			Vec3 stand = ground(level, hole.subtract(world(Vec3.ZERO, yaw, AT)));
			if (stand == null || Math.abs(stand.y - hole.y) > 0.6) continue;
			Vec3 eye = v.home.add(0, 1.6, 0);
			HitResult hit = v.to.clip(new ClipContext(eye, eye.add(dir.scale(32)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p));
			double score = Math.min(32, hit.getLocation().distanceTo(eye)) + 14 * dir.dot(look) - 6 * Math.abs(hole.y - p.getY());
			score -= 60 * bad(p, v.to, v.home, dir); // firm ground at home is worth more than any view
			if (score <= best) continue;
			best = score;
			v.hole = hole;
			v.yaw = yaw;
		}
		if (v.hole == null) { // in a cave or in the water: right in front of them, wherever that is
			v.yaw = p.getYRot() + 180;
			v.hole = p.position().add(new Vec3(look.x, 0, look.z).normalize().scale(2.5));
		}
		Vec3 stand = v.hole.subtract(world(Vec3.ZERO, v.yaw, AT));
		// he comes the longest way there is, rather from where they look
		v.path = List.of(stand, stand);
		double longest = 0;
		for (int i = 0; i < 32; i++) {
			double a = i * Math.PI / 16;
			Vec3 dir = new Vec3(Math.cos(a), 0, Math.sin(a));
			List<Vec3> path = new ArrayList<>(List.of(stand));
			while (path.size() < 60) {
				Vec3 last = path.getLast(), next = ground(level, last.add(dir.scale(0.5)));
				if (next == null || Math.abs(next.y - last.y) > 1.05) break;
				path.add(next);
			}
			double score = path.size() + 25 * dir.dot(look) * Math.min(1, path.size() / 20.0);
			if (path.size() < 2 || score <= longest) continue;
			longest = score;
			v.path = path;
		}
		v.walked = v.step = 0;
		v.steve = new Steve(JollyRegistry.STEVE, level);
		v.steve.setPos(v.path.getLast());
		Vec3 d = p.position().subtract(v.steve.position());
		v.steve.face((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
		level.addFreshEntity(v.steve);
	}

	/** Where somebody stands around here, on the ground or on the water, with room for them; or null. */
	static @Nullable Vec3 ground(ServerLevel level, Vec3 at) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		int from = Mth.floor(at.y + 0.01);
		for (int y = from + 1; y >= from - 3; y--) {
			pos.set(Mth.floor(at.x), y, Mth.floor(at.z));
			if (!level.isLoaded(pos)) return null;
			BlockState state = level.getBlockState(pos);
			VoxelShape shape = state.getCollisionShape(level, pos);
			double top = !shape.isEmpty() ? shape.max(Direction.Axis.Y) : state.getFluidState().isEmpty() ? -1 : state.getFluidState().getOwnHeight() - 0.05;
			if (top < 0) continue;
			Vec3 stand = new Vec3(at.x, y + top, at.z);
			if (level.noCollision(JollyRegistry.STEVE.getDimensions().makeBoundingBox(stand).move(0, 0.02, 0))) return stand;
		}
		return null;
	}

	/** What the player's game needs of a chunk to draw it: the blocks, their biomes, the light, and what chests, signs and the like know. only: just this section, or null. */
	private static Net.GlimpseChunkS2C copy(ServerLevel level, LevelChunk chunk, double height, @Nullable Integer only) {
		RegistryFriendlyByteBuf out = new RegistryFriendlyByteBuf(Unpooled.buffer(32768), level.registryAccess());
		int middle = SectionPos.blockToSectionCoord(height);
		for (int y = middle - DOWN; y <= middle + UP; y++) {
			int i = chunk.getSectionIndexFromSectionY(y);
			LevelChunkSection section = i < 0 || i >= chunk.getSectionsCount() || only != null && only != y ? null : chunk.getSection(i);
			out.writeBoolean(section != null);
			if (section == null) continue;
			section.write(out);
			SectionPos at = SectionPos.of(chunk.getPos(), y);
			for (LightLayer layer : LightLayer.values()) {
				DataLayer light = level.getLightEngine().getLayerListener(layer).getDataLayerData(at);
				boolean same = light == null || light.isEmpty();
				out.writeBoolean(!same);
				if (same) out.writeByte(level.getBrightness(layer, at.center()));
				else out.writeBytes(light.getData());
			}
			List<BlockEntity> things = chunk.getBlockEntities().values().stream().filter(b -> SectionPos.blockToSectionCoord(b.getBlockPos().getY()) == at.y()).limit(200).toList();
			out.writeVarInt(things.size());
			for (BlockEntity b : things) {
				out.writeBlockPos(b.getBlockPos());
				ByteBufCodecs.registry(Registries.BLOCK_ENTITY_TYPE).encode(out, b.getType());
				out.writeNbt(b.getUpdateTag(level.registryAccess()));
			}
		}
		byte[] data = new byte[out.readableBytes()];
		out.readBytes(data);
		return new Net.GlimpseChunkS2C(chunk.getPos().x(), chunk.getPos().z(), only == null, data);
	}

	/** A place in the space of an animation, in the world: at the middle of it, turned by yaw. */
	public static Vec3 world(Vec3 middle, float yaw, Vec3 v) {
		return new Vec3(-v.x, v.y, -v.z).yRot(-yaw * net.minecraft.util.Mth.DEG_TO_RAD).add(middle);
	}
}
