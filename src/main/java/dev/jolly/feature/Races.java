package dev.jolly.feature;

import dev.jolly.JollyRegistry;
import dev.jolly.entity.JabbaWorker;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Jabba races, called with the phone's app of that name: a track is put up on flat land nearby (PopUp, which takes it away again),
 * five Jabbas crawl to the posts and back, and everybody can bet any ore on them. Each has a form of its own that decides
 * how good its chances are; the odds come from running the race a few hundred times beforehand, less a tenth for the bookie.
 */
public final class Races {
	private Races() {}

	public static final int REFRESH = 0, CALL = 1, BET = 2, START = 3;
	public static final int NONE = 0, BETTING = 1, RUNNING = 2, OVER = 3;
	public static final int[] COLOURS = {0xE23B3B, 0x3B7BE2, 0xF2C230, 0x4CB84C, 0xFF5FB8};
	private static final DyeColor[] DYES = {DyeColor.RED, DyeColor.BLUE, DyeColor.YELLOW, DyeColor.LIME, DyeColor.PINK};
	private static final String[] NAMES = {"Slimy Pete", "Big Slurp", "Turbo Tail", "Lady Goo", "Sir Splat", "Old Drooly", "Puddle", "Gloop", "Miss Mucus", "Snot Rocket"};
	/** What the five wear (Jabba.outfit), so they can be told apart. */
	private static final int[] OUTFITS = {1, 4, 2, 5, 6};
	/** The start and the posts along the track (x from its corner), where the first lane is, and how far they crawl: there and back over the line. */
	private static final int START_X = -4, POST_X = 18, LINE_X = -2, LANE_Z = 3;
	private static final double WAY = (POST_X - START_X) + (POST_X - LINE_X);
	/** Blocks a second of a Jabba in ordinary form, and the most one may bet. */
	private static final double SPEED = 3.1;
	public static final int MOST = 64;

	private record Bet(int runner, Item ore, int amount) {}

	private static final class Race {
		final ServerLevel level;
		final BlockPos corner;
		final List<JabbaWorker> jabbas = new ArrayList<>();
		final String[] names = new String[5];
		final double[] odds = new double[5], run = new double[5], done = new double[5];
		double[][] plan;
		int phase = BETTING, winner, alone;
		/** When the race starts, started or was over. */
		long at;
		boolean called;
		final Map<UUID, Bet> bets = new HashMap<>();
		/** What a player's last bet came to. */
		final Map<UUID, String> news = new HashMap<>();

		Race(ServerLevel level, BlockPos corner) {
			this.level = level;
			this.corner = corner;
		}

		BlockPos middle() {
			return corner.offset(7, 0, 8);
		}
	}

	private static final List<Race> races = new ArrayList<>();

