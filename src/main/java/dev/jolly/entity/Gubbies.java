package dev.jolly.entity;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.jolly.JollyMod;
import dev.jolly.feature.Alpha;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.Vec3;

/** Where everybody's gubbies are, so that /gubby (or its key) can bring them, also out of land that is not loaded. */
public class Gubbies extends SavedData {
	private record Pet(UUID owner, GlobalPos at) {
		static final Codec<Pet> CODEC = RecordCodecBuilder.create(i -> i.group(UUIDUtil.STRING_CODEC.fieldOf("owner").forGetter(Pet::owner), GlobalPos.CODEC.fieldOf("at").forGetter(Pet::at)).apply(i, Pet::new));
	}

	private static final SavedDataType<Gubbies> TYPE = new SavedDataType<>(JollyMod.id("gubbies"), () -> new Gubbies(Map.of()),
		Codec.unboundedMap(UUIDUtil.STRING_CODEC, Pet.CODEC).xmap(Gubbies::new, g -> g.pets), DataFixTypes.SAVED_DATA_COMMAND_STORAGE);
	/** Ticks a called one has to come: its land may have to load first. */
	private static final int PATIENCE = 200;

	private final Map<UUID, Pet> pets;
	/** Those on their way, and until which tick. */
	private static final Map<UUID, Integer> called = new HashMap<>();

	private Gubbies(Map<UUID, Pet> pets) {
		this.pets = new HashMap<>(pets);
	}

	public static Gubbies get(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(TYPE);
	}

	public static void init() {
		CommandRegistrationCallback.EVENT.register((d, ctx, env) -> d.register(Commands.literal("gubby").executes(c -> get(c.getSource().getServer()).call(c.getSource().getPlayerOrException()))));
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (!called.isEmpty()) called.entrySet().removeIf(e -> get(server).comes(server, e.getKey(), e.getValue()));
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(s -> called.clear());
	}

	void saw(Gubby gubby) {
		if (gubby.getOwnerReference() == null) return;
		Pet now = new Pet(gubby.getOwnerReference().getUUID(), GlobalPos.of(gubby.level().dimension(), gubby.blockPosition()));
		if (!now.equals(pets.put(gubby.getUUID(), now))) setDirty();
	}

	void gone(UUID gubby) {
		if (pets.remove(gubby) != null) setDirty();
	}

	private int call(ServerPlayer owner) {
		owner.level().playSound(null, owner.blockPosition(), SoundEvents.NOTE_BLOCK_FLUTE.value(), SoundSource.PLAYERS, 1, 1.8F);
		if (Alpha.in(owner.level())) return 0; // nothing from outside comes there
		int n = 0;
		for (var e : pets.entrySet()) if (e.getValue().owner.equals(owner.getUUID())) {
			called.put(e.getKey(), owner.level().getServer().getTickCount() + PATIENCE);
			n++;
		}
		owner.sendOverlayMessage(Component.literal(n == 0 ? "You have no gubby. Tame one with carrots" : n == 1 ? "Your gubby is coming" : "Your " + n + " gubbies are coming"));
		return n;
	}

	/** Brings a called one if its land is loaded, or loads that. True when there is nothing left to do. */
	private boolean comes(MinecraftServer server, UUID id, int until) {
		Pet pet = pets.get(id);
		ServerPlayer owner = pet == null ? null : server.getPlayerList().getPlayer(pet.owner);
		ServerLevel level = pet == null ? null : server.getLevel(pet.at.dimension());
		if (owner == null || level == null || !owner.isAlive() || server.getTickCount() > until) return true;
		if (!(level.getEntity(id) instanceof Gubby gubby)) {
			if ((until - server.getTickCount()) % 20 == 0) level.getChunkSource().addTicketWithRadius(TicketType.ENDER_PEARL, ChunkPos.containing(pet.at.pos()), 2);
			return false;
		}
		Vec3 to = beside(owner);
		gubby.stopRiding();
		gubby.teleportTo(owner.level(), to.x, to.y, to.z, Set.of(), gubby.getYRot(), gubby.getXRot(), false);
		return true;
	}

	/** Firm ground next to a player, or where they are themselves. */
	private static Vec3 beside(ServerPlayer p) {
		ServerLevel level = p.level();
		for (int i = 0; i < 30; i++) {
			BlockPos at = p.blockPosition().offset(p.getRandom().nextInt(5) - 2, p.getRandom().nextInt(3) - 1, p.getRandom().nextInt(5) - 2);
			if (!at.equals(p.blockPosition()) && level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP) && level.getBlockState(at).getCollisionShape(level, at).isEmpty()
				&& level.getBlockState(at.above()).getCollisionShape(level, at.above()).isEmpty() && level.getFluidState(at).isEmpty()) return Vec3.atBottomCenterOf(at);
		}
		return p.position();
	}
}
