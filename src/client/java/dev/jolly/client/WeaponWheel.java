package dev.jolly.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.jolly.JollyMod;
import dev.jolly.feature.City;
import dev.jolly.feature.Guns;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

/** The weapon wheel, in Calora only: hold its key, push the mouse towards a gun and let go. You can keep walking or driving meanwhile. */
public final class WeaponWheel {
	private WeaponWheel() {}

	private static final KeyMapping KEY = new KeyMapping("key.jollymod.weapon_wheel", InputConstants.Type.KEYBOARD, InputConstants.KEY_LALT, KeyMapping.Category.GAMEPLAY);
	/** One slice, pointing up (tools/make_guns.py). */
	private static final Identifier SLICE = JollyMod.id("textures/gui/weapon_slice.png");
	/** Clockwise from the top; null: bare hands. */
	private static final Guns.Gun[] SLICES = {Guns.Gun.PISTOL, Guns.Gun.SMG, Guns.Gun.RIFLE, null, Guns.Gun.SHOTGUN, Guns.Gun.SNIPER};
	private static boolean open;
	private static int picked;
	private static double x, y;

	public static boolean open() {
		return open;
	}

	public static void init() {
		KeyMappingHelper.registerKeyMapping(KEY);
		ClientTickEvents.START_CLIENT_TICK.register(WeaponWheel::tick);
		ClientPreAttackCallback.EVENT.register((mc, player, clicks) -> open);
		HudElementRegistry.addLast(JollyMod.id("weapon_wheel"), (g, delta) -> {
			if (open) draw(g);
		});
	}

	private static void tick(Minecraft mc) {
		LocalPlayer p = mc.player;
		boolean may = p != null && City.in(p.level()) && p.isAlive() && !p.isSpectator() && mc.gui.screen() == null;
		if (VrPlayers.on()) { // there is no mouse to push: a screen, and the hand points at a gun
			while (KEY.consumeClick()) if (may) mc.gui.setScreen(new Pick());
			open = false;
			return;
		}
		if (open == (may && KEY.isDown())) return;
		open = !open;
		if (open) {
			x = y = 0;
			picked = java.util.Arrays.asList(SLICES).indexOf(Guns.held(p));
		} else if (may) take(mc, p, SLICES[picked]);
	}

	/** The mouse went this far. */
	public static void move(double dx, double dy) {
		x += dx;
		y += dy;
		double far = Math.hypot(x, y);
		if (far < 25) return;
		if (far > 90) { // so that turning back is always as quick
			x *= 90 / far;
			y *= 90 / far;
		}
		int now = Math.floorMod(Math.round((float) (Math.atan2(x, -y) / Mth.TWO_PI * SLICES.length)), SLICES.length);
		if (now != picked) Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.8F, 0.15F));
		picked = now;
	}

	private static final class Pick extends net.minecraft.client.gui.screens.Screen {
		Pick() {
			super(Component.translatable("key.jollymod.weapon_wheel"));
			x = y = 0;
			picked = java.util.Arrays.asList(SLICES).indexOf(Guns.held(Minecraft.getInstance().player));
		}

		@Override
		public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {}

		@Override
		public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
			x = y = 0;
			move(mouseX - width / 2.0, mouseY - height / 2.0);
			WeaponWheel.draw(g);
		}

		@Override
		public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent e, boolean doubleClick) {
			Guns.Gun gun = SLICES[picked];
			onClose();
			take(minecraft, minecraft.player, gun);
			return true;
		}

		@Override
		public boolean isPauseScreen() {
			return false;
		}
	}

	/** Where in the inventory such a gun is, the fullest one, or -1. */
	private static int find(Inventory inventory, Guns.Gun gun) {
		int best = -1;
		for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
			ItemStack s = inventory.getItem(i);
			if (s.is(gun.item) && (best < 0 || Guns.loaded(s) > Guns.loaded(inventory.getItem(best)))) best = i;
		}
		return best;
	}

	private static void take(Minecraft mc, LocalPlayer p, Guns.Gun gun) {
		if (Guns.held(p) == gun) return;
		Inventory inventory = p.getInventory();
		int hotbar = Inventory.getSelectionSize(), slot = -1;
		if (gun != null) slot = find(inventory, gun);
		else for (int i = hotbar - 1; i >= 0; i--) { // an empty slot, or else anything that is no gun
			ItemStack s = inventory.getItem(i);
			if (s.isEmpty() || !(s.getItem() instanceof Guns.GunItem) && (slot < 0 || !inventory.getItem(slot).isEmpty())) slot = i;
		}
		if (slot < 0) return;
		if (slot >= hotbar) { // it comes out of the backpack, as with a number key in the inventory
			if (p.containerMenu != p.inventoryMenu) return;
			int to = inventory.getSelectedSlot();
			if (Guns.held(p) == null) for (int i = 0; i < hotbar && !inventory.getItem(to).isEmpty(); i++) if (inventory.getItem(i).isEmpty()) to = i;
			mc.gameMode.handleContainerInput(p.inventoryMenu.containerId, slot, to, ContainerInput.SWAP, p); // both number these slots alike
			slot = to;
		}
		inventory.setSelectedSlot(slot);
	}

	private static void draw(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer p = mc.player;
		if (p == null) return;
		int w = g.guiWidth(), h = g.guiHeight(), size = Math.min(230, h - 16), cx = w / 2, cy = h / 2;
		if (open) g.fill(0, 0, w, h, 0x78000010);
		String rounds = p.hasInfiniteMaterials() ? "∞" : "" + p.getInventory().countItem(Guns.BULLETS);
		for (int i = 0; i < SLICES.length; i++) {
			int slot = SLICES[i] == null ? -1 : find(p.getInventory(), SLICES[i]);
			boolean has = SLICES[i] == null || slot >= 0;
			float angle = Mth.TWO_PI * i / SLICES.length;
			g.pose().pushMatrix();
			g.pose().translate(cx, cy);
			g.pose().rotate(angle);
			g.blit(RenderPipelines.GUI_TEXTURED, SLICE, -size / 2, -size / 2, 0, 0, size, size, 256, 256, 256, 256, i == picked ? 0xF0FF5FB8 : has ? 0xB0101018 : 0x60101018);
			g.pose().popMatrix();
			int x = cx + Math.round(Mth.sin(angle) * size * 0.36F), y = cy - Math.round(Mth.cos(angle) * size * 0.36F);
			if (SLICES[i] == null) g.centeredText(mc.font, Component.translatable("gui.jollymod.unarmed"), x, y - 4, 0xFFFFFFFF);
			if (slot < 0) continue;
			ItemStack stack = p.getInventory().getItem(slot);
			g.pose().pushMatrix();
			g.pose().translate(x, y - 3);
			g.pose().scale(size / 62F, size / 62F);
			g.item(stack, -8, -8);
			g.pose().popMatrix();
			g.centeredText(mc.font, Guns.loaded(stack) + " / " + rounds, x, y + size / 20, Guns.loaded(stack) == 0 ? 0xFFFF4A5E : 0xFFFFFFFF);
		}
		Guns.Gun gun = SLICES[picked];
		g.centeredText(mc.font, gun == null ? Component.translatable("gui.jollymod.unarmed") : new ItemStack(gun.item).getHoverName(), cx, cy - 9, 0xFFFFFFFF);
		if (gun != null && find(p.getInventory(), gun) < 0) g.centeredText(mc.font, Component.translatable("gui.jollymod.no_gun"), cx, cy + 3, 0xFFB0B0B8);
	}
}