	public static void init() {
		ServerPlayNetworking.registerGlobalReceiver(Net.RaceC2S.TYPE, (p, c) -> act(c.player(), p));
		ServerTickEvents.END_SERVER_TICK.register(server -> races.removeIf(Races::tick));
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> races.forEach(r -> refund(r, handler.player)));
		ServerLifecycleEvents.SERVER_STOPPING.register(s -> {
			for (Race r : races) s.getPlayerList().getPlayers().forEach(p -> refund(r, p));
			races.clear();
		});
	}

	// ---------- the odds ----------

	/** How fast one goes in each second of a race: mostly steady, now and then a sprint, or a stop for a snack. */
	private static double[] plan(double form, RandomSource random) {
		double[] out = new double[60];
		for (int i = 0; i < out.length; i++) {
			double r = random.nextDouble();
			out[i] = SPEED * form * (r < 0.05 ? 0.08 : r < 0.12 ? 1.9 : 0.65 + random.nextDouble() * 0.7);
		}
		return out;
	}

	/** After how many seconds a plan gets to the finish. */
	private static double finish(double[] plan) {
		double at = 0;
		for (int i = 0; i < plan.length; i++) {
			if (at + plan[i] >= WAY) return i + (WAY - at) / plan[i];
			at += plan[i];
		}
		return plan.length + (WAY - at);
	}

	private static int best(double[] times) {
		int best = 0;
		for (int i = 1; i < times.length; i++) if (times[i] < times[best]) best = i;
		return best;
	}

	/** What a bet on each pays, for one: a tenth less than fair. */
	static double[] odds(double[] form, RandomSource random) {
		int[] wins = new int[form.length];
		int runs = 600;
		for (int n = 0; n < runs; n++) {
			double[] times = new double[form.length];
			for (int i = 0; i < form.length; i++) times[i] = finish(plan(form[i], random));
			wins[best(times)]++;
		}
		double[] out = new double[form.length];
		for (int i = 0; i < form.length; i++) out[i] = Math.clamp(Math.floor(9.0 * runs / Math.max(1, wins[i])) / 10, 1.2, 15);
		return out;
	}

	// ---------- the app ----------

	/** The race a player can see on the phone: the nearest one within reach. */
	private static @Nullable Race near(ServerPlayer p) {
		return races.stream().filter(r -> r.level == p.level() && r.middle().closerToCenterThan(p.position(), 220)).min(java.util.Comparator.comparingDouble(r -> r.middle().distToCenterSqr(p.position()))).orElse(null);
	}

	private static void act(ServerPlayer p, Net.RaceC2S a) {
		Race r = near(p);
		if (a.action() == CALL && r == null) {
			BlockPos at = PopUp.find(p.level(), p.blockPosition());
			if (at == null) Christmas.notifyPhone(p, "Jabba Races", "No room for a track", "The Jabbas need flat, open, untouched land. Try somewhere else.");
			else {
				PopUp.build(p.level(), at, Races::track);
				r = new Race(p.level(), at);
				line(r);
				races.add(r);
				Christmas.notifyPhone(p, "Jabba Races", "The Jabbas are here", "The track is " + CityLife.way(p, r.middle(), -1) + " away. Follow the arrow in the app.");
			}
		} else if (a.action() == BET && r != null && r.phase == BETTING && !r.called && a.runner() >= 0 && a.runner() < 5 && a.amount() > 0 && a.amount() <= MOST) {
			Item ore = Ores.of(a.ore());
			if (ore != null) {
				refund(r, p); // a new bet takes the old one's place
				if (Ores.take(p, ore, a.amount())) {
					r.bets.put(p.getUUID(), new Bet(a.runner(), ore, a.amount()));
					CityLife.sound(p, JollyRegistry.fx("order_ding"));
				}
			}
		} else if (a.action() == START && r != null && r.phase == BETTING && !r.called && r.middle().closerToCenterThan(p.position(), 45)) {
			r.called = true;
			r.at = r.level.getGameTime() + 80;
		}
		show(p, false);
	}

	private static void refund(Race r, ServerPlayer p) {
		Bet bet = r.phase == BETTING || r.phase == RUNNING ? r.bets.remove(p.getUUID()) : null;
		if (bet != null) Ores.give(p, bet.ore, bet.amount);
	}

	public static void show(ServerPlayer p, boolean open) {
		if (!ServerPlayNetworking.canSend(p, Net.RaceS2C.TYPE)) return;
		Race r = near(p);
		if (r == null) {
			ServerPlayNetworking.send(p, new Net.RaceS2C(NONE, 0, 0, List.of(), -1, "", 0, "", open));
			return;
		}
		List<Net.Racer> racers = new ArrayList<>();
		for (int i = 0; i < 5; i++) racers.add(new Net.Racer(r.names[i], (int) Math.round(r.odds[i] * 10), (int) Math.min(100, r.run[i] * 100 / WAY)));
		Bet bet = r.bets.get(p.getUUID());
		ServerPlayNetworking.send(p, new Net.RaceS2C(r.called ? RUNNING : r.phase, r.middle().getX(), r.middle().getZ(), racers, bet == null ? -1 : bet.runner, bet == null ? "" : Ores.id(bet.ore), bet == null ? 0 : bet.amount, r.news.getOrDefault(p.getUUID(), ""), open));
	}

	// ---------- a race ----------

	/** Five Jabbas at the start with new names, forms and odds. */
	private static void line(Race r) {
		RandomSource random = r.level.getRandom();
		List<String> names = new ArrayList<>(List.of(NAMES));
		double[] form = new double[5];
		r.plan = new double[5][];
		for (int i = 0; i < 5; i++) {
			form[i] = 0.9 + random.nextDouble() * 0.2;
			r.names[i] = names.remove(random.nextInt(names.size()));
			r.plan[i] = plan(form[i], random);
			r.done[i] = finish(r.plan[i]);
			r.run[i] = 0;
		}
		System.arraycopy(odds(form, random), 0, r.odds, 0, 5);
		r.winner = best(r.done);
		r.phase = BETTING;
		r.called = false;
		r.bets.clear();
		for (JabbaWorker j : r.jabbas) j.discard();
		r.jabbas.clear();
		for (int i = 0; i < 5; i++) {
			JabbaWorker j = JabbaWorker.hire(r.level, JabbaWorker.Role.RACER, r.corner.offset(START_X, 0, LANE_Z + i * 2), BlockPos.ZERO, 0, -90);
			if (j == null) continue;
			j.setNoAi(true); // the race moves them
			j.setOutfit(OUTFITS[i]);
			j.setCustomName(Component.literal(r.names[i]).withColor(COLOURS[i]));
			j.setCustomNameVisible(true);
			r.jabbas.add(j);
			put(r, i);
		}
		gates(r, false);
	}

	private static void gates(Race r, boolean open) {
		for (int i = 0; i < 5; i++) r.level.setBlock(r.corner.offset(LINE_X, 0, LANE_Z + i * 2), open ? Blocks.AIR.defaultBlockState() : Blocks.BIRCH_FENCE_GATE.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.EAST), 2);
	}

	/** Puts one where it has got to: out to the posts, round, and back. */
	private static void put(Race r, int i) {
		double out = POST_X - START_X, run = r.run[i], x = run < out ? run : 2 * out - run;
		float yaw = run < out - 0.5 ? -90 : run > out + 0.5 ? 90 : (float) (-90 + (run - out + 0.5) * 180);
		JabbaWorker j = r.jabbas.get(i);
		j.snapTo(r.corner.getX() + START_X + 0.5 + x, r.corner.getY(), r.corner.getZ() + LANE_Z + i * 2 + 0.5, yaw, 0);
		j.setYHeadRot(yaw);
		j.setYBodyRot(yaw);
	}

	/** True once nobody watches any more: the track may go. */
	private static boolean tick(Race r) {
		long now = r.level.getGameTime();
		List<ServerPlayer> here = r.level.players().stream().filter(p -> r.middle().closerToCenterThan(p.position(), 60)).toList();
		if (now % 20 == 0) {
			r.alone = r.level.players().stream().anyMatch(p -> r.middle().closerToCenterThan(p.position(), 160)) ? 0 : r.alone + 1;
			if (r.alone > 45 || r.jabbas.size() < 5 || r.jabbas.stream().anyMatch(j -> j.isRemoved() && here.size() > 0)) {
				for (UUID id : List.copyOf(r.bets.keySet())) if (r.level.getServer().getPlayerList().getPlayer(id) instanceof ServerPlayer p) refund(r, p);
				r.jabbas.forEach(j -> j.discard());
				PopUp.release(r.corner);
				return true;
			}
		}
		switch (r.phase) {
			case BETTING -> {
				if (!r.called) return false;
				long left = r.at - now;
				if (left > 0) {
					if (left % 20 == 0) for (ServerPlayer p : here) {
						p.sendOverlayMessage(Component.literal(left > 60 ? "On your marks" : left / 20 + "").withColor(0xFFE14D));
						p.level().playSound(null, r.middle(), SoundEvents.NOTE_BLOCK_HAT.value(), SoundSource.NEUTRAL, 2, 1);
					}
					return false;
				}
				r.phase = RUNNING;
				r.at = now;
				gates(r, true);
				r.level.playSound(null, r.middle(), JollyRegistry.fx("race_horn"), SoundSource.NEUTRAL, 3, 1);
				r.level.playSound(null, r.middle(), JollyRegistry.fx("race_cheer"), SoundSource.NEUTRAL, 2, 1);
			}
			case RUNNING -> run(r, now, here);
			default -> {
				if (now > r.at + 20 * 12) {
					line(r);
					r.news.clear();
				}
			}
		}
		return false;
	}

	private static void run(Race r, long now, List<ServerPlayer> here) {
		int t = (int) (now - r.at);
		boolean all = true;
		for (int i = 0; i < 5; i++) {
			double v = r.plan[i][Math.min(t / 20, r.plan[i].length - 1)];
			r.run[i] = Math.min(WAY + 1.6, r.run[i] + v / 20);
			all &= r.run[i] >= WAY;
			put(r, i);
			if (r.run[i] >= WAY || t % 4 != 0) continue;
			var j = r.jabbas.get(i);
			if (v < SPEED * 0.2) { // a snack
				r.level.sendParticles(new net.minecraft.core.particles.ItemParticleOption(ParticleTypes.ITEM, JollyRegistry.GREEN_APPLE), j.getX(), j.getY() + 1.2, j.getZ(), 4, 0.15, 0.1, 0.15, 0.04);
				if (t % 8 == 0) j.playSound(SoundEvents.GENERIC_EAT.value(), 0.8F, 0.8F);
			} else if (v > SPEED * 1.6) r.level.sendParticles(ParticleTypes.ITEM_SLIME, j.getX(), j.getY() + 0.2, j.getZ(), 6, 0.3, 0.1, 0.3, 0.1);
		}
		if (t % 10 == 0) {
			MutableComponent board = Component.empty();
			List<Integer> order = new ArrayList<>(List.of(0, 1, 2, 3, 4));
			order.sort((a, b) -> Double.compare(r.run[b], r.run[a]));
			for (int n = 0; n < 5; n++) board.append(Component.literal((n > 0 ? "   " : "") + (n + 1) + " " + r.names[order.get(n)]).withColor(COLOURS[order.get(n)]));
			here.forEach(p -> p.sendOverlayMessage(board));
		}
		if (r.run[r.winner] >= WAY && !r.news.containsKey(NOBODY)) win(r, here);
		if (all) {
			r.phase = OVER;
			r.at = now;
			r.news.remove(NOBODY);
			r.bets.clear();
		}
	}

	/** Its key in a race's news says that the winner is in already. */
	private static final UUID NOBODY = new UUID(0, 0);

	private static void win(Race r, List<ServerPlayer> here) {
		r.news.put(NOBODY, "");
		var j = r.jabbas.get(r.winner);
		r.level.sendParticles(ParticleTypes.FIREWORK, j.getX(), j.getY() + 1.5, j.getZ(), 60, 0.5, 0.6, 0.5, 0.15);
		r.level.playSound(null, r.middle(), JollyRegistry.fx("race_cheer"), SoundSource.NEUTRAL, 3, 1.05F);
		for (ServerPlayer p : here) {
			p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket(5, 40, 15));
			p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket(Component.literal("wins the race!")));
			p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket(Component.literal(r.names[r.winner]).withColor(COLOURS[r.winner])));
		}
		r.bets.forEach((id, bet) -> {
			ServerPlayer p = r.level.getServer().getPlayerList().getPlayer(id);
			if (p == null) return;
			boolean won = bet.runner == r.winner;
			int pay = (int) Math.floor(bet.amount * r.odds[bet.runner] + 1e-6);
			if (won) Ores.give(p, bet.ore, pay);
			String news = won ? "You won " + Ores.text(bet.ore, pay) + "!" : "You lost " + Ores.text(bet.ore, bet.amount) + ".";
			r.news.put(id, news);
			Christmas.notifyPhone(p, "Jabba Races", r.names[r.winner] + " wins", news);
		});
	}

	// ---------- the track ----------

	/** Everything from its corner: five lanes of two blocks, the line with an arch over it, posts to turn at, and a stand. */
	private static void track(ServerLevel level, BlockPos corner) {
		var set = new Object() {
			void block(int x, int y, int z, BlockState s) {
				level.setBlock(corner.offset(x, y, z), s, 2);
			}
		};
		BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState(), fence = Blocks.BIRCH_FENCE.defaultBlockState(), black = Blocks.CONCRETE.pick(DyeColor.BLACK).defaultBlockState(), white = Blocks.CONCRETE.pick(DyeColor.WHITE).defaultBlockState();
		int first = LANE_Z - 1, last = LANE_Z + 9;
		for (int x = -6; x <= 20; x++) for (int z = -1; z <= 24; z++) {
			boolean lane = z >= first && z <= last;
			set.block(x, -1, z, !lane ? grass : x == LINE_X || x == LINE_X + 1 ? (x + z) % 2 == 0 ? black : white : ((z - first) / 2) % 2 == 0 ? Blocks.PACKED_MUD.defaultBlockState() : Blocks.CONCRETE_POWDER.pick(DyeColor.BROWN).defaultBlockState());
			for (int y = -2; y >= -8 && level.getBlockState(corner.offset(x, y, z)).canBeReplaced(); y--) set.block(x, y, z, Blocks.DIRT.defaultBlockState());
		}
		for (int x = -6; x <= 20; x++) for (int z : new int[] {first - 1, last + 1}) set.block(x, 0, z, fence.setValue(net.minecraft.world.level.block.CrossCollisionBlock.EAST, x < 20).setValue(net.minecraft.world.level.block.CrossCollisionBlock.WEST, x > -6));
		for (int i = 0; i < 5; i++) {
			int z = LANE_Z + i * 2;
			BlockState wool = Blocks.WOOL.pick(DYES[i]).defaultBlockState();
			set.block(START_X, -1, z, wool);
			set.block(START_X - 1, -1, z, wool);
			set.block(POST_X + 2, 0, z, wool); // the post
			set.block(POST_X + 2, 1, z, Blocks.LANTERN.defaultBlockState());
			set.block(LINE_X, 5, z, wool);
			set.block(LINE_X, 4, z, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
			if (i < 4) set.block(LINE_X, 5, z + 1, white);
		}
		for (int z : new int[] {first - 1, last + 1}) for (int y = 0; y <= 5; y++) set.block(LINE_X, y, z, y % 2 == 0 ? white : black);
		for (int z : new int[] {first, last}) set.block(LINE_X, 5, z, white);
		// the stand: three rows that look at the track
		for (int row = 0; row < 3; row++) for (int x = 1; x <= 15; x++) {
			for (int y = 0; y < row; y++) set.block(x, y, 16 + row, Blocks.SPRUCE_PLANKS.defaultBlockState());
			set.block(x, row, 16 + row, Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH));
		}
		for (int x : new int[] {0, 16}) for (int y = 0; y < 4; y++) set.block(x, y, 18, y == 3 ? Blocks.LANTERN.defaultBlockState() : Blocks.SPRUCE_FENCE.defaultBlockState());
		// the bookie at his desk
		set.block(-2, 0, 17, Blocks.BARREL.defaultBlockState());
		set.block(-3, 0, 17, Blocks.BARREL.defaultBlockState());
		set.block(-2, 1, 17, Blocks.DYED_CANDLE.pick(DyeColor.YELLOW).defaultBlockState().setValue(net.minecraft.world.level.block.CandleBlock.LIT, true));
		JabbaWorker bookie = JabbaWorker.hire(level, JabbaWorker.Role.RACER, corner.offset(-3, 0, 19), BlockPos.ZERO, 0, 180);
		if (bookie != null) {
			bookie.setCustomName(Component.literal("Jabba the Bookie"));
			bookie.setOutfit(6);
		}
	}

	/** For the tests: the corner of the track near a player, and the winner of its next race. */
	public static @Nullable BlockPos trackNear(ServerPlayer p) {
		Race r = near(p);
		return r == null ? null : r.corner;
	}

	public static int winner(ServerPlayer p) {
		return near(p).winner;
	}
}
