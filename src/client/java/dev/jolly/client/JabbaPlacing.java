package dev.jolly.client;

import dev.jolly.net.Net;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

/** Picking the spot for what Jabba builds: an outline of it follows the crosshair. Right-click builds there, left-click turns it. */
public final class JabbaPlacing {
	private static final int REACH = 60;
	private static @Nullable Net.JabbaPlaceS2C what;
	private static int turn, quiet;

	private JabbaPlacing() {}

	public static void init() {
		ClientPlayNetworking.registerGlobalReceiver(Net.JabbaPlaceS2C.TYPE, (p, c) -> {
			what = p;
			turn = 0;
			quiet = 10;
			c.player().closeContainer();
		});
		ClientTickEvents.START_CLIENT_TICK.register(JabbaPlacing::tick); // before the game looks at the mouse
		ClientPreAttackCallback.EVENT.register((mc, player, clicks) -> {
			if (what == null) return false;
			if (clicks > 0) turn = (turn + 1) % 4;
			return true;
		});
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> busy(level.isClientSide()));
		UseItemCallback.EVENT.register((player, level, hand) -> busy(level.isClientSide()));
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> busy(level.isClientSide()));
	}

	private static InteractionResult busy(boolean client) {
		return client && (what != null || quiet > 0) ? InteractionResult.FAIL : InteractionResult.PASS;
	}

	private static void tick(Minecraft mc) {
		if (quiet > 0) quiet--;
		if (what == null) return;
		if (mc.player == null || mc.gui.screen() != null && quiet == 0) { // opening any menu cancels
			what = null;
			return;
		}
		mc.player.sendOverlayMessage(Component.literal("Right-click: build here. Left-click: turn. E: cancel."));
		BlockPos corner = corner(mc);
		boolean use = false;
		while (mc.options.keyUse.consumeClick()) use = true;
		if (corner == null) return;
		boolean along = (turn & 1) == 0;
		AABB box = new AABB(corner.getX(), corner.getY(), corner.getZ(), corner.getX() + (along ? what.x() : what.z()), corner.getY() + what.y(), corner.getZ() + (along ? what.z() : what.x()));
		try (var ignored = mc.collectPerTickGizmos()) {
			Gizmos.cuboid(box, GizmoStyle.strokeAndFill(0xFF6FE06F, 3, 0x306FE06F)).setAlwaysOnTop();
			// the corner where the schematic's own north-west is, so that the turn can be seen
			Gizmos.cuboid(new AABB(turn == 1 || turn == 2 ? box.maxX - 1 : box.minX, box.minY, turn == 2 || turn == 3 ? box.maxZ - 1 : box.minZ,
				turn == 1 || turn == 2 ? box.maxX : box.minX + 1, box.minY + 1, turn == 2 || turn == 3 ? box.maxZ : box.minZ + 1), GizmoStyle.fill(0xC0FF4040)).setAlwaysOnTop();
		}
		if (!use || quiet > 0) return;
		ClientPlayNetworking.send(new Net.JabbaPlaceC2S(what.jabba(), corner, turn));
		what = null;
		quiet = 10;
	}

	/** Its lowest corner when it stands centred on the block that the player looks at. */
	private static @Nullable BlockPos corner(Minecraft mc) {
		VrPlayers.Hand hand = VrPlayers.hand();
		var seen = hand == null ? mc.player.pick(REACH, 1, false) : mc.level.clip(new net.minecraft.world.level.ClipContext(hand.at(), hand.at().add(hand.forward().scale(REACH)),
			net.minecraft.world.level.ClipContext.Block.OUTLINE, net.minecraft.world.level.ClipContext.Fluid.NONE, mc.player));
		if (!(seen instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return null;
		BlockPos at = mc.level.getBlockState(hit.getBlockPos()).canBeReplaced() ? hit.getBlockPos() : hit.getDirection() == Direction.DOWN ? hit.getBlockPos().below() : hit.getBlockPos().relative(hit.getDirection());
		boolean along = (turn & 1) == 0;
		return at.offset(-(along ? what.x() : what.z()) / 2, 0, -(along ? what.z() : what.x()) / 2);
	}
}
