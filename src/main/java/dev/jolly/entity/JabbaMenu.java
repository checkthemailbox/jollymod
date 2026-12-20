package dev.jolly.entity;

import dev.jolly.JollyRegistry;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Util;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.util.UUID;
import java.util.stream.IntStream;

/** Jabba's inventory: armor, weapon, tool and 27 slots to carry things, and the buttons that give him a job. */
public class JabbaMenu extends AbstractContainerMenu {
	public static final int WEAPON = 4, TOOL = 5, GEAR = 6, SIZE = GEAR + Jabba.STORAGE;
	/** Button ids: the ordinal of a {@link JabbaJob.Kind}, this one, or from PICK on one of the {@link JabbaJob#CHOICES}. */
	public static final int COME_HOME = 0, PICK = 10;
	private static final int NUMBERS = 7, BITS = 15;
	/** The number that says whether he knows a lit End portal. */
	public static final int END = 6;
	static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};
	private static final Identifier[] ICONS = {InventoryMenu.EMPTY_ARMOR_SLOT_HELMET, InventoryMenu.EMPTY_ARMOR_SLOT_CHESTPLATE, InventoryMenu.EMPTY_ARMOR_SLOT_LEGGINGS,
		InventoryMenu.EMPTY_ARMOR_SLOT_BOOTS, Identifier.withDefaultNamespace("container/slot/sword"), Identifier.withDefaultNamespace("container/slot/pickaxe")};

	private final @Nullable Jabba jabba;
	/** What he does: kind, phase, blocks from home, and three numbers with the picked blocks. */
	public final ContainerData job;

	public JabbaMenu(int id, Inventory inventory) {
		this(id, inventory, null, new SimpleContainer(Jabba.STORAGE), new SimpleContainerData(NUMBERS));
	}

	public JabbaMenu(int id, Inventory inventory, Jabba jabba) {
		this(id, inventory, jabba, jabba.storage, new ContainerData() {
			@Override
			public int get(int i) {
				if (i == END) return JabbaTrips.get(((ServerPlayer) inventory.player).level().getServer()).knowsEndPortal() ? 1 : 0;
				if (i >= 3) return IntStream.range(0, BITS).map(b -> b + (i - 3) * BITS).filter(jabba.job::picked).map(b -> 1 << b % BITS).sum();
				return i == 0 ? jabba.job.kind().ordinal() : i == 1 ? jabba.job.phase().ordinal() : distance(jabba.job.distanceFromHome());
			}

			@Override
			public void set(int i, int value) {}

			@Override
			public int getCount() {
				return NUMBERS;
			}
		});
	}

	/** Numbers reach the screen as shorts: farther than that the distance goes in thousands of blocks, as a negative number. */
	private static int distance(int blocks) {
		return blocks <= Short.MAX_VALUE ? blocks : -Math.min(blocks / 1000, -Short.MIN_VALUE);
	}

	/** The distance {@link #distance} sent, as words. */
	public static String distanceText(int sent) {
		return sent >= 0 ? sent + " blocks" : String.format(java.util.Locale.ROOT, "%,d", -sent * 1000) + "+ blocks";
	}

	private JabbaMenu(int id, Inventory inventory, @Nullable Jabba jabba, Container storage, ContainerData job) {
		super(JollyRegistry.JABBA_MENU, id);
		this.jabba = jabba;
		this.job = job;
		for (int i = 0; i < GEAR; i++) {
			int which = i;
			Container gear = jabba == null ? new SimpleContainer(1) : jabba.createEquipmentSlotContainer(SLOTS[i]);
			addSlot(new Slot(gear, 0, 8 + i * 18 + (i >= WEAPON ? 18 : 0), 18) {
				@Override
				public boolean mayPlace(ItemStack stack) {
					return fits(which, stack);
				}

				@Override
				public int getMaxStackSize() {
					return 1;
				}

				@Override
				public Identifier getNoItemIcon() {
					return ICONS[which];
				}
			});
		}
		for (int i = 0; i < Jabba.STORAGE; i++) addSlot(new Slot(storage, i, 8 + i % 9 * 18, 76 + i / 9 * 18));
		addStandardInventorySlots(inventory, 8, 144);
		addDataSlots(job);
	}

	private static boolean fits(int slot, ItemStack stack) {
		boolean digger = stack.is(ItemTags.PICKAXES) || stack.is(ItemTags.SHOVELS);
		if (slot == TOOL) return digger || stack.is(ItemTags.AXES);
		if (slot == WEAPON) return stack.has(DataComponents.WEAPON) && !digger && !stack.is(ItemTags.HOES);
		var wear = stack.get(DataComponents.EQUIPPABLE);
		return wear != null && wear.slot() == SLOTS[slot] && (wear.allowedEntities().isEmpty() || stack.is(JollyRegistry.JABBA_GOGGLES));
	}

	public boolean picked(int choice) {
		return (job.get(3 + choice / BITS) >> choice % BITS & 1) != 0;
	}

	@Override
	public boolean clickMenuButton(Player player, int button) {
		if (jabba == null || !(player instanceof ServerPlayer owner) || !jabba.isOwnedBy(player) || button < 0) return false;
		if (button >= PICK && button < PICK + JabbaJob.CHOICES.size()) {
			jabba.job.toggle(button - PICK);
			return true;
		}
		if (button == JabbaJob.Kind.BUILD.ordinal()) {
			jabba.job.askForSpot(owner);
			return true;
		}
		if (button == JabbaJob.Kind.DESTROY.ordinal()) {
			ServerPlayNetworking.send(owner, new Net.JabbaBuildsS2C(containerId, jabba.job.builds().reversed().stream()
				.map(b -> new Net.BuiltEntry(b.id(), b.name(), b.at().pos(), b.at().dimension() == jabba.level().dimension(), b.blocks())).toList()));
			return true;
		}
		if (button >= JabbaJob.Kind.FETCH.ordinal()) return false;
		if (button == COME_HOME) {
			jabba.job.recall("stops working.");
			return true;
		}
		String problem = jabba.job.begin(JabbaJob.Kind.values()[button]);
		if (problem == null) owner.closeContainer();
		else owner.sendSystemMessage(Component.literal(problem));
		return true;
	}

	public void fetch(ServerPlayer owner, Item item, int count) {
		if (jabba == null || !stillValid(owner)) return;
		String problem = jabba.job.fetch(item, count);
		if (problem == null) owner.closeContainer();
		else owner.sendSystemMessage(Component.literal(problem));
	}

	public void destroy(ServerPlayer owner, UUID build) {
		if (jabba == null || !stillValid(owner)) return;
		String problem = jabba.job.destroy(owner, build);
		if (problem == null) owner.closeContainer();
		else owner.sendSystemMessage(Component.literal(problem));
	}

	/** Reads the schematic away from the game's own thread, then sends him off. */
	public void build(ServerPlayer owner, String name, byte[] file) {
		if (jabba == null || !stillValid(owner) || jabba.job.active()) return;
		Util.backgroundExecutor().execute(() -> {
			Object read;
			try {
				read = JabbaPlan.read(file);
			} catch (IOException e) {
				read = e;
			}
			Object result = read;
			owner.level().getServer().execute(() -> {
				if (!jabba.isAlive()) return;
				String problem = result instanceof JabbaPlan plan ? jabba.job.build(plan, name, file) : "Jabba can't read " + name + ": " + ((IOException) result).getMessage() + ".";
				if (problem != null) owner.sendSystemMessage(Component.literal(problem));
				else if (owner.containerMenu == this) owner.closeContainer();
			});
		});
	}

	@Override
	public boolean stillValid(Player player) {
		return jabba == null || jabba.isAlive() && jabba.isOwnedBy(player) && player.isWithinEntityInteractionRange(jabba, 4);
	}

	@Override
	public ItemStack quickMoveStack(Player player, int index) {
		Slot slot = slots.get(index);
		if (!slot.hasItem()) return ItemStack.EMPTY;
		ItemStack stack = slot.getItem(), before = stack.copy();
		boolean moved = index < SIZE ? moveItemStackTo(stack, SIZE, slots.size(), true)
			: moveItemStackTo(stack, TOOL, GEAR, false) || moveItemStackTo(stack, 0, TOOL, false) || moveItemStackTo(stack, GEAR, SIZE, false);
		if (!moved) return ItemStack.EMPTY;
		if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
		else slot.setChanged();
		return before;
	}
}
