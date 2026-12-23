package dev.jolly.entity;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.jolly.JollyMod;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerBlockEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.StringUtil;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity;
import net.minecraft.world.level.block.entity.TheEndPortalBlockEntity;
import org.jetbrains.annotations.Nullable;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Where every tame Jabba was last seen, for his owner's phone, and where each working Jabba is (by chunk), so that the game keeps running around him far from any player, also after a restart. */
public class JabbaTrips extends SavedData {
	private static final SavedDataType<JabbaTrips> TYPE = new SavedDataType<>(JollyMod.id("jabba_trips"), () -> new JabbaTrips(Map.of(), Map.of(), Map.of(), List.of(), Map.of()),
		RecordCodecBuilder.create(i -> i.group(
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.LONG).fieldOf("trips").forGetter(t -> t.chunks),
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.LONG).optionalFieldOf("nether", Map.of()).forGetter(t -> t.nether),
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.LONG).optionalFieldOf("end", Map.of()).forGetter(t -> t.end),
			BlockPos.CODEC.listOf().optionalFieldOf("end_portals", List.of()).forGetter(t -> t.endPortals),
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, Seen.CODEC).optionalFieldOf("seen", Map.of()).forGetter(t -> t.seen)).apply(i, JabbaTrips::new)), DataFixTypes.SAVED_DATA_COMMAND_STORAGE);
	/** Each one keeps 7x7 chunks loaded and makes new land as he goes. */
	public static final int MAX = 8;
	/** Where he works away from home. */
	static final List<ResourceKey<Level>> WORK = List.of(Level.OVERWORLD, Level.NETHER, Level.END);
	/** Full chunks around him, in chunks: he works within this distance. */
	static final int RADIUS = 3;

	private static final List<ResourceKey<Recipe<?>>> GOGGLES = java.util.stream.Stream.of("jabba_goggles", "jabba_santa_hat", "jabba_sunglasses", "jabba_top_hat")
		.<ResourceKey<Recipe<?>>>map(name -> ResourceKey.create(Registries.RECIPE, JollyMod.id(name))).toList();

	private record Seen(UUID owner, String name, GlobalPos at, String doing, boolean goggles) {
		static final Codec<Seen> CODEC = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.STRING_CODEC.fieldOf("owner").forGetter(Seen::owner), Codec.STRING.fieldOf("name").forGetter(Seen::name),
			GlobalPos.CODEC.fieldOf("at").forGetter(Seen::at), Codec.STRING.fieldOf("doing").forGetter(Seen::doing),
			Codec.BOOL.optionalFieldOf("goggles", false).forGetter(Seen::goggles)).apply(i, Seen::new));
	}

	private final Map<UUID, Seen> seen;
	/** Those at work in the Overworld, in the Nether and in the End. */
	private final Map<UUID, Long> chunks, nether, end;
	/** Lit End portals in the Overworld that somebody came near. */
	private final List<BlockPos> endPortals;
	private final Map<UUID, Integer> missing = new HashMap<>();

	private JabbaTrips(Map<UUID, Long> chunks, Map<UUID, Long> nether, Map<UUID, Long> end, List<BlockPos> endPortals, Map<UUID, Seen> seen) {
		this.seen = new HashMap<>(seen);
		this.chunks = new HashMap<>(chunks);
		this.nether = new HashMap<>(nether);
		this.end = new HashMap<>(end);
		this.endPortals = new ArrayList<>(endPortals);
	}

	public static JabbaTrips get(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(TYPE);
	}

	private Map<UUID, Long> in(ResourceKey<Level> level) {
		return level == Level.NETHER ? nether : level == Level.END ? end : chunks;
	}

	public static void init() {
		ServerBlockEntityEvents.BLOCK_ENTITY_LOAD.register((block, level) -> { // a portal was lit, or land with one is loaded
			if (!(block instanceof TheEndPortalBlockEntity) || block instanceof TheEndGatewayBlockEntity || level.dimension() != Level.OVERWORLD) return;
			JabbaTrips trips = get(level.getServer());
			if (trips.endPortals.stream().anyMatch(p -> p.closerThan(block.getBlockPos(), 8))) return;
			trips.endPortals.add(block.getBlockPos().immutable());
			trips.setDirty();
		});
		// one who stayed in a dimension that is gone must not keep his owner from taming another
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			JabbaTrips trips = get(server);
			if (trips.seen.values().removeIf(s -> server.getLevel(s.at.dimension()) == null)) trips.setDirty();
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 20 != 0) return;
			JabbaTrips trips = get(server);
			for (var dimension : WORK) {
				var level = server.getLevel(dimension);
				if (level != null) trips.keepLoaded(level, trips.in(dimension));
			}
			trips.callFarmers(server);
			for (ServerPlayer p : server.getPlayerList().getPlayers()) { // also those who tamed theirs before there were goggles
				if (trips.seen.values().stream().anyMatch(s -> s.owner.equals(p.getUUID()))) p.awardRecipesByKey(GOGGLES);
				Integer left = trips.summoned.computeIfPresent(p.getUUID(), (k, v) -> v > 1 ? v - 1 : null);
				trips.pullFollowers(p, left != null ? SUMMON_MIN : FOLLOW_TELEPORT);
			}
		});
		CommandRegistrationCallback.EVENT.register((d, ctx, env) -> d.register(Commands.literal("jabba").executes(c -> whistle(c.getSource().getPlayerOrException()))));
	}

	/** Calls all of a player's working Jabbas back. */
	private static int whistle(ServerPlayer player) {
		var server = player.level().getServer();
		player.level().playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_FLUTE.value(), SoundSource.PLAYERS, 1, 1.8F);
		int called = 0;
		JabbaTrips trips = get(server);
		for (var dimension : WORK)
			for (UUID id : List.copyOf(trips.in(dimension).keySet()))
				if (server.getLevel(dimension) instanceof ServerLevel level && level.getEntity(id) instanceof Jabba jabba && jabba.isOwnedBy(player) && jabba.job.phase() != JabbaJob.Phase.BUILDING) { // Home in his screen stops him there
					jabba.job.recall("heard you.");
					called++;
				}
		for (var e : trips.seen.entrySet()) // farmers are no trips, and may stand in land that is not loaded
			if (e.getValue().owner.equals(player.getUUID()) && e.getValue().doing.startsWith("Farming")) {
				trips.farmers.put(e.getKey(), 5);
				called++;
			}
		player.sendOverlayMessage(Component.literal(called == 0 ? "You have no Jabba out working" : "Jabba is on his way back"));
		return called;
	}

	/** Whether the land at a block is finished. Level.hasChunk also says yes while it is still being made, and the whole server stands still for who looks at it then. */
	public static boolean ready(ServerLevel level, int x, int z) {
		return level.getChunkSource().getChunkNow(x >> 4, z >> 4) != null;
	}

	private void keepLoaded(ServerLevel level, Map<UUID, Long> chunks) {
		boolean lost = chunks.entrySet().removeIf(e -> {
			level.getChunkSource().addTicketWithRadius(TicketType.ENDER_PEARL, ChunkPos.unpack(e.getValue()), RADIUS); // lasts two seconds
			if (level.getEntity(e.getKey()) != null) missing.remove(e.getKey());
			else return missing.merge(e.getKey(), 1, Integer::sum) > 60; // a minute without him: he is not there any more
			return false;
		});
		if (lost) setDirty();
	}

	/** Past this many blocks, a Jabba with no job who is following his owner teleports to them. */
	static final int FOLLOW_TELEPORT = 200;

	/** A summon from the phone pulls in every following Jabba further than this. */
	static final int SUMMON_MIN = 4;
	/** Players who pressed Bring on the phone, and how many more seconds to keep pulling (far Jabbas take a moment to load). */
	private final Map<UUID, Integer> summoned = new HashMap<>();

	/** Whistled for at their farms, and how many more seconds to look for them. */
	private final Map<UUID, Integer> farmers = new HashMap<>();

	private void callFarmers(MinecraftServer server) {
		farmers.entrySet().removeIf(e -> {
			Seen s = seen.get(e.getKey());
			ServerLevel level = s == null ? null : server.getLevel(s.at.dimension());
			if (level == null) return true;
			if (level.getEntity(e.getKey()) instanceof Jabba jabba) {
				if (jabba.job.farming()) jabba.job.recall("heard you.");
				return true;
			}
			level.getChunkSource().addTicketWithRadius(TicketType.ENDER_PEARL, ChunkPos.containing(s.at.pos()), RADIUS);
			e.setValue(e.getValue() - 1);
			return e.getValue() <= 0;
		});
	}

	/** The phone's Bring button. */
	public void summon(ServerPlayer owner) {
		summoned.put(owner.getUUID(), 5);
		pullFollowers(owner, SUMMON_MIN);
		owner.sendOverlayMessage(Component.literal("Calling your Jabbas..."));
	}

	/** Brings a player's idle, following Jabbas further than {@code min} blocks back to them, loading their land first if nobody is near. */
	private void pullFollowers(ServerPlayer owner, int min) {
		var level = owner.level();
		double minSqr = (double) min * min;
		for (var e : List.copyOf(seen.entrySet())) {
			Seen s = e.getValue();
			if (!s.owner.equals(owner.getUUID()) || s.at.dimension() != level.dimension()) continue;
			if (s.at.pos().distSqr(owner.blockPosition()) < minSqr) continue;
			if (!(level.getEntity(e.getKey()) instanceof Jabba jabba)) {
				if ("Following you".equals(s.doing)) level.getChunkSource().addTicketWithRadius(TicketType.ENDER_PEARL, ChunkPos.containing(s.at.pos()), 1); // he loads in by the next check
				continue;
			}
			if (!jabba.isAlive() || !jabba.isOwnedBy(owner) || jabba.isOrderedToSit() || jabba.isLeashed() || jabba.isPassenger() || jabba.job.active()) continue;
			if (jabba.distanceToSqr(owner) < minSqr) continue;
			jabba.getNavigation().stop();
			jabba.teleportTo(owner.getX(), owner.getY(), owner.getZ());
			seen(jabba);
		}
	}

	/** Remembers a tame Jabba, so that his owner can find him when nobody is near him. */
	void seen(Jabba jabba) {
		var owner = jabba.getOwnerReference();
		if (owner == null) return;
		Seen now = new Seen(owner.getUUID(), jabba.getName().getString(), GlobalPos.of(jabba.level().dimension(), jabba.blockPosition()), jabba.job.doing(), jabba.hasGoggles());
		if (!now.equals(seen.put(jabba.getUUID(), now))) setDirty();
	}

	void gone(Jabba jabba) {
		if (seen.remove(jabba.getUUID()) != null) setDirty();
	}

	/** A player's Jabbas for the tracker on the phone. */
	public List<Net.JabbaEntry> of(ServerPlayer owner) {
		return seen.entrySet().stream().filter(e -> e.getValue().owner.equals(owner.getUUID())).limit(Net.MAX_JABBAS)
			.map(e -> entry(e.getKey(), e.getValue())).toList();
	}

	private static Net.JabbaEntry entry(UUID id, Seen s) {
		return new Net.JabbaEntry(id, StringUtil.truncateStringIfNecessary(s.name, 64, true), s.at.dimension().identifier().getPath(), s.at.pos().getX(), s.at.pos().getY(), s.at.pos().getZ(), s.doing, s.goggles);
	}

	/** What a player's Jabba carries, for the phone. */
	public Net.JabbaBagS2C bag(ServerPlayer owner, UUID id) {
		if (!(owner.level().getEntity(id) instanceof Jabba jabba)) return new Net.JabbaBagS2C(id, wake(owner, id), 0, 0, List.of());
		if (!jabba.isAlive() || !jabba.isOwnedBy(owner)) return new Net.JabbaBagS2C(id, "He is gone.", 0, 0, List.of());
		List<ItemStack> items = new java.util.ArrayList<>();
		for (var slot : JabbaMenu.SLOTS) items.add(jabba.getItemBySlot(slot).copy());
		for (ItemStack stack : jabba.storage.getItems()) items.add(stack.copy());
		return new Net.JabbaBagS2C(id, "", jabba.getHealth(), jabba.getMaxHealth(), items);
	}

	/** Loads the land around a Jabba that nobody is near. Returns what to tell his owner. */
	public String wake(ServerPlayer owner, UUID id) {
		Seen s = seen.get(id);
		if (s == null || !s.owner.equals(owner.getUUID())) return "He is gone.";
		if (s.at.dimension() != owner.level().dimension()) return "He is in another dimension.";
		owner.level().getChunkSource().addTicketWithRadius(TicketType.ENDER_PEARL, ChunkPos.containing(s.at.pos()), RADIUS);
		return "Looking for him...";
	}

	public int size() {
		return chunks.size() + nether.size() + end.size();
	}

	/** How many other Jabbas of the same owner are at work. */
	int out(Jabba jabba) {
		var owner = jabba.getOwnerReference();
		return owner == null ? 0 : (int) seen.entrySet().stream().filter(e -> e.getValue().owner.equals(owner.getUUID()) && !e.getKey().equals(jabba.getUUID())
			&& WORK.stream().anyMatch(d -> in(d).containsKey(e.getKey()))).count();
	}

	public boolean has(ServerPlayer owner) {
		return seen.values().stream().anyMatch(s -> s.owner.equals(owner.getUUID()));
	}

	boolean knowsEndPortal() {
		return !endPortals.isEmpty();
	}

	/** The nearest lit End portal that is still there. */
	@Nullable BlockPos endPortal(ServerLevel level, BlockPos from) {
		if (endPortals.removeIf(p -> !level.getBlockState(p).is(Blocks.END_PORTAL))) setDirty();
		return endPortals.stream().min(Comparator.comparingDouble(p -> p.distSqr(from))).orElse(null);
	}

	void at(Jabba jabba) {
		Long chunk = jabba.chunkPosition().pack();
		var here = in(jabba.level().dimension());
		for (var dimension : WORK) if (in(dimension) != here && in(dimension).remove(jabba.getUUID()) != null) setDirty();
		if (!chunk.equals(here.put(jabba.getUUID(), chunk))) setDirty();
	}

	void done(Jabba jabba) {
		for (var dimension : WORK) if (in(dimension).remove(jabba.getUUID()) != null) setDirty();
	}
}
