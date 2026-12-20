package dev.jolly.entity;

import com.mojang.serialization.Codec;
import dev.jolly.JollyMod;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/**
 * A tame Jabba's job: he crawls far out into land nobody lives in, breaks real blocks there with the tools he was given
 * and carries what they drop back to his owner. {@link JabbaTrips} keeps the land around him loaded.
 */
public class JabbaJob extends Goal {
	public enum Kind {
		NONE("Rest", null), MINE("Mine", ItemTags.PICKAXES), CHOP("Chop", ItemTags.AXES), DIG("Dig", ItemTags.SHOVELS), FETCH("Get items", null), BUILD("Get materials", null);

		public final String label;
		public final @Nullable TagKey<Item> tools;

		Kind(String label, @Nullable TagKey<Item> tools) {
			this.label = label;
			this.tools = tools;
		}
	}

	/** A builder comes back with his materials, is READY until his owner picks the spot, and then does his BUILDING. */
	public enum Phase { OUT, WORK, BACK, READY, BUILDING }

	/** A block to send him for: which states count, how deep it lies, and the land to look in if it is not everywhere. */
	public record Choice(Kind kind, Block icon, Predicate<BlockState> is, int depth, @Nullable Predicate<Holder<Biome>> land) {}

	private static final int SURFACE = 999;
	private static final Predicate<Holder<Biome>> BADLANDS = b -> b.is(BiomeTags.IS_BADLANDS), RIVER = b -> b.is(Biomes.RIVER);
	/** What can be picked in his screen. At most 45: {@link JabbaMenu} sends them as three numbers of 15 bits. */
	public static final List<Choice> CHOICES = List.of(
		ore(Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE, 44), ore(Blocks.COPPER_ORE, Blocks.DEEPSLATE_COPPER_ORE, 44), ore(Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE, 16),
		ore(Blocks.LAPIS_ORE, Blocks.DEEPSLATE_LAPIS_ORE, 0), ore(Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE, -16), ore(Blocks.REDSTONE_ORE, Blocks.DEEPSLATE_REDSTONE_ORE, -50),
		ore(Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE, -50),
		new Choice(Kind.MINE, Blocks.EMERALD_ORE, s -> s.is(Blocks.EMERALD_ORE) || s.is(Blocks.DEEPSLATE_EMERALD_ORE), 90, b -> b.is(BiomeTags.IS_MOUNTAIN) || b.is(BiomeTags.IS_HILL)),
		block(Kind.MINE, Blocks.STONE, 40, null), block(Kind.MINE, Blocks.GRANITE, 30, null), block(Kind.MINE, Blocks.DIORITE, 30, null),
		block(Kind.MINE, Blocks.ANDESITE, 30, null), block(Kind.MINE, Blocks.TUFF, -20, null), block(Kind.MINE, Blocks.DEEPSLATE, -20, null),
		block(Kind.MINE, Blocks.SANDSTONE, SURFACE, b -> b.is(Biomes.DESERT)), block(Kind.MINE, Blocks.TERRACOTTA, SURFACE, BADLANDS),
		tree(Blocks.OAK_LOG, b -> b.is(Biomes.FOREST) || b.is(Biomes.FLOWER_FOREST) || b.is(Biomes.WINDSWEPT_FOREST)),
		tree(Blocks.BIRCH_LOG, b -> b.is(Biomes.BIRCH_FOREST) || b.is(Biomes.OLD_GROWTH_BIRCH_FOREST) || b.is(Biomes.FOREST)),
		tree(Blocks.SPRUCE_LOG, b -> b.is(BiomeTags.IS_TAIGA)), tree(Blocks.JUNGLE_LOG, b -> b.is(BiomeTags.IS_JUNGLE)),
		tree(Blocks.ACACIA_LOG, b -> b.is(BiomeTags.IS_SAVANNA)), tree(Blocks.DARK_OAK_LOG, b -> b.is(Biomes.DARK_FOREST)),
		tree(Blocks.CHERRY_LOG, b -> b.is(Biomes.CHERRY_GROVE)), tree(Blocks.MANGROVE_LOG, b -> b.is(Biomes.MANGROVE_SWAMP)),
		tree(Blocks.PALE_OAK_LOG, b -> b.is(Biomes.PALE_GARDEN)), tree(Blocks.POPLAR_LOG, b -> b.is(Biomes.DAPPLED_FOREST)),
		new Choice(Kind.DIG, Blocks.DIRT, s -> s.is(Blocks.DIRT) || s.is(Blocks.GRASS_BLOCK), SURFACE, null),
		block(Kind.DIG, Blocks.SAND, SURFACE, b -> b.is(Biomes.DESERT) || b.is(Biomes.BEACH)), block(Kind.DIG, Blocks.RED_SAND, SURFACE, BADLANDS),
		block(Kind.DIG, Blocks.GRAVEL, SURFACE, b -> RIVER.test(b) || b.is(Biomes.WINDSWEPT_GRAVELLY_HILLS)), block(Kind.DIG, Blocks.CLAY, SURFACE, RIVER),
		block(Kind.DIG, Blocks.MUD, SURFACE, b -> b.is(Biomes.MANGROVE_SWAMP)));

	private static Choice ore(Block ore, Block deep, int depth) {
		return new Choice(Kind.MINE, ore, s -> s.is(ore) || s.is(deep), depth, null);
	}

	private static Choice tree(Block log, Predicate<Holder<Biome>> land) {
		return block(Kind.CHOP, log, SURFACE, land);
	}

	private static Choice block(Kind kind, Block block, int depth, @Nullable Predicate<Holder<Biome>> land) {
		return new Choice(kind, block, s -> s.is(block), depth, land);
	}

