package dev.jolly.feature;

import dev.jolly.JollyRegistry;
import dev.jolly.entity.Motorist;
import dev.jolly.net.Net;
import dev.jolly.world.Calora;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Heists: a vault upstairs in a hotel, a tower or a police station. A drill opens its door while the police come up the ladder;
 * then there are bags to carry out, and they can be opened once the police have lost whoever carries them (LootBag). The vault
 * only stands there for as long as the heist lasts.
 */
final class Heists {
	private Heists() {}

	/** A place to rob: where, how many bags, how many emeralds are in one, and how many officers are there at once. */
	private enum Place {
		HOTEL("Hotel safe", Calora.Zone.STRIP, 3, 2, Motorist.COP), BANK("Tower bank", Calora.Zone.DOWNTOWN, 4, 3, Motorist.COP), EVIDENCE("Evidence room", Calora.Zone.POLICE, 6, 4, Motorist.SWAT);

		final String title;
		final Calora.Zone zone;
		final int bags, officers, look;

		Place(String title, Calora.Zone zone, int bags, int officers, int look) {
			this.title = title;
			this.zone = zone;
			this.bags = bags;
			this.officers = officers;
			this.look = look;
		}
	}

	/** Ticks the drill needs, between two officers, until a heist is given up, and until the next one. */
	private static final int DRILLING = 20 * 40, REINFORCE = 20 * 9, LIMIT = 20 * 60 * 12, REST = 20 * 60 * 8;

	private static final class Heist {
		Place place;
		Calora.Office where;
		long until;
		/** 0: on the way, 1: at the vault, 2: drilling, 3: the door is open. */
		int stage, drilled;
		boolean stuck;
		final Map<BlockPos, BlockState> before = new LinkedHashMap<>();
		final List<Motorist> officers = new ArrayList<>();

		/** The floor of the vault's storey. */
		int y() {
			return Calora.GROUND + where.each() * (place == Place.HOTEL ? 2 : 1) + 1; // a hotel's first floor is a flat (Homes)
		}

		BlockPos door() {
			return new BlockPos(where.x() + where.w() / 2, y(), where.z() + where.d() - 7);
		}

		BlockPos entrance() {
			return new BlockPos(where.x() + where.w() / 2, Calora.GROUND + 1, where.z() - 1);
		}
	}

	private static final Map<UUID, Heist> heists = new HashMap<>();
	private static final Map<UUID, Long> rested = new HashMap<>();

	static boolean on(ServerPlayer p) {
		return heists.containsKey(p.getUUID());
	}

	static @Nullable BlockPos goal(ServerPlayer p) {
		Heist h = heists.get(p.getUUID());
		return h == null || h.stage > 2 ? null : h.stage == 0 ? h.entrance() : h.door().north();
	}

	static @Nullable BlockPos vault(ServerPlayer p) {
		Heist h = heists.get(p.getUUID());
		return h == null ? null : h.door();
	}

	static String task(ServerPlayer p) {
		Heist h = heists.get(p.getUUID());
		return h == null ? "" : h.place.title + ": " + switch (h.stage) {
			case 0 -> "get to the building";
			case 1 -> "climb the ladder and drill the vault";
			case 2 -> h.stuck ? "the drill is stuck!" : "guard the drill";
			default -> "grab the bags and lose the police";
		};
	}

	private static Calora.@Nullable Office find(ServerPlayer p, Place place) {
		Calora land = Calora.of(p.level());
		if (land == null) return null;
		for (int[] cell : CityLife.cells(p.blockPosition(), 24)) if (land.zone(cell[0], cell[1]) == place.zone) return land.building(cell[0], cell[1], 0);
		return null;
	}

	static List<Net.CityLine> lines(ServerPlayer p) {
		if (!Homes.owns(p)) return List.of(new Net.CityLine(2, "", "Heists", "Buy a flat to plan one in", "", 0));
		long wait = rested.getOrDefault(p.getUUID(), 0L) - p.level().getGameTime();
		List<Net.CityLine> out = new ArrayList<>();
		for (Place place : Place.values())
			out.add(new Net.CityLine(2, place.name(), place.title, place.bags + " bags of loot, " + (place.look == Motorist.SWAT ? "SWAT" : "police") + (wait > 0 ? ". In " + (wait / 1200 + 1) + " min" : ""), wait > 0 ? "" : "Start", CityLife.HEIST));
		return out;
	}

