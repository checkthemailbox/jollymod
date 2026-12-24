package dev.jolly.test;

import java.util.List;

/** Where MovementTest records somebody and VrTest films them. */
final class VrCourse {
	private VrCourse() {}

	/** A clearing with a wall to climb, a hill of stone to mine in and trees around. */
	static void build(net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext server) {
		for (String c : List.of("gamerule send_command_feedback false", "gamerule show_advancement_messages false", "gamerule spawn_mobs false", "gamerule advance_time false", "gamerule advance_weather false", "gamerule random_tick_speed 0", "time set 3000", "weather clear",
			"forceload add -32 -48 32 32")) server.runCommand(c);
		for (int i = 0; i < 60; i++) {
			double a = i * 2.4, r = 9 + i * 0.25;
			server.runCommand("place feature minecraft:spruce " + (int) (Math.cos(a) * r - 3) + " -60 " + (int) (Math.sin(a) * r * 1.9 - 3));
		}
		for (String c : List.of("fill 0 -60 -26 9 -45 18 air", "fill -2 -60 -26 0 -45 18 air", "fill 0 -60 7 1 -60 7 spruce_log[axis=x]", "fill -1 -60 -4 2 -56 -2 stone_bricks", "fill -1 -56 -4 2 -56 -2 mossy_stone_bricks",
			"fill -2 -60 -17 3 -58 -15 stone", "fill -1 -57 -17 2 -57 -15 stone", "setblock 0 -59 -15 diamond_ore", "setblock 0 -60 -15 iron_ore", "setblock 1 -58 -15 coal_ore", "setblock -1 -59 -15 gold_ore",
			"setblock -2 -60 -12 crafting_table", "setblock -2 -60 -11 furnace[facing=east]")) server.runCommand(c);
	}
}
