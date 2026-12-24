package dev.jolly.item;

import dev.jolly.JollyRegistry;
import dev.jolly.entity.HugeSnowball;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.function.Consumer;

/** Holds up to 64 snowballs and presses four of them into one huge one. Sneak and use it to fill it up, or click it with snowballs in the inventory. */
public class SnowballCannon extends Item {
	public static final int ROOM = 64, SHOT = 4;
	/** Client only: somebody fired, for the kick in their hands (set by the client). */
	public static Consumer<Player> clientFired = p -> {};

	public SnowballCannon(Properties properties) {
		super(properties);
	}

	public static int loaded(ItemStack stack) {
		return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getIntOr("snowballs", 0);
	}

	public static void load(ItemStack stack, int count) {
		CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt("snowballs", count));
	}

	@Override
	public InteractionResult use(Level level, Player p, InteractionHand hand) {
		ItemStack stack = p.getItemInHand(hand);
		int has = loaded(stack);
		if (p.isSecondaryUseActive() || has < SHOT && !p.hasInfiniteMaterials()) return fill(level, p, stack, has);
		if (level instanceof ServerLevel server) {
			HugeSnowball ball = new HugeSnowball(level, p);
			Vec3 look = dev.jolly.feature.VrRelay.aim(p);
			ball.setPos(p.getEyePosition().add(look.scale(1.3)).add(0, -0.28 * p.getEyeHeight(), 0)); // players in VR can be very low
			ball.shootFromRotation(p, (float) -Math.toDegrees(Math.asin(look.y)), (float) Math.toDegrees(Math.atan2(-look.x, look.z)), 0, 1.9F, 0.4F);
			server.addFreshEntity(ball);
			server.sendParticles(ParticleTypes.CLOUD, ball.getX() + look.x, ball.getY() + 0.3 + look.y, ball.getZ() + look.z, 14, 0.15, 0.15, 0.15, 0.06);
			server.playSound(null, p.getX(), p.getY(), p.getZ(), JollyRegistry.fx("cannon_fire"), SoundSource.PLAYERS, 1.4F, 0.95F + level.getRandom().nextFloat() * 0.1F);
			if (!p.hasInfiniteMaterials()) load(stack, has - SHOT);
		} else {
			clientFired.accept(p);
			p.push(dev.jolly.feature.VrRelay.aim(p).multiply(-0.35, -0.2, -0.35)); // it kicks
		}
		p.getCooldowns().addCooldown(stack, 18);
		return InteractionResult.CONSUME;
	}

	private InteractionResult fill(Level level, Player p, ItemStack stack, int has) {
		if (level.isClientSide()) return InteractionResult.CONSUME;
		int more = has >= ROOM ? 0 : p.hasInfiniteMaterials() ? ROOM - has : p.getInventory().clearOrCountMatchingItems(s -> s.is(Items.SNOWBALL), false, ROOM - has, p.inventoryMenu.getCraftSlots());
		if (more == 0) {
			p.sendOverlayMessage(Component.translatable(has >= ROOM ? "jollymod.cannon.full" : "jollymod.cannon.no_snowballs"));
			level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.DISPENSER_FAIL, SoundSource.PLAYERS, 0.6F, 1.2F);
			return InteractionResult.FAIL;
		}
		load(stack, has + more);
		p.sendOverlayMessage(Component.translatable("jollymod.cannon.loaded", has + more, ROOM));
		level.playSound(null, p.getX(), p.getY(), p.getZ(), JollyRegistry.fx("cannon_load"), SoundSource.PLAYERS, 1, 1);
		p.getCooldowns().addCooldown(stack, 10);
		return InteractionResult.CONSUME;
	}

	/** Snowballs clicked onto it in the inventory go in, like into a bundle. */
	@Override
	public boolean overrideOtherStackedOnMe(ItemStack self, ItemStack other, Slot slot, ClickAction action, Player p, SlotAccess carried) {
		if (!other.is(Items.SNOWBALL) || !slot.allowModification(p)) return false;
		int more = Math.min(action == ClickAction.SECONDARY ? 1 : other.getCount(), ROOM - loaded(self));
		if (more <= 0) return true;
		load(self, loaded(self) + more);
		other.shrink(more);
		p.playSound(SoundEvents.SNOW_PLACE, 0.8F, 1.1F);
		return true;
	}

	@Override
	public boolean isBarVisible(ItemStack stack) {
		return loaded(stack) > 0;
	}

	@Override
	public int getBarWidth(ItemStack stack) {
		return Math.max(1, Math.round(13F * loaded(stack) / ROOM));
	}

	@Override
	public int getBarColor(ItemStack stack) {
		return 0xBFE6FF;
	}

	@Override
	@SuppressWarnings("deprecation")
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> out, TooltipFlag flag) {
		out.accept(Component.translatable("jollymod.cannon.loaded", loaded(stack), ROOM).withStyle(ChatFormatting.AQUA));
		out.accept(Component.translatable("jollymod.cannon.how").withStyle(ChatFormatting.DARK_GRAY));
	}
}
