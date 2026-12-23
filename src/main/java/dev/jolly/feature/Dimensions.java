package dev.jolly.feature;

import dev.jolly.JollyMod;
import dev.jolly.block.JollyPortalBlock;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.object.builder.v1.world.poi.PoiHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The mod's own dimensions (for now one: dev.jolly.world.Calora) and the portals to them: a frame of an
 * ordinary block, lit with flint and steel or a fire charge. A place in one is as far out as in the world it belongs to.
 */
public final class Dimensions {
	private Dimensions() {}

	/** @param from where its portal can be lit, and where it leads back to */
	public record Place(String name, Block frame, ResourceKey<Level> from, ResourceKey<Level> level, ResourceKey<PoiType> poi) {
		Place(String name, Block frame, ResourceKey<Level> from) {
			this(name, frame, from, ResourceKey.create(Registries.DIMENSION, JollyMod.id(name)), ResourceKey.create(Registries.POINT_OF_INTEREST_TYPE, JollyMod.id(name + "_portal")));
		}

		public JollyPortalBlock portal() {
			return (JollyPortalBlock) BuiltInRegistries.BLOCK.getValue(JollyMod.id(name + "_portal"));
		}
	}

	/** Where somebody went into one of them: the way home leads back there. */
	private static final net.fabricmc.fabric.api.attachment.v1.AttachmentType<Vec3> HOME = net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry.create(JollyMod.id("home"), b -> b.persistent(Vec3.CODEC).copyOnDeath());

	public static final List<Place> ALL = List.of(
		new Place("calora", Blocks.CONCRETE.pick(net.minecraft.world.item.DyeColor.PINK), Level.OVERWORLD));
	/** The biggest portal, in blocks; how far an existing one is looked for; how far out room for a new one; and how far land, if that is on open water. */
	private static final int BIGGEST = 21 * 21, SEARCH = 96, ROOM = 16, STREET = 40, SHORE = 44; // STREET + SHORE < SEARCH, or the way back would not find the first portal

	/** Lets players walk up a whole block: kerbs and steps should not stop anybody who runs. */
	private static final AttributeModifier STRIDE = new AttributeModifier(JollyMod.id("stride"), 0.5, AttributeModifier.Operation.ADD_VALUE);

