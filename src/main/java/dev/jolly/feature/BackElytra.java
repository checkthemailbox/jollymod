package dev.jolly.feature;

import dev.jolly.JollyMod;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gamerules.GameRules;

/** An extra inventory slot for an elytra, so that a chestplate can be worn with it. */
public final class BackElytra {
	private BackElytra() {}

	/** Index of the slot in the player's own inventory menu, right after the game's slots. */
	public static final int SLOT = 46;

	public static final AttachmentType<ItemStack> ELYTRA = AttachmentRegistry.create(JollyMod.id("back_elytra"), b -> b
		.initializer(() -> ItemStack.EMPTY)
		.persistent(ItemStack.OPTIONAL_CODEC)
		.copyOnDeath()
		.syncWith(ItemStack.OPTIONAL_STREAM_CODEC, AttachmentSyncPredicate.all()));

	public static ItemStack get(Player p) {
		ItemStack stack = p.getAttached(ELYTRA);
		return stack == null ? ItemStack.EMPTY : stack;
	}

	public static boolean canGlide(LivingEntity entity) {
		return entity instanceof Player p && LivingEntity.canGlideUsing(get(p), EquipmentSlot.CHEST);
	}

	/** Wears it out by one. A new stack, so that everyone is told about it. */
	public static void wear(Player p) {
		ItemStack stack = get(p).copy();
		stack.hurtAndBreak(1, p, EquipmentSlot.CHEST);
		p.setAttached(ELYTRA, stack);
	}

	public static void init() {
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof ServerPlayer p && !get(p).isEmpty() && !((ServerLevel) p.level()).getGameRules().get(GameRules.KEEP_INVENTORY)) {
				p.drop(get(p), true, Prediction.SERVER_ONLY);
				p.setAttached(ELYTRA, ItemStack.EMPTY);
			}
		});
	}

	/** The slot's contents, which live on the player. */
	public static final class Box extends SimpleContainer {
		private final Player player;

		public Box(Player player) {
			super(1);
			this.player = player;
		}

		@Override
		public ItemStack getItem(int slot) {
			return get(player);
		}

		@Override
		public void setItem(int slot, ItemStack stack) {
			player.setAttached(ELYTRA, stack);
		}

		@Override
		public ItemStack removeItem(int slot, int count) {
			ItemStack left = get(player).copy(), taken = left.split(count);
			setItem(slot, left);
			return taken;
		}

		@Override
		public ItemStack removeItemNoUpdate(int slot) {
			return removeItem(slot, get(player).getCount());
		}

		@Override
		public boolean isEmpty() {
			return get(player).isEmpty();
		}

		@Override
		public void setChanged() {
			setItem(0, get(player).copy()); // the game may have changed the stack itself
		}
	}

	public static Slot slot(Player owner) {
		return new Slot(new Box(owner), 0, 77, 44) {
			@Override
			public boolean mayPlace(ItemStack stack) {
				return stack.has(DataComponents.GLIDER);
			}

			@Override
			public int getMaxStackSize() {
				return 1;
			}

			@Override
			public void setByPlayer(ItemStack stack, ItemStack previous) {
				owner.onEquipItem(EquipmentSlot.CHEST, previous, stack);
				super.setByPlayer(stack, previous);
			}

			@Override
			public Identifier getNoItemIcon() {
				return JollyMod.id("container/slot/elytra");
			}
		};
	}
}
