package dev.jolly;

import dev.jolly.entity.Duck;
import dev.jolly.entity.Elf;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.biome.v1.ModificationPhase;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.BiomeTags;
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
	public static SoundEvent KRAMPUS_MUSIC, KRAMPUS_VOICE;
	/** Carried by ducks. Repairs any damageable item in an anvil (see ItemStackRepairMixin). */
	public static Item GPU;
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
		ResourceKey<EntityType<?>> nukeKey = ResourceKey.create(Registries.ENTITY_TYPE, JollyMod.id("nuke"));
		NUKE = Registry.register(BuiltInRegistries.ENTITY_TYPE, nukeKey, EntityType.Builder.<dev.jolly.entity.Nuke>of(dev.jolly.entity.Nuke::new, MobCategory.MISC)
			.sized(4F, 20F).noSave().fireImmune().clientTrackingRange(32).updateInterval(1).build(nukeKey));
		dev.jolly.entity.Nuke.init();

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
			})
			.build());
	}
}
