package dev.jolly;

import dev.jolly.entity.ChristmasAnimal;
import dev.jolly.entity.Duck;
import dev.jolly.entity.Elf;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.biome.v1.ModificationPhase;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.component.Consumables;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;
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
	public static EntityType<dev.jolly.entity.Gubby> GUBBY;
	public static SoundEvent DUCK_AMBIENT, DUCK_HURT, DUCK_DEATH;
	/** Carried by ducks. Repairs any damageable item in an anvil (see ItemStackRepairMixin). */
	public static Item GPU;
	/** The mobs from blender/build_mobs.py, by name (also the name of their model, loot table and spawn egg). */
	public static final java.util.Map<String, EntityType<? extends Mob>> CHRISTMAS_MOBS = new java.util.LinkedHashMap<>();
	private static final java.util.List<Item> CHRISTMAS_ITEMS = new java.util.ArrayList<>();
	public static Item FESTIVE_DISC;
	public static EntityType<dev.jolly.entity.Car> CAR;
	/** Who walks about in the Alpha world. */
	public static EntityType<dev.jolly.entity.Steve> STEVE;
	public static Block CHRISTMAS_TREE;
	public static Item SLED_ITEM;
	public static EntityType<dev.jolly.entity.Sled> SLED;
	private static final java.util.Map<String, SoundEvent> FX = new java.util.HashMap<>();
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
		return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, EntityType.Builder.of(factory, MobCategory.CREATURE).sized(w, h)
			.clientTrackingRange(5).build(key));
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
		return christmasMob(name, EntityType.Builder.of(factory, category).sized(w, h), attributes);
	}

	private static <T extends Mob> EntityType<T> christmasMob(String name, EntityType.Builder<T> how, AttributeSupplier.Builder attributes) {
		ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, JollyMod.id(name));
		EntityType<T> type = Registry.register(BuiltInRegistries.ENTITY_TYPE, key, how.clientTrackingRange(8).build(key));
		FabricDefaultAttributeRegistry.register(type, attributes);
		CHRISTMAS_MOBS.put(name, type);
		return type;
	}

	private static EntityType<ChristmasAnimal> animal(String name, float w, float h, double health, double speed, Item food) {
		var kind = new ChristmasAnimal.Kind(food, sound(name + ".ambient"), sound(name + ".hurt"), sound(name + ".death"));
		return christmasMob(name, MobCategory.CREATURE, (type, level) -> new ChristmasAnimal(type, level, kind), w, h,
			Animal.createAnimalAttributes().add(Attributes.MAX_HEALTH, health).add(Attributes.MOVEMENT_SPEED, speed));
	}

	/** Where one of these animals or monsters of the game lives; the Alpha world keeps to its own. */
	private static java.util.function.Predicate<net.fabricmc.fabric.api.biome.v1.BiomeSelectionContext> spawns(EntityType<?>... types) {
		return BiomeSelectors.spawnsOneOf(types).and(biome -> biome.getBiomeKey() != dev.jolly.feature.Alpha.BIOME);
	}

	/** Biomes by name. */
	private static java.util.function.Predicate<net.fabricmc.fabric.api.biome.v1.BiomeSelectionContext> biomes(String... names) {
		var all = java.util.Set.of(names);
		return biome -> all.contains(biome.getBiomeKey().identifier().getPath());
	}

	private static EntityType<dev.jolly.entity.WildAnimal> wildAnimal(String name, MobCategory category, float w, float h, double health, double speed, double damage, Item food) {
		var attributes = Animal.createAnimalAttributes().add(Attributes.MAX_HEALTH, health).add(Attributes.MOVEMENT_SPEED, speed);
		if (damage > 0) attributes.add(Attributes.ATTACK_DAMAGE, damage);
		var kind = new ChristmasAnimal.Kind(food, sound(name + ".ambient"), sound(name + ".hurt"), sound(name + ".death"));
		SoundEvent attack = damage > 0 ? sound(name + ".attack") : null;
		var type = christmasMob(name, category, (EntityType<dev.jolly.entity.WildAnimal> t, net.minecraft.world.level.Level level) -> new dev.jolly.entity.WildAnimal(t, level, kind, attack), w, h, attributes);
		if (category == MobCategory.CREATURE) SpawnPlacements.register(type, SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, ChristmasAnimal::checkShoreSpawnRules);
		else SpawnPlacements.register(type, SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, dev.jolly.entity.WildAnimal::checkCaveSpawnRules);
		return type;
	}

	/** The animals of blender/build_wild.py. */
	private static void wildMobs() {
		var creature = MobCategory.CREATURE;
		var ambient = MobCategory.AMBIENT;
		BiomeModifications.addSpawn(biomes("taiga", "old_growth_pine_taiga", "old_growth_spruce_taiga", "windswept_forest"), creature, wildAnimal("grizzly_bear", creature, 0.95F, 1.5F, 36, 0.24, 7, Items.SALMON), 7, 1, 2);
		BiomeModifications.addSpawn(biomes("taiga", "snowy_taiga", "old_growth_pine_taiga", "old_growth_spruce_taiga"), creature, wildAnimal("moose", creature, 0.95F, 2.3F, 30, 0.22, 0, Items.WHEAT), 8, 1, 3);
		BiomeModifications.addSpawn(biomes("swamp", "mangrove_swamp", "jungle", "sparse_jungle"), creature, wildAnimal("capybara", creature, 0.7F, 1, 14, 0.18, 0, Items.MELON_SLICE), 12, 3, 5);
		BiomeModifications.addSpawn(biomes("mangrove_swamp", "beach"), creature, wildAnimal("flamingo", creature, 0.6F, 2.1F, 8, 0.2, 0, Items.KELP), 12, 3, 6);
		BiomeModifications.addSpawn(biomes("forest", "birch_forest", "dark_forest", "dappled_forest"), creature, wildAnimal("raccoon", creature, 0.6F, 0.85F, 10, 0.27, 0, Items.SWEET_BERRIES), 8, 1, 3);
		BiomeModifications.addSpawn(biomes("snowy_plains", "snowy_slopes", "grove", "meadow"), creature, wildAnimal("yak", creature, 0.95F, 1.6F, 28, 0.18, 0, Items.WHEAT), 10, 2, 4);
		BiomeModifications.addSpawn(biomes("lush_caves"), ambient, wildAnimal("cave_snail", ambient, 0.8F, 1, 16, 0.09, 0, Items.BROWN_MUSHROOM), 12, 1, 2);

		SoundEvent butterflyWings = sound("butterfly.ambient");
		var butterfly = christmasMob("butterfly", creature, (EntityType<dev.jolly.entity.Flutterer> t, net.minecraft.world.level.Level level) -> new dev.jolly.entity.Flutterer(t, level, butterflyWings), 0.8F, 0.6F, net.minecraft.world.entity.ambient.Bat.createAttributes().add(Attributes.MAX_HEALTH, 2).add(Attributes.SCALE, 0.7));
		SpawnPlacements.register(butterfly, SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (type, level, reason, pos, random) -> level.getRawBrightness(pos, 0) > 8);
		BiomeModifications.addSpawn(biomes("flower_forest", "meadow", "sunflower_plains", "cherry_grove"), creature, butterfly, 14, 3, 6);
		SoundEvent mothWings = sound("glow_moth.ambient");
		var moth = christmasMob("glow_moth", ambient, (EntityType<dev.jolly.entity.Flutterer> t, net.minecraft.world.level.Level level) -> new dev.jolly.entity.Flutterer(t, level, mothWings), 0.8F, 0.6F, net.minecraft.world.entity.ambient.Bat.createAttributes().add(Attributes.MAX_HEALTH, 4).add(Attributes.SCALE, 0.8));
		SpawnPlacements.register(moth, SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, dev.jolly.entity.WildAnimal::checkCaveSpawnRules);
		BiomeModifications.addSpawn(biomes("lush_caves"), ambient, moth, 14, 2, 4);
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
		var land = spawns(EntityTypes.SHEEP, EntityTypes.PIG);
		var shore = BiomeSelectors.tag(BiomeTags.IS_BEACH).or(BiomeSelectors.tag(BiomeTags.IS_RIVER)).or(BiomeSelectors.includeByKey(Biomes.SNOWY_PLAINS, Biomes.ICE_SPIKES));
		BiomeModifications.addSpawn(land, MobCategory.CREATURE, reindeer, 8, 2, 4);
		BiomeModifications.addSpawn(land, MobCategory.CREATURE, hedgehog, 8, 1, 3);
		BiomeModifications.addSpawn(land.or(shore), MobCategory.CREATURE, penguin, 8, 2, 5);
		BiomeModifications.addSpawn(land.or(shore), MobCategory.CREATURE, walrus, 5, 1, 2);

		// animal drops
		treat("gingerbread_cookie", 4, Consumables.defaultFood(), new MobEffectInstance(MobEffects.REGENERATION, 60));
		treat("candy_cane", 2, Consumables.defaultFood(), new MobEffectInstance(MobEffects.SPEED, 300));
		treat("hot_cocoa", 5, Consumables.defaultDrink(), new MobEffectInstance(MobEffects.REGENERATION, 100));
		treat("peppermint", 2, Consumables.defaultFood(), new MobEffectInstance(MobEffects.HASTE, 400));

		wildMobs();
		CHRISTMAS_MOBS.forEach((name, type) -> item(name + "_spawn_egg", SpawnEggItem::new, new Item.Properties().spawnEgg(type)));

		GUBBY = mob("gubby", dev.jolly.entity.Gubby::new, 0.7F, 0.95F);
		FabricDefaultAttributeRegistry.register(GUBBY, Animal.createAnimalAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.MOVEMENT_SPEED, 0.25));
		SpawnPlacements.register(GUBBY, SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Animal::checkAnimalSpawnRules);
		BiomeModifications.addSpawn(land, MobCategory.CREATURE, GUBBY, 6, 1, 3);
		item("gubby_spawn_egg", SpawnEggItem::new, new Item.Properties().spawnEgg(GUBBY));
		// worlds from before 3.0.0 say that their Overworld has our biomes: they go on with the game's own, which are named in there too
		Registry.register(BuiltInRegistries.BIOME_SOURCE, JollyMod.id("land"), net.minecraft.world.level.biome.BiomeSource.CODEC.fieldOf("base"));
		dev.jolly.feature.EndHouse.type = Registry.register(BuiltInRegistries.STRUCTURE_TYPE, JollyMod.id("end_house"), () -> dev.jolly.feature.EndHouse.CODEC);
		sound("music_disc.last_christmas");
		FESTIVE_DISC = item("festive_disc", Item::new, new Item.Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.RARE)
			.jukeboxPlayable(ResourceKey.create(Registries.JUKEBOX_SONG, JollyMod.id("last_christmas"))));
	}

	/** The sounds made for the Christmas tree's visitors and all that came with it (sounds/fx), by name. */
	public static SoundEvent fx(String name) {
		return FX.get(name);
	}

	/** The things of blender/build_christmas.py. */
	private static void winter() {
		for (String name : new String[] {"gift_drop", "santa_hoho", "santa_hush", "santa_land", "santa_magic", "santa_pop", "santa_rummage", "sled_slide", "sleigh_bells"})
			FX.put(name, sound("fx." + name));
		SLED = thing("sled", dev.jolly.entity.Sled::new, 1.25F, 0.6F, 10, 3);
		SLED_ITEM = item("sled", p -> new net.minecraft.world.item.BoatItem(SLED, p), new Item.Properties().stacksTo(1));
		var wood = BlockBehaviour.Properties.of().strength(0.6F).noOcclusion();
		CHRISTMAS_TREE = block("christmas_tree", p -> new dev.jolly.block.PropBlock(p, net.minecraft.world.level.block.Block.box(1, 0, 1, 15, 31, 15)),
			wood.mapColor(MapColor.PLANT).sound(SoundType.AZALEA_LEAVES).lightLevel(s -> 11).pushReaction(PushReaction.POPPED));
		CHRISTMAS_ITEMS.add(blockItem("christmas_tree", CHRISTMAS_TREE));
	}

	/** Something that is no creature. every: how many ticks lie between two looks at where it is. */
	private static <T extends net.minecraft.world.entity.Entity> EntityType<T> thing(String name, EntityType.EntityFactory<T> factory, float w, float h, int chunks, int every) {
		ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, JollyMod.id(name));
		return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, EntityType.Builder.of(factory, MobCategory.MISC).sized(w, h).noLootTable().clientTrackingRange(chunks).updateInterval(every).build(key));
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
		ResourceKey<EntityType<?>> steve = ResourceKey.create(Registries.ENTITY_TYPE, JollyMod.id("steve"));
		STEVE = Registry.register(BuiltInRegistries.ENTITY_TYPE, steve, EntityType.Builder.<dev.jolly.entity.Steve>of(dev.jolly.entity.Steve::new, MobCategory.MISC)
			.sized(0.6F, 1.8F).eyeHeight(1.62F).noSave().noSummon().noLootTable().clientTrackingRange(10).updateInterval(1).build(steve));
		FabricDefaultAttributeRegistry.register(STEVE, net.minecraft.world.entity.Mob.createMobAttributes());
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
		DUCK_AMBIENT = sound("duck.ambient");
		DUCK_HURT = sound("duck.hurt");
		DUCK_DEATH = sound("duck.death");
		SpawnPlacements.register(DUCK, SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Animal::checkAnimalSpawnRules);
		// ducks take the place of chickens in every biome that has them, and also live by rivers and in swamps
		BiomeModifications.create(JollyMod.id("ducks_replace_chickens")).add(ModificationPhase.REPLACEMENTS,
			spawns(net.minecraft.world.entity.EntityTypes.CHICKEN), ctx -> {
				ctx.getMobSpawnSettings().removeSpawnsOfEntityType(net.minecraft.world.entity.EntityTypes.CHICKEN);
				ctx.getMobSpawnSettings().addSpawn(DUCK, 10, 2, 4);
			});
		BiomeModifications.addSpawn(BiomeSelectors.tag(BiomeTags.IS_RIVER).or(BiomeSelectors.includeByKey(Biomes.SWAMP, Biomes.MANGROVE_SWAMP)),
			MobCategory.CREATURE, DUCK, 8, 2, 4);
		Elf.init();
		christmasMobs();
		winter();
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
