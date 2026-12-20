package dev.jolly.world;

import dev.jolly.JollyMod;
import dev.jolly.entity.ChristmasAnimal;
import dev.jolly.entity.ChristmasMonster;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.BossEvent.BossBarColor;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** What the mod's dimensions are made of: their blocks, relics (trees, ruins, plants) and creatures, all made by the scripts in blender/worlds. */
public final class Worlds {
	private Worlds() {}

	public static final List<String> NAMES = List.of("frostgrave", "bloodmire", "hollow_woods", "crystal_depths", "ashen_void");
	/** By name, which is also the name of the mesh and the loot table. */
	public static final Map<String, EntityType<? extends Mob>> CREATURES = new LinkedHashMap<>();
	/** What drifts through the air of each world. */
	public static final Map<String, SimpleParticleType> MOTES = new HashMap<>();
	public static final List<RelicBlock> RELICS = new ArrayList<>();
	private static final List<Item> ITEMS = new ArrayList<>();

	public static Block block(String name) {
		return BuiltInRegistries.BLOCK.getValue(JollyMod.id(name));
	}

	private static Block add(String name, Function<BlockBehaviour.Properties, Block> factory, BlockBehaviour.Properties properties) {
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, JollyMod.id(name));
		Block block = Registry.register(BuiltInRegistries.BLOCK, key, factory.apply(properties.setId(key)));
		ResourceKey<Item> id = ResourceKey.create(Registries.ITEM, JollyMod.id(name));
		BlockItem item = Registry.register(BuiltInRegistries.ITEM, id, new BlockItem(block, new Item.Properties().setId(id).useBlockDescriptionPrefix()));
		item.registerBlocks(Item.BY_BLOCK, item);
		ITEMS.add(item);
		return block;
	}

	private static void relic(String dimension, String kind, String... names) {
		for (String name : names) {
			Relic relic = Relic.load(name, dimension, kind);
			BlockBehaviour.Properties p = BlockBehaviour.Properties.of().noOcclusion().lightLevel(s -> ((RelicBlock) s.getBlock()).piece(s).light())
				.isSuffocating((s, l, b) -> false).isViewBlocking((s, l, b, box) -> false).isRedstoneConductor((s, l, b) -> false);
			switch (kind) {
				case "wood" -> p.strength(1.6F).sound(dimension.equals("bloodmire") ? SoundType.HONEY_BLOCK : dimension.equals("crystal_depths") ? SoundType.AMETHYST : SoundType.WOOD);
				case "plant" -> p.instabreak().noCollision().sound(SoundType.GRASS);
				default -> p.strength(2, 6).sound(dimension.equals("bloodmire") ? SoundType.BONE_BLOCK : dimension.equals("crystal_depths") ? SoundType.AMETHYST : SoundType.STONE);
			}
			RELICS.add((RelicBlock) add(name, q -> name.equals("bonfire") ? new Bonfire(q, relic) : name.equals("coffin") ? new Coffin(q, relic) : new RelicBlock(q, relic), p));
		}
	}

	private static <T extends Mob> void creature(String name, MobCategory category, float w, float h, EntityType.EntityFactory<T> factory, AttributeSupplier.Builder attributes, SpawnPlacements.SpawnPredicate<T> where) {
		ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, JollyMod.id(name));
		EntityType.Builder<T> builder = EntityType.Builder.of(factory, category).sized(w, h).clientTrackingRange(10);
		if (name.startsWith("ash") || name.startsWith("cinder") || name.startsWith("lord")) builder.fireImmune();
		EntityType<T> type = Registry.register(BuiltInRegistries.ENTITY_TYPE, key, builder.build(key));
		FabricDefaultAttributeRegistry.register(type, attributes);
		SpawnPlacements.register(type, SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, where);
		CREATURES.put(name, type);
		ResourceKey<Item> egg = ResourceKey.create(Registries.ITEM, JollyMod.id(name + "_spawn_egg"));
		ITEMS.add(Registry.register(BuiltInRegistries.ITEM, egg, new SpawnEggItem(new Item.Properties().setId(egg).spawnEgg(type))));
	}

	private static void animal(String name, float w, float h, double health, Item food, float pitch, SoundEvent ambient, SoundEvent hurt, SoundEvent death) {
		var kind = new ChristmasAnimal.Kind(food, ambient, hurt, death);
		creature(name, MobCategory.CREATURE, w, h, (EntityType<ChristmasAnimal> type, net.minecraft.world.level.Level level) -> new ChristmasAnimal(type, level, kind) {
			@Override
			public float getVoicePitch() {
				return pitch * super.getVoicePitch();
			}
		}, Animal.createAnimalAttributes().add(Attributes.MAX_HEALTH, health).add(Attributes.MOVEMENT_SPEED, 0.22), // these worlds have no daylight for the usual rule
			(type, level, reason, pos, random) -> level.getBlockState(pos.below()).is(BlockTags.ANIMALS_SPAWNABLE_ON));
	}

	private static void monster(String name, float w, float h, double health, double speed, double damage, float pitch, SoundEvent ambient, SoundEvent hurt, SoundEvent death, Fiend.@Nullable Boss boss) {
		var kind = new ChristmasMonster.Kind(ambient, hurt, death);
		AttributeSupplier.Builder attributes = Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, health).add(Attributes.MOVEMENT_SPEED, speed).add(Attributes.ATTACK_DAMAGE, damage).add(Attributes.FOLLOW_RANGE, boss == null ? 24 : 40);
		if (boss != null) attributes.add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.ARMOR, 8).add(Attributes.STEP_HEIGHT, 1.6);
		creature(name, MobCategory.MONSTER, w, h, (EntityType<Fiend> type, net.minecraft.world.level.Level level) -> new Fiend(type, level, kind, pitch, boss), attributes,
			(type, level, reason, pos, random) -> Monster.checkMonsterSpawnRules(type, level, reason, pos, random) // one boss at a time
				&& (boss == null || !wild(reason) || level.getEntitiesOfClass(Fiend.class, new net.minecraft.world.phys.AABB(pos).inflate(160), Fiend::isBoss).isEmpty()));
	}

	private static boolean wild(EntitySpawnReason reason) {
		return reason == EntitySpawnReason.NATURAL || reason == EntitySpawnReason.CHUNK_GENERATION;
	}

	public static void register() {
		Registry.register(BuiltInRegistries.FEATURE_TYPE, JollyMod.id("relic"), RelicFeature.CODEC);
		for (String name : NAMES) {
			MOTES.put(name, Registry.register(BuiltInRegistries.PARTICLE_TYPE, JollyMod.id(name + "_mote"), FabricParticleTypes.simple()));
			SoundType ground = switch (name) {
				case "frostgrave" -> SoundType.SNOW;
				case "bloodmire" -> SoundType.HONEY_BLOCK;
				case "hollow_woods" -> SoundType.ROOTED_DIRT;
				case "crystal_depths" -> SoundType.AMETHYST;
				default -> SoundType.SOUL_SAND;
			};
			add(name + "_ground", SmoothBlock::new, BlockBehaviour.Properties.of().strength(0.7F).sound(ground));
			add(name + "_rock", SmoothBlock::new, BlockBehaviour.Properties.of().strength(1.8F, 6).requiresCorrectToolForDrops().sound(SoundType.DEEPSLATE));
			add(name + "_ore", SmoothBlock.Ore::new, BlockBehaviour.Properties.of().strength(3, 4).requiresCorrectToolForDrops().sound(SoundType.DEEPSLATE));
			add(name + "_wood", Block::new, BlockBehaviour.Properties.of().strength(2).sound(SoundType.WOOD));
		}
		relic("frostgrave", "wood", "frozen_pine", "tall_frozen_pine", "frozen_oak");
		relic("frostgrave", "stone", "gravestone", "grave_cross", "sword_grave", "ice_spikes", "frost_ruin");
		relic("frostgrave", "plant", "frozen_grass");
		relic("bloodmire", "wood", "tendon_tree", "flayed_tree");
		relic("bloodmire", "stone", "great_ribs", "great_skull", "teeth");
		relic("bloodmire", "plant", "veins");
		relic("hollow_woods", "wood", "hollow_oak", "crooked_oak", "gaunt_tree", "gallows_lantern");
		relic("hollow_woods", "stone", "praying_statue", "mossy_boulder", "woods_ruin");
		relic("hollow_woods", "plant", "dead_grass", "ghost_mushrooms");
		relic("crystal_depths", "wood", "crystal_tree");
		relic("crystal_depths", "stone", "crystal_spire", "crystal_cluster", "stalagmite");
		relic("crystal_depths", "plant", "crystal_sprouts");
		relic("ashen_void", "wood", "burnt_tree");
		relic("ashen_void", "stone", "broken_pillar", "pillar", "ash_ruin", "great_sword", "bonfire", "coffin", "open_coffin");
		relic("ashen_void", "plant", "ember_shrub", "ash_grass", "candles");

		monster("hollow_knight", 0.7F, 1.95F, 34, 0.24, 7, 0.7F, SoundEvents.WITHER_SKELETON_AMBIENT, SoundEvents.IRON_GOLEM_HURT, SoundEvents.WITHER_SKELETON_DEATH, null);
		monster("frost_wolf", 0.9F, 1.15F, 22, 0.33, 5, 0.8F, SoundEvents.POLAR_BEAR_WARNING, SoundEvents.POLAR_BEAR_HURT, SoundEvents.POLAR_BEAR_DEATH, null);
		animal("snow_elk", 0.9F, 2, 26, Items.WHEAT, 0.7F, SoundEvents.CAMEL_AMBIENT, SoundEvents.CAMEL_HURT, SoundEvents.CAMEL_DEATH);
		monster("frozen_king", 1.3F, 4.3F, 320, 0.25, 14, 0.5F, SoundEvents.WITHER_AMBIENT, SoundEvents.IRON_GOLEM_HURT, SoundEvents.WITHER_DEATH, new Fiend.Boss(BossBarColor.BLUE, "frostgrave", "hollow_knight"));

		monster("flayed_one", 0.8F, 2.1F, 30, 0.3, 6, 0.5F, SoundEvents.DROWNED_AMBIENT, SoundEvents.DROWNED_HURT, SoundEvents.DROWNED_DEATH, null);
		monster("flesh_crawler", 0.95F, 1.3F, 28, 0.29, 5, 0.6F, SoundEvents.ZOGLIN_AMBIENT, SoundEvents.ZOGLIN_HURT, SoundEvents.ZOGLIN_DEATH, null);
		animal("bone_hog", 0.9F, 0.95F, 22, Items.ROTTEN_FLESH, 0.8F, SoundEvents.HOGLIN_AMBIENT, SoundEvents.HOGLIN_HURT, SoundEvents.HOGLIN_DEATH);
		monster("great_maw", 1.9F, 3, 340, 0.27, 13, 0.5F, SoundEvents.RAVAGER_AMBIENT, SoundEvents.RAVAGER_HURT, SoundEvents.RAVAGER_DEATH, new Fiend.Boss(BossBarColor.RED, "bloodmire", "flesh_crawler"));

		monster("bark_walker", 0.95F, 2.5F, 45, 0.21, 8, 0.7F, SoundEvents.CREAKING_AMBIENT, SoundEvents.CREAKING_SWAY, SoundEvents.CREAKING_DEATH, null);
		monster("thorn_stalker", 0.95F, 1.35F, 26, 0.32, 5, 0.5F, SoundEvents.SPIDER_AMBIENT, SoundEvents.SPIDER_HURT, SoundEvents.SPIDER_DEATH, null);
		animal("lantern_deer", 0.8F, 1.7F, 20, Items.BROWN_MUSHROOM, 1.2F, SoundEvents.CAMEL_AMBIENT, SoundEvents.CAMEL_HURT, SoundEvents.CAMEL_DEATH);
		monster("elder_root", 1.4F, 4.8F, 380, 0.22, 15, 0.4F, SoundEvents.CREAKING_AMBIENT, SoundEvents.CREAKING_SWAY, SoundEvents.CREAKING_DEATH, new Fiend.Boss(BossBarColor.GREEN, "hollow_woods", "bark_walker"));

		monster("crystal_golem", 0.95F, 2.2F, 60, 0.2, 9, 0.6F, SoundEvents.AMETHYST_BLOCK_CHIME, SoundEvents.AMETHYST_BLOCK_HIT, SoundEvents.IRON_GOLEM_DEATH, null);
		monster("crystal_spider", 0.95F, 0.9F, 18, 0.35, 4, 1.2F, SoundEvents.SPIDER_AMBIENT, SoundEvents.AMETHYST_BLOCK_HIT, SoundEvents.SPIDER_DEATH, null);
		animal("glow_beetle", 0.7F, 0.6F, 10, Items.AMETHYST_SHARD, 1.4F, SoundEvents.AMETHYST_BLOCK_CHIME, SoundEvents.SILVERFISH_HURT, SoundEvents.SILVERFISH_DEATH);
		monster("crystal_titan", 1.6F, 4.4F, 420, 0.22, 16, 0.4F, SoundEvents.WARDEN_AMBIENT, SoundEvents.AMETHYST_BLOCK_BREAK, SoundEvents.WARDEN_DEATH, new Fiend.Boss(BossBarColor.PURPLE, "crystal_depths", "crystal_spider"));

		monster("ash_knight", 0.8F, 2.1F, 44, 0.23, 9, 0.5F, SoundEvents.WITHER_SKELETON_AMBIENT, SoundEvents.IRON_GOLEM_HURT, SoundEvents.WITHER_SKELETON_DEATH, null);
		monster("ash_wraith", 0.7F, 2.3F, 26, 0.28, 6, 0.5F, SoundEvents.PHANTOM_AMBIENT, SoundEvents.PHANTOM_HURT, SoundEvents.PHANTOM_DEATH, null);
		animal("cinder_ram", 0.95F, 1.35F, 28, Items.CHARCOAL, 0.6F, SoundEvents.GOAT_AMBIENT, SoundEvents.GOAT_HURT, SoundEvents.GOAT_DEATH);
		monster("lord_of_ash", 1.3F, 4.5F, 460, 0.26, 17, 0.4F, SoundEvents.WITHER_AMBIENT, SoundEvents.WITHER_HURT, SoundEvents.WITHER_DEATH, new Fiend.Boss(BossBarColor.YELLOW, "ashen_void", "ash_knight"));

		ResourceKey<CreativeModeTab> tab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, JollyMod.id("dimensions"));
		Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, tab, FabricCreativeModeTab.builder().title(Component.translatable("itemGroup.jollymod.dimensions"))
			.icon(() -> new ItemStack(block("bonfire"))).displayItems((params, out) -> ITEMS.forEach(out::accept)).build());
	}
}
