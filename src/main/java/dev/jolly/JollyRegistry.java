package dev.jolly;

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

		ResourceKey<CreativeModeTab> tabKey = ResourceKey.create(Registries.CREATIVE_MODE_TAB, JollyMod.id("jolly"));
		Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, tabKey, FabricCreativeModeTab.builder()
			.title(Component.translatable("itemGroup.jollymod.jolly"))
			.icon(() -> new ItemStack(RED_PRESENT_ITEM))
			.displayItems((params, out) -> {
				out.accept(TV_ITEM);
				out.accept(CHRISTMAS_LIGHTS_ITEM);
				out.accept(RED_PRESENT_ITEM);
				out.accept(GREEN_PRESENT_ITEM);
				out.accept(BLUE_PRESENT_ITEM);
			})
			.build());
	}
}
