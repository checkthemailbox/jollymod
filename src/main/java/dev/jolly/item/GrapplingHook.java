package dev.jolly.item;

import dev.jolly.JollyRegistry;
import dev.jolly.entity.GrappleHook;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

/** Throws a hook on a rope (see GrappleHook); used again, it lets go. */
public class GrapplingHook extends Item {
	public GrapplingHook(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player p, InteractionHand hand) {
		if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;
		GrappleHook out = GrappleHook.of(p);
		if (out != null) {
			out.discard();
			return InteractionResult.SUCCESS;
		}
		ItemStack stack = p.getItemInHand(hand);
		server.addFreshEntity(new GrappleHook(p, stack));
		server.playSound(null, p.getX(), p.getY(), p.getZ(), JollyRegistry.fx("hook_fire"), SoundSource.PLAYERS, 1, 0.95F + level.getRandom().nextFloat() * 0.1F);
		stack.hurtAndBreak(1, p, hand);
		p.getCooldowns().addCooldown(stack, 8);
		return InteractionResult.SUCCESS;
	}

	@Override
	@SuppressWarnings("deprecation")
	public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> out, TooltipFlag flag) {
		out.accept(Component.translatable("jollymod.hook.how").withStyle(ChatFormatting.DARK_GRAY));
		out.accept(Component.translatable("jollymod.hook.how2").withStyle(ChatFormatting.DARK_GRAY));
	}
}
