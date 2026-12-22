package dev.jolly;

import dev.jolly.entity.ChristmasAnimal;
import dev.jolly.entity.ChristmasMonster;
import dev.jolly.entity.Duck;
import dev.jolly.entity.Elf;
import dev.jolly.entity.Jabba;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.biome.v1.ModificationPhase;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BiomeTags;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.component.Consumables;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;
import net.minecraft.world.level.storage.loot.providers.number.ints.ContextIntProviders;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;
import dev.jolly.block.ChristmasLightsBlock;
import dev.jolly.block.PresentBlock;
import dev.jolly.block.TvBlock;
import dev.jolly.block.TvBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import dev.jolly.entity.SantaSleigh;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

import java.util.function.Function;

public final class JollyRegistry {
	private JollyRegistry() {}

	public static Block CHRISTMAS_LIGHTS;
	public static Block RED_PRESENT, GREEN_PRESENT, BLUE_PRESENT;
	public static Item CHRISTMAS_LIGHTS_ITEM, RED_PRESENT_ITEM, GREEN_PRESENT_ITEM, BLUE_PRESENT_ITEM;
	public static EntityType<SantaSleigh> SANTA_SLEIGH;
	public static Block TV;
	public static Item TV_ITEM;
	public static BlockEntityType<TvBlockEntity> TV_BLOCK_ENTITY;
	public static EntityType<Duck> DUCK;
	public static EntityType<Elf> ELF;
	public static EntityType<dev.jolly.entity.Nuke> NUKE;
	public static EntityType<dev.jolly.entity.Krampus> KRAMPUS;
	public static EntityType<Jabba> JABBA;
	public static Item JABBA_EGG;
	public static net.minecraft.world.inventory.MenuType<dev.jolly.entity.JabbaMenu> JABBA_MENU;
	public static SoundEvent JABBA_AMBIENT, JABBA_HURT, JABBA_DEATH, JABBA_SPIT, JABBA_CRAWL;
	public static SoundEvent KRAMPUS_MUSIC, KRAMPUS_VOICE, DUCK_AMBIENT, DUCK_HURT, DUCK_DEATH;
	/** Carried by ducks. Repairs any damageable item in an anvil (see ItemStackRepairMixin). */
	public static Item GPU;
	/** The mobs from blender/build_mobs.py, by name (also the name of their model, loot table and spawn egg). */
	public static final java.util.Map<String, EntityType<? extends Mob>> CHRISTMAS_MOBS = new java.util.LinkedHashMap<>();
	private static final java.util.List<Item> CHRISTMAS_ITEMS = new java.util.ArrayList<>();
	public static Block GREEN_APPLE_PLANT;
	public static Item GREEN_APPLE, GREEN_APPLE_SEEDS, FROSTBALL, JABBA_GOGGLES;
	public static EntityType<dev.jolly.entity.Car> CAR;
	/** The Jabbas at work at gas stations and garages (dev.jolly.feature.Roadside builds them). */
	public static EntityType<dev.jolly.entity.JabbaWorker> JABBA_WORKER;
	/** The villagers that drive on the roads (dev.jolly.feature.Traffic). */
	public static EntityType<dev.jolly.entity.Motorist> MOTORIST;
	/** Ground in eighths of a block (dev.jolly.world.SlopeBlock). */
	public static Block ASPHALT, GRASS_SLOPE;
	public static final net.minecraft.core.particles.SimpleParticleType BLOOD = net.fabricmc.fabric.api.particle.v1.FabricParticleTypes.simple();
	public static Block GAS_PUMP, JOLLY_GAS_SIGN, GARAGE_SIGN, GUN_COUNTER, COMPUTER;
	/** Glowing tubes for Calora: red, blue, pink, orange, cyan, purple, green. */
	public static final Block[] NEON = new Block[7];
	/** Car parts: wheels for every car, an engine for everyday cars, turbo for sports cars, V12 for supercars and hypercars. */
	public static Item WHEEL, ENGINE, TURBO_ENGINE, V12_ENGINE;
	private static final java.util.List<Item> CAR_ITEMS = new java.util.ArrayList<>();
	public static SoundEvent CAR_ENGINE_START, CAR_TIRE_SCREECH;
	public static SoundEvent ELF_AMBIENT, ELF_SING, ELF_HURT, ELF_DEATH, ELF_LAUGH, ELF_GIFT;

