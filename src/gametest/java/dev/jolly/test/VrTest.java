package dev.jolly.test;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.jolly.client.VrPlayers;
import dev.jolly.client.render.VrPose;
import dev.jolly.feature.VrRelay;
import dev.jolly.net.Net;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.vivecraft.api.client.VRClientAPI;
import org.vivecraft.api.data.VRBodyPartData;
import org.vivecraft.api.data.VRPose;

import java.util.List;
import java.util.UUID;

/** Somebody in VR, seen on an ordinary screen. Nobody wears a headset here: the movements are made up, their way through the game is real. */
final class VrTest {
	private VrTest() {}

	private static final UUID WHO = UUID.fromString("5a3c1c1e-7d44-4c39-9d0b-6f1f6f0a26b1");
	private static ServerPlayer player;
	private static EmbeddedChannel line;

	/** Seconds; where the head is and how it is turned (left, down, tilted to the right, degrees); where the right hand is and where it points; the left one. They face -z. */
	private static final float[][] MOVES = {
		{0, 0, 1.62F, 0, 0, 0, 0, 0.32F, 1, -0.2F, 0, -0.5F, -1, -0.32F, 1, -0.2F, 0, -0.5F, -1},
		{1, 0.05F, 1.62F, 0, 50, 0, 0, 0.32F, 1, -0.2F, 0, -0.5F, -1, -0.32F, 1, -0.2F, 0, -0.5F, -1},
		{1.8F, -0.05F, 1.62F, 0, -50, 0, 0, 0.32F, 1, -0.2F, 0, -0.5F, -1, -0.32F, 1, -0.2F, 0, -0.5F, -1},
		{2.4F, 0, 1.6F, -0.03F, 0, 25, 0, 0.32F, 1, -0.2F, 0, -0.5F, -1, -0.32F, 1, -0.2F, 0, -0.5F, -1},
		{3, 0, 1.62F, 0, 0, 0, 10, 0.5F, 1.75F, -0.15F, 0.2F, 1, -0.2F, -0.32F, 1, -0.2F, 0, -0.5F, -1}, // waves until 5
		{5, 0, 1.62F, 0, 0, 0, 10, 0.5F, 1.75F, -0.15F, 0.2F, 1, -0.2F, -0.32F, 1, -0.2F, 0, -0.5F, -1},
		{5.7F, 0, 1.62F, 0, 0, -10, 0, 0.35F, 2.05F, -0.1F, 0, 1, 0, -0.35F, 2.05F, -0.1F, 0, 1, 0},
		{6.4F, 0, 1.62F, 0, 0, 0, 0, 0.75F, 1.38F, -0.05F, 1, 0, 0, -0.75F, 1.38F, -0.05F, -1, 0, 0},
		{7.1F, 0, 0.95F, -0.1F, 0, 5, 0, 0.3F, 0.75F, -0.5F, 0, 0, -1, -0.3F, 0.75F, -0.5F, 0, 0, -1},
		{7.9F, 0, 0.95F, -0.1F, 0, 5, 0, 0.3F, 0.75F, -0.5F, 0, 0, -1, -0.3F, 0.75F, -0.5F, 0, 0, -1},
		{8.6F, 0.35F, 1.5F, 0, -5, 0, 22, 0.55F, 1, -0.25F, 0, -0.3F, -1, -0.1F, 1, -0.3F, 0, -0.3F, -1},
		{9.3F, -0.35F, 1.5F, 0, 5, 0, -22, 0.1F, 1, -0.3F, 0, -0.3F, -1, -0.55F, 1, -0.25F, 0, -0.3F, -1},
		{10, 0, 1.62F, 0, 0, 0, 0, 0.35F, 1.7F, 0.05F, 0, 1, -0.5F, -0.3F, 1.1F, -0.35F, 0.3F, 0, -1}, // the sword goes up
		{10.35F, 0, 1.55F, -0.08F, 10, 8, 0, -0.15F, 0.95F, -0.55F, -0.4F, -0.4F, -1, -0.35F, 1.1F, -0.2F, 0, 0, -1},
		{10.9F, 0, 1.58F, 0, 20, 0, 0, -0.35F, 1.35F, -0.3F, -1, 0, -0.5F, -0.35F, 1, -0.1F, 0, 0, -1},
		{11.25F, 0, 1.58F, -0.05F, -15, 5, 0, 0.7F, 1.25F, -0.35F, 0.7F, 0, -0.8F, -0.35F, 1, -0.1F, 0, 0, -1},
		{11.9F, 0, 1.6F, 0, 0, 0, 0, 0.3F, 1.15F, -0.2F, 0, 0, -1, -0.3F, 1.15F, -0.3F, 0.3F, 0, -1},
		{12.2F, 0, 1.52F, -0.15F, 0, 5, 0, 0.1F, 1.35F, -0.72F, 0, -0.6F, -1, -0.35F, 1.05F, -0.05F, 0, 0, -1},
		{13, 0, 1.62F, 0, 0, 0, 0, 0.32F, 1, -0.2F, 0, -0.5F, -1, -0.32F, 1, -0.2F, 0, -0.5F, -1},
		{14, 0, 1.62F, 0, 0, 0, 0, 0.32F, 1, -0.2F, 0, -0.5F, -1, -0.32F, 1, -0.2F, 0, -0.5F, -1}};