	/** Blocks he goes at least before he starts; the game test shortens it. */
	public static int far = 800;
	/** Ticks he works at most (ten minutes). */
	private static final int SHIFT = 12000;
	/** Players were near this chunk for longer than this many ticks in all: it may be somebody's base. */
	private static final long LIVED_IN = 3600;
	private static final double SPEED = 0.6;
	private static final int REACH = 3, ORE_REACH = 6, SITE = JabbaTrips.RADIUS * 16 - 8, LANE = 11;

	private static final Codec<List<Block>> PICKS = BuiltInRegistries.BLOCK.byNameCodec().listOf();

	private final Jabba jabba;
	private Kind kind = Kind.NONE;
	private Phase phase = Phase.OUT;
	private BlockPos home = BlockPos.ZERO, site = BlockPos.ZERO;
	private int worked, moves;
	/** Bits of the {@link #CHOICES} his owner picked. None of a kind: whatever he finds. */
	private long picked;
	/** Which pick he is after now, the blocks he broke. */
	private int turn, broken;
	/** Ticks he still has to come home by himself; then he is teleported to his owner. */
	private int patience;
	/** What he was asked to get, how many, and how many he has. */
	private @Nullable Item fetch;
	private int fetchCount, fetched;
	/** What he builds; read from his file again after a restart. */
	private @Nullable JabbaPlan plan;
	private String planName = "";
	private boolean gathered;
	private BlockPos corner = BlockPos.ZERO;
	/** A quarter turn each; what he does now (see {@link #build}), how far he is, and what he put right on this round. */
	private int planTurn, stage, cursor, repaired;
	// mining: a shaft down, then tunnels side by side
	private final List<BlockPos> trail = new ArrayList<>();
	private Direction heading = Direction.NORTH;
	private boolean deep, turnRight;
	private int lane, stuck, aside;
	// not saved: found again after a restart
	private final List<BlockPos> queue = new ArrayList<>();
	private @Nullable BlockPos breaking, next;
	private int breakTicks, breakTime, check, climb;
	private double lastDistance;

	JabbaJob(Jabba jabba) {
		this.jabba = jabba;
		setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
	}

	public Kind kind() {
		return kind;
	}

	public Phase phase() {
		return phase;
	}

	public boolean active() {
		return kind != Kind.NONE;
	}

	/** At work, and not just waiting for his owner to pick a spot. */
	public boolean busy() {
		return active() && phase != Phase.READY;
	}

	/** For the tracker on the phone. */
	String doing() {
		if (!active()) return jabba.isOrderedToSit() ? "Sitting" : "Following you";
		if (kind == Kind.FETCH && phase != Phase.BACK) return net.minecraft.util.StringUtil.truncateStringIfNecessary(
			(phase == Phase.OUT ? "Going out for " : "Getting " + fetched + "/") + fetchCount + " " + new ItemStack(fetch).getItemName().getString(), 60, true);
		if (kind == Kind.BUILD && phase != Phase.BACK) return switch (phase) {
			case READY -> "Waiting for a spot: " + planName;
			case BUILDING -> "Building " + planName + (plan == null || stage > 1 ? "" : ", " + (int) (100L * cursor / Math.max(1, stage == 0 ? plan.clearing.length : plan.blocks)) + (stage == 0 ? "% cleared" : "%"));
			default -> "Getting materials: " + planName + (plan == null ? "" : ", " + 100L * worked / plan.gatherTicks() + "%");
		};
		return switch (phase) {
			case OUT -> "Going out to " + kind.label.toLowerCase(java.util.Locale.ROOT);
			case WORK -> "Working: " + kind.label.toLowerCase(java.util.Locale.ROOT);
			default -> "Coming back";
		};
	}

	public int distanceFromHome() {
		return active() ? (int) Math.sqrt(jabba.blockPosition().distSqr(home)) : 0;
	}

	public boolean picked(int choice) {
		return (picked >> choice & 1) != 0;
	}

	public void toggle(int choice) {
		if (!active()) picked ^= 1L << choice;
	}

	/** What he was sent for, from the top down. */
	private List<Choice> picks(Kind job) {
		return IntStream.range(0, CHOICES.size()).filter(this::picked).mapToObj(CHOICES::get).filter(c -> c.kind == job)
			.sorted(Comparator.comparingInt(c -> -c.depth)).toList();
	}

	/** The pick he is after now: each gets the same share of his time and tools. Null if nothing was picked. */
	private @Nullable Choice focus() {
		List<Choice> picks = picks(kind);
		return picks.isEmpty() ? null : picks.get(Math.min(turn, picks.size() - 1));
	}

	/** Sends him off to find or craft something. Returns why not, or null when he goes. */
	public @Nullable String fetch(Item item, int count) {
		if (active()) return "Jabba is already working.";
		if (!JabbaFetch.items().contains(item) || count < 1 || count > JabbaFetch.most(item)) return "Jabba can't get that.";
		fetch = item;
		fetchCount = count;
		fetched = 0;
		return begin(Kind.FETCH);
	}

	/** Sends him off for the materials of a schematic. Returns why not, or null when he goes. */
	public @Nullable String build(JabbaPlan what, String name, byte[] file) {
		if (active()) return "Jabba is already working.";
		if (what.blocks == 0) return "There is nothing in it that Jabba could build.";
		try {
			Files.createDirectories(file().getParent());
			Files.write(file(), file);
		} catch (IOException e) {
			JollyMod.LOG.warn("Could not save a schematic", e);
			return "The server could not save the schematic.";
		}
		plan = what;
		planName = net.minecraft.util.StringUtil.truncateStringIfNecessary(name, 28, true);
		gathered = false;
		String problem = begin(Kind.BUILD);
		if (problem != null) {
			forgetPlan();
			return problem;
		}
		int minutes = plan.gatherTicks() / 1200;
		tell("needs " + plan.blocks + " blocks of " + plan.kinds() + " kinds for " + planName + ": " + (minutes < 1 ? "less than a minute" : "about " + minutes + " min") + " plus the trip."
			+ (plan.impossible == 0 ? "" : " He leaves out " + plan.impossible + " that nobody can have in survival or that this server does not know."));
		return null;
	}

