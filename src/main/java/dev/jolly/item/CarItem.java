package dev.jolly.item;

import dev.jolly.JollyRegistry;
import dev.jolly.entity.Car;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;

import java.util.function.Consumer;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.component.CustomData;

/** Use it on the ground to park the car there, facing the way you look. */
public class CarItem extends Item {
	public final Car.Kind kind;

	public CarItem(Car.Kind kind, Properties properties) {
		super(properties);
		this.kind = kind;
	}

	@Override
	public InteractionResult useOn(UseOnContext ctx) {
		if (!(ctx.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
		BlockPos pos = ctx.getClickedPos().relative(ctx.getClickedFace());
		Vec3 at = Vec3.atBottomCenterOf(pos);
		Car car = JollyRegistry.CAR.create(level, EntitySpawnReason.SPAWN_ITEM_USE);
		if (car == null) return InteractionResult.FAIL;
		Player player = ctx.getPlayer();
		car.setKind(kind);
		// a car picked up before keeps its fuel and damage; whoever puts it down owns it
		CompoundTag tag = ctx.getItemInHand().getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
		car.restore(tag.getFloatOr("fuel", 1F), tag.getFloatOr("wear", 0F), tag.getIntOr("lost", 0), tag.read("car", UUIDUtil.CODEC).orElse(null),
			player != null ? player.getUUID() : tag.read("owner", UUIDUtil.CODEC).orElse(null));
		car.setTune(tag.getIntOr("tune", 0));
		car.snapTo(at.x, at.y, at.z, player != null ? player.getYRot() : ctx.getRotation(), 0);
		if (!level.noCollision(car, car.getBoundingBox())) return InteractionResult.FAIL; // no room here
		level.addFreshEntity(car);
		level.gameEvent(player, GameEvent.ENTITY_PLACE, pos);
		ItemStack stack = ctx.getItemInHand();
		if (player == null || !player.getAbilities().instabuild) stack.shrink(1);
		return InteractionResult.SUCCESS;
	}

	/** Keeps a picked-up car's fuel, damage, id and owner on its item. */
	public static void store(ItemStack stack, Car car) {
		CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
			tag.putFloat("fuel", car.fuel());
			tag.putFloat("wear", car.wear());
			tag.putInt("lost", car.lost());
			tag.putInt("tune", car.tune().bits());
			tag.store("car", UUIDUtil.CODEC, car.carId());
			if (car.owner() != null) tag.store("owner", UUIDUtil.CODEC, car.owner());
		});
	}

	@Override
	@SuppressWarnings("deprecation")
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> out, TooltipFlag flag) {
		ChatFormatting color = switch (kind.tier) {
			case NORMAL -> ChatFormatting.GRAY;
			case SPORTS -> ChatFormatting.AQUA;
			case SUPER -> ChatFormatting.LIGHT_PURPLE;
			case HYPER -> ChatFormatting.GOLD;
		};
		out.accept(Component.literal(kind.tier.label + " · top speed " + kind.topSpeedKmh() + " km/h").withStyle(color));
		out.accept(Component.literal(kind.seats == 1 ? "1 seat" : kind.seats + " seats").withStyle(ChatFormatting.DARK_GRAY));
		CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
		if (tag.contains("fuel")) out.accept(Component.literal("Fuel " + Math.round(tag.getFloatOr("fuel", 1F) * 100) + "% · damage "
			+ Math.round(tag.getFloatOr("wear", 0F) * 100) + "%").withStyle(ChatFormatting.GRAY));
		var tune = dev.jolly.entity.Tune.of(tag.getIntOr("tune", 0));
		if (tune.engine() + tune.tyres() > 0) out.accept(Component.literal("Tuned: engine " + tune.engine() + ", tyres " + tune.tyres()).withStyle(ChatFormatting.LIGHT_PURPLE));
		out.accept(Component.literal("WASD to drive, scroll to shift gears, Space to drift, Shift to get out").withStyle(ChatFormatting.DARK_GRAY));
		out.accept(Component.literal("Runs on coal: right-click the car with it").withStyle(ChatFormatting.DARK_GRAY));
	}
}
