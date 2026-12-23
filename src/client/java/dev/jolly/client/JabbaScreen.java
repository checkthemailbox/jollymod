package dev.jolly.client;

import dev.jolly.entity.Jabba;
import dev.jolly.entity.JabbaJob;
import dev.jolly.entity.JabbaMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

/** Jabba's gear, his pack, buttons for his jobs, and beside them the blocks he can be sent for. Drawn without a texture, in the colours of the game's own containers. */
public class JabbaScreen extends AbstractContainerScreen<JabbaMenu> {
	private static final String[] NEEDS = {"He stops working and comes home.",
		"Needs a pickaxe. He digs down and tunnels for ore: an iron one or better goes down to the diamonds.",
		"Needs an axe. He fells trees.", "Needs a shovel. He digs sand, gravel, clay and mud."};
	private static final String[] GROUPS = {"", "Ores and stone", "Trees", "Ground"};
	private static final int PANEL = 178, COLUMNS = 5, CELL = 18;
	private final Button[] jobs = new Button[NEEDS.length];
	private final List<Button> picks = new ArrayList<>();
	private Button fetch, build, destroy, farm;
	private final int[] groupY = new int[GROUPS.length];

	public JabbaScreen(JabbaMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title, PANEL + COLUMNS * CELL + 8, 226);
	}

	@Override
	protected void init() {
		super.init();
		for (int i = 0; i < jobs.length; i++) {
			int id = i, column = i == JabbaMenu.COME_HOME ? 4 : i - 1; // "come home" goes last
			String label = i == JabbaMenu.COME_HOME ? "Home" : JabbaJob.Kind.values()[i].label;
			String trip = i == JabbaMenu.COME_HOME ? "" : " He travels far away first, and brings everything back here.";
			jobs[i] = addRenderableWidget(Button.builder(Component.literal(label), b -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id))
				.bounds(leftPos + 7 + column * 33, topPos + 39, 31, 16).tooltip(Tooltip.create(Component.literal(NEEDS[i] + trip))).build());
		}
		fetch = addRenderableWidget(Button.builder(Component.literal("Items"), b -> minecraft.gui.setScreen(new JabbaFetchScreen(this, menu.containerId, menu.job.get(JabbaMenu.END) != 0)))
			.bounds(leftPos + 136, topPos + 18, 34, 16).tooltip(Tooltip.create(Component.literal("Send him out for building blocks. Needs no tool. For blocks from the Nether he needs a Nether portal near here, and for those from the End a lit End portal."))).build());
		build = addRenderableWidget(Button.builder(Component.literal("Build"), b -> {
			if (ready()) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, JabbaJob.Kind.BUILD.ordinal());
			else minecraft.gui.setScreen(new JabbaBuildScreen(this, menu.containerId));
		}).bounds(leftPos + 7 + 3 * 33, topPos + 39, 31, 16).tooltip(Tooltip.create(Component.literal("Give him a schematic. He gets the materials, comes back, and builds it where you want it."))).build());
		destroy = addRenderableWidget(Button.builder(Component.literal("Destroy"), b -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, JabbaJob.Kind.DESTROY.ordinal()))
			.bounds(leftPos + 124, topPos + 57, 46, 15).tooltip(Tooltip.create(Component.literal("He remembers what he built. Pick one and he tears it down again."))).build());
		farm = addRenderableWidget(Button.builder(Component.literal("Farm"), b -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, JabbaJob.Kind.FARM.ordinal()))
			.bounds(leftPos + 91, topPos + 57, 31, 15).tooltip(Tooltip.create(Component.literal("Needs no tool. He stays here, harvests what is ripe within 24 blocks, plants it again, and puts it all into a chest of his own."))).build());
		picks.clear();
		int y = 6;
		for (var kind : JabbaJob.Kind.values()) {
			if (kind == JabbaJob.Kind.NONE || kind.tools == null) continue;
			groupY[kind.ordinal()] = y;
			y += 11;
			int n = 0;
			for (int i = 0; i < JabbaJob.CHOICES.size(); i++) {
				var choice = JabbaJob.CHOICES.get(i);
				if (choice.kind() == kind) picks.add(addRenderableWidget(new Pick(i, choice.icon(), leftPos + PANEL + n % COLUMNS * CELL, topPos + y + n++ / COLUMNS * CELL)));
			}
			y += (n + COLUMNS - 1) / COLUMNS * CELL + 4;
		}
		groupY[0] = y;
		containerTick();
	}

	/** A block to pick: green while he is sent for it. */
	private class Pick extends Button {
		private final int choice;
		private final ItemStack icon;

		Pick(int choice, Block block, int x, int y) {
			super(x, y, CELL, CELL, block.getName(), b -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, JabbaMenu.PICK + choice), DEFAULT_NARRATION);
			this.choice = choice;
			this.icon = new ItemStack(block);
			setTooltip(Tooltip.create(block.getName()));
		}

		@Override
		protected MutableComponent createNarrationMessage() {
			return super.createNarrationMessage().append(menu.picked(choice) ? ", picked" : ", not picked");
		}

		@Override
		protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
			int x = getX(), y = getY();
			boolean on = menu.picked(choice);
			g.fill(x, y, x + CELL, y + CELL, on ? 0xFF1E7A1E : isHoveredOrFocused() ? 0xFFFFFFFF : 0xFF8B8B8B);
			g.fill(x + 1, y + 1, x + CELL - 1, y + CELL - 1, on ? 0xFF6FE06F : 0xFFA8A8A8);
			g.fakeItem(icon, x + 1, y + 1);
		}
	}

	/** Back with all materials, waiting for the spot. */
	private boolean ready() {
		return menu.job.get(0) == JabbaJob.Kind.BUILD.ordinal() && menu.job.get(1) == JabbaJob.Phase.READY.ordinal();
	}

	@Override
	protected void containerTick() {
		boolean working = menu.job.get(0) != 0;
		for (int i = 0; i < jobs.length; i++) jobs[i].active = working == (i == JabbaMenu.COME_HOME);
		fetch.active = !working;
		build.active = !working || ready();
		destroy.visible = farm.visible = !working; // the text beside it needs the room then
		for (Button pick : picks) pick.active = !working;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
		super.extractBackground(g, mouseX, mouseY, a);
		int x = leftPos, y = topPos, r = x + imageWidth, b = y + imageHeight;
		g.fill(x + 1, y, r - 1, b, 0xFF000000);
		g.fill(x, y + 1, r, b - 1, 0xFF000000);
		g.fill(x + 1, y + 1, r - 1, b - 1, 0xFFFFFFFF);
		g.fill(x + 3, y + 3, r - 1, b - 1, 0xFF555555);
		g.fill(x + 3, y + 3, r - 3, b - 3, 0xFFC6C6C6);
		for (Slot slot : menu.slots) {
			int sx = x + slot.x - 1, sy = y + slot.y - 1;
			g.fill(sx, sy, sx + 18, sy + 18, 0xFFFFFFFF);
			g.fill(sx, sy, sx + 17, sy + 17, 0xFF373737);
			g.fill(sx + 1, sy + 1, sx + 17, sy + 17, 0xFF8B8B8B);
		}
	}

	@Override
	protected void extractLabels(GuiGraphicsExtractor g, int mouseX, int mouseY) {
		super.extractLabels(g, mouseX, mouseY);
		var kind = JabbaJob.Kind.values()[Math.floorMod(menu.job.get(0), JabbaJob.Kind.values().length)];
		String doing = kind == JabbaJob.Kind.NONE ? "Give him a job." : ready() ? "Press Build to pick the spot." : switch (JabbaJob.Phase.values()[Math.floorMod(menu.job.get(1), JabbaJob.Phase.values().length)]) {
			case OUT -> "Leaving";
			case WORK -> kind == JabbaJob.Kind.FARM ? "Farming" : "Working";
			case BUILDING -> kind == JabbaJob.Kind.DESTROY ? "Tearing down" : "Building";
			default -> "Coming home";
		} + ", " + dev.jolly.entity.JabbaMenu.distanceText(menu.job.get(2)) + " away";
		g.text(font, doing, 8, 60, 0xFF404040, false);
		for (int i = 1; i < GROUPS.length; i++) g.text(font, GROUPS[i], PANEL, groupY[i], 0xFF404040, false);
		boolean any = IntStream.range(0, JabbaJob.CHOICES.size()).anyMatch(menu::picked);
		g.text(font, any ? "He goes only" : "Pick blocks, or", PANEL, groupY[0] + 2, 0xFF404040, false);
		g.text(font, any ? "for green ones." : "he takes any.", PANEL, groupY[0] + 12, 0xFF404040, false);
	}
}
