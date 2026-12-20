package dev.jolly.client;

import dev.jolly.entity.JabbaFetch;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Locale;

/** Pick an item, how many, and send Jabba out for it. In the colours of the game's own containers, like {@link JabbaScreen}. */
public class JabbaFetchScreen extends Screen {
	private static final int W = 190, H = 208, COLUMNS = 9, ROWS = 6, CELL = 18, GRID_X = 8, GRID_Y = 40;
	private static final int[] STEPS = {-16, -1, 1, 16};
	private final Screen parent;
	private final int menu;
	private final Button[] steps = new Button[STEPS.length];
	private String search = "";
	private final List<Item> items;
	private List<Item> found;
	private Item picked;
	private int count = 1, row, left, top;
	private Button send;

	/** @param end whether he knows a way to the End; its blocks are not on the list otherwise */
	public JabbaFetchScreen(Screen parent, int menu, boolean end) {
		super(Component.literal("What should Jabba get?"));
		this.parent = parent;
		this.menu = menu;
		items = found = JabbaFetch.items().stream().filter(i -> end || !JabbaFetch.end(i)).toList();
	}

	@Override
	protected void init() {
		left = (width - W) / 2;
		top = (height - H) / 2;
		EditBox box = new EditBox(font, left + GRID_X, top + 20, W - 16, 16, Component.literal("Search"));
		box.setHint(Component.literal("Search..."));
		box.setValue(search);
		box.setResponder(s -> {
			search = s;
			String wanted = s.strip().toLowerCase(Locale.ROOT);
			found = items.stream().filter(i -> new ItemStack(i).getItemName().getString().toLowerCase(Locale.ROOT).contains(wanted)).toList();
			row = 0;
		});
		addRenderableWidget(box);
		setInitialFocus(box);
		for (int i = 0; i < STEPS.length; i++) {
			int step = STEPS[i];
			steps[i] = addRenderableWidget(Button.builder(Component.literal((step > 0 ? "+" : "") + step), b -> {
				count = Mth.clamp(step == 16 && count == 1 ? 16 : count + step, 1, JabbaFetch.most(picked));
				update();
			}).bounds(left + GRID_X + (i * 26 + (i < 2 ? 0 : 28)), top + 184, 24, 16).build());
		}
		send = addRenderableWidget(Button.builder(Component.literal("Send"), b -> {
			ClientPlayNetworking.send(new Net.JabbaFetchC2S(menu, picked, count));
			minecraft.gui.setScreen(parent); // the server closes it when he goes
		}).bounds(left + W - 50, top + 184, 42, 16).build());
		update();
	}

	private void update() {
		for (Button step : steps) step.active = picked != null;
		send.active = picked != null;
	}

	private int rows() {
		return Math.max(0, (found.size() + COLUMNS - 1) / COLUMNS - ROWS);
	}

	/** The item under the mouse, or null. */
	private Item at(double mx, double my) {
		int c = Mth.floor((mx - left - GRID_X) / CELL), r = Mth.floor((my - top - GRID_Y) / CELL), i = (row + r) * COLUMNS + c;
		return c < 0 || c >= COLUMNS || r < 0 || r >= ROWS || i >= found.size() ? null : found.get(i);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		Item item = at(e.x(), e.y());
		if (item == null) return super.mouseClicked(e, doubleClick);
		picked = item;
		count = Math.min(count, JabbaFetch.most(item));
		update();
		return true;
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		row = Mth.clamp(row - (int) Math.signum(dy), 0, rows());
		return true;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
		super.extractBackground(g, mouseX, mouseY, a);
		int r = left + W, b = top + H;
		g.fill(left + 1, top, r - 1, b, 0xFF000000);
		g.fill(left, top + 1, r, b - 1, 0xFF000000);
		g.fill(left + 1, top + 1, r - 1, b - 1, 0xFFFFFFFF);
		g.fill(left + 3, top + 3, r - 1, b - 1, 0xFF555555);
		g.fill(left + 3, top + 3, r - 3, b - 3, 0xFFC6C6C6);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
		super.extractRenderState(g, mouseX, mouseY, a);
		g.text(font, title, left + 8, top + 8, 0xFF404040, false);
		Item hover = at(mouseX, mouseY);
		for (int i = 0; i < COLUMNS * ROWS; i++) {
			int x = left + GRID_X + i % COLUMNS * CELL, y = top + GRID_Y + i / COLUMNS * CELL, n = row * COLUMNS + i;
			Item item = n < found.size() ? found.get(n) : null;
			g.fill(x, y, x + 18, y + 18, 0xFFFFFFFF);
			g.fill(x, y, x + 17, y + 17, 0xFF373737);
			g.fill(x + 1, y + 1, x + 17, y + 17, item != null && item == picked ? 0xFF5FA83C : item != null && item == hover ? 0xFFB5B5B5 : 0xFF8B8B8B);
			if (item != null) g.item(new ItemStack(item), x + 1, y + 1);
		}
		int track = ROWS * CELL, thumb = Math.max(10, track * ROWS / (rows() + ROWS)), sx = left + GRID_X + COLUMNS * CELL + 4;
		int sy = top + GRID_Y + (rows() == 0 ? 0 : (track - thumb) * row / rows());
		g.fill(sx, top + GRID_Y, sx + 6, top + GRID_Y + track, 0xFF8B8B8B);
		g.fill(sx, sy, sx + 6, sy + thumb, 0xFF404040);
		if (picked == null) g.text(font, "Click an item to pick it.", left + 8, top + 155, 0xFF404040, false);
		else {
			g.item(new ItemStack(picked), left + 8, top + 154);
			g.text(font, font.plainSubstrByWidth(new ItemStack(picked).getItemName().getString(), W - 40), left + 28, top + 153, 0xFF404040, false);
			int seconds = JabbaFetch.seconds(picked) * count;
			g.text(font, (seconds < 60 ? seconds + " s" : (seconds + 30) / 60 + " min") + (JabbaFetch.nether(picked) ? " plus a trip through a Nether portal." : JabbaFetch.end(picked) ? " plus a trip through an End portal." : " plus the trip. Most: " + JabbaFetch.most(picked)), left + 28, top + 164, 0xFF606060, false);
			g.centeredText(font, "" + count, left + GRID_X + 65, top + 188, 0xFFFFFFFF);
		}
		if (hover != null) g.setTooltipForNextFrame(font, new ItemStack(hover), mouseX, mouseY);
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
