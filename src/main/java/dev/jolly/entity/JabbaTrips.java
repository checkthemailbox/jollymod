package dev.jolly.entity;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.jolly.JollyMod;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.StringUtil;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Where every tame Jabba was last seen, for his owner's phone, and where each working Jabba is (by chunk), so that the game keeps running around him far from any player, also after a restart. */
public class JabbaTrips extends SavedData {
	private static final SavedDataType<JabbaTrips> TYPE = new SavedDataType<>(JollyMod.id("jabba_trips"), () -> new JabbaTrips(Map.of(), Map.of()),
		RecordCodecBuilder.create(i -> i.group(
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.LONG).fieldOf("trips").forGetter(t -> t.chunks),
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, Seen.CODEC).optionalFieldOf("seen", Map.of()).forGetter(t -> t.seen)).apply(i, JabbaTrips::new)), DataFixTypes.SAVED_DATA_COMMAND_STORAGE);
	/** Each one keeps 7x7 chunks loaded and makes new land as he goes. */
	public static final int MAX = 8;
	/** Full chunks around him, in chunks: he works within this distance. */
	static final int RADIUS = 3;

	private record Seen(UUID owner, String name, GlobalPos at, String doing) {
		static final Codec<Seen> CODEC = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.STRING_CODEC.fieldOf("owner").forGetter(Seen::owner), Codec.STRING.fieldOf("name").forGetter(Seen::name),
			GlobalPos.CODEC.fieldOf("at").forGetter(Seen::at), Codec.STRING.fieldOf("doing").forGetter(Seen::doing)).apply(i, Seen::new));
	}

	private final Map<UUID, Seen> seen;
	private final Map<UUID, Long> chunks;
	private final Map<UUID, Integer> missing = new HashMap<>();

	private JabbaTrips(Map<UUID, Long> chunks, Map<UUID, Seen> seen) {
		this.seen = new HashMap<>(seen);
		this.chunks = new HashMap<>(chunks);
	}

	public static JabbaTrips get(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(TYPE);
	}

	public static void init() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 20 == 0) get(server).keepLoaded(server);
		});
		CommandRegistrationCallback.EVENT.register((d, ctx, env) -> d.register(Commands.literal("jabba").executes(c -> whistle(c.getSource().getPlayerOrException()))));
	}

	/** Calls all of a player's working Jabbas back. */
	private static int whistle(ServerPlayer player) {
		var level = player.level().getServer().overworld();
		player.level().playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_FLUTE.value(), SoundSource.PLAYERS, 1, 1.8F);
		int called = 0;
		for (UUID id : get(level.getServer()).chunks.keySet())
			if (level.getEntity(id) instanceof Jabba jabba && jabba.isOwnedBy(player)) {
				jabba.job.recall("heard you.");
				called++;
			}
		player.sendOverlayMessage(Component.literal(called == 0 ? "You have no Jabba out working" : "Jabba is on his way back"));
		return called;
	}

	private void keepLoaded(MinecraftServer server) {
		var level = server.overworld();
		boolean lost = chunks.entrySet().removeIf(e -> {
			level.getChunkSource().addTicketWithRadius(TicketType.ENDER_PEARL, ChunkPos.unpack(e.getValue()), RADIUS); // lasts two seconds
			if (level.getEntity(e.getKey()) != null) missing.remove(e.getKey());
			else return missing.merge(e.getKey(), 1, Integer::sum) > 60; // a minute without him: he is not there any more
			return false;
		});
		if (lost) setDirty();
	}

	/** Remembers a tame Jabba, so that his owner can find him when nobody is near him. */
	void seen(Jabba jabba) {
		var owner = jabba.getOwnerReference();
		if (owner == null) return;
		Seen now = new Seen(owner.getUUID(), jabba.getName().getString(), GlobalPos.of(jabba.level().dimension(), jabba.blockPosition()), jabba.job.doing());
		if (!now.equals(seen.put(jabba.getUUID(), now))) setDirty();
	}

	void gone(Jabba jabba) {
		if (seen.remove(jabba.getUUID()) != null) setDirty();
	}

	/** A player's Jabbas for the tracker on the phone. */
	public List<Net.JabbaEntry> of(ServerPlayer owner) {
		return seen.values().stream().filter(s -> s.owner.equals(owner.getUUID())).limit(Net.MAX_JABBAS)
			.map(s -> new Net.JabbaEntry(StringUtil.truncateStringIfNecessary(s.name, 64, true), s.at.dimension().identifier().getPath(), s.at.pos().getX(), s.at.pos().getY(), s.at.pos().getZ(), s.doing)).toList();
	}

	public int size() {
		return chunks.size();
	}

	void at(Jabba jabba) {
		Long chunk = jabba.chunkPosition().pack();
		if (!chunk.equals(chunks.put(jabba.getUUID(), chunk))) setDirty();
	}

	void done(Jabba jabba) {
		if (chunks.remove(jabba.getUUID()) != null) setDirty();
	}
}