	static void start(ServerPlayer p, String id) {
		Place place = java.util.Arrays.stream(Place.values()).filter(q -> q.name().equals(id)).findFirst().orElse(null);
		if (place == null || !Homes.owns(p) || rested.getOrDefault(p.getUUID(), 0L) > p.level().getGameTime()) return;
		Calora.Office where = find(p, place);
		if (where == null || heists.values().stream().anyMatch(h -> h.where.id() == where.id())) {
			p.sendOverlayMessage(Component.literal(where == null ? "There is none around here" : "Somebody is robbing it already"));
			return;
		}
		Heist h = new Heist();
		h.place = place;
		h.where = where;
		h.until = p.level().getGameTime() + LIMIT;
		heists.put(p.getUUID(), h);
	}

	// ---------- the vault ----------

	private static void set(ServerLevel level, Heist h, BlockPos at, BlockState s) {
		h.before.putIfAbsent(at, level.getBlockState(at));
		level.setBlock(at, s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
	}

	private static void build(ServerLevel level, Heist h) {
		BlockPos door = h.door();
		BlockState wall = Blocks.REINFORCED_DEEPSLATE.defaultBlockState(), air = Blocks.AIR.defaultBlockState();
		for (int u = -3; u <= 3; u++) for (int v = -3; v <= 5; v++) for (int y = 0; y < h.where.each() - 1; y++) {
			BlockPos at = door.offset(u, y, v);
			set(level, h, at, v >= 0 && (v == 0 || v == 5 || Math.abs(u) == 3) ? wall : air);
		}
		for (int half = 0; half < 2; half++) set(level, h, door.above(half), Blocks.IRON_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH)
			.setValue(DoorBlock.HALF, half == 0 ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER));
		for (int u : new int[] {-2, 2}) for (int v = 1; v < 5; v++) set(level, h, door.offset(u, 0, v), (v % 2 == 0 ? Blocks.GOLD_BLOCK : Blocks.BARREL).defaultBlockState());
		for (Motorist m : level.getEntitiesOfClass(Motorist.class, new AABB(door).inflate(5, 2, 7))) m.discard(); // whoever worked there
	}

