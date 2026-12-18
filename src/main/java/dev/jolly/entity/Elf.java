package dev.jolly.entity;

import com.mojang.serialization.Codec;
import dev.jolly.JollyMod;
import dev.jolly.JollyRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.List;

/** Christmas elves that live in villages. Right-click one for a wrapped present, once per player per in-game day. */
public class Elf extends PathfinderMob {
	/** In-game day of the last present this player got from an elf. */
	public static final AttachmentType<Long> LAST_GIFT_DAY = AttachmentRegistry.create(JollyMod.id("elf_gift_day"), b -> b
		.initializer(() -> -1L).persistent(Codec.LONG).copyOnDeath());
	private static final int MAX_PER_VILLAGE = 3, SPAWN_EVERY = 400;

	public Elf(EntityType<? extends Elf> type, Level level) {
		super(type, level);
		setPersistenceRequired();
	}

	public static AttributeSupplier.Builder createAttributes() {
		return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 16).add(Attributes.MOVEMENT_SPEED, 0.32);
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(1, new PanicGoal(this, 1.3));
		goalSelector.addGoal(4, new MoveTowardsRestrictionGoal(this, 0.8));
		goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 8));
		goalSelector.addGoal(6, new WaterAvoidingRandomStrollGoal(this, 0.6));
		goalSelector.addGoal(7, new RandomLookAroundGoal(this));
	}

	@Override
	protected InteractionResult mobInteract(Player player, InteractionHand hand) {
		if (!(player instanceof ServerPlayer sp)) return InteractionResult.SUCCESS;
		long day = level().getOverworldClockTime() / 24000L;
		if (sp.getAttachedOrElse(LAST_GIFT_DAY, -1L) >= day) {
			sp.sendOverlayMessage(Component.translatable("jollymod.elf.no_gift"));
			playSound(JollyRegistry.ELF_AMBIENT, 1, getVoicePitch());
			return InteractionResult.SUCCESS;
		}
		sp.setAttached(LAST_GIFT_DAY, day);
		List<Item> presents = List.of(JollyRegistry.RED_PRESENT_ITEM, JollyRegistry.GREEN_PRESENT_ITEM, JollyRegistry.BLUE_PRESENT_ITEM);
		ItemStack gift = new ItemStack(presents.get(random.nextInt(presents.size())));
		if (!sp.getInventory().add(gift)) spawnAtLocation((ServerLevel) level(), gift);
		sp.sendOverlayMessage(Component.translatable("jollymod.elf.gift"));
		level().playSound(null, this, JollyRegistry.ELF_GIFT, SoundSource.NEUTRAL, 0.8F, 1);
		playSound(JollyRegistry.ELF_LAUGH, 1, getVoicePitch());
		return InteractionResult.SUCCESS;
	}

	@Override
	protected SoundEvent getAmbientSound() {
		return random.nextInt(8) == 0 ? JollyRegistry.ELF_SING : JollyRegistry.ELF_AMBIENT;
	}

	@Override
	protected SoundEvent getHurtSound(DamageSource source) {
		return JollyRegistry.ELF_HURT;
	}

	@Override
	protected SoundEvent getDeathSound() {
		return JollyRegistry.ELF_DEATH;
	}

	/** Every 20 s, villages with a player in them get elves (up to 3), standing next to a villager. */
	public static void init() {
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			if (level.getGameTime() % SPAWN_EVERY != 0 || level.dimension() != Level.OVERWORLD) return;
			for (ServerPlayer p : level.players()) {
				BlockPos at = p.blockPosition();
				if (p.isSpectator() || !level.isVillage(at)) continue;
				var area = p.getBoundingBox().inflate(48, 16, 48);
				if (level.getEntitiesOfClass(Elf.class, area).size() >= MAX_PER_VILLAGE) continue;
				List<Villager> villagers = level.getEntitiesOfClass(Villager.class, area);
				if (villagers.isEmpty()) continue;
				Villager near = villagers.get(level.getRandom().nextInt(villagers.size()));
				Elf elf = JollyRegistry.ELF.create(level, EntitySpawnReason.EVENT);
				if (elf == null) continue;
				elf.snapTo(near.getX(), near.getY(), near.getZ(), level.getRandom().nextFloat() * 360, 0);
				elf.setHomeTo(near.blockPosition(), 32); // stays in the village
				level.addFreshEntity(elf);
			}
		});
	}
}
