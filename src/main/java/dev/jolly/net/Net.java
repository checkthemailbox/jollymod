package dev.jolly.net;

import dev.jolly.JollyMod;
import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.UUID;

/** Every custom packet the mod sends. C2S = client to server, S2C = server to client. */
public final class Net {
	private Net() {}

	public static final int MAP_PART_BYTES = 1 << 20; // 1 MiB per upload part
	public static final int MAX_HD_PNG = 3 << 20;
	/** Photos sent in phone Messages: JPEG, at most 512 px on the long side, and at most this many bytes. */
	public static final int MAX_PHONE_IMAGE = 256 << 10;

	private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> t(String path) {
		return new CustomPacketPayload.Type<>(JollyMod.id(path));
	}

	// ---------- client -> server ----------

	/** Sends the Jabba whose screen is open out for something. */
	public record JabbaFetchC2S(int menu, net.minecraft.world.item.Item item, int count) implements CustomPacketPayload {
		public static final Type<JabbaFetchC2S> TYPE = t("jabba_fetch_c2s");
		public static final StreamCodec<RegistryFriendlyByteBuf, JabbaFetchC2S> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, JabbaFetchC2S::menu, ByteBufCodecs.registry(net.minecraft.core.registries.Registries.ITEM), JabbaFetchC2S::item, ByteBufCodecs.VAR_INT, JabbaFetchC2S::count, JabbaFetchC2S::new);
		@Override public Type<JabbaFetchC2S> type() { return TYPE; }
	}

	/** Gives a schematic to the Jabba whose screen is open. */
	public record JabbaBuildC2S(int menu, String name, byte[] file) implements CustomPacketPayload {
		public static final Type<JabbaBuildC2S> TYPE = t("jabba_build_c2s");
		public static final StreamCodec<ByteBuf, JabbaBuildC2S> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, JabbaBuildC2S::menu,
			ByteBufCodecs.stringUtf8(128), JabbaBuildC2S::name, ByteBufCodecs.byteArray(dev.jolly.entity.JabbaPlan.MAX_FILE), JabbaBuildC2S::file, JabbaBuildC2S::new);
		@Override public Type<JabbaBuildC2S> type() { return TYPE; }
	}

	/** The spot for it: its lowest corner, and how many quarter turns to the right. */
	public record JabbaPlaceC2S(int jabba, net.minecraft.core.BlockPos corner, int turn) implements CustomPacketPayload {
		public static final Type<JabbaPlaceC2S> TYPE = t("jabba_place_c2s");
		public static final StreamCodec<ByteBuf, JabbaPlaceC2S> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, JabbaPlaceC2S::jabba,
			net.minecraft.core.BlockPos.STREAM_CODEC, JabbaPlaceC2S::corner, ByteBufCodecs.VAR_INT, JabbaPlaceC2S::turn, JabbaPlaceC2S::new);
		@Override public Type<JabbaPlaceC2S> type() { return TYPE; }
	}

	/** Lets the owner pick the spot for a building of this size. */
	public record JabbaPlaceS2C(int jabba, String name, int x, int y, int z) implements CustomPacketPayload {
		public static final Type<JabbaPlaceS2C> TYPE = t("jabba_place_s2c");
		public static final StreamCodec<ByteBuf, JabbaPlaceS2C> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, JabbaPlaceS2C::jabba, ByteBufCodecs.stringUtf8(128), JabbaPlaceS2C::name,
			ByteBufCodecs.VAR_INT, JabbaPlaceS2C::x, ByteBufCodecs.VAR_INT, JabbaPlaceS2C::y, ByteBufCodecs.VAR_INT, JabbaPlaceS2C::z, JabbaPlaceS2C::new);
		@Override public Type<JabbaPlaceS2C> type() { return TYPE; }
	}

	/** Something a Jabba built. here: in the dimension he is in. */
	public record BuiltEntry(UUID id, String name, net.minecraft.core.BlockPos at, boolean here, int blocks) {
		public static final StreamCodec<ByteBuf, BuiltEntry> CODEC = StreamCodec.composite(UUIDUtil.STREAM_CODEC, BuiltEntry::id, ByteBufCodecs.stringUtf8(128), BuiltEntry::name,
			net.minecraft.core.BlockPos.STREAM_CODEC, BuiltEntry::at, ByteBufCodecs.BOOL, BuiltEntry::here, ByteBufCodecs.VAR_INT, BuiltEntry::blocks, BuiltEntry::new);
	}

	/** What the Jabba whose screen is open remembers building, newest first. */
	public record JabbaBuildsS2C(int menu, List<BuiltEntry> builds) implements CustomPacketPayload {
		public static final Type<JabbaBuildsS2C> TYPE = t("jabba_builds_s2c");
		public static final StreamCodec<ByteBuf, JabbaBuildsS2C> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, JabbaBuildsS2C::menu,
			BuiltEntry.CODEC.apply(ByteBufCodecs.list()), JabbaBuildsS2C::builds, JabbaBuildsS2C::new);
		@Override public Type<JabbaBuildsS2C> type() { return TYPE; }
	}

	/** Tells the Jabba whose screen is open to tear down something he built. */
	public record JabbaDestroyC2S(int menu, UUID build) implements CustomPacketPayload {
		public static final Type<JabbaDestroyC2S> TYPE = t("jabba_destroy_c2s");
		public static final StreamCodec<ByteBuf, JabbaDestroyC2S> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, JabbaDestroyC2S::menu, UUIDUtil.STREAM_CODEC, JabbaDestroyC2S::build, JabbaDestroyC2S::new);
		@Override public Type<JabbaDestroyC2S> type() { return TYPE; }
	}

	/** From the phone: teleports all of the sender's following Jabbas to them. */
	public record JabbaSummonC2S() implements CustomPacketPayload {
		public static final JabbaSummonC2S INSTANCE = new JabbaSummonC2S();
		public static final Type<JabbaSummonC2S> TYPE = t("jabba_summon_c2s");
		public static final StreamCodec<ByteBuf, JabbaSummonC2S> CODEC = StreamCodec.unit(INSTANCE);
		@Override public Type<JabbaSummonC2S> type() { return TYPE; }
	}

	/** Asks what a Jabba carries. */
	public record JabbaBagC2S(UUID jabba) implements CustomPacketPayload {
		public static final Type<JabbaBagC2S> TYPE = t("jabba_bag_c2s");
		public static final StreamCodec<ByteBuf, JabbaBagC2S> CODEC = UUIDUtil.STREAM_CODEC.map(JabbaBagC2S::new, JabbaBagC2S::jabba);
		@Override public Type<JabbaBagC2S> type() { return TYPE; }
	}

	/** Sent twice a second while a player looks through a Jabba's goggles; empty to stop. */
	public record JabbaCamC2S(java.util.Optional<UUID> jabba) implements CustomPacketPayload {
		public static final Type<JabbaCamC2S> TYPE = t("jabba_cam_c2s");
		public static final StreamCodec<ByteBuf, JabbaCamC2S> CODEC = ByteBufCodecs.optional(UUIDUtil.STREAM_CODEC).map(JabbaCamC2S::new, JabbaCamC2S::jabba);
		@Override public Type<JabbaCamC2S> type() { return TYPE; }
	}

	/** to = "" means the Everyone group chat, otherwise a player name. */
	public record PhoneMsgC2S(String to, String text) implements CustomPacketPayload {
		public static final Type<PhoneMsgC2S> TYPE = t("phone_msg_c2s");
		public static final StreamCodec<ByteBuf, PhoneMsgC2S> CODEC = StreamCodec.composite(
			ByteBufCodecs.stringUtf8(32), PhoneMsgC2S::to, ByteBufCodecs.stringUtf8(512), PhoneMsgC2S::text, PhoneMsgC2S::new);
		@Override public Type<PhoneMsgC2S> type() { return TYPE; }
	}

	public record PhoneStateC2S(boolean open) implements CustomPacketPayload {
		public static final Type<PhoneStateC2S> TYPE = t("phone_state");
		public static final StreamCodec<ByteBuf, PhoneStateC2S> CODEC = ByteBufCodecs.BOOL.map(PhoneStateC2S::new, PhoneStateC2S::open);
		@Override public Type<PhoneStateC2S> type() { return TYPE; }
	}

	/** Attack with a raised shield: a bash or a throw. */
	public record ShieldC2S(boolean thrown) implements CustomPacketPayload {
		public static final Type<ShieldC2S> TYPE = t("shield");
		public static final StreamCodec<ByteBuf, ShieldC2S> CODEC = ByteBufCodecs.BOOL.map(ShieldC2S::new, ShieldC2S::thrown);
		@Override public Type<ShieldC2S> type() { return TYPE; }
	}

	/** pocket 0 = left, 1 = right. Swaps the main-hand stack with the pocket. */
	public record PocketSwapC2S(int pocket) implements CustomPacketPayload {
		public static final Type<PocketSwapC2S> TYPE = t("pocket_swap");
		public static final StreamCodec<ByteBuf, PocketSwapC2S> CODEC = ByteBufCodecs.VAR_INT.map(PocketSwapC2S::new, PocketSwapC2S::pocket);
		@Override public Type<PocketSwapC2S> type() { return TYPE; }
	}

	public static final int TPA = 0, TPA_HERE = 1, TPA_ACCEPT = 2, TPA_DENY = 3, TPA_CANCEL = 4;

	public record TpaC2S(int action, String target) implements CustomPacketPayload {
		public static final Type<TpaC2S> TYPE = t("tpa");
		public static final StreamCodec<ByteBuf, TpaC2S> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, TpaC2S::action, ByteBufCodecs.stringUtf8(32), TpaC2S::target, TpaC2S::new);
		@Override public Type<TpaC2S> type() { return TYPE; }
	}

	/** One part of a /png2map upload blob (see MapArt for the blob layout). */
	public record PhoneImageC2S(String to, byte[] jpeg) implements CustomPacketPayload {
		public static final Type<PhoneImageC2S> TYPE = t("phone_image_c2s");
		public static final StreamCodec<ByteBuf, PhoneImageC2S> CODEC = StreamCodec.composite(
			ByteBufCodecs.stringUtf8(32), PhoneImageC2S::to, ByteBufCodecs.byteArray(MAX_PHONE_IMAGE), PhoneImageC2S::jpeg, PhoneImageC2S::new);
		@Override public Type<PhoneImageC2S> type() { return TYPE; }
	}

	/** From the TV's menu: play this link on the TV at pos for everyone ("" turns it off). */
	public record TvRemoteC2S(net.minecraft.core.BlockPos pos, String link) implements CustomPacketPayload {
		public static final Type<TvRemoteC2S> TYPE = t("tv_remote");
		public static final StreamCodec<ByteBuf, TvRemoteC2S> CODEC = StreamCodec.composite(
			net.minecraft.core.BlockPos.STREAM_CODEC, TvRemoteC2S::pos, ByteBufCodecs.stringUtf8(512), TvRemoteC2S::link, TvRemoteC2S::new);
		@Override public Type<TvRemoteC2S> type() { return TYPE; }
	}

	public record MapUploadC2S(int uploadId, int part, int parts, byte[] data) implements CustomPacketPayload {
		public static final Type<MapUploadC2S> TYPE = t("map_upload");
		public static final StreamCodec<ByteBuf, MapUploadC2S> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, MapUploadC2S::uploadId, ByteBufCodecs.VAR_INT, MapUploadC2S::part,
			ByteBufCodecs.VAR_INT, MapUploadC2S::parts, ByteBufCodecs.byteArray(MAP_PART_BYTES), MapUploadC2S::data, MapUploadC2S::new);
		@Override public Type<MapUploadC2S> type() { return TYPE; }
	}

	public record HdMapRequestC2S(int mapId) implements CustomPacketPayload {
		public static final Type<HdMapRequestC2S> TYPE = t("hd_map_request");
		public static final StreamCodec<ByteBuf, HdMapRequestC2S> CODEC = ByteBufCodecs.VAR_INT.map(HdMapRequestC2S::new, HdMapRequestC2S::mapId);
		@Override public Type<HdMapRequestC2S> type() { return TYPE; }
	}

	// ---------- server -> client ----------

	public record PhoneMsgS2C(String from, String to, String text, long time) implements CustomPacketPayload {
		public static final Type<PhoneMsgS2C> TYPE = t("phone_msg_s2c");
		public static final StreamCodec<ByteBuf, PhoneMsgS2C> CODEC = StreamCodec.composite(
			ByteBufCodecs.stringUtf8(32), PhoneMsgS2C::from, ByteBufCodecs.stringUtf8(32), PhoneMsgS2C::to,
			ByteBufCodecs.stringUtf8(512), PhoneMsgS2C::text, ByteBufCodecs.VAR_LONG, PhoneMsgS2C::time, PhoneMsgS2C::new);
		@Override public Type<PhoneMsgS2C> type() { return TYPE; }
	}

	public record RosterEntry(UUID id, String name, String dimension, int ping, boolean hiddenFromTab) {
		public static final StreamCodec<ByteBuf, RosterEntry> CODEC = StreamCodec.composite(
			UUIDUtil.STREAM_CODEC, RosterEntry::id, ByteBufCodecs.stringUtf8(32), RosterEntry::name,
			ByteBufCodecs.stringUtf8(64), RosterEntry::dimension, ByteBufCodecs.VAR_INT, RosterEntry::ping,
			ByteBufCodecs.BOOL, RosterEntry::hiddenFromTab, RosterEntry::new);
	}

	/** Server-truth list of everyone online (vanish cannot hide from this) plus the Santa tracker. */
	public record RosterS2C(List<RosterEntry> players, int santaState, int santaX, int santaZ) implements CustomPacketPayload {
		public static final Type<RosterS2C> TYPE = t("roster");
		public static final StreamCodec<ByteBuf, RosterS2C> CODEC = StreamCodec.composite(
			RosterEntry.CODEC.apply(ByteBufCodecs.list(512)), RosterS2C::players, ByteBufCodecs.VAR_INT, RosterS2C::santaState,
			ByteBufCodecs.VAR_INT, RosterS2C::santaX, ByteBufCodecs.VAR_INT, RosterS2C::santaZ, RosterS2C::new);
		@Override public Type<RosterS2C> type() { return TYPE; }
	}

	public static final int MAX_JABBAS = 64;

	public record JabbaEntry(UUID id, String name, String dimension, int x, int y, int z, String doing, boolean goggles) {
		public static final StreamCodec<ByteBuf, JabbaEntry> CODEC = StreamCodec.composite(
			UUIDUtil.STREAM_CODEC, JabbaEntry::id, ByteBufCodecs.stringUtf8(64), JabbaEntry::name, ByteBufCodecs.stringUtf8(256), JabbaEntry::dimension, ByteBufCodecs.VAR_INT, JabbaEntry::x,
			ByteBufCodecs.VAR_INT, JabbaEntry::y, ByteBufCodecs.VAR_INT, JabbaEntry::z, ByteBufCodecs.stringUtf8(64), JabbaEntry::doing,
			ByteBufCodecs.BOOL, JabbaEntry::goggles, JabbaEntry::new);
	}

	/** Where a player's own Jabbas are. */
	public record JabbasS2C(List<JabbaEntry> jabbas) implements CustomPacketPayload {
		public static final Type<JabbasS2C> TYPE = t("jabbas");
		public static final StreamCodec<ByteBuf, JabbasS2C> CODEC = JabbaEntry.CODEC.apply(ByteBufCodecs.list(MAX_JABBAS)).map(JabbasS2C::new, JabbasS2C::jabbas);
		@Override public Type<JabbasS2C> type() { return TYPE; }
	}

	/**
	 * Once a second: the middle of the nearest Jolly Gas station and garage to the player (x, z), for the phone's Roadside
	 * app. gas / garage = false: none known in this dimension (they're only in the overworld).
	 */
	public record RoadsideS2C(boolean gas, int gasX, int gasZ, boolean garage, int garageX, int garageZ, boolean tuning, int tuningX, int tuningZ) implements CustomPacketPayload {
		public static final Type<RoadsideS2C> TYPE = t("roadside");
		public static final StreamCodec<ByteBuf, RoadsideS2C> CODEC = StreamCodec.composite(
			ByteBufCodecs.BOOL, RoadsideS2C::gas, ByteBufCodecs.VAR_INT, RoadsideS2C::gasX, ByteBufCodecs.VAR_INT, RoadsideS2C::gasZ,
			ByteBufCodecs.BOOL, RoadsideS2C::garage, ByteBufCodecs.VAR_INT, RoadsideS2C::garageX, ByteBufCodecs.VAR_INT, RoadsideS2C::garageZ,
			ByteBufCodecs.BOOL, RoadsideS2C::tuning, ByteBufCodecs.VAR_INT, RoadsideS2C::tuningX, ByteBufCodecs.VAR_INT, RoadsideS2C::tuningZ, RoadsideS2C::new);
		@Override public Type<RoadsideS2C> type() { return TYPE; }
	}

	/** What a Jabba wears, holds and carries, in the order of his inventory screen; or no items and why not. */
	public record JabbaBagS2C(UUID jabba, String problem, float health, float maxHealth, List<ItemStack> items) implements CustomPacketPayload {
		public static final Type<JabbaBagS2C> TYPE = t("jabba_bag_s2c");
		public static final StreamCodec<RegistryFriendlyByteBuf, JabbaBagS2C> CODEC = StreamCodec.composite(
			UUIDUtil.STREAM_CODEC, JabbaBagS2C::jabba, ByteBufCodecs.stringUtf8(64), JabbaBagS2C::problem, ByteBufCodecs.FLOAT, JabbaBagS2C::health,
			ByteBufCodecs.FLOAT, JabbaBagS2C::maxHealth, ItemStack.OPTIONAL_STREAM_CODEC.apply(ByteBufCodecs.list(64)), JabbaBagS2C::items, JabbaBagS2C::new);
		@Override public Type<JabbaBagS2C> type() { return TYPE; }
	}

	/** What became of a {@link JabbaCamC2S}: the entity to look through, or -1 and why not. */
	public record JabbaCamS2C(int entity, String problem) implements CustomPacketPayload {
		public static final Type<JabbaCamS2C> TYPE = t("jabba_cam_s2c");
		public static final StreamCodec<ByteBuf, JabbaCamS2C> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, JabbaCamS2C::entity, ByteBufCodecs.stringUtf8(64), JabbaCamS2C::problem, JabbaCamS2C::new);
		@Override public Type<JabbaCamS2C> type() { return TYPE; }
	}

	public record PhoneImageS2C(String from, String to, byte[] jpeg, long time) implements CustomPacketPayload {
		public static final Type<PhoneImageS2C> TYPE = t("phone_image_s2c");
		public static final StreamCodec<ByteBuf, PhoneImageS2C> CODEC = StreamCodec.composite(
			ByteBufCodecs.stringUtf8(32), PhoneImageS2C::from, ByteBufCodecs.stringUtf8(32), PhoneImageS2C::to,
			ByteBufCodecs.byteArray(MAX_PHONE_IMAGE), PhoneImageS2C::jpeg, ByteBufCodecs.VAR_LONG, PhoneImageS2C::time, PhoneImageS2C::new);
		@Override public Type<PhoneImageS2C> type() { return TYPE; }
	}

	public record HdMapS2C(int mapId, byte[] png) implements CustomPacketPayload {
		public static final Type<HdMapS2C> TYPE = t("hd_map");
		public static final StreamCodec<ByteBuf, HdMapS2C> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, HdMapS2C::mapId, ByteBufCodecs.byteArray(MAX_HD_PNG), HdMapS2C::png, HdMapS2C::new);
		@Override public Type<HdMapS2C> type() { return TYPE; }
	}

	public record TpaPromptS2C(String from, boolean here) implements CustomPacketPayload {
		public static final Type<TpaPromptS2C> TYPE = t("tpa_prompt");
		public static final StreamCodec<ByteBuf, TpaPromptS2C> CODEC = StreamCodec.composite(
			ByteBufCodecs.stringUtf8(32), TpaPromptS2C::from, ByteBufCodecs.BOOL, TpaPromptS2C::here, TpaPromptS2C::new);
		@Override public Type<TpaPromptS2C> type() { return TYPE; }
	}

	/** iOS-style banner on the HUD. */
	public record NotifyS2C(String app, String title, String body) implements CustomPacketPayload {
		public static final Type<NotifyS2C> TYPE = t("notify");
		public static final StreamCodec<ByteBuf, NotifyS2C> CODEC = StreamCodec.composite(
			ByteBufCodecs.stringUtf8(32), NotifyS2C::app, ByteBufCodecs.stringUtf8(128), NotifyS2C::title,
			ByteBufCodecs.stringUtf8(512), NotifyS2C::body, NotifyS2C::new);
		@Override public Type<NotifyS2C> type() { return TYPE; }
	}

	// ---------- cars, gas stations and mechanics ----------

	/** The driver shifted: -1 = R, 0 = N, 1 to 5. */
	public record CarGearC2S(int car, int gear) implements CustomPacketPayload {
		public static final Type<CarGearC2S> TYPE = t("car_gear");
		public static final StreamCodec<ByteBuf, CarGearC2S> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, CarGearC2S::car, ByteBufCodecs.VAR_INT, CarGearC2S::gear, CarGearC2S::new);
		@Override public Type<CarGearC2S> type() { return TYPE; }
	}

	/** The driver's game felt a crash: how much speed the car lost, which way it was going, and the car it hit (-1: none). */
	public record CarCrashC2S(int car, float impact, float dirX, float dirZ, float hitX, float hitZ, int victim) implements CustomPacketPayload {
		public static final Type<CarCrashC2S> TYPE = t("car_crash");
		public static final StreamCodec<ByteBuf, CarCrashC2S> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, CarCrashC2S::car, ByteBufCodecs.FLOAT, CarCrashC2S::impact, ByteBufCodecs.FLOAT, CarCrashC2S::dirX,
			ByteBufCodecs.FLOAT, CarCrashC2S::dirZ, ByteBufCodecs.FLOAT, CarCrashC2S::hitX, ByteBufCodecs.FLOAT, CarCrashC2S::hitZ, ByteBufCodecs.VAR_INT, CarCrashC2S::victim, CarCrashC2S::new);
		@Override public Type<CarCrashC2S> type() { return TYPE; }
	}

	/** The driver's car tips over: how far it leans to its right and lifts its nose, in degrees (upright: not tumbling any more). */
	public record CarTiltC2S(int car, boolean tumbling, float flip, float nose) implements CustomPacketPayload {
		public static final Type<CarTiltC2S> TYPE = t("car_tilt");
		public static final StreamCodec<ByteBuf, CarTiltC2S> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, CarTiltC2S::car, ByteBufCodecs.BOOL, CarTiltC2S::tumbling,
			ByteBufCodecs.FLOAT, CarTiltC2S::flip, ByteBufCodecs.FLOAT, CarTiltC2S::nose, CarTiltC2S::new);
		@Override public Type<CarTiltC2S> type() { return TYPE; }
	}

	/** Something hit the car you drive: it is shoved (blocks per tick), and spins and rolls (degrees per tick). */
	public record CarShoveS2C(int car, float x, float y, float z, float spin, float roll) implements CustomPacketPayload {
		public static final Type<CarShoveS2C> TYPE = t("car_shove");
		public static final StreamCodec<ByteBuf, CarShoveS2C> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, CarShoveS2C::car, ByteBufCodecs.FLOAT, CarShoveS2C::x,
			ByteBufCodecs.FLOAT, CarShoveS2C::y, ByteBufCodecs.FLOAT, CarShoveS2C::z, ByteBufCodecs.FLOAT, CarShoveS2C::spin, ByteBufCodecs.FLOAT, CarShoveS2C::roll, CarShoveS2C::new);
		@Override public Type<CarShoveS2C> type() { return TYPE; }
	}

	/** One of a player's cars, for the mechanic's list. */
	public record CarEntry(String id, String kind, float wear, int lost, float fuel, String where, int tune) {
		public static final StreamCodec<ByteBuf, CarEntry> CODEC = StreamCodec.composite(
			ByteBufCodecs.stringUtf8(40), CarEntry::id, ByteBufCodecs.stringUtf8(32), CarEntry::kind, ByteBufCodecs.FLOAT, CarEntry::wear,
			ByteBufCodecs.VAR_INT, CarEntry::lost, ByteBufCodecs.FLOAT, CarEntry::fuel, ByteBufCodecs.stringUtf8(64), CarEntry::where, ByteBufCodecs.VAR_INT, CarEntry::tune, CarEntry::new);
	}

	public static final int MAX_CAR_ENTRIES = 64;

	/** Opens a gas station attendant's (role 0), a mechanic's (role 1) or a tuner's (role 2) screen. busy: what he is doing now, or "". */
	public record WorkerS2C(int worker, int role, String busy, List<CarEntry> cars) implements CustomPacketPayload {
		public static final Type<WorkerS2C> TYPE = t("worker");
		public static final StreamCodec<ByteBuf, WorkerS2C> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, WorkerS2C::worker, ByteBufCodecs.VAR_INT, WorkerS2C::role, ByteBufCodecs.stringUtf8(128), WorkerS2C::busy,
			CarEntry.CODEC.apply(ByteBufCodecs.list(MAX_CAR_ENTRIES)), WorkerS2C::cars, WorkerS2C::new);
		@Override public Type<WorkerS2C> type() { return TYPE; }
	}

	public static final int FILL_UP = 0, SHOP = 1, REPAIR = 2, TUNE = 3;

	/** A button in a worker's screen: fill up my car, open the shop, or repair or tune this car (car: its id). A tuning is TUNE with Tune.bits above its lowest four bits. */
	public record WorkerC2S(int worker, int action, String car) implements CustomPacketPayload {
		public static final Type<WorkerC2S> TYPE = t("worker_action");
		public static final StreamCodec<ByteBuf, WorkerC2S> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, WorkerC2S::worker, ByteBufCodecs.VAR_INT, WorkerC2S::action, ByteBufCodecs.stringUtf8(40), WorkerC2S::car, WorkerC2S::new);
		@Override public Type<WorkerC2S> type() { return TYPE; }
	}

	/** A shot at a point in the world; aimed: through the sights. */
	public record ShootC2S(double x, double y, double z, boolean aimed) implements CustomPacketPayload {
		public static final Type<ShootC2S> TYPE = t("shoot");
		public static final StreamCodec<ByteBuf, ShootC2S> CODEC = StreamCodec.composite(ByteBufCodecs.DOUBLE, ShootC2S::x, ByteBufCodecs.DOUBLE, ShootC2S::y, ByteBufCodecs.DOUBLE, ShootC2S::z,
			ByteBufCodecs.BOOL, ShootC2S::aimed, ShootC2S::new);
		@Override public Type<ShootC2S> type() { return TYPE; }
	}

	/** The player raises their gun, or lowers it. */
	public record AimC2S(boolean on) implements CustomPacketPayload {
		public static final Type<AimC2S> TYPE = t("aim");
		public static final StreamCodec<ByteBuf, AimC2S> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, AimC2S::on, AimC2S::new);
		@Override public Type<AimC2S> type() { return TYPE; }
	}

	/** Somebody reloads, and how many ticks it takes them. */
	public record ReloadS2C(int who, int ticks) implements CustomPacketPayload {
		public static final Type<ReloadS2C> TYPE = t("reloads");
		public static final StreamCodec<ByteBuf, ReloadS2C> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, ReloadS2C::who, ByteBufCodecs.VAR_INT, ReloadS2C::ticks, ReloadS2C::new);
		@Override public Type<ReloadS2C> type() { return TYPE; }
	}

	public record ReloadC2S() implements CustomPacketPayload {
		public static final Type<ReloadC2S> TYPE = t("reload");
		public static final StreamCodec<ByteBuf, ReloadC2S> CODEC = StreamCodec.unit(new ReloadC2S());
		@Override public Type<ReloadC2S> type() { return TYPE; }
	}

	/** Walk along these places, to the door of a car (see Theft); none: stop. */
	public record WalkS2C(List<net.minecraft.world.phys.Vec3> way) implements CustomPacketPayload {
		public static final Type<WalkS2C> TYPE = t("walk");
		public static final StreamCodec<ByteBuf, WalkS2C> CODEC = StreamCodec.composite(net.minecraft.world.phys.Vec3.STREAM_CODEC.apply(ByteBufCodecs.list(8)), WalkS2C::way, WalkS2C::new);
		@Override public Type<WalkS2C> type() { return TYPE; }
	}

	/**
	 * An animation (see Clip) begins, or ends early without a name: with a car that is there, or (car -1) with one that is only drawn, at
	 * a place and coming through the air or not. who: the player in it, other: the driver who loses the car.
	 */
	public record SceneS2C(String clip, int car, int who, int other, net.minecraft.world.phys.Vec3 at, float yaw, boolean fly) implements CustomPacketPayload {
		public static final Type<SceneS2C> TYPE = t("scene");
		public static final StreamCodec<ByteBuf, SceneS2C> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(32), SceneS2C::clip, ByteBufCodecs.INT, SceneS2C::car, ByteBufCodecs.INT, SceneS2C::who,
			ByteBufCodecs.INT, SceneS2C::other, net.minecraft.world.phys.Vec3.STREAM_CODEC, SceneS2C::at, ByteBufCodecs.FLOAT, SceneS2C::yaw, ByteBufCodecs.BOOL, SceneS2C::fly, SceneS2C::new);
		@Override public Type<SceneS2C> type() { return TYPE; }
	}

	/** A head or a hand of somebody in VR: where it is from their feet, and how it is turned (its front at -z). */
	public record VrPart(org.joml.Vector3fc at, org.joml.Quaternionfc turn) {
		static final StreamCodec<ByteBuf, VrPart> CODEC = StreamCodec.composite(ByteBufCodecs.VECTOR3F, VrPart::at, ByteBufCodecs.QUATERNIONF, VrPart::turn, VrPart::new);

		boolean sane() {
			float turned = turn.lengthSquared();
			return at.isFinite() && at.lengthSquared() < 25 && turned > 0.8F && turned < 1.2F;
		}
	}

	/** How somebody in VR holds themselves; tall: their height as a part of the usual one; legless: they move with their hands (in our fork of Vivecraft). */
	public record Vr(float tall, boolean leftHanded, boolean legless, VrPart head, VrPart main, VrPart off) {
		static final StreamCodec<ByteBuf, Vr> CODEC = StreamCodec.composite(ByteBufCodecs.FLOAT, Vr::tall, ByteBufCodecs.BOOL, Vr::leftHanded, ByteBufCodecs.BOOL, Vr::legless,
			VrPart.CODEC, Vr::head, VrPart.CODEC, Vr::main, VrPart.CODEC, Vr::off, Vr::new);

		/** Whether it can be a person: it comes from another player's game. */
		public boolean sane() {
			return tall >= 0.5F && tall <= 1.5F && head.sane() && main.sane() && off.sane();
		}
	}

	/** I am in VR, and this is how I hold myself. Every tick. */
	public record VrC2S(Vr vr) implements CustomPacketPayload {
		public static final Type<VrC2S> TYPE = t("vr_me");
		public static final StreamCodec<ByteBuf, VrC2S> CODEC = Vr.CODEC.map(VrC2S::new, VrC2S::vr);
		@Override public Type<VrC2S> type() { return TYPE; }
	}

	/** How a player in VR near you holds themselves. */
	public record VrS2C(int player, Vr vr) implements CustomPacketPayload {
		public static final Type<VrS2C> TYPE = t("vr_player");
		public static final StreamCodec<ByteBuf, VrS2C> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, VrS2C::player, Vr.CODEC, VrS2C::vr, VrS2C::new);
		@Override public Type<VrS2C> type() { return TYPE; }
	}

	/** Shows everybody near a place something. */
	public static void near(net.minecraft.server.level.ServerLevel level, net.minecraft.world.phys.Vec3 at, CustomPacketPayload packet) {
		for (var p : net.fabricmc.fabric.api.networking.v1.PlayerLookup.around(level, at, 128))
			if (net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.canSend(p, packet.type())) net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(p, packet);
	}

	/** The ride home, please. */
	public record RideC2S() implements CustomPacketPayload {
		public static final Type<RideC2S> TYPE = t("ride");
		public static final StreamCodec<ByteBuf, RideC2S> CODEC = StreamCodec.unit(new RideC2S());
		@Override public Type<RideC2S> type() { return TYPE; }
	}

	/** Home from the Alpha world, please; or, at home: the hole behind me is shut. */
	public record HomeC2S() implements CustomPacketPayload {
		public static final Type<HomeC2S> TYPE = t("home");
		public static final StreamCodec<ByteBuf, HomeC2S> CODEC = StreamCodec.unit(new HomeC2S());
		@Override public Type<HomeC2S> type() { return TYPE; }
	}

	/** Steve's hole in the air will lead there; the land around it follows in so many chunks. light: how bright the sky is. */
	public record GlimpseS2C(net.minecraft.world.phys.Vec3 to, int sky, int fog, float light, int chunks) implements CustomPacketPayload {
		public static final Type<GlimpseS2C> TYPE = t("glimpse");
		public static final StreamCodec<ByteBuf, GlimpseS2C> CODEC = StreamCodec.composite(net.minecraft.world.phys.Vec3.STREAM_CODEC, GlimpseS2C::to, ByteBufCodecs.INT, GlimpseS2C::sky,
			ByteBufCodecs.INT, GlimpseS2C::fog, ByteBufCodecs.FLOAT, GlimpseS2C::light, ByteBufCodecs.VAR_INT, GlimpseS2C::chunks, GlimpseS2C::new);
		@Override public Type<GlimpseS2C> type() { return TYPE; }
	}

	/** One of those chunks, as Guide.copy writes it; first: false when only some of it has changed. */
	public record GlimpseChunkS2C(int x, int z, boolean first, byte[] data) implements CustomPacketPayload {
		public static final int MAX = 400_000;
		public static final Type<GlimpseChunkS2C> TYPE = t("glimpse_chunk");
		public static final StreamCodec<ByteBuf, GlimpseChunkS2C> CODEC = StreamCodec.composite(ByteBufCodecs.INT, GlimpseChunkS2C::x, ByteBufCodecs.INT, GlimpseChunkS2C::z, ByteBufCodecs.BOOL, GlimpseChunkS2C::first,
			ByteBufCodecs.byteArray(MAX), GlimpseChunkS2C::data, GlimpseChunkS2C::new);
		@Override public Type<GlimpseChunkS2C> type() { return TYPE; }
	}

	/** Who and what is on the other side of the hole now: how those look who are new or have changed, and where all of them are. */
	public record GlimpseThingsS2C(List<net.minecraft.network.protocol.game.ClientboundAddEntityPacket> added, List<net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket> looks,
		List<net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket> worn, List<Spot> all) implements CustomPacketPayload {
		public record Spot(int id, net.minecraft.world.phys.Vec3 at, float yaw, float pitch, float head) {
			static final StreamCodec<ByteBuf, Spot> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Spot::id, net.minecraft.world.phys.Vec3.STREAM_CODEC, Spot::at, ByteBufCodecs.FLOAT, Spot::yaw,
				ByteBufCodecs.FLOAT, Spot::pitch, ByteBufCodecs.FLOAT, Spot::head, Spot::new);
		}

		public static final Type<GlimpseThingsS2C> TYPE = t("glimpse_things");
		public static final StreamCodec<RegistryFriendlyByteBuf, GlimpseThingsS2C> CODEC = StreamCodec.composite(net.minecraft.network.protocol.game.ClientboundAddEntityPacket.STREAM_CODEC.apply(ByteBufCodecs.list()), GlimpseThingsS2C::added,
			net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket.STREAM_CODEC.apply(ByteBufCodecs.list()), GlimpseThingsS2C::looks,
			net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket.STREAM_CODEC.apply(ByteBufCodecs.list()), GlimpseThingsS2C::worn, Spot.CODEC.apply(ByteBufCodecs.list()), GlimpseThingsS2C::all, GlimpseThingsS2C::new);
		@Override public Type<GlimpseThingsS2C> type() { return TYPE; }
	}

	/** The hole opens here now, or closes. */
	public record GlimpseOpenS2C(net.minecraft.world.phys.Vec3 at, float yaw, boolean open) implements CustomPacketPayload {
		public static final Type<GlimpseOpenS2C> TYPE = t("glimpse_open");
		public static final StreamCodec<ByteBuf, GlimpseOpenS2C> CODEC = StreamCodec.composite(net.minecraft.world.phys.Vec3.STREAM_CODEC, GlimpseOpenS2C::at, ByteBufCodecs.FLOAT, GlimpseOpenS2C::yaw,
			ByteBufCodecs.BOOL, GlimpseOpenS2C::open, GlimpseOpenS2C::new);
		@Override public Type<GlimpseOpenS2C> type() { return TYPE; }
	}

	/** Come and get me and my car, mechanic! */
	public record MechanicC2S() implements CustomPacketPayload {
		public static final Type<MechanicC2S> TYPE = t("mechanic");
		public static final StreamCodec<ByteBuf, MechanicC2S> CODEC = StreamCodec.unit(new MechanicC2S());
		@Override public Type<MechanicC2S> type() { return TYPE; }
	}

	/** On the mechanic's way: the view goes dark, or comes back. */
	public record DarkS2C(boolean on) implements CustomPacketPayload {
		public static final Type<DarkS2C> TYPE = t("dark");
		public static final StreamCodec<ByteBuf, DarkS2C> CODEC = ByteBufCodecs.BOOL.map(DarkS2C::new, DarkS2C::on);
		@Override public Type<DarkS2C> type() { return TYPE; }
	}

	/** The player parried: for the flash and the freeze frame. */
	public record ParryS2C() implements CustomPacketPayload {
		public static final Type<ParryS2C> TYPE = t("parry");
		public static final StreamCodec<ByteBuf, ParryS2C> CODEC = StreamCodec.unit(new ParryS2C());
		@Override public Type<ParryS2C> type() { return TYPE; }
	}

	/** Somebody fired, and where it hit: for the flash and the streak. */
	public record ShotS2C(int shooter, double x, double y, double z) implements CustomPacketPayload {
		public static final Type<ShotS2C> TYPE = t("shot");
		public static final StreamCodec<ByteBuf, ShotS2C> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, ShotS2C::shooter, ByteBufCodecs.DOUBLE, ShotS2C::x, ByteBufCodecs.DOUBLE, ShotS2C::y,
			ByteBufCodecs.DOUBLE, ShotS2C::z, ShotS2C::new);
		@Override public Type<ShotS2C> type() { return TYPE; }
	}

	/** Orders a meal (its place on JollyEats.MENU) and pays with an ore (its item id). */
	public record EatsC2S(int meal, String ore) implements CustomPacketPayload {
		public static final Type<EatsC2S> TYPE = t("eats_order");
		public static final StreamCodec<ByteBuf, EatsC2S> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, EatsC2S::meal, ByteBufCodecs.stringUtf8(64), EatsC2S::ore, EatsC2S::new);
		@Override public Type<EatsC2S> type() { return TYPE; }
	}

	/** A button of the Jabba Races app: see Races. */
	public record RaceC2S(int action, int runner, String ore, int amount) implements CustomPacketPayload {
		public static final Type<RaceC2S> TYPE = t("race_action");
		public static final StreamCodec<ByteBuf, RaceC2S> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, RaceC2S::action, ByteBufCodecs.VAR_INT, RaceC2S::runner,
			ByteBufCodecs.stringUtf8(64), RaceC2S::ore, ByteBufCodecs.VAR_INT, RaceC2S::amount, RaceC2S::new);
		@Override public Type<RaceC2S> type() { return TYPE; }
	}

	/** Somebody comes to the Christmas tree while the player sleeps: the animation, and the side of the tree (Direction's 2D number) on which it plays. */
	public record VisitS2C(String clip, net.minecraft.core.BlockPos tree, int side) implements CustomPacketPayload {
		public static final Type<VisitS2C> TYPE = t("visit");
		public static final StreamCodec<ByteBuf, VisitS2C> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(32), VisitS2C::clip, net.minecraft.core.BlockPos.STREAM_CODEC, VisitS2C::tree, ByteBufCodecs.VAR_INT, VisitS2C::side, VisitS2C::new);
		@Override public Type<VisitS2C> type() { return TYPE; }
	}

	/** One of the five: tenths of what a bet pays, and how much of the way it has behind it in percent. */
	public record Racer(String name, int odds, int way) {
		static final StreamCodec<ByteBuf, Racer> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(32), Racer::name, ByteBufCodecs.VAR_INT, Racer::odds, ByteBufCodecs.VAR_INT, Racer::way, Racer::new);
	}

	/** The race near a player: where the track is, who runs, the player's bet (runner -1: none) and what came of the last one. */
	public record RaceS2C(int phase, int x, int z, List<Racer> racers, int bet, String ore, int amount, String news, boolean open) implements CustomPacketPayload {
		public static final Type<RaceS2C> TYPE = t("race");
		public static final StreamCodec<ByteBuf, RaceS2C> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, RaceS2C::phase, ByteBufCodecs.VAR_INT, RaceS2C::x, ByteBufCodecs.VAR_INT, RaceS2C::z,
			Racer.CODEC.apply(ByteBufCodecs.list(5)), RaceS2C::racers, ByteBufCodecs.VAR_INT, RaceS2C::bet, ByteBufCodecs.stringUtf8(64), RaceS2C::ore, ByteBufCodecs.VAR_INT, RaceS2C::amount,
			ByteBufCodecs.stringUtf8(128), RaceS2C::news, ByteBufCodecs.BOOL, RaceS2C::open, RaceS2C::new);
		@Override public Type<RaceS2C> type() { return TYPE; }
	}

	/** The radar's sign for where a job, a heist or a route leads. */
	public static final int GOAL = 100;

	/** A button of the City Life app: see CityLife. what: a job, home or heist. */
	public record CityLifeC2S(int action, String what) implements CustomPacketPayload {
		public static final Type<CityLifeC2S> TYPE = t("city_life_action");
		public static final StreamCodec<ByteBuf, CityLifeC2S> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, CityLifeC2S::action, ByteBufCodecs.stringUtf8(64), CityLifeC2S::what, CityLifeC2S::new);
		@Override public Type<CityLifeC2S> type() { return TYPE; }
	}

	/** One line of the City Life app. list: 0 a job, 1 a home, 2 a heist. button: what it says, or "" for none. action: what it sends. */
	public record CityLine(int list, String id, String title, String text, String button, int action) {
		static final StreamCodec<ByteBuf, CityLine> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, CityLine::list, ByteBufCodecs.stringUtf8(64), CityLine::id, ByteBufCodecs.stringUtf8(64), CityLine::title,
			ByteBufCodecs.stringUtf8(128), CityLine::text, ByteBufCodecs.stringUtf8(24), CityLine::button, ByteBufCodecs.VAR_INT, CityLine::action, CityLine::new);
	}

	/** What the City Life app shows. task: what the player is doing now, or "". open: bring the app up. */
	public record CityLifeS2C(String task, int emeralds, List<CityLine> lines, boolean open) implements CustomPacketPayload {
		public static final Type<CityLifeS2C> TYPE = t("city_life");
		public static final StreamCodec<ByteBuf, CityLifeS2C> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(128), CityLifeS2C::task, ByteBufCodecs.VAR_INT, CityLifeS2C::emeralds,
			CityLine.CODEC.apply(ByteBufCodecs.list(32)), CityLifeS2C::lines, ByteBufCodecs.BOOL, CityLifeS2C::open, CityLifeS2C::new);
		@Override public Type<CityLifeS2C> type() { return TYPE; }
	}

	/** A place on the radar. zone: a Calora.Zone's number, or GOAL. */
	public record Spot(int zone, int x, int z) {
		public static final StreamCodec<ByteBuf, Spot> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Spot::zone, ByteBufCodecs.INT, Spot::x, ByteBufCodecs.INT, Spot::z, Spot::new);
	}

	/** In Calora: how many stars you have, whether the police see you, and what is near. */
	public record CityS2C(int stars, boolean seen, List<Spot> spots) implements CustomPacketPayload {
		public static final Type<CityS2C> TYPE = t("city");
		public static final StreamCodec<ByteBuf, CityS2C> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, CityS2C::stars, ByteBufCodecs.BOOL, CityS2C::seen,
			Spot.CODEC.apply(ByteBufCodecs.list(16)), CityS2C::spots, CityS2C::new);
		@Override public Type<CityS2C> type() { return TYPE; }
	}

	public static void register() {
		PayloadTypeRegistry<RegistryFriendlyByteBuf> c2s = PayloadTypeRegistry.serverboundPlay();
		PayloadTypeRegistry<RegistryFriendlyByteBuf> s2c = PayloadTypeRegistry.clientboundPlay();
		c2s.register(ShieldC2S.TYPE, ShieldC2S.CODEC);
		c2s.register(VrC2S.TYPE, VrC2S.CODEC);
		s2c.register(VrS2C.TYPE, VrS2C.CODEC);
		c2s.register(PhoneMsgC2S.TYPE, PhoneMsgC2S.CODEC);
		c2s.register(JabbaFetchC2S.TYPE, JabbaFetchC2S.CODEC);
		c2s.registerLarge(JabbaBuildC2S.TYPE, JabbaBuildC2S.CODEC, dev.jolly.entity.JabbaPlan.MAX_FILE + 512);
		c2s.register(JabbaPlaceC2S.TYPE, JabbaPlaceC2S.CODEC);
		s2c.register(JabbaPlaceS2C.TYPE, JabbaPlaceS2C.CODEC);
		c2s.register(JabbaDestroyC2S.TYPE, JabbaDestroyC2S.CODEC);
		s2c.register(JabbaBuildsS2C.TYPE, JabbaBuildsS2C.CODEC);
		c2s.register(JabbaBagC2S.TYPE, JabbaBagC2S.CODEC);
		c2s.register(JabbaSummonC2S.TYPE, JabbaSummonC2S.CODEC);
		c2s.register(JabbaCamC2S.TYPE, JabbaCamC2S.CODEC);
		c2s.register(PhoneStateC2S.TYPE, PhoneStateC2S.CODEC);
		c2s.register(PocketSwapC2S.TYPE, PocketSwapC2S.CODEC);
		c2s.register(TpaC2S.TYPE, TpaC2S.CODEC);
		c2s.registerLarge(MapUploadC2S.TYPE, MapUploadC2S.CODEC, MAP_PART_BYTES + 64);
		c2s.register(HdMapRequestC2S.TYPE, HdMapRequestC2S.CODEC);
		c2s.register(TvRemoteC2S.TYPE, TvRemoteC2S.CODEC);
		c2s.registerLarge(PhoneImageC2S.TYPE, PhoneImageC2S.CODEC, MAX_PHONE_IMAGE + 64);
		c2s.register(CarGearC2S.TYPE, CarGearC2S.CODEC);
		c2s.register(CarCrashC2S.TYPE, CarCrashC2S.CODEC);
		c2s.register(CarTiltC2S.TYPE, CarTiltC2S.CODEC);
		s2c.register(CarShoveS2C.TYPE, CarShoveS2C.CODEC);
		c2s.register(ShootC2S.TYPE, ShootC2S.CODEC);
		c2s.register(ReloadC2S.TYPE, ReloadC2S.CODEC);
		c2s.register(AimC2S.TYPE, AimC2S.CODEC);
		s2c.register(WalkS2C.TYPE, WalkS2C.CODEC);
		s2c.register(SceneS2C.TYPE, SceneS2C.CODEC);
		c2s.register(RideC2S.TYPE, RideC2S.CODEC);
		c2s.register(HomeC2S.TYPE, HomeC2S.CODEC);
		s2c.register(GlimpseS2C.TYPE, GlimpseS2C.CODEC);
		s2c.registerLarge(GlimpseChunkS2C.TYPE, GlimpseChunkS2C.CODEC, GlimpseChunkS2C.MAX + 64);
		s2c.register(GlimpseThingsS2C.TYPE, GlimpseThingsS2C.CODEC);
		s2c.register(GlimpseOpenS2C.TYPE, GlimpseOpenS2C.CODEC);
		c2s.register(MechanicC2S.TYPE, MechanicC2S.CODEC);
		s2c.register(DarkS2C.TYPE, DarkS2C.CODEC);
		s2c.register(ParryS2C.TYPE, ParryS2C.CODEC);
		s2c.register(ReloadS2C.TYPE, ReloadS2C.CODEC);
		s2c.register(ShotS2C.TYPE, ShotS2C.CODEC);
		s2c.register(CityS2C.TYPE, CityS2C.CODEC);
		s2c.register(CityLifeS2C.TYPE, CityLifeS2C.CODEC);
		c2s.register(CityLifeC2S.TYPE, CityLifeC2S.CODEC);
		c2s.register(EatsC2S.TYPE, EatsC2S.CODEC);
		c2s.register(RaceC2S.TYPE, RaceC2S.CODEC);
		s2c.register(RaceS2C.TYPE, RaceS2C.CODEC);
		s2c.register(VisitS2C.TYPE, VisitS2C.CODEC);
		c2s.register(WorkerC2S.TYPE, WorkerC2S.CODEC);
		s2c.register(WorkerS2C.TYPE, WorkerS2C.CODEC);
		s2c.register(PhoneMsgS2C.TYPE, PhoneMsgS2C.CODEC);
		s2c.register(RosterS2C.TYPE, RosterS2C.CODEC);
		s2c.register(JabbaBagS2C.TYPE, JabbaBagS2C.CODEC);
		s2c.register(JabbaCamS2C.TYPE, JabbaCamS2C.CODEC);
		s2c.register(JabbasS2C.TYPE, JabbasS2C.CODEC);
		s2c.register(RoadsideS2C.TYPE, RoadsideS2C.CODEC);
		s2c.registerLarge(HdMapS2C.TYPE, HdMapS2C.CODEC, MAX_HD_PNG + 64);
		s2c.register(TpaPromptS2C.TYPE, TpaPromptS2C.CODEC);
		s2c.register(NotifyS2C.TYPE, NotifyS2C.CODEC);
		s2c.registerLarge(PhoneImageS2C.TYPE, PhoneImageS2C.CODEC, MAX_PHONE_IMAGE + 128);
	}
}
