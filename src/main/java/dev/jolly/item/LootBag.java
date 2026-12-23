package dev.jolly.item;

import dev.jolly.JollyRegistry;
import dev.jolly.feature.City;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

/** The loot of a heist (feature.Heists). It stays shut as long as the police are after whoever holds it. */
public class LootBag extends Item {
	public LootBag(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (!(player instanceof ServerPlayer p)) return InteractionResult.CONSUME;
		if (City.stars(p) > 0) {
			p.sendOverlayMessage(Component.translatable("jollymod.loot.police"));
			return InteractionResult.FAIL;
		}
		p.getItemInHand(hand).shrink(1);
		var random = level.getRandom();
		give(p, new ItemStack(Items.EMERALD, 14 + random.nextInt(11)));
		if (random.nextInt(3) == 0) give(p, new ItemStack(random.nextBoolean() ? Items.DIAMOND : Items.GOLD_INGOT, 1 + random.nextInt(3)));
		level.playSound(null, p.getX(), p.getY(), p.getZ(), JollyRegistry.fx("order_ding"), SoundSource.PLAYERS, 1, 1);
		return InteractionResult.CONSUME;
	}

	private static void give(ServerPlayer p, ItemStack stack) {
		if (!p.getInventory().add(stack)) p.spawnAtLocation(p.level(), stack);
	}

	@Override
	@SuppressWarnings("deprecation")
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> out, TooltipFlag flag) {
		out.accept(Component.translatable("jollymod.loot.how").withStyle(ChatFormatting.DARK_GRAY));
	}
}