	private static Net.Vr move(float seconds) {
		int k = 1;
		while (k < MOVES.length - 1 && MOVES[k][0] < seconds) k++;
		float[] a = MOVES[k - 1], b = MOVES[k], m = new float[a.length];
		float t = Mth.clamp((seconds - a[0]) / (b[0] - a[0]), 0, 1);
		t = t * t * (3 - 2 * t);
		for (int i = 0; i < m.length; i++) m[i] = Mth.lerp(t, a[i], b[i]);
		if (seconds > 3 && seconds < 5) {
			float sway = Mth.sin((seconds - 3) * Mth.TWO_PI * 1.5F);
			m[7] += sway * 0.14F;
			m[10] += sway * 0.5F;
		}
		return new Net.Vr(1, false, false,
			new Net.VrPart(new Vector3f(m[1], m[2], m[3]), new Quaternionf().rotationYXZ(m[4] * Mth.DEG_TO_RAD, -m[5] * Mth.DEG_TO_RAD, -m[6] * Mth.DEG_TO_RAD)),
			new Net.VrPart(new Vector3f(m[7], m[8], m[9]), points(m[10], m[11], m[12])), new Net.VrPart(new Vector3f(m[13], m[14], m[15]), points(m[16], m[17], m[18])));
	}

	private static Quaternionf points(float x, float y, float z) {
		return new Quaternionf().rotationTo(new Vector3f(0, 0, -1), new Vector3f(x, y, z).normalize());
	}

	/** The way it really comes in: as bytes, through the player's connection. */
	private static void send(Net.Vr vr) {
		var bytes = Unpooled.buffer();
		Net.VrC2S.CODEC.encode(bytes, new Net.VrC2S(vr));
		player.connection.handleCustomPayload(new ServerboundCustomPayloadPacket(Net.VrC2S.CODEC.decode(bytes)));
		WinterTest.check(!bytes.isReadable(), "bytes left over");
		player.doTick(); // nobody else does: what they hold and wear only shows then
		for (Object out; (out = line.readOutbound()) != null; ) if (out instanceof ClientboundKeepAlivePacket alive) player.connection.handleKeepAlive(new ServerboundKeepAlivePacket(alive.getId()));
	}

	private static void join(net.minecraft.server.MinecraftServer server) {
		var cookie = CommonListenerCookie.createInitial(new GameProfile(WHO, "VR_Player"), false);
		player = new ServerPlayer(server, server.overworld(), cookie.gameProfile(), cookie.clientInformation());
		Connection connection = new Connection(PacketFlow.SERVERBOUND);
		line = new EmbeddedChannel(connection);
		server.getPlayerList().placeNewPlayer(connection, player, cookie);
		player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
	}

