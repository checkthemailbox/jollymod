package dev.jolly.entity;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.jolly.JollyMod;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Every owned car: whose it is, how it is and where it was last, so a mechanic can list a player's cars and fetch one
 * from anywhere, also from land nobody has loaded. When the mechanic takes a car away, its copy number goes up: an older
 * copy that loads later (its chunk was not loaded when it was fetched) sees it is out of date and goes.
 */
public class CarRecords extends SavedData {
	public record Rec(UUID owner, String kind, float fuel, float wear, int lost, GlobalPos at, UUID entity, int copy, int tune) {
		static final Codec<Rec> CODEC = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.STRING_CODEC.fieldOf("owner").forGetter(Rec::owner), Codec.STRING.fieldOf("kind").forGetter(Rec::kind),
			Codec.FLOAT.fieldOf("fuel").forGetter(Rec::fuel), Codec.FLOAT.fieldOf("wear").forGetter(Rec::wear),
			Codec.INT.fieldOf("lost").forGetter(Rec::lost), GlobalPos.CODEC.fieldOf("at").forGetter(Rec::at),
			UUIDUtil.STRING_CODEC.fieldOf("entity").forGetter(Rec::entity), Codec.INT.fieldOf("copy").forGetter(Rec::copy), Codec.INT.optionalFieldOf("tune", 0).forGetter(Rec::tune)).apply(i, Rec::new));

		public Car.Kind carKind() {
			return Car.Kind.byName(kind);
		}
	}

	private static final SavedDataType<CarRecords> TYPE = new SavedDataType<>(JollyMod.id("cars"), () -> new CarRecords(Map.of()),
		RecordCodecBuilder.create(i -> i.group(Codec.unboundedMap(UUIDUtil.STRING_CODEC, Rec.CODEC).fieldOf("cars").forGetter(r -> r.cars))
			.apply(i, CarRecords::new)), DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	private final Map<UUID, Rec> cars;

	private CarRecords(Map<UUID, Rec> cars) {
		this.cars = new HashMap<>(cars);
	}

	public static CarRecords get(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(TYPE);
	}

	/** This car's latest state. */
	void update(Car car) {
		if (car.owner() == null) return;
		Rec old = cars.get(car.carId());
		int copy = old == null ? car.copy() : old.copy();
		if (old != null && old.copy() != car.copy()) return; // an old copy: not this one's to tell
		cars.put(car.carId(), new Rec(car.owner(), car.kind().id, car.fuel(), car.wear(), car.lost(),
			GlobalPos.of(car.level().dimension(), car.blockPosition()), car.getUUID(), copy, car.tune().bits()));
		setDirty();
	}

	void forget(UUID carId) {
		if (cars.remove(carId) != null) setDirty();
	}

	/** False for an old copy of a car the mechanic has fetched since. */
	boolean current(Car car) {
		Rec rec = cars.get(car.carId());
		return rec == null || rec.copy() == car.copy();
	}

	public @Nullable Rec get(UUID carId) {
		return cars.get(carId);
	}

	/** A player's cars, by their id. */
	public List<Map.Entry<UUID, Rec>> of(UUID owner) {
		List<Map.Entry<UUID, Rec>> out = new ArrayList<>();
		for (var e : cars.entrySet()) if (e.getValue().owner().equals(owner)) out.add(e);
		out.sort(Map.Entry.comparingByValue((a, b) -> a.kind().compareTo(b.kind())));
		return out;
	}

	/** The car itself, if it is loaded now. */
	public static @Nullable Car find(MinecraftServer server, Rec rec) {
		ServerLevel level = server.getLevel(rec.at().dimension());
		return level != null && level.getEntity(rec.entity()) instanceof Car car && !car.isRemoved() ? car : null;
	}

	/**
	 * Takes a car away to be put somewhere else: the loaded one goes now (its riders get out), one in unloaded land goes when
	 * it loads. Returns the copy number the new one gets.
	 */
	int fetch(MinecraftServer server, UUID carId) {
		Rec rec = cars.get(carId);
		if (rec == null) return 0;
		Car car = find(server, rec);
		if (car != null) {
			car.ejectPassengers();
			car.leave();
			car.discard();
		}
		int copy = rec.copy() + 1;
		cars.put(carId, new Rec(rec.owner(), rec.kind(), rec.fuel(), rec.wear(), rec.lost(), rec.at(), rec.entity(), copy, rec.tune()));
		setDirty();
		return copy;
	}
}
