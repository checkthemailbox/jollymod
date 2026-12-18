package dev.jolly.mixin;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ChunkMap.class)
public interface ChunkMapAccessor {
	/** Values are ChunkMap.TrackedEntity (private), cast them to TrackedEntityAccessor. */
	@Accessor("entityMap")
	Int2ObjectMap<Object> jolly$entityMap();

	/** The viewer's own render distance (in chunks), capped by the server's. */
	@org.spongepowered.asm.mixin.gen.Invoker("getPlayerViewDistance")
	int jolly$getPlayerViewDistance(net.minecraft.server.level.ServerPlayer player);
}