	private Path file() {
		return ((ServerLevel) jabba.level()).getServer().getWorldPath(LevelResource.ROOT).resolve("jollymod").resolve("schematics").resolve(jabba.getUUID() + ".nbt");
	}

	private void forgetPlan() {
		plan = null;
		gathered = false;
		try {
			Files.deleteIfExists(file());
		} catch (IOException e) {
			JollyMod.LOG.warn("Could not delete a schematic", e);
		}
	}

	private @Nullable JabbaPlan plan() {
		if (plan == null) {
			try {
				plan = JabbaPlan.read(Files.readAllBytes(file()));
			} catch (IOException e) {
				JollyMod.LOG.warn("Could not read a schematic again", e);
				gathered = false;
			}
		}
		return plan;
	}

	/** Shows the owner what he is going to build, to pick the spot. */
	void askForSpot(ServerPlayer owner) {
		if (kind == Kind.BUILD && phase == Phase.READY && plan() != null) ServerPlayNetworking.send(owner, new Net.JabbaPlaceS2C(jabba.getId(), planName, plan.sizeX, plan.sizeY, plan.sizeZ));
	}

	/** Begins to build at the spot his owner picked. Returns why not, or null. */
	public @Nullable String place(ServerPlayer owner, BlockPos at, int turn) {
		ServerLevel level = (ServerLevel) jabba.level();
		if (kind != Kind.BUILD || phase != Phase.READY || turn < 0 || turn > 3 || plan() == null) return "Jabba has nothing to build.";
		int x = (turn & 1) == 0 ? plan.sizeX : plan.sizeZ, z = (turn & 1) == 0 ? plan.sizeZ : plan.sizeX;
		if (AABB.encapsulatingFullBlocks(at, at.offset(x - 1, plan.sizeY - 1, z - 1)).distanceToSqr(owner.position()) > 64 * 64) return "That is too far away from you.";
		if (at.getY() < level.getMinY() || at.getY() + plan.sizeY - 1 > level.getMaxY()) return "It does not fit there: too high or too low.";
		if (!owner.mayBuild()) return "You can't build here.";
		for (int dx = 0; dx < x + 8; dx += 8)
			for (int dz = 0; dz < z + 8; dz += 8)
				if (!level.mayInteract(owner, at.offset(Math.min(dx, x - 1), 0, Math.min(dz, z - 1)))) return "You can't build here."; // spawn protection, world border
		corner = at.immutable();
		planTurn = turn;
		stage = cursor = repaired = 0;
		phase = Phase.BUILDING;
		home = corner;
		forget();
		jabba.stopRiding();
		jabba.dropLeash();
		jabba.setOrderedToSit(false);
		tell("starts to build " + planName + ".");
		return null;
	}

	/** Sends him off. Returns why not, or null when he goes. */
	public @Nullable String begin(Kind job) {
		ServerLevel level = (ServerLevel) jabba.level();
		if (active()) return "Jabba is already working.";
		if (level.dimension() != Level.OVERWORLD) return "Jabba only works in the Overworld.";
		if (job == Kind.FETCH ? fetch == null : job == Kind.NONE) return "Jabba needs to know what to get.";
		if (job.tools != null && !takeTool(job)) return "Jabba needs " + (job == Kind.MINE ? "a pickaxe" : job == Kind.CHOP ? "an axe" : "a shovel") + (picks(job).isEmpty() ? " for that." : " that is good enough for what you picked.");
		JabbaTrips trips = JabbaTrips.get(level.getServer());
		if (trips.size() >= JabbaTrips.MAX) return "Too many Jabbas are out working already.";
		List<Choice> picks = picks(job);
		BlockPos goal = farAway(level, jabba.blockPosition(), picks.isEmpty() ? null : picks.getFirst());
		if (goal == null) goal = farAway(level, jabba.blockPosition(), null); // he goes on from there until he finds the right land
		if (goal == null) return "Jabba can't get out of here.";
		home = jabba.blockPosition();
		site = goal;
		phase = Phase.OUT;
		worked = moves = lane = stuck = aside = turn = broken = 0;
		deep = turnRight = false;
		trail.clear();
		forget();
		kind = job;
		trips.at(jabba);
		jabba.stopRiding();
		jabba.dropLeash();
		jabba.setOrderedToSit(false);
		jabba.setPersistenceRequired();
		tell("sets off to " + job.label.toLowerCase(java.util.Locale.ROOT) + " far away from here.");
		return null;
	}

	/** Stops working and comes home. */
	public void recall(String why) {
		if (!active() || phase == Phase.BACK) return;
		if (phase == Phase.READY) {
			tell("forgets about " + planName + ".");
			end();
			return;
		}
		if (phase == Phase.BUILDING) gathered = false; // not to be built again somewhere else
		if (breaking != null) jabba.level().destroyBlockProgress(jabba.getId(), breaking, -1);
		phase = Phase.BACK;
		ServerPlayer owner = owner();
		double blocks = owner != null && owner.level() == jabba.level() ? jabba.distanceTo(owner) : distanceFromHome();
		patience = 1200 + (int) (blocks * 6); // a minute, and 0.3 seconds for each block: 5 minutes from 800 blocks away
		forget();
		tell(why + " Coming home from " + distanceFromHome() + " blocks away.");
	}

	private void forget() {
		queue.clear();
		breaking = next = null;
		check = climb = 0;
		lastDistance = Double.MAX_VALUE;
	}