	public static void init() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer p : server.getPlayerList().getPlayers()) {
				var step = p.getAttribute(Attributes.STEP_HEIGHT);
				boolean here = ALL.stream().anyMatch(place -> place.level == p.level().dimension());
				if (here == step.hasModifier(STRIDE.id())) continue;
				if (here) step.addTransientModifier(STRIDE);
				else step.removeModifier(STRIDE.id());
			}
		});
		for (Place place : ALL) {
			ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, JollyMod.id(place.name + "_portal"));
			Block portal = Registry.register(BuiltInRegistries.BLOCK, key, new JollyPortalBlock(BlockBehaviour.Properties.of().setId(key).noCollision().noLootTable()
				.strength(-1).sound(SoundType.GLASS).lightLevel(s -> 11).pushReaction(PushReaction.IMMOVEABLE), place.frame));
			PoiHelper.register(place.poi.identifier(), 0, 1, portal);
		}
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			ItemStack stack = player.getItemInHand(hand);
			if (!(level instanceof ServerLevel world) || player.isSpectator() || !player.mayBuild() || !(stack.is(Items.FLINT_AND_STEEL) || stack.is(Items.FIRE_CHARGE))) return InteractionResult.PASS;
			BlockPos pos = hit.getBlockPos().relative(hit.getDirection());
			if (!world.mayInteract(player, pos) || !light(world, pos, level.getBlockState(hit.getBlockPos()).getBlock())) return InteractionResult.PASS;
			world.playSound(null, pos, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 1, 1);
			if (stack.is(Items.FIRE_CHARGE)) stack.consume(1, player);
			else stack.hurtAndBreak(1, player, hand);
			return InteractionResult.SUCCESS;
		});
	}

	/** Fills the frame around a spot with the portal that belongs to it. False if there is no whole frame, or not in this world. */
	public static boolean light(ServerLevel level, BlockPos pos, Block frame) {
		for (Place place : ALL) {
			if (place.frame != frame || level.dimension() != place.from && level.dimension() != place.level) continue;
			for (Direction.Axis axis : new Direction.Axis[] {Direction.Axis.X, Direction.Axis.Z}) {
				Set<BlockPos> inside = inside(level, pos, axis, frame);
				if (inside == null) continue;
				BlockState portal = place.portal().defaultBlockState().setValue(JollyPortalBlock.AXIS, axis);
				for (BlockPos p : inside) level.setBlock(p, portal, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
				return true;
			}
		}
		return false;
	}

	/** The empty blocks inside a frame standing along an axis, of any shape with room for a player; null if it is open. */
	private static @Nullable Set<BlockPos> inside(ServerLevel level, BlockPos start, Direction.Axis axis, Block frame) {
		Direction side = Direction.get(Direction.AxisDirection.POSITIVE, axis);
		Set<BlockPos> found = new HashSet<>();
		ArrayDeque<BlockPos> open = new ArrayDeque<>(List.of(start));
		while (!open.isEmpty()) {
			BlockPos pos = open.poll();
			BlockState state = level.getBlockState(pos);
			if (state.is(frame) || found.contains(pos)) continue;
			if (!state.isAir() && !state.is(Blocks.FIRE) || found.size() >= BIGGEST) return null;
			found.add(pos);
			for (Direction d : new Direction[] {Direction.UP, Direction.DOWN, side, side.getOpposite()}) open.add(pos.relative(d));
		}
		return found.stream().anyMatch(p -> found.contains(p.above()) && found.contains(p.relative(side)) && found.contains(p.above().relative(side)) && found.contains(p.above(2))) ? found : null;
	}

	/** Back to where somebody went into one of the dimensions, or to their bed. */
	public static TeleportTransition home(ServerPlayer p) {
		Vec3 home = p.getAttached(HOME);
		return home == null ? p.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING)
			: new TeleportTransition(p.level().getServer().overworld(), home, Vec3.ZERO, p.getYRot(), p.getXRot(), TeleportTransition.PLACE_PORTAL_TICKET);
	}

	/** Where a portal leads an entity: to the portal nearest to the same place on the other side, or to a new one. */
	public static @Nullable TeleportTransition destination(Block portal, ServerLevel level, Entity entity) {
		Place place = ALL.stream().filter(p -> p.portal() == portal).findFirst().orElse(null);
		ServerLevel to = place == null ? null : level.getServer().getLevel(level.dimension() == place.level ? place.from : place.level);
		if (to == null) return null;
		if (entity instanceof ServerPlayer p) {
			var land = dev.jolly.world.Calora.of(level);
			if (land == null) p.setAttached(HOME, p.position());
			else if (land.wayOut(p.blockPosition())) return home(p); // one from before there were rides home
		}
		BlockPos at = to.getWorldBorder().clampToBounds(entity.getX(), entity.getY(), entity.getZ());
		PoiManager pois = to.getPoiManager();
		pois.ensureLoadedAndValid(to, at, SEARCH);
		BlockPos exit = pois.getInSquare(type -> type.is(place.poi), at, SEARCH, PoiManager.Occupancy.ANY).map(PoiRecord::getPos).filter(p -> to.getBlockState(p).is(portal))
			.min(Comparator.<BlockPos>comparingDouble(p -> p.distSqr(at)).thenComparingInt(BlockPos::getY)).orElse(null);
		if (exit == null) {
			if (entity.isSpectator()) return null;
			if (entity instanceof ServerPlayer && City.in(to)) { // a street, and no portal: the way back is a ride
				BlockPos floor = floor(to, shore(to, at), STREET);
				if (floor != null) return new TeleportTransition(to, Vec3.atBottomCenterOf(floor.above()), Vec3.ZERO, entity.getYRot(), 0, TeleportTransition.PLAY_PORTAL_SOUND.then(TeleportTransition.PLACE_PORTAL_TICKET));
			}
			exit = build(to, shore(to, at), place);
		}
		while (to.getBlockState(exit.below()).is(portal)) exit = exit.below();
		if (entity instanceof ServerPlayer && City.in(to)) { // in front of it and along it, so that it is not between them and the view from behind
			Direction.Axis axis = to.getBlockState(exit).getValue(JollyPortalBlock.AXIS);
			Direction side = Direction.get(Direction.AxisDirection.POSITIVE, axis == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X);
			for (Direction out : open(to, exit, side) >= open(to, exit, side.getOpposite()) ? new Direction[] {side, side.getOpposite()} : new Direction[] {side.getOpposite(), side}) {
				BlockPos front = exit.relative(out);
				if (to.getBlockState(front).isAir() && to.getBlockState(front.above()).isAir() && to.getBlockState(front.below()).isSolid())
					return new TeleportTransition(to, Vec3.atBottomCenterOf(front).add(out.getUnitVec3().scale(0.2)), Vec3.ZERO, out.getCounterClockWise().toYRot(), 0, TeleportTransition.PLAY_PORTAL_SOUND.then(TeleportTransition.PLACE_PORTAL_TICKET));
			}
		}
		return new TeleportTransition(to, Vec3.atBottomCenterOf(exit), Vec3.ZERO, entity.getYRot(), entity.getXRot(), TeleportTransition.PLAY_PORTAL_SOUND.then(TeleportTransition.PLACE_PORTAL_TICKET));
	}

	/** How many blocks are free on one side of a portal, up to 8. */
	private static int open(ServerLevel level, BlockPos at, Direction to) {
		int n = 0;
		while (n < 8 && level.getBlockState(at.relative(to, n + 1).above()).isAir()) n++;
		return n;
	}

	/** The nearest place with land in the dimension's plans, so that nothing has to be generated to look for it; or the place itself. */
	private static BlockPos shore(ServerLevel level, BlockPos at) {
		if (level.dimensionType().hasCeiling()) return at;
		for (int away = 0; away <= SHORE; away += SHORE / 4)
			for (int i = 0; i < 16; i++) {
				BlockPos p = level.getWorldBorder().clampToBounds(at.getX() + away * Math.cos(i * Math.PI / 8), at.getY(), at.getZ() + away * Math.sin(i * Math.PI / 8));
				var source = level.getChunkSource();
				if (source.getGenerator().getBaseHeight(p.getX(), p.getZ(), Heightmap.Types.OCEAN_FLOOR_WG, level, source.randomState()) > Math.max(level.getSeaLevel(), level.getMinY()) + 1) return p;
			}
		return at;
	}

	/** Firm ground near a place, under the sky if there is any, with room for a portal; or null. */
	private static @Nullable BlockPos floor(ServerLevel level, BlockPos at, int far) {
		int top = Math.min(level.getMaxY(), level.getMinY() + level.getLogicalHeight() - 1) - 6, bottom = level.getMinY() + 6;
		BlockPos best = null;
		boolean roof = level.dimensionType().hasCeiling(), city = City.in(level);
		for (BlockPos column : BlockPos.betweenClosed(at.offset(-far, 0, -far), at.offset(far, 0, far))) {
			int highest = Math.min(top, level.getChunkAt(column).getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX() & 15, column.getZ() & 15) + 1); // loads the chunk, unlike the level's own getHeight
			if (city && highest > dev.jolly.world.Calora.GROUND + 1) continue; // down in the street, not on top of a tower
			for (int y = highest; y >= (roof ? bottom : highest); y--) { // under the sky, not in a cave
				BlockPos floor = new BlockPos(column.getX(), y - 1, column.getZ());
				if (best != null && best.distSqr(at) <= floor.distSqr(at) || !level.getBlockState(floor).isSolid() || !room(level, floor)) continue;
				best = floor;
			}
		}
		return best;
	}

	/** Builds a portal near a place. Returns a block of it. */
	private static BlockPos build(ServerLevel level, BlockPos at, Place place) {
		int top = Math.min(level.getMaxY(), level.getMinY() + level.getLogicalHeight() - 1) - 6;
		boolean roof = level.dimensionType().hasCeiling();
		BlockPos best = floor(level, at, City.in(level) ? STREET : ROOM);
		boolean found = best != null;
		if (!found) best = new BlockPos(at.getX(), Math.clamp(roof ? at.getY() : level.getChunkAt(at).getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX() & 15, at.getZ() & 15) + 1, Math.min(64, top), top), at.getZ());
		BlockState frame = place.frame.defaultBlockState(), portal = place.portal().defaultBlockState();
		for (int x = -1; x <= 2; x++) {
			for (int z = -1; z <= 1; z++)
				for (int y = found ? 1 : 0; y <= 4; y++) level.setBlockAndUpdate(best.offset(x, y, z), y == 0 ? frame : Blocks.AIR.defaultBlockState());
			for (int y = 0; y <= 4; y++) if (x < 0 || x > 1 || y == 0 || y == 4) level.setBlockAndUpdate(best.offset(x, y, 0), frame);
		}
		for (int x = 0; x <= 1; x++)
			for (int y = 1; y <= 3; y++) level.setBlock(best.offset(x, y, 0), portal, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		return best.above();
	}

	/** Firm ground four wide and three deep, and nothing but air or plants above it. */
	private static boolean room(ServerLevel level, BlockPos floor) {
		for (int x = -1; x <= 2; x++)
			for (int z = -1; z <= 1; z++) {
				BlockState ground = level.getBlockState(floor.offset(x, 0, z));
				if (!ground.isSolid() || ground.is(BlockTags.LEAVES) || ground.is(dev.jolly.JollyRegistry.ASPHALT)) return false;
				for (int y = 1; y <= 4; y++) {
					BlockState state = level.getBlockState(floor.offset(x, y, z));
					if (!state.canBeReplaced() || !state.getFluidState().isEmpty()) return false;
				}
			}
		return true;
	}
}
