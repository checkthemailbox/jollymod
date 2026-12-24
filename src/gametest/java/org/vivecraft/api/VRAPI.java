package org.vivecraft.api;

import net.minecraft.world.entity.player.Player;

/** Stands in for Vivecraft in the tests: only the names this mod asks for. */
public interface VRAPI {
	static VRAPI instance() {
		return player -> false;
	}

	boolean isVRPlayer(Player player);
}