	/** Looks in many directions and takes the spot farthest from every player and their bed, in the right land. */
	private static @Nullable BlockPos farAway(ServerLevel level, BlockPos home, @Nullable Choice pick) {
		List<BlockPos> people = new ArrayList<>(List.of(home));
		for (ServerPlayer p : level.getServer().getPlayerList().getPlayers()) {
			if (p.level() == level) people.add(p.blockPosition());
			var bed = p.getRespawnConfig();
			if (bed != null && bed.respawnData().globalPos().dimension() == Level.OVERWORLD) people.add(bed.respawnData().globalPos().pos());
		}
		ToDoubleFunction<BlockPos> distance = pos -> people.stream().mapToDouble(p -> flat(p, pos)).min().orElseThrow();
		List<BlockPos> spots = new ArrayList<>();
		for (int i = 0; i < 24; i++) {
			double angle = level.getRandom().nextDouble() * Math.PI * 2, r = far * (1 + level.getRandom().nextDouble() * 0.5);
			BlockPos pos = home.offset((int) (Math.cos(angle) * r), 0, (int) (Math.sin(angle) * r));
			if (level.getWorldBorder().isWithinBounds(pos.getX(), pos.getZ(), 64)) spots.add(pos);
		}
		spots.sort(Comparator.comparingDouble(distance).reversed());
		for (BlockPos spot : spots.subList(0, Math.min(4, spots.size()))) {
			BlockPos pos = land(level, spot, pick);
			if (pos != null && distance.applyAsDouble(pos) >= Math.min(far * 0.9, distance.applyAsDouble(spot))) return pos;
		}
		return null;
	}

	/** The nearest place with the land that a pick is found in. */
	private static @Nullable BlockPos land(ServerLevel level, BlockPos from, @Nullable Choice pick) {
		if (pick == null || pick.land == null || pick.land.test(level.getUncachedNoiseBiome(from.getX() >> 2, 16, from.getZ() >> 2))) return from;
		var found = level.findClosestBiome3d(pick.land, from.atY(64), 4000, 64, 128);
		return found == null || !level.getWorldBorder().isWithinBounds(found.getFirst().getX(), found.getFirst().getZ(), 64) ? null : found.getFirst();
	}

