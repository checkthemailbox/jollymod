package dev.jolly.net;

import dev.jolly.JollyMod;
import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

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

	/** Attack with a raised shield: a bash. */
	public record ShieldC2S() implements CustomPacketPayload {
		public static final Type<ShieldC2S> TYPE = t("shield");
		public static final StreamCodec<ByteBuf, ShieldC2S> CODEC = StreamCodec.unit(new ShieldC2S());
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

	// ---------- cars ----------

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

	/** The player parried: for the flash and the freeze frame. */
	public record ParryS2C() implements CustomPacketPayload {
		public static final Type<ParryS2C> TYPE = t("parry");
		public static final StreamCodec<ByteBuf, ParryS2C> CODEC = StreamCodec.unit(new ParryS2C());
		@Override public Type<ParryS2C> type() { return TYPE; }
	}

	/** Somebody comes to the Christmas tree while the player sleeps: the animation, and the side of the tree (Direction's 2D number) on which it plays. */
	public record VisitS2C(String clip, net.minecraft.core.BlockPos tree, int side) implements CustomPacketPayload {
		public static final Type<VisitS2C> TYPE = t("visit");
		public static final StreamCodec<ByteBuf, VisitS2C> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(32), VisitS2C::clip, net.minecraft.core.BlockPos.STREAM_CODEC, VisitS2C::tree, ByteBufCodecs.VAR_INT, VisitS2C::side, VisitS2C::new);
		@Override public Type<VisitS2C> type() { return TYPE; }
	}

	public static void register() {
		PayloadTypeRegistry<RegistryFriendlyByteBuf> c2s = PayloadTypeRegistry.serverboundPlay();
		PayloadTypeRegistry<RegistryFriendlyByteBuf> s2c = PayloadTypeRegistry.clientboundPlay();
		c2s.register(ShieldC2S.TYPE, ShieldC2S.CODEC);
		c2s.register(VrC2S.TYPE, VrC2S.CODEC);
		s2c.register(VrS2C.TYPE, VrS2C.CODEC);
		c2s.register(PhoneMsgC2S.TYPE, PhoneMsgC2S.CODEC);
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
		c2s.register(HomeC2S.TYPE, HomeC2S.CODEC);
		s2c.register(GlimpseS2C.TYPE, GlimpseS2C.CODEC);
		s2c.registerLarge(GlimpseChunkS2C.TYPE, GlimpseChunkS2C.CODEC, GlimpseChunkS2C.MAX + 64);
		s2c.register(GlimpseThingsS2C.TYPE, GlimpseThingsS2C.CODEC);
		s2c.register(GlimpseOpenS2C.TYPE, GlimpseOpenS2C.CODEC);
		s2c.register(ParryS2C.TYPE, ParryS2C.CODEC);
		s2c.register(VisitS2C.TYPE, VisitS2C.CODEC);
		s2c.register(PhoneMsgS2C.TYPE, PhoneMsgS2C.CODEC);
		s2c.register(RosterS2C.TYPE, RosterS2C.CODEC);
		s2c.registerLarge(HdMapS2C.TYPE, HdMapS2C.CODEC, MAX_HD_PNG + 64);
		s2c.register(TpaPromptS2C.TYPE, TpaPromptS2C.CODEC);
		s2c.register(NotifyS2C.TYPE, NotifyS2C.CODEC);
		s2c.registerLarge(PhoneImageS2C.TYPE, PhoneImageS2C.CODEC, MAX_PHONE_IMAGE + 128);
	}
}
