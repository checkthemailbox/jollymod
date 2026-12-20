package dev.jolly.client;

import dev.jolly.net.Net;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/** What Jabba remembers building: pick one and he tears it down. Looks like {@link JabbaBuildScreen}. */
public class JabbaBuildsScreen extends Screen {
	private static final int W = 230, H = 180, ROWS = 5, ROW = 24, LIST_X = 8, LIST_Y = 22;
	private final Screen parent;
	private final Net.JabbaBuildsS2C builds;
	private Net.BuiltEntry picked;
	private boolean sure;
	private int row, left, top;
	private Button destroy;

	public JabbaBuildsScreen(Screen parent, Net.JabbaBuildsS2C builds) {
		super(Component.literal("What should Jabba destroy?"));
		this.parent = parent;
		this.builds = builds;
	}

	@Override
	protected void init() {
		left = (width - W) / 2;
		top = (height - H) / 2;
		destroy = addRenderableWidget(Button.builder(Component.empty(), b -> {
			if (sure) {
				ClientPlayNetworking.send(new Net.JabbaDestroyC2S(builds.menu(), picked.id()));
				minecraft.gui.setScreen(parent); // the server closes it when he goes
			} else pick(picked, true);
		}).bounds(left + W - 98, top + 154, 90, 16).build());
		pick(picked, false);
	}

	private void pick(Net.BuiltEntry build, boolean sure) {
		picked = build;
		this.sure = sure;
		destroy.active = build != null;
		destroy.setMessage(Component.literal(sure ? "Sure? Destroy!" : "Destroy"));
	}

	private int rows() {
		return Math.max(0, builds.builds().size() - ROWS);
	}

	private Net.BuiltEntry at(double mx, double my) {
		int r = Mth.floor((my - top - LIST_Y) / ROW), i = row + r;
		return mx < left + LIST_X || mx >= left + W - 18 || r < 0 || r >= ROWS || i >= builds.builds().size() ? null : builds.builds().get(i);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		var build = at(e.x(), e.y());
		if (build == null) return super.mouseClicked(e, doubleClick);
		pick(build, false);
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
		int x = left + LIST_X, y = top + LIST_Y, w = W - 26, h = ROWS * ROW;
		g.fill(x, y, x + w, y + h, 0xFF8B8B8B);
		var hover = at(mouseX, mouseY);
		for (int i = 0; i < ROWS && row + i < builds.builds().size(); i++) {
			var build = builds.builds().get(row + i);
			if (build == picked || build == hover) g.fill(x, y + i * ROW, x + w, y + (i + 1) * ROW, build == picked ? 0xFF3F7A28 : 0xFF6E6E6E);
			var at = build.at();
			g.text(font, font.plainSubstrByWidth(build.name(), w - 6), x + 3, y + i * ROW + 3, 0xFFFFFFFF, false);
			g.text(font, build.blocks() + " blocks, " + (build.here() ? "at " + at.getX() + " " + at.getY() + " " + at.getZ() : "in another dimension"), x + 3, y + i * ROW + 13, 0xFFD8D8D8, false);
		}
		if (builds.builds().isEmpty()) g.textWithWordWrap(font, Component.literal("He has not built anything that he remembers. Press Build and give him a schematic."), x + 6, y + 8, w - 12, 0xFFFFFFFF);
		int thumb = Math.max(10, h * ROWS / (rows() + ROWS)), sx = x + w + 4, sy = y + (rows() == 0 ? 0 : (h - thumb) * row / rows());
		g.fill(sx, y, sx + 6, y + h, 0xFF8B8B8B);
		g.fill(sx, sy, sx + 6, sy + thumb, 0xFF404040);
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
