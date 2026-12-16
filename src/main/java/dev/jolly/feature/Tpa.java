package dev.jolly.feature;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.jolly.JollyMod;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * /tpa &lt;player&gt;, /tpahere &lt;player&gt;, /tpaccept [player], /tpdeny [player], /tpacancel.
 * Accepted teleports wait 5 seconds (configurable); moving or getting hurt cancels them.
 */
public final class Tpa {
	private Tpa() {}

	/** here = the target is pulled to the requester instead of the other way round. */
	private record Request(UUID from, UUID to, boolean here, long createdTick) {}

	private static final class Pending {
		final UUID mover, destination;
		final Vec3 start;
		final float startHealth;
		int ticksLeft;
		Pending(ServerPlayer mover, ServerPlayer destination, int ticks) {
			this.mover = mover.getUUID();
			this.destination = destination.getUUID();
			this.start = mover.position();
			this.startHealth = mover.getHealth();
			this.ticksLeft = ticks;
		}
	}

	/** Requests keyed by target, then by requester (insertion order = newest last). */
	private static final Map<UUID, LinkedHashMap<UUID, Request>> requests = new HashMap<>();
	private static final Map<UUID, Pending> pending = new HashMap<>();

	public static void init() {
		CommandRegistrationCallback.EVENT.register((d, ctx, sel) -> registerCommands(d));
		ServerTickEvents.END_SERVER_TICK.register(Tpa::tick);
		ServerPlayNetworking.registerGlobalReceiver(Net.TpaC2S.TYPE, (pkt, ctx) -> {
			ServerPlayer p = ctx.player();
			ServerPlayer other = pkt.target().isEmpty() ? null : ctx.server().getPlayerList().getPlayerByName(pkt.target());
			switch (pkt.action()) {
				case Net.TPA, Net.TPA_HERE -> { if (other != null) request(p, other, pkt.action() == Net.TPA_HERE); }
				case Net.TPA_ACCEPT -> accept(p, other);
				case Net.TPA_DENY -> deny(p, other);
				case Net.TPA_CANCEL -> cancel(p);
				default -> {}
			}
		});
		ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> {
			UUID id = h.player.getUUID();
			requests.remove(id);
			requests.values().forEach(m -> m.remove(id));
			pending.remove(id);
		});
	}

	private static void registerCommands(CommandDispatcher<CommandSourceStack> d) {
		d.register(Commands.literal("tpa").then(Commands.argument("player", EntityArgument.player())
			.executes(c -> request(c.getSource().getPlayerOrException(), EntityArgument.getPlayer(c, "player"), false))));
		d.register(Commands.literal("tpahere").then(Commands.argument("player", EntityArgument.player())
			.executes(c -> request(c.getSource().getPlayerOrException(), EntityArgument.getPlayer(c, "player"), true))));
		d.register(Commands.literal("tpaccept").executes(c -> accept(c.getSource().getPlayerOrException(), null))
			.then(Commands.argument("player", EntityArgument.player()).executes(c -> accept(c.getSource().getPlayerOrException(), playerArg(c)))));
		d.register(Commands.literal("tpdeny").executes(c -> deny(c.getSource().getPlayerOrException(), null))
			.then(Commands.argument("player", EntityArgument.player()).executes(c -> deny(c.getSource().getPlayerOrException(), playerArg(c)))));
		d.register(Commands.literal("tpacancel").executes(c -> cancel(c.getSource().getPlayerOrException())));
	}

	private static ServerPlayer playerArg(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
		return EntityArgument.getPlayer(c, "player");
	}

	private static MutableComponent prefix() {
		return Component.literal("[TPA] ").withStyle(ChatFormatting.GOLD);
	}

	private static MutableComponent button(String label, ChatFormatting color, String command, String hover) {
		return Component.literal("[" + label + "]").withStyle(s -> s.withColor(color).withBold(true)
			.withClickEvent(new ClickEvent.RunCommand(command))
			.withHoverEvent(new HoverEvent.ShowText(Component.literal(hover))));
	}

	static int request(ServerPlayer from, ServerPlayer to, boolean here) {
		if (from == to) {
			from.sendSystemMessage(prefix().append(Component.literal("You can't teleport to yourself.").withStyle(ChatFormatting.RED)));
			return 0;
		}
		String fromName = from.getGameProfile().name(), toName = to.getGameProfile().name();
		requests.computeIfAbsent(to.getUUID(), k -> new LinkedHashMap<>())
			.put(from.getUUID(), new Request(from.getUUID(), to.getUUID(), here, from.level().getServer().getTickCount()));
		from.sendSystemMessage(prefix().append("Request sent to " + toName + ". ").append(button("Cancel", ChatFormatting.GRAY, "/tpacancel", "Cancel request")));
		to.sendSystemMessage(prefix().append(Component.literal(fromName).withStyle(ChatFormatting.YELLOW))
			.append(here ? " wants you to teleport to them. " : " wants to teleport to you. ")
			.append(button("Accept", ChatFormatting.GREEN, "/tpaccept " + fromName, "Teleport in " + JollyMod.config.tpaWarmupSeconds + "s"))
			.append(" ")
			.append(button("Decline", ChatFormatting.RED, "/tpdeny " + fromName, "Decline")));
		to.level().playSound(null, to.getX(), to.getY(), to.getZ(), SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.PLAYERS, 1F, 1.5F);
		if (ServerPlayNetworking.canSend(to, Net.TpaPromptS2C.TYPE)) ServerPlayNetworking.send(to, new Net.TpaPromptS2C(fromName, here));
		return 1;
	}

	private static @Nullable Request take(ServerPlayer target, @Nullable ServerPlayer from) {
		LinkedHashMap<UUID, Request> mine = requests.get(target.getUUID());
		if (mine == null || mine.isEmpty()) return null;
		if (from != null) return mine.remove(from.getUUID());
		UUID newest = null;
		for (UUID id : mine.keySet()) newest = id;
		return mine.remove(newest);
	}

	static int accept(ServerPlayer target, @Nullable ServerPlayer from) {
		Request r = take(target, from);
		MinecraftServer server = target.level().getServer();
		ServerPlayer requester = r == null ? null : server.getPlayerList().getPlayer(r.from());
		if (requester == null) {
			target.sendSystemMessage(prefix().append(Component.literal("No pending request.").withStyle(ChatFormatting.RED)));
			return 0;
		}
		ServerPlayer mover = r.here() ? target : requester;
		ServerPlayer dest = r.here() ? requester : target;
		int ticks = Math.max(0, JollyMod.config.tpaWarmupSeconds) * 20;
		pending.put(mover.getUUID(), new Pending(mover, dest, ticks));
		Component wait = Component.literal("Teleporting in " + JollyMod.config.tpaWarmupSeconds + " seconds - don't move!").withStyle(ChatFormatting.AQUA);
		mover.sendSystemMessage(prefix().append(wait));
		(mover == target ? requester : target).sendSystemMessage(prefix().append(target.getGameProfile().name() + " accepted."));
		return 1;
	}

	static int deny(ServerPlayer target, @Nullable ServerPlayer from) {
		Request r = take(target, from);
		if (r == null) {
			target.sendSystemMessage(prefix().append(Component.literal("No pending request.").withStyle(ChatFormatting.RED)));
			return 0;
		}
		target.sendSystemMessage(prefix().append("Request declined."));
		ServerPlayer requester = target.level().getServer().getPlayerList().getPlayer(r.from());
		if (requester != null) requester.sendSystemMessage(prefix().append(Component.literal(target.getGameProfile().name() + " declined your request.").withStyle(ChatFormatting.RED)));
		return 1;
	}

	static int cancel(ServerPlayer from) {
		boolean any = false;
		for (LinkedHashMap<UUID, Request> m : requests.values()) any |= m.remove(from.getUUID()) != null;
		any |= pending.remove(from.getUUID()) != null;
		from.sendSystemMessage(prefix().append(any ? "Cancelled." : "Nothing to cancel."));
		return any ? 1 : 0;
	}

	private static void tick(MinecraftServer server) {
		long now = server.getTickCount();
		long expire = JollyMod.config.tpaExpireSeconds * 20L;
		for (LinkedHashMap<UUID, Request> m : requests.values()) m.values().removeIf(r -> now - r.createdTick() > expire);

		Iterator<Pending> it = pending.values().iterator();
		while (it.hasNext()) {
			Pending p = it.next();
			ServerPlayer mover = server.getPlayerList().getPlayer(p.mover);
			ServerPlayer dest = server.getPlayerList().getPlayer(p.destination);
			if (mover == null || dest == null || !mover.isAlive()) {
				it.remove();
				continue;
			}
			if (mover.position().distanceToSqr(p.start) > 0.6 * 0.6 || mover.getHealth() < p.startHealth) {
				mover.sendSystemMessage(prefix().append(Component.literal("Teleport cancelled - you moved or took damage.").withStyle(ChatFormatting.RED)));
				it.remove();
				continue;
			}
			ServerLevel level = (ServerLevel) mover.level();
			if (p.ticksLeft % 20 == 0 && p.ticksLeft > 0) {
				mover.sendOverlayMessage(Component.literal("✨ Teleporting in " + (p.ticksLeft / 20) + "...").withStyle(ChatFormatting.AQUA));
				level.playSound(null, mover.getX(), mover.getY(), mover.getZ(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 0.8F, 0.8F + (5 - p.ticksLeft / 20) * 0.15F);
			}
			level.sendParticles(ParticleTypes.PORTAL, mover.getX(), mover.getY() + 1, mover.getZ(), 4, 0.4, 0.8, 0.4, 0.2);
			if (--p.ticksLeft <= 0) {
				it.remove();
				ServerLevel destLevel = (ServerLevel) dest.level();
				level.sendParticles(ParticleTypes.REVERSE_PORTAL, mover.getX(), mover.getY() + 1, mover.getZ(), 40, 0.4, 0.8, 0.4, 0.1);
				mover.teleportTo(destLevel, dest.getX(), dest.getY(), dest.getZ(), Set.of(), dest.getYRot(), dest.getXRot(), true);
				destLevel.playSound(null, dest.getX(), dest.getY(), dest.getZ(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1F, 1F);
				mover.sendOverlayMessage(Component.literal("Whoosh! ❄").withStyle(ChatFormatting.GREEN));
			}
		}
	}
}