	/** Everything as it was. */
	private static void end(ServerLevel level, Heist h) {
		h.before.forEach((at, s) -> level.setBlock(at, s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
		h.officers.forEach(m -> {
			if (m.isAlive() && level.getNearestPlayer(m, 24) == null) m.discard();
		});
	}

	static void close(ServerPlayer p) {
		Heist h = heists.remove(p.getUUID());
		if (h == null) return;
		if (h.stage > 0) rested.put(p.getUUID(), p.level().getServer().overworld().getGameTime() + REST);
		ServerLevel level = p.level().getServer().getLevel(City.CALORA);
		if (level != null) end(level, h);
	}

	/** Before the world is saved for the last time. */
	static void closeAll(net.minecraft.server.MinecraftServer server) {
		ServerLevel level = server.getLevel(City.CALORA);
		if (level != null) heists.values().forEach(h -> end(level, h));
		heists.clear();
		rested.clear();
	}

	// ---------- the heist ----------

	/** Somebody used a block: the vault's door gets the drill, a stuck drill gets a knock. Anyone may help. */
	static boolean touch(ServerPlayer p, BlockPos at) {
		for (Heist h : heists.values()) {
			if (h.stage == 1 && (at.equals(h.door()) || at.equals(h.door().above()))) {
				h.stage = 2;
				set(p.level(), h, h.door().north(), JollyRegistry.HEIST_DRILL.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
				CityLife.sound(p, JollyRegistry.fx("wrench"));
				p.level().playSound(null, at, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 3, 1.4F);
				if (City.stars(p) < 2) City.setStars(p, 2);
				return true;
			}
			if (h.stage == 2 && at.equals(h.door().north())) {
				if (h.stuck) CityLife.sound(p, JollyRegistry.fx("wrench"));
				h.stuck = false;
				return true;
			}
		}
		return false;
	}

	static void tick(ServerLevel level, ServerPlayer p) {
		Heist h = heists.get(p.getUUID());
		if (h == null) return;
		long now = level.getGameTime();
		BlockPos door = h.door();
		double away = Vec3.atCenterOf(door).subtract(p.position()).horizontalDistance();
		if (now >= h.until) {
			close(p);
			p.sendOverlayMessage(Component.literal("Too slow. The vault has been moved").withColor(0xFF6070));
			return;
		}
		if (now % 10 == 0) p.sendOverlayMessage(Component.literal(task(p) + (h.stage == 2 ? "  " + "■".repeat(h.drilled * 10 / DRILLING) + "□".repeat(10 - h.drilled * 10 / DRILLING)
			: h.stage < 3 ? "   " + CityLife.way(p, goal(p), h.until - now) : "")));
		switch (h.stage) {
			case 0 -> {
				if (away > 60 || !Stores.ready(level, h.where.inside())) return;
				build(level, h);
				h.stage = 1;
			}
			case 2 -> drill(level, p, h, away < 40);
			case 3 -> {
				if (away < 70) return;
				close(p);
				p.sendOverlayMessage(Component.literal("You are out. Lose the police, then open the bags").withColor(0x5FE08A));
			}
			default -> {}
		}
	}

	private static void drill(ServerLevel level, ServerPlayer p, Heist h, boolean near) {
		BlockPos drill = h.door().north();
		long now = level.getGameTime();
		if (City.stars(p) < 2) City.setStars(p, 2); // the alarm goes on and on
		h.officers.removeIf(m -> !m.isAlive());
		if (near && now % REINFORCE == 0 && h.officers.size() < h.place.officers) { // up the ladder
			Motorist m = City.person(level, new BlockPos(drill.getX(), drill.getY(), h.where.z() + h.where.d() / 2 + 2), h.place.look);
			if (m != null) {
				m.prey = p;
				m.chase = 20 * 120;
				h.officers.add(m);
			}
		}
		if (h.stuck) {
			if (now % 6 == 0) level.sendParticles(ParticleTypes.LARGE_SMOKE, drill.getX() + 0.5, drill.getY() + 0.9, drill.getZ() + 0.5, 2, 0.2, 0.1, 0.2, 0.01);
			return;
		}
		if (!near) return; // it waits for somebody to look after it
		h.drilled++;
		if (h.drilled % 60 == 1) level.playSound(null, drill, JollyRegistry.fx("drill"), SoundSource.BLOCKS, 1.2F, 1);
		if (h.drilled % 3 == 0) level.sendParticles(ParticleTypes.CRIT, drill.getX() + 0.5, drill.getY() + 0.6, drill.getZ() + 1, 3, 0.1, 0.1, 0.05, 0.3);
		if (h.drilled == DRILLING * 2 / 5 || h.drilled == DRILLING * 3 / 4) {
			h.stuck = true;
			level.playSound(null, drill, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.6F, 1.7F);
		}
		if (h.drilled < DRILLING) return;
		h.stage = 3;
		if (City.stars(p) < 3) City.setStars(p, 3);
		for (int half = 1; half >= 0; half--) set(level, h, h.door().above(half), Blocks.AIR.defaultBlockState());
		set(level, h, drill, Blocks.AIR.defaultBlockState());
		level.playSound(null, drill, JollyRegistry.fx("vault_open"), SoundSource.BLOCKS, 1.6F, 1);
		for (int n = 0; n < h.place.bags; n++) {
			ItemEntity bag = new ItemEntity(level, h.door().getX() + 0.5 + (n % 2 == 0 ? -0.6 : 0.6), h.door().getY() + 0.2, h.door().getZ() + 1.6 + n / 2 * 0.9, new ItemStack(JollyRegistry.LOOT_BAG));
			bag.setDeltaMovement(Vec3.ZERO);
			bag.setPickUpDelay(15);
			level.addFreshEntity(bag);
		}
	}
}
