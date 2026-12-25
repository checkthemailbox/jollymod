package dev.jolly.test;

import dev.jolly.JollyRegistry;
import dev.jolly.entity.Gubby;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** A gubby is tamed, sits, and comes when it is called, also from land that is not loaded. */
final class GubbyTest {
	private GubbyTest() {}

	private static Gubby mine(ServerPlayer p) {
		var all = p.level().getEntitiesOfClass(Gubby.class, p.getBoundingBox().inflate(12));
		return all.isEmpty() ? null : all.getFirst();
	}

	static void run(ClientGameTestContext ctx) {
		try (TestSingleplayerContext sp = ctx.worldBuilder().create()) {
			var server = sp.getServer();
			WinterTest.floor(ctx, server, "survival");
			server.runOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				for (int i = 0; i < 3; i++) {
					Gubby g = JollyRegistry.GUBBY.create(p.level(), EntitySpawnReason.COMMAND);
					g.snapTo(99 + i * 1.5, 101, 104, 180, 0);
					g.setNoAi(true);
					if (i == 2) g.setBaby(true);
					if (i == 0) g.setInSittingPose(true);
					p.level().addFreshEntity(g);
				}
			});
			ctx.waitTicks(30);
			ctx.takeScreenshot("gubby_front");
			server.runCommand("tp @a 104.5 101 104 90 15");
			ctx.waitTicks(10);
			ctx.takeScreenshot("gubby_side");
			server.runCommand("kill @e[type=jollymod:gubby]");
			server.runCommand("tp @a 100.5 101 100.5 0 20");
			ctx.waitTicks(25);
			server.runOnServer(s -> {
				ServerPlayer p = s.getPlayerList().getPlayers().getFirst();
				Gubby g = JollyRegistry.GUBBY.create(p.level(), EntitySpawnReason.COMMAND);
				g.snapTo(100.5, 101, 102.5, 180, 0);
				p.level().addFreshEntity(g);
				p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.CARROT, 64));
				for (int i = 0; i < 60 && !g.isTame(); i++) g.mobInteract(p, InteractionHand.MAIN_HAND);
				WinterTest.check(g.isOwnedBy(p), "60 carrots did not tame it");
				p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				g.mobInteract(p, InteractionHand.MAIN_HAND);
				WinterTest.check(g.isOrderedToSit(), "it does not sit");
			});
			ctx.waitTicks(20);
			server.runCommand("forceload remove all");
			server.runCommand("gamemode creative @a");
			server.runCommand("tp @a 2000 200 2000");
			ctx.waitTicks(200);
			server.runCommand("fill 1995 199 1995 2005 199 2005 stone");
			server.runCommand("tp @a 2000.5 200 2000.5");
			ctx.waitTicks(20);
			server.runOnServer(s -> WinterTest.check(s.overworld().getEntitiesOfClass(Gubby.class, new net.minecraft.world.phys.AABB(90, 90, 90, 110, 110, 110)).isEmpty(), "its land is still loaded"));
			ctx.runOnClient(mc -> mc.player.connection.sendCommand("gubby"));
			for (int i = 0; i < 20 && !server.computeOnServer(s -> mine(s.getPlayerList().getPlayers().getFirst()) != null); i++) ctx.waitTicks(10);
			server.runOnServer(s -> {
				Gubby g = mine(s.getPlayerList().getPlayers().getFirst());
				WinterTest.check(g != null, "it did not come");
				WinterTest.check(g.isOrderedToSit(), "it no longer sits");
			});
			System.out.println("(winter) gubby tamed, sat, came");
			ctx.waitTicks(20);
		}
	}
}
