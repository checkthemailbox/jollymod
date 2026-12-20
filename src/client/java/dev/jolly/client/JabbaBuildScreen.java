package dev.jolly.client;

import dev.jolly.JollyMod;
import dev.jolly.entity.JabbaPlan;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/** Pick a schematic from the folder that Litematica uses as well, and give it to Jabba. Looks like {@link JabbaFetchScreen}. */
public class JabbaBuildScreen extends Screen {
	private static final int W = 230, H = 200, ROWS = 9, ROW = 14, LIST_X = 8, LIST_Y = 40;
	private static final Path FOLDER = FabricLoader.getInstance().getGameDir().resolve("schematics");
	private final Screen parent;
	private final int menu;
	private String search = "", problem = "";
	private List<Path> files = List.of(), found = List.of();
	private Path picked;
	private int row, left, top;
	private Button send;

	public JabbaBuildScreen(Screen parent, int menu) {
		super(Component.literal("What should Jabba build?"));
		this.parent = parent;
		this.menu = menu;
	}

	@Override
	protected void init() {
		left = (width - W) / 2;
		top = (height - H) / 2;
		list();
		EditBox box = new EditBox(font, left + LIST_X, top + 20, W - 16, 16, Component.literal("Search"));
		box.setHint(Component.literal("Search..."));
		box.setValue(search);
		box.setResponder(s -> {
			search = s;
			filter();
		});
		addRenderableWidget(box);
		setInitialFocus(box);
		addRenderableWidget(Button.builder(Component.literal("Open folder"), b -> com.mojang.blaze3d.Blaze3D.openPath(FOLDER)).bounds(left + LIST_X, top + 176, 74, 16).build());
		send = addRenderableWidget(Button.builder(Component.literal("Send"), b -> send()).bounds(left + W - 50, top + 176, 42, 16).build());
		send.active = picked != null;
	}

	/** Files dropped into the folder show up when this is opened again, or when the window gets the focus back. */
	private void list() {
		try {
			Files.createDirectories(FOLDER);
			try (var walk = Files.walk(FOLDER, 6)) {
				files = walk.filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).matches(".*\\.(litematic|schem|nbt)") && Files.isRegularFile(p)).sorted().toList();
			}
		} catch (IOException | java.io.UncheckedIOException e) {
			JollyMod.LOG.warn("Could not list the schematics", e);
			problem = "Can't read the schematics folder.";
		}
		filter();
	}

	private void filter() {
		String wanted = search.strip().toLowerCase(Locale.ROOT);
		found = files.stream().filter(p -> name(p).toLowerCase(Locale.ROOT).contains(wanted)).toList();
		row = 0;
	}

	private static String name(Path file) {
		return FOLDER.relativize(file).toString();
	}

	private void send() {
		try {
			if (Files.size(picked) > JabbaPlan.MAX_FILE) {
				problem = "That file is too big: at most " + (JabbaPlan.MAX_FILE >> 20) + " MB.";
				return;
			}
			String name = picked.getFileName().toString();
			name = name.substring(0, name.lastIndexOf('.'));
			ClientPlayNetworking.send(new Net.JabbaBuildC2S(menu, name.substring(0, Math.min(40, name.length())), Files.readAllBytes(picked)));
			minecraft.gui.setScreen(parent); // the server closes it when he goes
		} catch (IOException e) {
			JollyMod.LOG.warn("Could not read {}", picked, e);
			problem = "Can't read that file.";
		}
	}

	private int rows() {
		return Math.max(0, found.size() - ROWS);
	}

	private Path at(double mx, double my) {
		int r = Mth.floor((my - top - LIST_Y) / ROW), i = row + r;
		return mx < left + LIST_X || mx >= left + W - 18 || r < 0 || r >= ROWS || i >= found.size() ? null : found.get(i);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent e, boolean doubleClick) {
		Path file = at(e.x(), e.y());
		if (file == null) return super.mouseClicked(e, doubleClick);
		picked = file;
		problem = "";
		send.active = true;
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
		Path hover = at(mouseX, mouseY);
		for (int i = 0; i < ROWS && row + i < found.size(); i++) {
			Path file = found.get(row + i);
			if (file.equals(picked) || file.equals(hover)) g.fill(x, y + i * ROW, x + w, y + (i + 1) * ROW, file.equals(picked) ? 0xFF3F7A28 : 0xFF6E6E6E);
			g.text(font, font.plainSubstrByWidth(name(file), w - 6), x + 3, y + i * ROW + 3, 0xFFFFFFFF, false);
		}
		if (found.isEmpty()) g.textWithWordWrap(font, Component.literal(files.isEmpty() ? "Put .litematic, .schem or structure .nbt files in the schematics folder, then open this again." : "Nothing found."), x + 6, y + 8, w - 12, 0xFFFFFFFF);
		int thumb = Math.max(10, h * ROWS / (rows() + ROWS)), sx = x + w + 4, sy = y + (rows() == 0 ? 0 : (h - thumb) * row / rows());
		g.fill(sx, y, sx + 6, y + h, 0xFF8B8B8B);
		g.fill(sx, sy, sx + 6, sy + thumb, 0xFF404040);
		if (!problem.isEmpty()) g.text(font, font.plainSubstrByWidth(problem, 92), left + 86, top + 180, 0xFFA01010, false);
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
