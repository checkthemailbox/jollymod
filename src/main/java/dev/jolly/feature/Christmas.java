package dev.jolly.feature;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.serialization.Codec;
import dev.jolly.JollyMod;
import dev.jolly.JollyRegistry;
import dev.jolly.block.ChristmasLightsBlock;
import dev.jolly.entity.SantaSleigh;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.time.LocalDate;
import java.time.Month;
import java.util.ArrayList;
import java.util.List;

/** Christmas lights on every tree, and Santa's night-time visits. */
public final class Christmas {
	private Christmas() {}

	/** Chunk flags: lights hung; snow of older versions taken away. */
	public static final AttachmentType<Boolean> DECORATED = AttachmentRegistry.createPersistent(JollyMod.id("decorated"), Codec.BOOL),
		THAWED = AttachmentRegistry.createPersistent(JollyMod.id("thawed"), Codec.BOOL);

	/** 0 = no visit planned, 1 = Santa is coming tonight, 2 = Santa is in the sky right now. */
	public static int santaState, santaX, santaZ;
	private static long plannedNight = -1, visitTime;
	private static final List<SantaSleigh> sleighs = new ArrayList<>();
	private static final Direction[] LIGHT_SIDES = {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.DOWN};

	public static void init() {
		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			ServerLevel overworld = server.overworld();
			if (overworld.getGameRules().get(GameRules.MAX_SNOW_ACCUMULATION_HEIGHT) == 3) // left by older versions, which made it snow everywhere
				overworld.getGameRules().set(GameRules.MAX_SNOW_ACCUMULATION_HEIGHT, 1, server);
			santaState = 0;
			plannedNight = -1;
			sleighs.clear();
		});
		ServerTickEvents.END_SERVER_TICK.register(Christmas::tick);
		CommandRegistrationCallback.EVENT.register((d, ctx, sel) -> d.register(Commands.literal("jolly")
			.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
			.then(Commands.literal("santa").executes(c -> {
				launchSanta(c.getSource().getServer());
				c.getSource().sendSuccess(() -> Component.literal("🎅 Santa is on his way!"), true);
				return 1;
			}))
			.then(Commands.literal("decorate").then(Commands.argument("radius", IntegerArgumentType.integer(0, 8)).executes(c -> {
				ServerPlayer p = c.getSource().getPlayerOrException();
				int r = IntegerArgumentType.getInteger(c, "radius"), n = 0;
				for (int dx = -r; dx <= r; dx++) {
					for (int dz = -r; dz <= r; dz++) {
						LevelChunk chunk = ((ServerLevel) p.level()).getChunkSource().getChunkNow(p.chunkPosition().x() + dx, p.chunkPosition().z() + dz);
						if (chunk != null) { decorate((ServerLevel) p.level(), chunk, true); n++; }
					}
				}
				int done = n;
				c.getSource().sendSuccess(() -> Component.literal("Decorated " + done + " chunks."), false);
				return n;
			})))));
	}

	// ------------------------------------------------------------ gifts

	public static ItemStack randomPresentItem(RandomSource r) {
		Item[] presents = {JollyRegistry.RED_PRESENT_ITEM, JollyRegistry.GREEN_PRESENT_ITEM, JollyRegistry.BLUE_PRESENT_ITEM};
		return new ItemStack(presents[r.nextInt(presents.length)]);
	}

	private record Gift(Item item, int min, int max, int weight) {}

	private static final Gift[] GIFTS = {
		new Gift(Items.DIAMOND, 1, 3, 8), new Gift(Items.EMERALD, 2, 8, 10), new Gift(Items.GOLD_INGOT, 3, 8, 10),
		new Gift(Items.IRON_INGOT, 4, 12, 12), new Gift(Items.COOKIE, 8, 24, 14), new Gift(Items.CAKE, 1, 1, 6),
		new Gift(Items.GOLDEN_APPLE, 1, 3, 6), new Gift(Items.ENCHANTED_GOLDEN_APPLE, 1, 1, 1), new Gift(Items.FIREWORK_ROCKET, 8, 24, 10),
		new Gift(Items.MUSIC_DISC_CAT, 1, 1, 2), new Gift(JollyRegistry.FESTIVE_DISC, 1, 1, 6), new Gift(Items.NAME_TAG, 1, 2, 4), new Gift(Items.TOTEM_OF_UNDYING, 1, 1, 1),
		new Gift(Items.EXPERIENCE_BOTTLE, 4, 12, 8), new Gift(Items.SNOWBALL, 16, 16, 6), new Gift(Items.SPYGLASS, 1, 1, 3),
		new Gift(Items.PUMPKIN_PIE, 4, 8, 6), new Gift(Items.NETHERITE_SCRAP, 1, 2, 2), new Gift(Items.ELYTRA, 1, 1, 1),
		new Gift(Items.COAL, 1, 3, 5), // naughty list
	};

	public static ItemStack rollGift(RandomSource r) {
		int total = 0;
		for (Gift g : GIFTS) total += g.weight;
		int roll = r.nextInt(total);
		for (Gift g : GIFTS) {
			if ((roll -= g.weight) < 0) return new ItemStack(g.item, g.min + r.nextInt(g.max - g.min + 1));
		}
		return new ItemStack(Items.COOKIE, 12);
	}

	/** What is in the present of the one who comes instead of Santa. */
	public static ItemStack rareGift(RandomSource r) {
		return switch (r.nextInt(5)) {
			case 0 -> new ItemStack(Items.TOTEM_OF_UNDYING);
			case 1 -> new ItemStack(Items.ENCHANTED_GOLDEN_APPLE);
			case 2 -> new ItemStack(Items.NETHERITE_INGOT);
			case 3 -> new ItemStack(Items.DIAMOND, 8);
			default -> new ItemStack(Items.TRIDENT);
		};
	}

	public static void notifyPhone(ServerPlayer p, String app, String title, String body) {
		if (ServerPlayNetworking.canSend(p, Net.NotifyS2C.TYPE)) ServerPlayNetworking.send(p, new Net.NotifyS2C(app, title, body));
	}

	// ------------------------------------------------------------ ticking

	private static void tick(MinecraftServer server) {
		ServerLevel overworld = server.overworld();
		int t = server.getTickCount();
		tickSanta(server, overworld);
		if (t % 10 != 0) return;
		decorateAroundPlayers(overworld);
		thawAroundPlayers(overworld);
	}

	/** Older versions made it snow in every land: takes that snow away, nearest land first. */
	private static void thawAroundPlayers(ServerLevel level) {
		int budget = 8;
		for (ServerPlayer p : level.players())
			for (ChunkPos at : (Iterable<ChunkPos>) ChunkPos.rangeClosed(p.chunkPosition(), 12).sorted(java.util.Comparator.comparingInt(p.chunkPosition()::distanceSquared))::iterator) {
				if (budget == 0) return;
				LevelChunk chunk = level.getChunkSource().getChunkNow(at.x(), at.z());
				if (chunk == null || Boolean.TRUE.equals(chunk.getAttached(THAWED))) continue;
				thaw(level, chunk);
				budget--;
			}
	}

	/** Removes snow under the open sky, and ice on lakes, where the land is too warm for it. */
	public static void thaw(ServerLevel level, LevelChunk chunk) {
		chunk.setAttached(THAWED, true);
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				BlockPos top = chunk.getPos().getBlockAt(x, chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z);
				if (!level.getBiome(top).value().warmEnoughToRain(top, level.getSeaLevel())) continue;
				for (BlockPos pos : new BlockPos[] {top.above(), top})
					if (chunk.getBlockState(pos).is(Blocks.SNOW)) level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
				if (chunk.getBlockState(top).is(Blocks.ICE) && chunk.getBlockState(top.below()).is(Blocks.WATER)) level.setBlock(top, Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS);
			}
		}
	}

	private static void decorateAroundPlayers(ServerLevel level) {
		int budget = 2;
		for (ServerPlayer p : level.players()) {
			int cx = p.chunkPosition().x(), cz = p.chunkPosition().z();
			for (int r = 0; r <= 5 && budget > 0; r++) {
				for (int dx = -r; dx <= r && budget > 0; dx++) {
					for (int dz = -r; dz <= r && budget > 0; dz++) {
						if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
						LevelChunk chunk = level.getChunkSource().getChunkNow(cx + dx, cz + dz);
						if (chunk == null || Boolean.TRUE.equals(chunk.getAttached(DECORATED))) continue;
						decorate(level, chunk, false);
						budget--;
					}
				}
			}
		}
	}

	/** Strings lights on the outside of tree canopies. */
	public static void decorate(ServerLevel level, LevelChunk chunk, boolean force) {
		chunk.setAttached(DECORATED, true);
		RandomSource r = RandomSource.create(chunk.getPos().pack() ^ 0x5EEDL);
		int baseX = chunk.getPos().getMinBlockX(), baseZ = chunk.getPos().getMinBlockZ();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				int top = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
				int ground = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
				if (!JollyMod.config.christmasLights) continue;
				for (int y = ground; y <= top; y++) {
					pos.set(baseX + x, y, baseZ + z);
					if (!chunk.getBlockState(pos).is(BlockTags.LEAVES)) continue;
					for (Direction side : LIGHT_SIDES) {
						if (r.nextDouble() >= JollyMod.config.lightDensity) continue;
						BlockPos at = pos.relative(side);
						if (!dev.jolly.entity.JabbaTrips.ready(level, at.getX(), at.getZ()) || !level.getBlockState(at).isAir()) continue;
						BlockState lights = JollyRegistry.CHRISTMAS_LIGHTS.defaultBlockState()
							.setValue(ChristmasLightsBlock.ATTACH, side.getOpposite())
							.setValue(ChristmasLightsBlock.STYLE, r.nextInt(4));
						level.setBlock(at, lights, Block.UPDATE_CLIENTS);
					}
				}
			}
		}
	}

	// ------------------------------------------------------------ Santa

	private static boolean isChristmasEve() {
		LocalDate d = LocalDate.now();
		return d.getMonth() == Month.DECEMBER && (d.getDayOfMonth() == 24 || d.getDayOfMonth() == 25);
	}

	private static void tickSanta(MinecraftServer server, ServerLevel overworld) {
		sleighs.removeIf(s -> s.isRemoved());
		if (santaState == 2) {
			if (sleighs.isEmpty()) santaState = 0;
			else {
				santaX = (int) sleighs.get(0).getX();
				santaZ = (int) sleighs.get(0).getZ();
			}
			return;
		}
		if (overworld.dimensionType().hasFixedTime()) return;
		long clock = overworld.getOverworldClockTime();
		long night = clock / 24000L, timeOfDay = clock % 24000L;
		if (timeOfDay >= 12500 && timeOfDay < 23000 && plannedNight != night) {
			plannedNight = night;
			boolean coming = isChristmasEve() || overworld.getRandom().nextDouble() < JollyMod.config.santaChancePerNight;
			santaState = coming ? 1 : 0;
			visitTime = 16000 + overworld.getRandom().nextInt(4000);
			if (coming) {
				for (ServerPlayer p : server.getPlayerList().getPlayers()) {
					notifyPhone(p, "Santa Tracker", "Santa is coming tonight!", "Stay outside around midnight and watch the sky 🎅");
				}
			}
		}
		if (santaState != 1) return;
		if (timeOfDay >= visitTime && timeOfDay < 23000) {
			launchSanta(server);
		} else if (timeOfDay < 12000 && plannedNight != night) {
			// everyone slept through the night: Santa came while you were sleeping
			santaState = 0;
			for (ServerPlayer p : server.getPlayerList().getPlayers()) if (!Visits.came(p, plannedNight)) leavePresentsBySide(p);
		}
	}

	private static void leavePresentsBySide(ServerPlayer p) {
		ServerLevel level = (ServerLevel) p.level();
		RandomSource r = level.getRandom();
		int placed = 0;
		for (int i = 0; i < 30 && placed < JollyMod.config.presentsPerPlayer; i++) {
			BlockPos at = p.blockPosition().offset(r.nextInt(5) - 2, 0, r.nextInt(5) - 2);
			at = level.getBlockState(at).canBeReplaced() && !level.getBlockState(at.below()).canBeReplaced() ? at : null;
			if (at == null || at.equals(p.blockPosition())) continue;
			Block present = switch (r.nextInt(3)) {
				case 0 -> JollyRegistry.RED_PRESENT;
				case 1 -> JollyRegistry.GREEN_PRESENT;
				default -> JollyRegistry.BLUE_PRESENT;
			};
			level.setBlockAndUpdate(at, present.defaultBlockState());
			placed++;
		}
		if (placed > 0) {
			p.sendSystemMessage(Component.literal("🎅 Santa visited while you were sleeping and left " + placed + " presents next to you!")
				.withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
			level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.NEUTRAL, 1F, 1.2F);
		}
	}

	/** One sleigh per group of nearby players, flying straight over them. */
	public static void launchSanta(MinecraftServer server) {
		List<ServerPlayer> served = new ArrayList<>();
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			if (p.isSpectator() || served.stream().anyMatch(o -> o.level() == p.level() && o.distanceToSqr(p) < 40 * 40)) continue;
			served.add(p);
			ServerLevel level = (ServerLevel) p.level();
			double angle = level.getRandom().nextDouble() * Math.PI * 2;
			Vec3 dir = new Vec3(Math.cos(angle), 0, Math.sin(angle));
			int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING, p.getBlockX(), p.getBlockZ());
			double y = Math.min(Math.max(p.getY(), surface) + 22, level.getMaxY() - 4);
			// start inside loaded, ticking chunks, or the sleigh would sit frozen out of reach
			double away = Math.clamp((Math.min(server.getPlayerList().getViewDistance(), server.getPlayerList().getSimulationDistance()) - 1) * 16.0 - 8, 32, 110);
			Vec3 start = new Vec3(p.getX(), y, p.getZ()).subtract(dir.scale(away));
			SantaSleigh sleigh = JollyRegistry.SANTA_SLEIGH.create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
			if (sleigh == null) continue;
			sleigh.launch(start, dir);
			level.addFreshEntity(sleigh);
			sleighs.add(sleigh);
			notifyPhone(p, "Santa Tracker", "Santa is overhead!", "Look up! 🦌🛷");
		}
		if (!sleighs.isEmpty()) {
			santaState = 2;
			server.getPlayerList().broadcastSystemMessage(Component.literal("🔔 You hear sleigh bells in the distance...")
				.withStyle(ChatFormatting.GOLD, ChatFormatting.ITALIC), false);
		}
	}

	static boolean isOverworld(Level level) {
		return level.dimension() == Level.OVERWORLD;
	}
}
