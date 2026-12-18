package dev.jolly.entity;

import dev.jolly.JollyRegistry;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * A harmless joke: a huge bomb drifts down out of the sky, then a big flash, boom and mushroom cloud.
 * Nobody is hurt. The plain version breaks nothing; the crater version blows a hole that {@link Crater}
 * copies first and puts back exactly a few seconds later. One at a time per server.
 */
public class Nuke extends Entity {
	/** -1 while falling, else the age (ticks) when it landed. */
	private static final EntityDataAccessor<Integer> LANDED_AT = SynchedEntityData.defineId(Nuke.class, EntityDataSerializers.INT);
	public static final double FALL_SPEED = 0.3, START_HEIGHT = 140;
	private static final int CLOUD_TICKS = 260;
	private static @Nullable Nuke active;
	private int groundY;
	private boolean crater;

	public Nuke(EntityType<? extends Nuke> type, Level level) {
		super(type, level);
		noPhysics = true;
	}

	public static void init() {
		Crater.init();
		CommandRegistrationCallback.EVENT.register((d, ctx, env) -> {
			d.register(Commands.literal("nukeworld").executes(c -> launch(c.getSource().getPlayerOrException(), false)));
			// the big one: blows a real crater that puts itself back after a few seconds
			d.register(Commands.literal("nukeworldxtroll").executes(c -> launch(c.getSource().getPlayerOrException(), true)));
		});
	}

	private static int launch(ServerPlayer p, boolean crater) {
		{
			if ((active != null && !active.isRemoved()) || Crater.busy()) {
				p.sendSystemMessage(Component.literal("☢ A nuke is already on its way. Wait for it to land."));
				return 0;
			}
			ServerLevel level = p.level();
			Vec3 at = p.position(); // straight above whoever called it
			Nuke nuke = JollyRegistry.NUKE.create(level, EntitySpawnReason.COMMAND);
			if (nuke == null) return 0;
			nuke.crater = crater;
			nuke.groundY = level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(at.x), (int) Math.floor(at.z));
			nuke.snapTo(at.x, Math.min(level.getMaxY() - 2, nuke.groundY + START_HEIGHT), at.z, p.getYRot(), 0);
			level.addFreshEntity(nuke);
			active = nuke;
			level.getServer().getPlayerList().broadcastSystemMessage(Component.literal("☢ " + p.getGameProfile().name()
				+ " launched a nuke! Look up!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), false);
			level.playSound(null, nuke.getX(), nuke.getY(), nuke.getZ(), SoundEvents.WITHER_SPAWN, SoundSource.WEATHER, 30F, 0.6F);
			return 1;
		}
	}

	public boolean landed() {
		return entityData.get(LANDED_AT) >= 0;
	}

	/** Ticks since it landed, or -1 while falling. */
	public int sinceLanding() {
		return landed() ? tickCount - entityData.get(LANDED_AT) : -1;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		builder.define(LANDED_AT, -1);
	}

	@Override
	public void tick() {
		super.tick();
		if (!landed()) {
			setPos(getX(), getY() - FALL_SPEED, getZ());
			if (!(level() instanceof ServerLevel level)) return;
			if (tickCount % 20 == 0) level.playSound(null, getX(), getY(), getZ(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.WEATHER, 12F, 0.5F);
			if (getY() <= groundY) {
				setPos(getX(), groundY, getZ());
				entityData.set(LANDED_AT, tickCount);
				boom(level);
			}
			return;
		}
		if (!(level() instanceof ServerLevel level)) return;
		int t = sinceLanding();
		cloud(level, t);
		if (t > CLOUD_TICKS) discard();
	}

	private void boom(ServerLevel level) {
		double x = getX(), y = getY(), z = getZ();
		boolean hole = crater && Crater.blast(level, blockPosition());
		level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, true, true, x, y + 2, z, 30, 8, 4, 8, 0);
		level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, true, true, x, y + 2, z, 60, 18, 3, 18, 0);
		level.playSound(null, x, y, z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.WEATHER, 40F, 0.5F);
		level.playSound(null, x, y, z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER, 40F, 0.6F);
		level.playSound(null, x, y, z, SoundEvents.DRAGON_FIREBALL_EXPLODE, SoundSource.WEATHER, 40F, 0.5F);
		for (ServerPlayer p : level.players()) {
			if (p.distanceToSqr(x, y, z) > 400 * 400) continue;
			p.connection.send(new ClientboundSetTitlesAnimationPacket(0, 50, 20));
			p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(hole ? "(relax, it all comes back in 5 seconds)" : "(relax, nothing was destroyed)").withStyle(ChatFormatting.GRAY)));
			p.connection.send(new ClientboundSetTitleTextPacket(Component.literal("☢ BOOM ☢").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)));
		}
	}

	/** The mushroom cloud: a rising stem, a widening fireball cap and a shock ring along the ground. */
	private void cloud(ServerLevel level, int t) {
		double x = getX(), y = getY(), z = getZ();
		double top = Math.min(70, 8 + t * 0.6), capR = Math.min(30, 6 + t * 0.25);
		if (t < 40) {
			double ring = t * 2.5;
			for (int i = 0; i < 48; i++) {
				double a = i * Math.PI * 2 / 48;
				level.sendParticles(ParticleTypes.CLOUD, true, true, x + Math.cos(a) * ring, y + 1, z + Math.sin(a) * ring, 1, 0.5, 0.2, 0.5, 0.02);
			}
		}
		if (t % 2 == 0) {
			// big billboard particles: the small ones vanish to specks from a distance
			level.sendParticles(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, true, true, x, y + top * 0.5, z, 20, 3.5, top * 0.3, 3.5, 0.01);
			level.sendParticles(ParticleTypes.CAMPFIRE_SIGNAL_SMOKE, true, true, x, y + top, z, 45, capR * 0.6, 5, capR * 0.6, 0.01);
			if (t < 100) level.sendParticles(ParticleTypes.EXPLOSION, true, true, x, y + top - 2, z, 12, capR * 0.5, 4, capR * 0.5, 0);
			if (t < 50) level.sendParticles(ParticleTypes.EXPLOSION, true, true, x, y + top * 0.4, z, 8, 3, top * 0.3, 3, 0);
			if (t < 60) level.sendParticles(ParticleTypes.LAVA, true, true, x, y + 2, z, 10, 6, 1, 6, 0);
		}
		if (t % 30 == 0 && t < 150) level.playSound(null, x, y, z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.WEATHER, 20F, 0.3F);
	}

	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		return false;
	}

	@Override
	public boolean shouldBeSaved() {
		return false; // a restart simply ends the show
	}

	@Override
	public boolean shouldRenderAtSqrDistance(double distance) {
		return distance < 512 * 512;
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {}
}