	private static boolean seen(ClientGameTestContext ctx) {
		return ctx.computeOnClient(mc -> {
			var p = mc.level.getPlayerByUUID(WHO);
			WinterTest.check(p != null, "the other player is not there");
			return VrPlayers.at(p, 1) != null;
		});
	}

	static void run(ClientGameTestContext ctx, String key) {
		boolean film = key.equals("film_vr");
		if (key.equals("film_movement")) {
			watchMovement(ctx);
			return;
		}
		pose(ctx);
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			var server = sp.getServer();
			for (String c : List.of("gamerule send_command_feedback false", "gamerule show_advancement_messages false", "gamerule spawn_mobs false", "gamerule advance_time false", "gamerule advance_weather false", "time set 3000", "weather clear",
				"gamemode spectator @a", "tp @a 0.5 -60 -3.5 0 0", "team add vr")) server.runCommand(c);
			ctx.waitTicks(20);
			for (int i = 0; i < 44; i++) { // a clearing in a wood
				double a = i * 2.4, r = 12 + i * 0.35;
				server.runCommand("place feature minecraft:spruce " + (int) (Math.cos(a) * r) + " -60 " + (int) (Math.sin(a) * r));
			}
			server.runOnServer(VrTest::join);
			server.runCommand("tp VR_Player 0.5 -60 0.5 180 0");
			server.runCommand("team join vr VR_Player"); // their name shows without the rest of the screen, too
			ctx.runOnClient(mc -> mc.options.fov().set(60));
			view(ctx, 0);
			ctx.waitTicks(40);
			if (film) {
				film(ctx, server);
				return;
			}
			WinterTest.check(!seen(ctx), "in VR before anything came in");
			server.runOnServer(s -> send(new Net.Vr(1, false, false, new Net.VrPart(new Vector3f(0, Float.NaN, 0), new Quaternionf()), move(0).main(), move(0).off())));
			server.runOnServer(s -> send(new Net.Vr(50, false, false, move(0).head(), move(0).main(), move(0).off())));
			ctx.waitTicks(4);
			WinterTest.check(!VrRelay.heard(WHO) && !seen(ctx), "nonsense got through");
			for (float at : new float[] {0, 1, 4.17F, 5.7F, 6.4F, 7.5F, 8.6F, 10, 10.35F, 11.25F}) {
				if (at == 5.7F) server.runCommand("item replace entity VR_Player armor.chest with iron_chestplate");
				if (at == 8.6F) server.runCommand("item replace entity VR_Player armor.chest with air");
				if (at == 8.6F) server.runCommand("item replace entity VR_Player weapon.mainhand with iron_sword");
				for (int i = 0; i < 4; i++) {
					server.runOnServer(s -> send(move(at)));
					ctx.waitTick();
				}
				WinterTest.check(seen(ctx), "not seen in VR");
				for (int side = 0; side < 2; side++) {
					view(ctx, side == 0 ? 0 : 65);
					server.runOnServer(s -> send(move(at)));
					ctx.waitTicks(2);
					ctx.takeScreenshot("vr_" + at + (side == 0 ? "_front" : "_side"));
				}
			}
			ctx.waitTicks(30);
			WinterTest.check(!seen(ctx), "still in VR without news");
			ctx.takeScreenshot("vr_over");
			self(ctx);
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
	}

	/** With Vivecraft (its stand-in here) the player's own movements go to the server. */
	private static void self(ClientGameTestContext ctx) {
		UUID me = ctx.computeOnClient(mc -> mc.player.getUUID());
		ctx.waitTicks(5);
		WinterTest.check(!VrRelay.heard(me), "sent without VR");
		ctx.runOnClient(mc -> {
			Vec3 feet = mc.player.position();
			Net.Vr vr = move(0);
			VRClientAPI.POSE[0] = new VRPose() {
				@Override public VRBodyPartData getHead() { return part(vr.head(), feet); }
				@Override public VRBodyPartData getMainHand() { return part(vr.main(), feet); }
				@Override public VRBodyPartData getOffHand() { return part(vr.off(), feet); }
			};
		});
		ctx.waitTicks(5);
		ctx.runOnClient(mc -> VRClientAPI.POSE[0] = null);
		WinterTest.check(VrRelay.heard(me), "the movements in VR did not go out");
	}

