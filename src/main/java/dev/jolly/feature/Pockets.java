package dev.jolly.feature;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.jolly.JollyMod;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.util.Prediction;

/** Two pockets (left/right hip) per player. Everyone with the mod sees what you carry in them. */
public final class Pockets {
	private Pockets() {}

	public record Contents(ItemStack left, ItemStack right) {
		public static final Contents EMPTY = new Contents(ItemStack.EMPTY, ItemStack.EMPTY);
		public static final Codec<Contents> CODEC = RecordCodecBuilder.create(i -> i.group(
			ItemStack.OPTIONAL_CODEC.fieldOf("left").forGetter(Contents::left),
			ItemStack.OPTIONAL_CODEC.fieldOf("right").forGetter(Contents::right)
		).apply(i, Contents::new));
		public static final StreamCodec<RegistryFriendlyByteBuf, Contents> STREAM_CODEC = StreamCodec.composite(
			ItemStack.OPTIONAL_STREAM_CODEC, Contents::left, ItemStack.OPTIONAL_STREAM_CODEC, Contents::right, Contents::new);

		public ItemStack get(int pocket) { return pocket == 0 ? left : right; }
		public Contents with(int pocket, ItemStack stack) { return pocket == 0 ? new Contents(stack, right) : new Contents(left, stack); }
	}

	public static final AttachmentType<Contents> POCKETS = AttachmentRegistry.create(JollyMod.id("pockets"), b -> b
		.initializer(() -> Contents.EMPTY)
		.persistent(Contents.CODEC)
		.copyOnDeath()
		.syncWith(Contents.STREAM_CODEC, AttachmentSyncPredicate.all()));

	/** True while the player has their phone out (other players see it in their hand). */
	public static final AttachmentType<Boolean> PHONE_OUT = AttachmentRegistry.create(JollyMod.id("phone_out"), b -> b
		.initializer(() -> false)
		.syncWith(ByteBufCodecs.BOOL, AttachmentSyncPredicate.all()));

	public static Contents get(Player p) {
		Contents c = p.getAttached(POCKETS);
		return c == null ? Contents.EMPTY : c;
	}

	public static void init() {
		ServerPlayNetworking.registerGlobalReceiver(Net.PocketSwapC2S.TYPE, (pkt, ctx) -> swap(ctx.player(), pkt.pocket()));
		ServerPlayNetworking.registerGlobalReceiver(Net.PhoneStateC2S.TYPE, (pkt, ctx) -> ctx.player().setAttached(PHONE_OUT, pkt.open()));
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof ServerPlayer p && !((ServerLevel) p.level()).getGameRules().get(GameRules.KEEP_INVENTORY)) {
				Contents c = get(p);
				if (!c.left().isEmpty()) p.drop(c.left(), true, Prediction.SERVER_ONLY);
				if (!c.right().isEmpty()) p.drop(c.right(), true, Prediction.SERVER_ONLY);
				p.setAttached(POCKETS, Contents.EMPTY);
			}
		});
	}

	public static void swap(ServerPlayer p, int pocket) {
		if (pocket != 0 && pocket != 1 || p.isSpectator() || !p.isAlive()) return;
		Contents c = get(p);
		ItemStack held = p.getItemInHand(InteractionHand.MAIN_HAND);
		ItemStack inPocket = c.get(pocket);
		if (held.isEmpty() && inPocket.isEmpty()) return;
		p.setItemInHand(InteractionHand.MAIN_HAND, inPocket.copy());
		p.setAttached(POCKETS, c.with(pocket, held.copy()));
		p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 0.7F, 1.3F);
	}
}