	private static Block block(String name, Function<BlockBehaviour.Properties, Block> factory, BlockBehaviour.Properties props) {
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, JollyMod.id(name));
		return Registry.register(BuiltInRegistries.BLOCK, key, factory.apply(props.setId(key)));
	}

	private static Item blockItem(String name, Block block) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, JollyMod.id(name));
		Item item = new BlockItem(block, new Item.Properties().setId(key).useBlockDescriptionPrefix());
		((BlockItem) item).registerBlocks(Item.BY_BLOCK, item);
		return Registry.register(BuiltInRegistries.ITEM, key, item);
	}

	private static Block present(String name) {
		return block(name, PresentBlock::new, BlockBehaviour.Properties.of()
			.mapColor(MapColor.WOOL).strength(0.4F).sound(SoundType.WOOL).noOcclusion().pushReaction(PushReaction.POPPED));
	}

	private static SoundEvent sound(String name) {
		Identifier id = JollyMod.id(name);
		return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
	}

	private static <T extends net.minecraft.world.entity.Entity> EntityType<T> mob(String name, EntityType.EntityFactory<T> factory, float w, float h) {
		ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, JollyMod.id(name));
		return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, EntityType.Builder.of(factory, MobCategory.CREATURE).sized(w, h).build(key));
	}

	private static Item item(String name, Function<Item.Properties, Item> factory, Item.Properties props) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, JollyMod.id(name));
		Item item = Registry.register(BuiltInRegistries.ITEM, key, factory.apply(props.setId(key)));
		CHRISTMAS_ITEMS.add(item);
		return item;
	}

	/** A treat dropped by a Christmas mob: can always be eaten, and gives a short effect. */
	private static void treat(String name, int nutrition, Consumable.Builder how, MobEffectInstance effect) {
		item(name, Item::new, new Item.Properties().food(new FoodProperties.Builder().nutrition(nutrition).saturationModifier(0.4F).alwaysEdible().build(),
			how.onConsume(new ApplyStatusEffectsConsumeEffect(effect)).build()));
	}

	private static <T extends Mob> EntityType<T> christmasMob(String name, MobCategory category, EntityType.EntityFactory<T> factory, float w, float h, AttributeSupplier.Builder attributes) {
		ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, JollyMod.id(name));
		EntityType<T> type = Registry.register(BuiltInRegistries.ENTITY_TYPE, key, EntityType.Builder.of(factory, category).sized(w, h).clientTrackingRange(8).build(key));
		FabricDefaultAttributeRegistry.register(type, attributes);
		CHRISTMAS_MOBS.put(name, type);
		return type;
	}

	private static EntityType<ChristmasAnimal> animal(String name, float w, float h, double health, double speed, Item food) {
		var kind = new ChristmasAnimal.Kind(food, sound(name + ".ambient"), sound(name + ".hurt"), sound(name + ".death"));
		return christmasMob(name, MobCategory.CREATURE, (type, level) -> new ChristmasAnimal(type, level, kind), w, h,
			Animal.createAnimalAttributes().add(Attributes.MAX_HEALTH, health).add(Attributes.MOVEMENT_SPEED, speed));
	}

	/** Hostile: spawns in the dark (at night, or in caves) wherever creepers do. Keep w under 1: from 1 up the game finds paths for a mob two blocks wide, and it gets stuck at obstacles. */
	private static <T extends ChristmasMonster> void monster(String name, EntityType.EntityFactory<T> factory, float w, float h, double health, double speed, double damage, int weight, int maxGroup) {
		EntityType<T> type = christmasMob(name, MobCategory.MONSTER, factory, w, h, Monster.createMonsterAttributes()
			.add(Attributes.MAX_HEALTH, health).add(Attributes.MOVEMENT_SPEED, speed).add(Attributes.ATTACK_DAMAGE, damage).add(Attributes.FOLLOW_RANGE, 24));
		SpawnPlacements.register(type, SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Monster::checkMonsterSpawnRules);
		BiomeModifications.addSpawn(BiomeSelectors.spawnsOneOf(EntityTypes.CREEPER), MobCategory.MONSTER, type, weight, 1, maxGroup);
	}

	private static ChristmasMonster.Kind monsterSounds(String name) {
		return new ChristmasMonster.Kind(sound(name + ".ambient"), sound(name + ".hurt"), sound(name + ".death"));
	}

	private static void christmasMobs() {
		var penguin = animal("penguin", 0.6F, 1.3F, 8, 0.2, Items.COD);
		var reindeer = animal("reindeer", 0.9F, 1.8F, 20, 0.25, Items.WHEAT);
		var hedgehog = animal("christmas_hedgehog", 0.6F, 0.7F, 6, 0.22, Items.SWEET_BERRIES);
		var walrus = animal("candy_cane_walrus", 0.95F, 1.0F, 24, 0.16, Items.SALMON);
		SpawnPlacements.register(reindeer, SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Animal::checkAnimalSpawnRules);
		SpawnPlacements.register(hedgehog, SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Animal::checkAnimalSpawnRules);
		SpawnPlacements.register(penguin, SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, ChristmasAnimal::checkShoreSpawnRules);
		SpawnPlacements.register(walrus, SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, ChristmasAnimal::checkShoreSpawnRules);
		var land = BiomeSelectors.spawnsOneOf(EntityTypes.SHEEP, EntityTypes.PIG);
		var shore = BiomeSelectors.tag(BiomeTags.IS_BEACH).or(BiomeSelectors.tag(BiomeTags.IS_RIVER)).or(BiomeSelectors.includeByKey(Biomes.SNOWY_PLAINS, Biomes.ICE_SPIKES));
		BiomeModifications.addSpawn(land, MobCategory.CREATURE, reindeer, 8, 2, 4);
		BiomeModifications.addSpawn(land, MobCategory.CREATURE, hedgehog, 8, 1, 3);
		BiomeModifications.addSpawn(land.or(shore), MobCategory.CREATURE, penguin, 8, 2, 5);
		BiomeModifications.addSpawn(land.or(shore), MobCategory.CREATURE, walrus, 5, 1, 2);

		var gingerbread = monsterSounds("gingerbread_man");
		var nutcracker = monsterSounds("nutcracker");
		var evergrim = monsterSounds("evergrim");
		monster("gingerbread_man", (type, level) -> new ChristmasMonster(type, level, gingerbread), 0.6F, 1.6F, 16, 0.32, 3, 30, 3);
		monster("nutcracker", (type, level) -> new ChristmasMonster(type, level, nutcracker), 0.7F, 2.6F, 28, 0.25, 5, 25, 2);
		monster("evergrim", (type, level) -> new ChristmasMonster(type, level, evergrim), 0.95F, 2.6F, 40, 0.21, 7, 15, 1);

		// animal drops
		treat("gingerbread_cookie", 4, Consumables.defaultFood(), new MobEffectInstance(MobEffects.REGENERATION, 60));
		treat("candy_cane", 2, Consumables.defaultFood(), new MobEffectInstance(MobEffects.SPEED, 300));
		treat("hot_cocoa", 5, Consumables.defaultDrink(), new MobEffectInstance(MobEffects.REGENERATION, 100));
		treat("peppermint", 2, Consumables.defaultFood(), new MobEffectInstance(MobEffects.HASTE, 400));
		// monster drops
		treat("gumdrop", 2, Consumables.defaultFood(), new MobEffectInstance(MobEffects.JUMP_BOOST, 400, 1));
		treat("golden_walnut", 4, Consumables.defaultFood(), new MobEffectInstance(MobEffects.ABSORPTION, 1200));
		treat("hot_coffee", 3, Consumables.defaultDrink(), new MobEffectInstance(MobEffects.HASTE, 1200)); // sold at gas stations
		treat("star_cookie", 4, Consumables.defaultFood(), new MobEffectInstance(MobEffects.NIGHT_VISION, 1200));
		FROSTBALL = item("frostball", dev.jolly.item.Frostball::new, new Item.Properties().stacksTo(16));

		GREEN_APPLE_PLANT = block("green_apple_plant", dev.jolly.block.GreenApplePlantBlock::new, BlockBehaviour.Properties.of()
			.mapColor(MapColor.PLANT).noCollision().randomTicks().instabreak().sound(SoundType.CROP).pushReaction(PushReaction.POPPED).noOcclusion());
		GREEN_APPLE = item("green_apple", Item::new, new Item.Properties().food(net.minecraft.world.food.Foods.APPLE).compostable(ContextIntProviders.COMPOSTABLE_MEDIUM));
		GREEN_APPLE_SEEDS = item("green_apple_seeds", p -> new BlockItem(GREEN_APPLE_PLANT, p), new Item.Properties().compostable(ContextIntProviders.COMPOSTABLE_LOW));
		((BlockItem) GREEN_APPLE_SEEDS).registerBlocks(Item.BY_BLOCK, GREEN_APPLE_SEEDS);
		LootTableEvents.MODIFY.register((key, table, source, registries) -> { // any leaves, broken by hand or decaying: both use the block's loot table
			String path = key.identifier().getPath();
			if (path.startsWith("blocks/") && path.endsWith("_leaves"))
				table.withPool(LootPool.lootPool().add(LootItem.lootTableItem(GREEN_APPLE_SEEDS)).when(LootItemRandomChanceCondition.randomChance(0.05F)))
					.withPool(LootPool.lootPool().add(LootItem.lootTableItem(GREEN_APPLE)).when(LootItemRandomChanceCondition.randomChance(0.02F)));
		});
		CHRISTMAS_MOBS.forEach((name, type) -> item(name + "_spawn_egg", SpawnEggItem::new, new Item.Properties().spawnEgg(type)));

		JABBA_AMBIENT = sound("jabba.ambient");
		JABBA_HURT = sound("jabba.hurt");
		JABBA_DEATH = sound("jabba.death");
		JABBA_SPIT = sound("jabba.spit");
		JABBA_CRAWL = sound("jabba.crawl");
		JABBA = mob("jabba", Jabba::new, 0.95F, 1.6F);
		FabricDefaultAttributeRegistry.register(JABBA, Jabba.createAttributes());
		SpawnPlacements.register(JABBA, SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, ChristmasAnimal::checkShoreSpawnRules);
		BiomeModifications.addSpawn(land.or(BiomeSelectors.includeByKey(Biomes.DESERT)), MobCategory.CREATURE, JABBA, 8, 1, 2);
		JABBA_MENU = Registry.register(BuiltInRegistries.MENU, JollyMod.id("jabba"), new net.minecraft.world.inventory.MenuType<>(dev.jolly.entity.JabbaMenu::new, net.minecraft.world.flag.FeatureFlags.VANILLA_SET));
		JABBA_EGG = item("jabba_egg", Jabba.Egg::new, new Item.Properties().stacksTo(16));
		JABBA_GOGGLES = item("jabba_goggles", Item::new, new Item.Properties().stacksTo(1).component(net.minecraft.core.component.DataComponents.EQUIPPABLE,
			net.minecraft.world.item.equipment.Equippable.builder(net.minecraft.world.entity.EquipmentSlot.HEAD).setAllowedEntities(JABBA).build()));
		item("jabba_spawn_egg", SpawnEggItem::new, new Item.Properties().spawnEgg(JABBA));
	}

	private static Item plainItem(String name, Item.Properties props) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, JollyMod.id(name));
		Item item = Registry.register(BuiltInRegistries.ITEM, key, new Item(props.setId(key)));
		CAR_ITEMS.add(item);
		return item;
	}

	private static void cars() {
		ResourceKey<EntityType<?>> carKey = ResourceKey.create(Registries.ENTITY_TYPE, JollyMod.id("car"));
		CAR = Registry.register(BuiltInRegistries.ENTITY_TYPE, carKey, EntityType.Builder.<dev.jolly.entity.Car>of(dev.jolly.entity.Car::new, MobCategory.MISC)
			.sized(2.0F, 1.5F).clientTrackingRange(10).updateInterval(1).build(carKey));
		CAR_ENGINE_START = sound("car.engine_start");
		CAR_TIRE_SCREECH = sound("car.tire_screech");
		for (dev.jolly.entity.Car.Kind kind : dev.jolly.entity.Car.Kind.values()) kind.engine = sound("car.engine_" + kind.sound);
		JABBA_WORKER = mob("jabba_worker", dev.jolly.entity.JabbaWorker::new, 0.95F, 1.6F);
		FabricDefaultAttributeRegistry.register(JABBA_WORKER, Jabba.createAttributes());
		ResourceKey<EntityType<?>> motorist = ResourceKey.create(Registries.ENTITY_TYPE, JollyMod.id("motorist"));
		MOTORIST = Registry.register(BuiltInRegistries.ENTITY_TYPE, motorist, EntityType.Builder.<dev.jolly.entity.Motorist>of(dev.jolly.entity.Motorist::new, MobCategory.MISC)
			.sized(0.6F, 1.95F).eyeHeight(1.62F).vehicleAttachment(new net.minecraft.world.phys.Vec3(0, 0.6, 0)).noSave().noLootTable().clientTrackingRange(10).build(motorist));
		FabricDefaultAttributeRegistry.register(MOTORIST, dev.jolly.entity.Motorist.createAttributes());
		Registry.register(BuiltInRegistries.PARTICLE_TYPE, JollyMod.id("blood"), BLOOD);
		Registry.register(BuiltInRegistries.FEATURE_TYPE, JollyMod.id("road"), dev.jolly.world.RoadFeature.CODEC);
		BiomeModifications.addFeature(BiomeSelectors.all(), net.minecraft.world.level.levelgen.GenerationStep.Decoration.FLUID_SPRINGS,
			ResourceKey.create(Registries.PLACED_FEATURE, JollyMod.id("road")));
		ASPHALT = block("asphalt", dev.jolly.world.SlopeBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(1.8F, 6F).sound(SoundType.STONE));
		GRASS_SLOPE = block("grass_slope", dev.jolly.world.SlopeBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.GRASS).strength(0.6F).sound(SoundType.GRASS));
		CAR_ITEMS.add(blockItem("asphalt", ASPHALT));
		CAR_ITEMS.add(blockItem("grass_slope", GRASS_SLOPE));
		BlockBehaviour.Properties metal = BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN).strength(2F, 6F).sound(SoundType.METAL).noOcclusion();
		GAS_PUMP = block("gas_pump", p -> new dev.jolly.block.RoadsideBlock(dev.jolly.block.RoadsideBlock.Type.PUMP, p), metal.lightLevel(s -> 6));
		JOLLY_GAS_SIGN = block("jolly_gas_sign", p -> new dev.jolly.block.RoadsideBlock(dev.jolly.block.RoadsideBlock.Type.GAS_SIGN, p),
			BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN).strength(2F, 6F).sound(SoundType.METAL).noOcclusion());
		GARAGE_SIGN = block("garage_sign", p -> new dev.jolly.block.RoadsideBlock(dev.jolly.block.RoadsideBlock.Type.GARAGE_SIGN, p),
			BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(2F, 6F).sound(SoundType.METAL).noOcclusion());
		String[] neon = {"red", "blue", "pink", "orange", "cyan", "purple", "green"};
		for (int i = 0; i < NEON.length; i++) {
			NEON[i] = block(neon[i] + "_neon", Block::new, BlockBehaviour.Properties.of().strength(0.3F).sound(SoundType.GLASS).lightLevel(s -> 15));
			CAR_ITEMS.add(blockItem(neon[i] + "_neon", NEON[i]));
		}
		GUN_COUNTER = block("gun_counter", dev.jolly.feature.Guns.Counter::new, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(2F, 6F).sound(SoundType.METAL));
		CAR_ITEMS.add(blockItem("gun_counter", GUN_COUNTER));
		COMPUTER = block("computer", dev.jolly.block.ComputerBlock::new, BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(0.5F).sound(SoundType.METAL).noOcclusion().lightLevel(s -> 5));
		CAR_ITEMS.add(blockItem("computer", COMPUTER));
		dev.jolly.feature.Guns.register(CAR_ITEMS);
		Registry.register(BuiltInRegistries.CHUNK_GENERATOR, JollyMod.id("calora"), dev.jolly.world.Calora.CODEC);
		CAR_ITEMS.add(blockItem("gas_pump", GAS_PUMP));
		CAR_ITEMS.add(blockItem("jolly_gas_sign", JOLLY_GAS_SIGN));
		CAR_ITEMS.add(blockItem("garage_sign", GARAGE_SIGN));
		WHEEL = plainItem("wheel", new Item.Properties());
		ENGINE = plainItem("engine", new Item.Properties().stacksTo(16));
		TURBO_ENGINE = plainItem("turbo_engine", new Item.Properties().stacksTo(16).rarity(net.minecraft.world.item.Rarity.UNCOMMON));
		V12_ENGINE = plainItem("v12_engine", new Item.Properties().stacksTo(16).rarity(net.minecraft.world.item.Rarity.RARE));
		for (dev.jolly.entity.Car.Kind kind : dev.jolly.entity.Car.Kind.values()) {
			ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, JollyMod.id(kind.id));
			Item.Properties props = new Item.Properties().setId(key).stacksTo(1);
			if (kind.tier == dev.jolly.entity.Car.Tier.SUPER) props.rarity(net.minecraft.world.item.Rarity.RARE);
			if (kind.tier == dev.jolly.entity.Car.Tier.HYPER) props.rarity(net.minecraft.world.item.Rarity.EPIC);
			kind.item = Registry.register(BuiltInRegistries.ITEM, key, new dev.jolly.item.CarItem(kind, props));
			CAR_ITEMS.add(kind.item);
		}
	}

	public static void register() {
		CHRISTMAS_LIGHTS = block("christmas_lights", ChristmasLightsBlock::new, BlockBehaviour.Properties.of()
			.mapColor(MapColor.NONE).replaceable().noCollision().instabreak().sound(SoundType.GLASS)
			.lightLevel(s -> 9).pushReaction(PushReaction.POPPED).noOcclusion());
		RED_PRESENT = present("red_present");
		GREEN_PRESENT = present("green_present");
		BLUE_PRESENT = present("blue_present");
		TV = block("tv", TvBlock::new, BlockBehaviour.Properties.of()
			.mapColor(MapColor.COLOR_BLACK).strength(1.5F).sound(SoundType.METAL).noOcclusion());
		TV_ITEM = blockItem("tv", TV);
		TV_BLOCK_ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, JollyMod.id("tv"),
			new BlockEntityType<>(TvBlockEntity::new, java.util.Set.of(TV)));
		CHRISTMAS_LIGHTS_ITEM = blockItem("christmas_lights", CHRISTMAS_LIGHTS);
		RED_PRESENT_ITEM = blockItem("red_present", RED_PRESENT);
		GREEN_PRESENT_ITEM = blockItem("green_present", GREEN_PRESENT);
		BLUE_PRESENT_ITEM = blockItem("blue_present", BLUE_PRESENT);

		ResourceKey<EntityType<?>> sleighKey = ResourceKey.create(Registries.ENTITY_TYPE, JollyMod.id("santa_sleigh"));
		SANTA_SLEIGH = Registry.register(BuiltInRegistries.ENTITY_TYPE, sleighKey,
			EntityType.Builder.<SantaSleigh>of(SantaSleigh::new, MobCategory.MISC)
				.sized(3.0F, 2.0F).noSave().clientTrackingRange(16).updateInterval(1).build(sleighKey));

		ELF_AMBIENT = sound("elf.ambient");
		ELF_SING = sound("elf.sing");
		ELF_HURT = sound("elf.hurt");
		ELF_DEATH = sound("elf.death");
		ELF_LAUGH = sound("elf.laugh");
		ELF_GIFT = sound("elf.gift");
		ResourceKey<Item> gpuKey = ResourceKey.create(Registries.ITEM, JollyMod.id("radeon_rx_9070_xt"));
		GPU = Registry.register(BuiltInRegistries.ITEM, gpuKey, new Item(new Item.Properties().setId(gpuKey).stacksTo(16)));

		DUCK = mob("duck", Duck::new, 0.5F, 0.75F);
		ELF = mob("elf", Elf::new, 0.5F, 1.35F);
		FabricDefaultAttributeRegistry.register(DUCK, Duck.createAttributes());
		FabricDefaultAttributeRegistry.register(ELF, Elf.createAttributes());
		ResourceKey<EntityType<?>> krampusKey = ResourceKey.create(Registries.ENTITY_TYPE, JollyMod.id("krampus"));
		KRAMPUS = Registry.register(BuiltInRegistries.ENTITY_TYPE, krampusKey, EntityType.Builder.of(dev.jolly.entity.Krampus::new, MobCategory.MONSTER)
			.sized(0.9F, 2.7F).clientTrackingRange(10).build(krampusKey));
		FabricDefaultAttributeRegistry.register(KRAMPUS, dev.jolly.entity.Krampus.createAttributes());
		KRAMPUS_MUSIC = sound("krampus.music");
		KRAMPUS_VOICE = sound("krampus.voice");
		DUCK_AMBIENT = sound("duck.ambient");
		DUCK_HURT = sound("duck.hurt");
		DUCK_DEATH = sound("duck.death");
		dev.jolly.entity.Krampus.init();
		SpawnPlacements.register(DUCK, SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Animal::checkAnimalSpawnRules);
		// ducks take the place of chickens in every biome that has them, and also live by rivers and in swamps
		BiomeModifications.create(JollyMod.id("ducks_replace_chickens")).add(ModificationPhase.REPLACEMENTS,
			BiomeSelectors.spawnsOneOf(net.minecraft.world.entity.EntityTypes.CHICKEN), ctx -> {
				ctx.getMobSpawnSettings().removeSpawnsOfEntityType(net.minecraft.world.entity.EntityTypes.CHICKEN);
				ctx.getMobSpawnSettings().addSpawn(DUCK, 10, 2, 4);
			});
		BiomeModifications.addSpawn(BiomeSelectors.tag(BiomeTags.IS_RIVER).or(BiomeSelectors.includeByKey(Biomes.SWAMP, Biomes.MANGROVE_SWAMP)),
			MobCategory.CREATURE, DUCK, 8, 2, 4);
		Elf.init();
		christmasMobs();
		ResourceKey<EntityType<?>> nukeKey = ResourceKey.create(Registries.ENTITY_TYPE, JollyMod.id("nuke"));
		NUKE = Registry.register(BuiltInRegistries.ENTITY_TYPE, nukeKey, EntityType.Builder.<dev.jolly.entity.Nuke>of(dev.jolly.entity.Nuke::new, MobCategory.MISC)
			.sized(4F, 20F).noSave().fireImmune().clientTrackingRange(32).updateInterval(1).build(nukeKey));
		dev.jolly.entity.Nuke.init();
		cars();

		ResourceKey<CreativeModeTab> tabKey = ResourceKey.create(Registries.CREATIVE_MODE_TAB, JollyMod.id("jolly"));
		Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, tabKey, FabricCreativeModeTab.builder()
			.title(Component.translatable("itemGroup.jollymod.jolly"))
			.icon(() -> new ItemStack(RED_PRESENT_ITEM))
			.displayItems((params, out) -> {
				out.accept(TV_ITEM);
				out.accept(GPU);
				out.accept(CHRISTMAS_LIGHTS_ITEM);
				out.accept(RED_PRESENT_ITEM);
				out.accept(GREEN_PRESENT_ITEM);
				out.accept(BLUE_PRESENT_ITEM);
				CHRISTMAS_ITEMS.forEach(out::accept);
				CAR_ITEMS.forEach(out::accept);
			})
			.build());
	}
}