	private static VRBodyPartData part(Net.VrPart part, Vec3 feet) {
		return new VRBodyPartData() {
			@Override public Vec3 getPos() { return feet.add(part.at().x(), part.at().y(), part.at().z()); }
			@Override public org.joml.Quaternionfc getRotation() { return part.turn(); }
		};
	}

	/** On the model both palms, of the hand itself and at the end of the bent arm, are where the hands really are. */
	private static void pose(ClientGameTestContext ctx) {
		ctx.runOnClient(mc -> {
			var kept = new AvatarRenderState(); // some clients keep one for several frames
			Net.Vr big = new Net.Vr(1.2F, false, false, move(0).head(), move(0).main(), move(0).off());
			for (int i = 0; i < 60; i++) VrPose.between(big, big, 1).extract(kept, 1, true, true);
			WinterTest.check(Math.abs(kept.scale - 1.2F) < 1e-4F, "grew to " + kept.scale);
			for (boolean legless : new boolean[] {false, true}) for (boolean slim : new boolean[] {false, true}) {
				PlayerModel m = new PlayerModel(mc.getEntityModels().bakeLayer(slim ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER), slim);
				for (float t = 0; t < 14; t += 0.1F) {
					Net.Vr of = move(t), vr = new Net.Vr(1, false, legless, of.head(), of.main(), of.off());
					var state = new AvatarRenderState();
					state.scale = 1;
					var pose = VrPose.between(vr, vr, 1);
					WinterTest.check(pose.extract(state, 1, false, true), "no pose");
					m.setupAnim(state);
					pose.apply(m, slim);
					WinterTest.check(m.leftLeg.visible != legless && m.rightLeg.visible != legless, "legs");
					near(state, m.rightArm, slim ? -0.5F : -1, vr.main().at(), t);
					near(state, m.leftArm, slim ? 0.5F : 1, vr.off().at(), t);
				}
			}
		});
	}

	private static void near(AvatarRenderState state, ModelPart arm, float middle, Vector3fc hand, float t) {
		for (boolean lower : new boolean[] {false, true}) {
			PoseStack p = new PoseStack();
			p.rotate(new Quaternionf().rotationY(Mth.PI - state.bodyRot * Mth.DEG_TO_RAD));
			p.scale(-0.9375F * state.scale, -0.9375F * state.scale, 0.9375F * state.scale);
			p.translate(0, -1.5F, 0);
			arm.translateAndRotate(p);
			if (lower) arm.getChild("jolly_lower").translateAndRotate(p);
			Vector3f at = p.last().pose().transformPosition(new Vector3f(middle / 16, 9 / 16F, 0));
			WinterTest.check(at.distance(hand) < 0.01F, "at " + t + " the hand is at " + at + " and not at " + hand + (lower ? " (bent arm)" : ""));
		}
	}

	/** Looks at them from that many degrees beside the front. */
	private static void view(ClientGameTestContext ctx, float beside) {
		ctx.runOnClient(mc -> look(mc, beside, 3.6F));
	}

	private static void look(net.minecraft.client.Minecraft mc, float beside, float far) {
		float a = beside * Mth.DEG_TO_RAD, eye = mc.player.getEyeHeight();
		mc.player.snapTo(0.5 + Mth.sin(a) * far, -58.5 - eye, 0.5 - Mth.cos(a) * far, beside, 7);
	}