	private static double flat(BlockPos a, BlockPos b) {
		return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ());
	}

	@Override
	public boolean canUse() {
		return busy();
	}

	@Override
	public boolean requiresUpdateEveryTick() {
		return true;
	}

	@Override
	public void stop() { // done, or a fight: back on the ground like any animal
		letGo();
	}

	@Override
	public void tick() {
		if (!busy()) return; // goals are stopped only every other tick: without this he comes home twice
		ServerLevel level = (ServerLevel) jabba.level();
		switch (phase) {
			case OUT -> {
				if (overland(level, site)) arrive(level);
			}
			case WORK -> {
				if (kind == Kind.FETCH) get(level);
				else if (kind == Kind.BUILD) gather();
				else if (++worked > SHIFT) recall("worked long enough.");
				else work(level);
			}
			case BUILDING -> build(level);
			case READY -> {}
			case BACK -> {
				ServerPlayer owner = owner();
				boolean there = owner != null && owner.level() == level && !owner.isSpectator();
				if (--patience <= 0 && there) {
					letGo();
					jabba.tryToTeleportToOwner(); // finds no room while the owner flies or swims: then he crawls on and tries again
					if (jabba.distanceToSqr(owner) < 64) {
						finish(true);
						return;
					}
				}
				if (!trail.isEmpty()) {
					if (step(Vec3.atBottomCenterOf(trail.getLast()))) trail.removeLast();
				} else {
					if (overland(level, there ? owner.blockPosition() : home) && step(there && owner.onGround() ? owner.position() : Vec3.atBottomCenterOf(there ? standing(level) : home))) finish(there);
				}
			}
		}
	}

	private void arrive(ServerLevel level) {
		BlockPos ground = new BlockPos(site.getX(), surface(level, site.getX(), site.getZ()), site.getZ());
		Choice focus = focus();
		if (focus != null && focus.land != null && !focus.land.test(level.getBiome(site))) { // not this land yet
			goFarther(level, 1000);
			return;
		}
		if (livedIn(level) || kind == Kind.MINE && !level.getFluidState(ground.below()).isEmpty()) {
			goFarther(level, 96);
			return;
		}
		site = ground;
		phase = Phase.WORK;
		forget();
		if (kind == Kind.MINE) next = site;
	}

	private boolean livedIn(ServerLevel level) {
		int r = JabbaTrips.RADIUS;
		for (int x = -r; x <= r; x++)
			for (int z = -r; z <= r; z++) {
				var chunk = level.getChunkSource().getChunkNow((site.getX() >> 4) + x, (site.getZ() >> 4) + z);
				if (chunk != null && chunk.getInhabitedTime() > LIVED_IN) return true;
			}
		return false;
	}

	private void goFarther(ServerLevel level, int blocks) {
		trail.clear();
		deep = false;
		blocks += moves * 32; // the same kind of land again would lead him back to the same spot
		double x = site.getX() - home.getX(), z = site.getZ() - home.getZ(), d = Math.max(1, Math.hypot(x, z));
		BlockPos far = site.offset((int) (x / d * blocks), 0, (int) (z / d * blocks)), right = land(level, far, focus()), on = right == null ? far : right;
		moves++;
		if (!level.getWorldBorder().isWithinBounds(on.getX(), on.getZ(), 64)) {
			recall("is at the end of the world.");
			return;
		}
		site = on;
		phase = Phase.OUT;
		forget();
	}

	// ---------------------------------------------------------------- crawling

	/** Crawls over land towards a place. True once he is there (horizontally). */
	private boolean overland(ServerLevel level, BlockPos to) {
		double x = to.getX() + 0.5 - jabba.getX(), z = to.getZ() + 0.5 - jabba.getZ(), distance = Math.hypot(x, z);
		if (distance < 1.5) return true;
		x /= distance;
		z /= distance;
		if (climb > 0) {
			climb--;
			climbOver(level, x, z);
			return false;
		}
		letGo();
		if (check % 10 == 0 || jabba.getNavigation().isDone()) {
			double ahead = Math.min(distance, 14);
			int wx = Mth.floor(jabba.getX() + x * ahead), wz = Mth.floor(jabba.getZ() + z * ahead);
			if (level.hasChunk(wx >> 4, wz >> 4)) jabba.getNavigation().moveTo(wx + 0.5, surface(level, wx, wz), wz + 0.5, 2);
		}
		if (++check >= 40) { // hardly got anywhere in two seconds: a cliff, water or a wall
			if (lastDistance - distance < 5) climb = 50;
			lastDistance = distance;
			check = 0;
		}
		return false;
	}

	/** Like a slug: straight up cliffs and walls, and across water. */
	private void climbOver(ServerLevel level, double x, double z) {
		Vec3 at = jabba.position(), to = at.add(x * SPEED, 0, z * SPEED);
		int cx = Mth.floor(to.x), cz = Mth.floor(to.z);
		if (!level.hasChunk(cx >> 4, cz >> 4)) return; // still being made
		double ground = surface(level, cx, cz);
		if (ground > at.y + SPEED) {
			climb = Math.max(climb, 10); // all the way over the top, or he falls back down and starts again
			step(new Vec3(at.x, ground, at.z));
		} else step(new Vec3(to.x, Math.max(ground, at.y - SPEED), to.z));
		jabba.setYRot((float) (Mth.atan2(z, x) * Mth.RAD_TO_DEG) - 90);
		jabba.setYBodyRot(jabba.getYRot());
	}

	/** Moves him a little straight towards a point, through anything. True once he is there. */
	private boolean step(Vec3 to) {
		Vec3 way = to.subtract(jabba.position());
		double distance = way.length();
		jabba.getNavigation().stop();
		jabba.setNoGravity(true);
		jabba.noPhysics = true;
		jabba.setDeltaMovement(Vec3.ZERO);
		jabba.resetFallDistance();
		if (way.horizontalDistanceSqr() > 0.001) {
			jabba.setYRot((float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90);
			jabba.setYBodyRot(jabba.getYRot());
			jabba.setYHeadRot(jabba.getYRot());
		}
		jabba.setPos(distance <= SPEED ? to : jabba.position().add(way.scale(SPEED / distance)));
		return distance <= SPEED;
	}

	private void letGo() {
		jabba.setNoGravity(false);
		jabba.noPhysics = false;
	}

	/** Where he can stand in a column: on the ground or on water, not on top of trees. */
	private static int surface(ServerLevel level, int x, int z) {
		var pos = new BlockPos.MutableBlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
		while (pos.getY() > level.getMinY()) {
			BlockState state = level.getBlockState(pos);
			if (!state.isAir() && !state.is(BlockTags.LOGS) && !state.is(BlockTags.LEAVES)) break;
			pos.move(0, -1, 0);
		}
		return pos.getY() + 1;
	}

	// ---------------------------------------------------------------- working

	/** Looks around and crafts; every item takes its time. */
	private void get(ServerLevel level) {
		letGo();
		if (worked % 60 == 0) {
			jabba.getNavigation().moveTo(site.getX() + level.getRandom().nextInt(21) - 10, site.getY(), site.getZ() + level.getRandom().nextInt(21) - 10, 1);
			jabba.swing(InteractionHand.MAIN_HAND, new net.minecraft.world.item.component.SwingAnimation(net.minecraft.world.item.SwingAnimationType.WHACK, 12), false);
		}
		if (++worked % (JabbaFetch.seconds(fetch) * 20) != 0) return;
		if (!jabba.storage.addItem(new ItemStack(fetch)).isEmpty()) recall("can't carry any more.");
		else if (++fetched >= fetchCount) recall("has everything you asked for.");
	}

	private void gather() {
		if (plan() == null) {
			recall("lost the schematic.");
			return;
		}
		letGo();
		if (worked % 60 == 0) {
			var random = jabba.getRandom();
			jabba.getNavigation().moveTo(site.getX() + random.nextInt(21) - 10, site.getY(), site.getZ() + random.nextInt(21) - 10, 1);
			jabba.swingForAttack(InteractionHand.MAIN_HAND);
		}
		if (++worked < plan.gatherTicks()) return;
		gathered = true;
		recall("has everything for " + planName + ".");
	}

	/**
	 * Builds it block by block: stage 0 clears the spot, 1 puts every block in its place, 2 and 3 put right what is not
	 * as drawn, and 4 counts what is still missing.
	 */
	private void build(ServerLevel level) {
		if (plan() == null) {
			recall("lost the schematic.");
			return;
		}
		if (stage == 4) {
			int missing = 0;
			for (int i = 0; i < plan.blocks; i++) {
				BlockPos pos = plan.pos(corner, plan.building[i], planTurn);
				if (level.isLoaded(pos) && !level.getBlockState(pos).is(plan.state(plan.building[i], planTurn).getBlock())) missing++;
			}
			gathered = false;
			recall("finished " + planName + ": " + (missing == 0 ? "all " + plan.blocks + " blocks are in their place." : plan.blocks - missing + " of " + plan.blocks + " blocks are in their place, " + missing + " would not stay."));
			return;
		}
		int[] order = stage == 0 ? plan.clearing : plan.building;
		int end = stage == 0 ? order.length : plan.blocks, changes = Math.max(1, plan.blocks / 12000) * (stage == 0 ? 4 : 1);
		for (int looked = 0; looked < 4096 && changes > 0 && cursor < end; looked++) {
			int cell = order[cursor];
			BlockPos pos = plan.pos(corner, cell, planTurn);
			if (!level.isLoaded(pos) || flat(pos, jabba.blockPosition()) > 40) break; // he has to get there first
			cursor++;
			BlockState wanted = plan.state(cell, planTurn), there = level.getBlockState(pos);
			if (wanted == null || wanted == there || there.getDestroySpeed(level, pos) < 0) continue;
			if (stage == 0) {
				if (there.isAir()) continue;
				clear(level, pos, there);
			} else {
				if (stage > 1 && JabbaPlan.rare(wanted)) continue; // somebody took it: no second one for free
				level.setBlock(pos, wanted, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
				if (stage == 1 && cursor % 4 == 0) {
					var sound = wanted.getSoundType();
					level.playSound(null, pos, sound.getPlaceSound(), net.minecraft.sounds.SoundSource.BLOCKS, 0.4F, sound.getPitch() * 0.8F);
				}
				repaired++;
			}
			changes--;
		}
		if (cursor < end) {
			step(Vec3.atBottomCenterOf(plan.pos(corner, order[cursor], planTurn).above()));
			if (cursor % 8 == 0) jabba.swingForAttack(InteractionHand.MAIN_HAND);
			return;
		}
		stage = stage >= 2 && repaired == 0 ? 4 : stage + 1;
		cursor = repaired = 0;
	}

	/** Takes a block away. He keeps what fits in his pack; what is in a chest falls out. */
	private void clear(ServerLevel level, BlockPos pos, BlockState there) {
		if (there.hasBlockEntity()) {
			level.destroyBlock(pos, true, jabba);
			return;
		}
		for (ItemStack drop : Block.getDrops(there, level, pos, null)) jabba.storage.addItem(drop);
		level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
	}

	private void work(ServerLevel level) {
		if (!takeTool(kind)) {
			recall("has no tool left for this.");
			return;
		}
		if (jabba.storage.getItems().stream().noneMatch(ItemStack::isEmpty)) {
			recall("can't carry any more.");
			return;
		}
		if (breaking != null) {
			breakOn(level);
			return;
		}
		int picks = picks(kind).size(), now = (int) ((double) worked / SHIFT * picks);
		if (now > turn && now < picks) { // on to the next pick: deeper down, or in another land
			turn = now;
			deep = false;
			lane = aside = 0;
			forget();
			if (!site.equals(land(level, site, focus()))) {
				site = jabba.blockPosition();
				goFarther(level, 0);
				return;
			}
		}
		if (next != null) {
			if (!step(Vec3.atBottomCenterOf(next))) return;
			if (kind == Kind.MINE) trail.add(next);
			next = null;
		} else if (kind == Kind.MINE) mine(level);
		else gather(level);
	}

	private ItemStack tool() {
		return jabba.getItemBySlot(EquipmentSlot.OFFHAND);
	}

	/** Puts a fitting tool from his pack into his tool slot, if there is none. */
	private boolean takeTool(Kind job) {
		ItemStack held = tool();
		if (fits(held, job)) return true;
		for (int i = 0; i < jabba.storage.getContainerSize(); i++) {
			ItemStack stack = jabba.storage.getItem(i);
			if (!fits(stack, job)) continue;
			jabba.storage.setItem(i, held);
			jabba.setItemSlot(EquipmentSlot.OFFHAND, stack);
			jabba.setGuaranteedDrop(EquipmentSlot.OFFHAND);
			return true;
		}
		return false;
	}

	private boolean fits(ItemStack stack, Kind job) {
		return stack.is(job.tools) && picks(job).stream().map(c -> c.icon.defaultBlockState()).allMatch(s -> !s.requiresCorrectToolForDrops() || stack.isCorrectToolForDrops(s));
	}

	private void mine(ServerLevel level) {
		BlockPos at = jabba.blockPosition();
		ItemStack tool = tool();
		BlockPos ore = null;
		Choice focus = focus();
		for (BlockPos p : BlockPos.betweenClosed(at.offset(-ORE_REACH, -ORE_REACH, -ORE_REACH), at.offset(ORE_REACH, ORE_REACH, ORE_REACH)))
			if ((focus != null && focus.is.test(level.getBlockState(p)) || level.getBlockState(p).is(ConventionalBlockTags.ORES) && wanted(level.getBlockState(p))) && tool.isCorrectToolForDrops(level.getBlockState(p)) && safe(level, p)
				&& (ore == null || p.distSqr(at) < ore.distSqr(at))) ore = p.immutable();
		if (ore != null) {
			start(level, ore);
			return;
		}
		if (!deep && aside == 0) {
			int depth = focus != null ? Math.min(focus.depth, site.getY() - 4) : tool.isCorrectToolForDrops(Blocks.DIAMOND_ORE.defaultBlockState()) ? -50 : tool.isCorrectToolForDrops(Blocks.IRON_ORE.defaultBlockState()) ? 16 : 44;
			BlockPos below = at.below();
			if (at.getY() <= depth || level.getBlockState(below).getDestroySpeed(level, below) < 0) deep = true; // deep enough, or bedrock
			else if (open(level, below)) next = below;
			else if (safe(level, below)) start(level, below);
			else if (at.getY() > site.getY() - 12) { // water right under the surface: another place
				goFarther(level, 48);
			} else if (++stuck > 12) deep = true;
			else aside = 4; // round the water or lava
			return;
		}
		moves = 0;
		BlockPos ahead = at.relative(heading);
		for (BlockPos p : new BlockPos[] {ahead.above(), ahead}) {
			if (open(level, p)) continue;
			if (!safe(level, p)) {
				turn(true);
				return;
			}
			start(level, p);
			return;
		}
		if (Math.max(Math.abs(ahead.getX() - site.getX()), Math.abs(ahead.getZ() - site.getZ())) > SITE) {
			turn(true);
			return;
		}
		next = ahead;
		if (aside > 0) aside--;
		else if (lane > 0 && --lane == 0) turn(false);
	}

	/** At the end of a tunnel: a few blocks sideways, then back the other way. */
	private void turn(boolean end) {
		if (end && ++stuck > 40) {
			stuck = 0;
			goFarther((ServerLevel) jabba.level(), 48);
			return;
		}
		if (end && lane > 0) { // the way aside is blocked as well: the other side then
			turnRight = !turnRight;
			heading = heading.getOpposite();
		} else heading = turnRight ? heading.getClockWise() : heading.getCounterClockWise();
		if (end) lane = LANE;
		else turnRight = !turnRight;
	}

	/** Trees for the axe; sand, gravel and clay for the shovel. */
	private void gather(ServerLevel level) {
		if (queue.isEmpty() && !scan(level)) {
			goFarther(level, 48);
			return;
		}
		BlockPos target = queue.getLast();
		if (!wanted(level.getBlockState(target))) {
			queue.removeLast();
			return;
		}
		if (flat(target, jabba.blockPosition()) > 2.5) climbOver(level, direction(target).x, direction(target).z);
		else if (Math.abs(target.getY() - jabba.getY()) > REACH) step(new Vec3(jabba.getX(), target.getY(), jabba.getZ()));
		else {
			queue.removeLast();
			start(level, target);
		}
	}

	private Vec3 direction(BlockPos to) {
		return new Vec3(to.getX() + 0.5 - jabba.getX(), 0, to.getZ() + 0.5 - jabba.getZ()).normalize();
	}

	private boolean wanted(BlockState state) {
		List<Choice> picks = picks(kind);
		if (!picks.isEmpty()) return picks.stream().anyMatch(c -> c.is.test(state));
		return kind == Kind.MINE ? state.is(ConventionalBlockTags.ORES) : kind == Kind.CHOP ? state.is(BlockTags.LOGS)
			: state.is(BlockTags.SAND) || state.is(Blocks.GRAVEL) || state.is(Blocks.CLAY) || state.is(Blocks.MUD)
			|| moves >= 6 && (state.is(BlockTags.DIRT) || state.is(Blocks.GRASS_BLOCK)); // nothing better anywhere
	}

	/** Fills the queue with what he wants around here, nearest last. */
	private boolean scan(ServerLevel level) {
		var pos = new BlockPos.MutableBlockPos();
		BlockPos at = jabba.blockPosition();
		for (int x = at.getX() - 20; x <= at.getX() + 20; x++)
			for (int z = at.getZ() - 20; z <= at.getZ() + 20; z++) {
				if (!level.hasChunk(x >> 4, z >> 4)) continue;
				int top = level.getHeight(kind == Kind.DIG ? Heightmap.Types.OCEAN_FLOOR : Heightmap.Types.MOTION_BLOCKING, x, z) - 1;
				if (kind == Kind.DIG && level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1 - top > REACH) continue; // under deep water, or a tree
				BlockState crown = level.getBlockState(pos.set(x, top, z));
				// only trees that grew: wood under leaves that nobody placed
				if (kind == Kind.CHOP && !(crown.is(BlockTags.LEAVES) && !crown.getValueOrElse(BlockStateProperties.PERSISTENT, true))) continue;
				for (int y = top; y > top - (kind == Kind.CHOP ? 32 : 3); y--)
					if (wanted(level.getBlockState(pos.set(x, y, z)))) queue.add(pos.immutable());
					else if (kind == Kind.DIG) break;
			}
		// shovel from the top down, chop from the bottom up
		queue.sort(Comparator.<BlockPos>comparingInt(p -> (int) flat(p, at)).thenComparingInt(p -> kind == Kind.DIG ? -p.getY() : p.getY()).reversed());
		if (!queue.isEmpty()) moves = 0;
		return !queue.isEmpty();
	}

	private static boolean open(ServerLevel level, BlockPos pos) {
		return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() && level.getFluidState(pos).isEmpty();
	}

	/** A natural block he may break without letting water or lava in. */
	private static boolean safe(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (state.hasBlockEntity() || state.getDestroySpeed(level, pos) < 0 || !level.getFluidState(pos).isEmpty()) return false;
		if (!state.is(BlockTags.MINEABLE_WITH_PICKAXE) && !state.is(BlockTags.MINEABLE_WITH_SHOVEL)) return false;
		for (Direction d : Direction.values()) if (!level.getFluidState(pos.relative(d)).isEmpty()) return false;
		return true;
	}

	private void start(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		boolean fits = !state.requiresCorrectToolForDrops() || tool().isCorrectToolForDrops(state);
		breaking = pos;
		breakTicks = 0; // twice as fast as a player
		breakTime = Mth.clamp(Mth.ceil(state.getDestroySpeed(level, pos) * (fits ? 15 : 50) / tool().getDestroySpeed(state)), 2, 100);
	}

	private void breakOn(ServerLevel level) {
		BlockPos pos = breaking;
		step(jabba.position());
		jabba.getLookControl().setLookAt(Vec3.atCenterOf(pos));
		if (breakTicks % 8 == 0) jabba.swingForAttack(InteractionHand.OFF_HAND);
		if (++breakTicks < breakTime) {
			level.destroyBlockProgress(jabba.getId(), pos, breakTicks * 10 / breakTime);
			return;
		}
		breaking = null;
		level.destroyBlockProgress(jabba.getId(), pos, -1);
		BlockState state = level.getBlockState(pos);
		if (state.isAir()) return;
		ItemStack tool = tool();
		List<ItemStack> drops = state.requiresCorrectToolForDrops() && !tool.isCorrectToolForDrops(state) ? List.of() : Block.getDrops(state, level, pos, null, jabba, tool);
		if (!level.destroyBlock(pos, false, jabba)) return;
		tool.hurtAndBreak(1, jabba, EquipmentSlot.OFFHAND);
		if (broken++ == 0) tell("starts to " + kind.label.toLowerCase(java.util.Locale.ROOT) + " at " + site.getX() + ", " + site.getZ() + ", " + distanceFromHome() + " blocks away.");
		// what he only dug through: a stack of each kind is enough, and nothing if he was sent for something else
		int enough = wanted(state) ? Integer.MAX_VALUE : focus() != null ? 0 : 64;
		for (ItemStack drop : drops) {
			ItemStack left = jabba.storage.countItem(drop.getItem()) >= enough ? drop : jabba.storage.addItem(drop);
			if (!left.isEmpty()) Block.popResource(level, pos, left);
		}
	}

	// ---------------------------------------------------------------- home again

	/** Back to his owner wherever they are now, or to where he left and sits down there. */
	private void finish(boolean there) {
		letGo();
		if (kind == Kind.BUILD) {
			if (gathered) {
				phase = Phase.READY;
				forget();
				JabbaTrips.get(((ServerLevel) jabba.level()).getServer()).done(jabba);
				tell("is back with everything for " + planName + ". Sneak and right-click him and press Build to pick the spot.");
			} else end();
			jabba.setOrderedToSit(!there);
			return;
		}
		Map<Component, Integer> haul = new LinkedHashMap<>();
		for (ItemStack stack : jabba.storage.getItems()) if (!stack.isEmpty() && !stack.isDamageableItem()) haul.merge(stack.getItemName(), stack.getCount(), Integer::sum);
		MutableComponent list = Component.empty();
		haul.forEach((name, count) -> list.append(list.getSiblings().isEmpty() ? "" : ", ").append(count + " ").append(name));
		tell(Component.literal("is back with ").append(haul.isEmpty() ? Component.literal("nothing") : list).append("."));
		end();
		jabba.setOrderedToSit(!there);
	}

	private BlockPos standing(ServerLevel level) {
		return new BlockPos(jabba.getBlockX(), surface(level, jabba.getBlockX(), jabba.getBlockZ()), jabba.getBlockZ());
	}

	private @Nullable ServerPlayer owner() {
		var owner = jabba.getOwnerReference();
		return owner == null ? null : ((ServerLevel) jabba.level()).getServer().getPlayerList().getPlayer(owner.getUUID());
	}

	/** Forgets the job without another word. */
	void end() {
		if (!active()) return;
		if (kind == Kind.BUILD) forgetPlan();
		kind = Kind.NONE;
		trail.clear();
		forget();
		JabbaTrips.get(((ServerLevel) jabba.level()).getServer()).done(jabba);
	}

	private void tell(String what) {
		tell(Component.literal(what));
	}

	void tell(Component what) {
		ServerPlayer player = owner();
		if (player != null) player.sendSystemMessage(Component.empty().withStyle(ChatFormatting.GREEN).append(jabba.getDisplayName()).append(" ").append(what));
	}

	void save(ValueOutput out) {
		out.store("job_picks", PICKS, IntStream.range(0, CHOICES.size()).filter(this::picked).mapToObj(i -> CHOICES.get(i).icon).toList());
		if (!active()) return;
		out.putString("job", kind.name());
		out.putString("job_phase", phase.name());
		out.store("job_home", BlockPos.CODEC, home);
		out.store("job_site", BlockPos.CODEC, site);
		out.store("job_trail", Codec.LONG.listOf(), trail.stream().map(BlockPos::asLong).toList());
		out.store("job_heading", Direction.CODEC, heading);
		out.putIntArray("job_numbers", new int[] {worked, moves, lane, stuck, deep ? 1 : 0, turnRight ? 1 : 0, aside, turn, broken, 0, patience, fetchCount, fetched});
		if (kind == Kind.FETCH) out.store("job_fetch", BuiltInRegistries.ITEM.byNameCodec(), fetch);
		if (kind != Kind.BUILD) return;
		out.putString("job_plan", planName);
		out.store("job_corner", BlockPos.CODEC, corner);
		out.putIntArray("job_building", new int[] {gathered ? 1 : 0, planTurn, stage, cursor, repaired});
	}

	void load(ValueInput in) {
		List<Block> picks = in.read("job_picks", PICKS).orElse(List.of());
		picked = IntStream.range(0, CHOICES.size()).filter(i -> picks.contains(CHOICES.get(i).icon)).mapToLong(i -> 1L << i).sum();
		String job = in.getStringOr("job", "NONE");
		int[] n = in.getIntArray("job_numbers").orElse(new int[0]);
		if (job.equals("NONE") || n.length < 10) {
			letGo();
			return;
		}
		kind = Kind.valueOf(job);
		phase = Phase.valueOf(in.getStringOr("job_phase", "BACK"));
		home = in.read("job_home", BlockPos.CODEC).orElse(jabba.blockPosition());
		site = in.read("job_site", BlockPos.CODEC).orElse(home);
		trail.clear();
		in.read("job_trail", Codec.LONG.listOf()).ifPresent(l -> l.forEach(p -> trail.add(BlockPos.of(p))));
		heading = in.read("job_heading", Direction.CODEC).orElse(Direction.NORTH);
		worked = n[0];
		moves = n[1];
		lane = n[2];
		stuck = n[3];
		deep = n[4] == 1;
		turnRight = n[5] == 1;
		aside = n[6];
		turn = n[7];
		broken = n[8];
		patience = n.length > 10 ? n[10] : 6000;
		fetch = in.read("job_fetch", BuiltInRegistries.ITEM.byNameCodec()).orElse(null);
		fetchCount = n.length > 12 ? n[11] : 0;
		fetched = n.length > 12 ? n[12] : 0;
		if (kind == Kind.FETCH && fetch == null) phase = Phase.BACK; // the item is gone from the game
		planName = in.getStringOr("job_plan", "");
		corner = in.read("job_corner", BlockPos.CODEC).orElse(home);
		int[] b = in.getIntArray("job_building").filter(a -> a.length == 5).orElse(new int[5]);
		gathered = b[0] == 1;
		planTurn = b[1];
		stage = b[2];
		cursor = b[3];
		repaired = b[4];
		forget();
		if (kind == Kind.MINE && phase == Phase.WORK) next = trail.isEmpty() ? site : trail.getLast();
	}
}
