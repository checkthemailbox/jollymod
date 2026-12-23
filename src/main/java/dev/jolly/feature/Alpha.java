package dev.jolly.feature;

import dev.jolly.JollyMod;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The world under the void: Minecraft as it was in its Alpha days. The way there is a hole in the bedrock at the bottom of the
 * Overworld: whoever falls through it keeps falling, until there is an old sky around them. There is no hunger and no sprinting,
 * whatever Minecraft got later does nothing ({@link #knows}), food heals at once, wounds don't close by themselves, and swords and bows strike as fast as you click (see the mixins that ask {@link #in}).
 * The way back is Steve (see {@link Guide}).
 */
public final class Alpha {
	private Alpha() {}

	public static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION, JollyMod.id("alpha"));
	public static final ResourceKey<Biome> BIOME = ResourceKey.create(Registries.BIOME, JollyMod.id("alpha"));

	/** Everything of today's Minecraft that was there already. */
	private static final TagKey<Item> KNOWN = TagKey.create(Registries.ITEM, JollyMod.id("alpha"));

	/** How deep under the bedrock the worlds change, how high they come out, and how many chunks around must be there first. */
	private static final int DEEP = 36, SKY = 300, READY = 4;
	/**
	 * Who came through the void, and for how many ticks a fall still can't hurt them. It counts down from their first touch of the ground:
	 * the game knows of that before it does the damage, and somebody who lands in a tree falls once more.
	 */
	private static final Map<UUID, Integer> falling = new HashMap<>();
	private static final int GRACE = 60;

	public static boolean in(Level level) {
		return level != null && level.dimension() == LEVEL;
	}

	/** Whether Minecraft had something in its Alpha days. What this mod adds may come along. */
	public static boolean knows(ItemStack stack) {
		return stack.isEmpty() || stack.is(KNOWN) || !BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().equals("minecraft");
	}

	/** Axes and shovels: they had no use on a block but digging it. */
	public static boolean onlyDigs(ItemStack stack) {
		return stack.is(ItemTags.AXES) || stack.is(ItemTags.SHOVELS);
	}

	/** What enchantments and newer armor and weapons change about somebody, and Alpha did not have. */
	private static final Set<Holder<Attribute>> LATER = Set.of(Attributes.MINING_EFFICIENCY, Attributes.OXYGEN_BONUS, Attributes.WATER_MOVEMENT_EFFICIENCY, Attributes.MOVEMENT_EFFICIENCY, Attributes.SNEAKING_SPEED,
		Attributes.BURNING_TIME, Attributes.EXPLOSION_KNOCKBACK_RESISTANCE, Attributes.ATTACK_KNOCKBACK, Attributes.KNOCKBACK_RESISTANCE, Attributes.ARMOR_TOUGHNESS);

	/** Whether an attribute of a player here is what it is without anything they wear or hold. */
	public static boolean bare(LivingEntity who, Holder<Attribute> attribute) {
		return who instanceof Player && in(who.level()) && (LATER.contains(attribute) || attribute.is(Attributes.ATTACK_DAMAGE) && !knows(who.getMainHandItem()));
	}

	/** Whether the void of a world leads somewhere, instead of killing. */
	public static boolean above(Level level) {
		return level.dimension() == Level.OVERWORLD;
	}

	/** How much of the bedrock at the bottom of the Overworld somebody digs away in a tick: about 15 seconds a block with diamond, as if it were harder obsidian. */
	public static float dig(BlockState state, Player player, BlockPos pos) {
		if (!state.is(Blocks.BEDROCK) || !above(player.level()) || pos.getY() >= player.level().getMinY() + 5) return 0;
		BlockState obsidian = Blocks.OBSIDIAN.defaultBlockState();
		return player.getMainHandItem().is(ItemTags.PICKAXES) && player.hasCorrectToolForDrops(obsidian) ? player.getDestroySpeed(obsidian) / 2400 : 0;
	}

	public static void init() {
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, entity) -> {
			if (state.is(Blocks.BEDROCK) && player instanceof ServerPlayer p && above(level)) prepare(p);
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			for (ServerPlayer p : server.getPlayerList().getPlayers()) tick(p);
		});
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> !source.is(DamageTypeTags.IS_FALL) || !falling.containsKey(entity.getUUID()));
		LootTableEvents.MODIFY_DROPS.register((table, context, drops) -> {
			if (in(context.getLevel())) old(context, drops);
		});
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (in(level) && entity instanceof Mob mob && BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).getNamespace().equals("minecraft")) old(mob);
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(s -> falling.clear());
	}

	/** What something leaves behind, as it was: ore instead of raw metal, feathers from zombies, only saplings from leaves, and nothing that came later. */
	private static void old(LootContext context, List<ItemStack> drops) {
		drops.replaceAll(s -> s.is(Items.RAW_IRON) ? new ItemStack(Items.IRON_ORE) : s.is(Items.RAW_GOLD) ? new ItemStack(Items.GOLD_ORE) : s.is(Items.ROTTEN_FLESH) ? new ItemStack(Items.FEATHER, s.getCount()) : s);
		BlockState block = context.getOptional(LootContextParams.BLOCK_STATE);
		boolean leaves = block != null && block.is(BlockTags.LEAVES);
		drops.removeIf(s -> !knows(s) || leaves && !s.is(Items.OAK_SAPLING));
		for (ItemStack s : drops) s.remove(DataComponents.ENCHANTMENTS);
	}

	/** No young ones, no armor, no riders: monsters and animals as they were. */
	private static void old(Mob mob) {
		if (mob instanceof Zombie zombie) zombie.setBaby(false);
		else if (mob instanceof AgeableMob animal && animal.isBaby()) animal.setAge(0);
		mob.setCanPickUpLoot(false);
		mob.stopRiding();
		for (EquipmentSlot slot : EquipmentSlot.VALUES) if (!(slot == EquipmentSlot.MAINHAND && mob instanceof AbstractSkeleton)) mob.setItemSlot(slot, ItemStack.EMPTY);
		mob.getMainHandItem().remove(DataComponents.ENCHANTMENTS);
	}

	/** There was no second hand, and newer armor protects nobody here: both go into the bag, if there is room. */
	private static void pack(ServerPlayer p) {
		for (EquipmentSlot slot : EquipmentSlot.VALUES) {
			ItemStack stack = p.getItemBySlot(slot);
			if (slot == EquipmentSlot.MAINHAND || stack.isEmpty() || slot != EquipmentSlot.OFFHAND && knows(stack) || p.getInventory().getFreeSlot() < 0) continue;
			p.setItemSlot(slot, ItemStack.EMPTY);
			p.getInventory().add(stack);
		}
	}

	/** Has the land below made before somebody gets there. True once it is. */
	private static boolean prepare(ServerPlayer p) {
		ServerLevel to = p.level().getServer().getLevel(LEVEL);
		if (to == null) return false;
		ChunkPos at = ChunkPos.containing(p.blockPosition());
		if (p.tickCount % 20 == 0 || to.getChunkSource().getChunkNow(at.x(), at.z()) == null) to.getChunkSource().addTicketWithRadius(TicketType.PORTAL, at, READY + 2);
		for (int x = -READY; x <= READY; x++) for (int z = -READY; z <= READY; z++) if (to.getChunkSource().getChunkNow(at.x() + x, at.z() + z) == null) return false;
		return true;
	}

	private static void tick(ServerPlayer p) {
		falling.computeIfPresent(p.getUUID(), (id, left) -> {
			p.resetFallDistance();
			if (left == GRACE && !p.onGround() && !p.isInWater() && !p.isInLava() && in(p.level())) return left;
			return left > 1 && in(p.level()) ? left - 1 : null;
		});
		if (in(p.level()) && p.tickCount % 5 == 0) pack(p);
		double depth = p.level().getMinY() - p.getY();
		if (!above(p.level()) || depth < 1 || p.isSpectator() || !p.isAlive() || !prepare(p) || depth < DEEP) return;
		ServerLevel to = p.level().getServer().getLevel(LEVEL);
		p.stopRiding();
		p.removeAllEffects();
		falling.put(p.getUUID(), GRACE);
		Vec3 speed = p.getKnownMovement();
		p.teleport(new TeleportTransition(to, new Vec3(p.getX(), SKY, p.getZ()), speed.y < -0.5 ? speed : new Vec3(speed.x, -2, speed.z), p.getYRot(), p.getXRot(), TeleportTransition.DO_NOTHING));
	}
}