	private static void film(ClientGameTestContext ctx, net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext server) throws Exception {
		ctx.runOnClient(mc -> {
			mc.getWindow().setWindowed(1920, 1080);
			mc.gui.hud.toggle();
		});
		ctx.waitTicks(20);
		int ticks = Math.round(MOVES[MOVES.length - 1][0] * 20);
		WinterTest.record(ctx, "vr", ticks, i -> {
			if (i == 9 * 20 + 10) server.runCommand("item replace entity VR_Player weapon.mainhand with diamond_sword");
			server.runOnServer(s -> send(move(i / 20F)));
		}, t -> look(net.minecraft.client.Minecraft.getInstance(), 45 * Mth.sin((float) t / ticks * Mth.TWO_PI), 3.4F));
	}

	/** What the player in VR did in "movement_record", with the real fork of Vivecraft: the same way and the same packets, seen by somebody on an ordinary screen without Vivecraft. */
	private static void watchMovement(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			var server = sp.getServer();
			var lines = java.nio.file.Files.readAllLines(java.nio.file.Path.of(System.getenv("MOVEMENT_RECORD")));
			VrCourse.build(server);
			server.runCommand("gamemode spectator @a");
			server.runCommand("tp @a 6 -58 14 90 0");
			server.runCommand("team add vr");
			server.runOnServer(VrTest::join);
			server.runCommand("team join vr VR_Player");
			float[][] at = new float[lines.size()][];
			for (int i = 0; i < at.length; i++) {
				String[] n = lines.get(i).split("\\|")[0].trim().split(" ");
				at[i] = new float[n.length];
				for (int k = 0; k < n.length; k++) at[i][k] = Float.parseFloat(n[k]);
			}
			server.runOnServer(s -> replay(at[0]));
			ctx.runOnClient(mc -> {
				mc.options.fov().set(60);
				mc.getWindow().setWindowed(1920, 1080);
				mc.gui.hud.toggle();
			});
			ctx.waitTicks(60);
			WinterTest.record(ctx, "movement", at.length, i -> {
				String[] all = lines.get(i).split("\\|");
				for (int k = 1; k < all.length; k++) server.runCommand(all[k].trim());
				server.runOnServer(s -> replay(at[i]));
			}, t -> follow(net.minecraft.client.Minecraft.getInstance(), at, (float) t));
		} catch (Exception e) {
			throw new RuntimeException(e);
		}
	}

	private static void replay(float[] n) {
		player.absSnapTo(n[0], n[1], n[2], n[3], 0);
		send(new Net.Vr(1, false, n[4] > 0, part(n, 5), part(n, 12), part(n, 19)));
	}

	private static Net.VrPart part(float[] n, int i) {
		return new Net.VrPart(new Vector3f(n[i], n[i + 1], n[i + 2]), new Quaternionf(n[i + 3], n[i + 4], n[i + 5], n[i + 6]));
	}

	/** Beside them, a little ahead, in the middle of what they do in the second around that. */
	private static void follow(net.minecraft.client.Minecraft mc, float[][] at, float t) {
		float x = 0, y = 0, z = 0, weight = 0;
		for (int k = -20; k <= 20; k++) {
			float i = Mth.clamp(t - 2 + k, 0, at.length - 1), part = i - (int) i, w = 1 + Mth.cos(k * Mth.PI / 21); // others are seen a moment later
			float[] a = at[(int) i], b = at[Math.min((int) i + 1, at.length - 1)];
			x += w * Mth.lerp(part, a[0], b[0]);
			y += w * Mth.lerp(part, a[1], b[1]);
			z += w * Mth.lerp(part, a[2], b[2]);
			weight += w;
		}
		x /= weight;
		y /= weight;
		z /= weight;
		// further back at the end, or the camera is in the rock
		float beside = 62 + 14 * Mth.sin(t / 60) + 45 * Mth.smoothstep(Mth.clamp((-5 - z) / 6, 0, 1)), a = beside * Mth.DEG_TO_RAD, far = 4.4F;
		mc.player.snapTo(x + Mth.sin(a) * far, y + 1.5F - mc.player.getEyeHeight(), z - Mth.cos(a) * far, beside, 9);
	}
}
