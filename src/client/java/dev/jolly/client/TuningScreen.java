package dev.jolly.client;

import dev.jolly.entity.Car;
import dev.jolly.entity.Tune;
import dev.jolly.feature.Shop;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/** Jabba the Tuner's screen, at the left so the car beside it shows every colour at once: engine, tyres, paint and neon, and what it all costs. */
public class TuningScreen extends Screen {
	private static final int X = 14, W = 176, SWATCH = 18, H = 206;
	private final Net.WorkerS2C data;
	private final @Nullable Car car;
	private Tune now = Tune.of(0), want = now;
	private Button fit;

	TuningScreen(Net.WorkerS2C data, @Nullable Car car) {
		super(Component.literal("Jabba's Tuning"));
		this.data = data;
		this.car = car;
		if (car != null) want = now = car.tune();
	}

	private int top() {
		return Math.max(4, height / 2 - H / 2);
	}

	@Override
	protected void init() {
		if (car == null || !data.busy().isEmpty()) return;
		minecraft.player.lookAt(EntityAnchorArgument.Anchor.EYES, car.position().add(0, 0.6, 0));
		int y = top();
		for (int row = 0; row < 2; row++) {
			boolean engine = row == 0;
			addRenderableWidget(Button.builder(Component.literal("-"), b -> stage(engine, -1)).bounds(X + W - 62, y + 26 + row * 22, 18, 18).build());
			addRenderableWidget(Button.builder(Component.literal("+"), b -> stage(engine, 1)).bounds(X + W - 26, y + 26 + row * 22, 18, 18).build());
		}
		fit = addRenderableWidget(Button.builder(Component.empty(), b -> {
			ClientPlayNetworking.send(new Net.WorkerC2S(data.worker(), Net.TUNE | want.bits() << 4, data.cars().getFirst().id()));
			onClose();
		}).bounds(X + 8, y + H - 26, W - 16, 20).build());
		show();
	}

	private void stage(boolean engine, int by) {
		int e = Math.clamp(want.engine() + (engine ? by : 0), now.engine(), Tune.STAGES), t = Math.clamp(want.tyres() + (engine ? 0 : by), now.tyres(), Tune.STAGES);
		want = new Tune(e, t, want.paint(), want.neon());
		show();
	}

	private void show() {
		car.tryOn = -1;
		if (!want.equals(now)) car.tryOn = want.bits();
		int cost = now.cost(want), have = Shop.emeralds(minecraft.player);
		fit.active = !want.equals(now) && (cost <= have || minecraft.player.hasInfiniteMaterials());
		fit.setMessage(Component.literal(want.equals(now) ? "Pick something" : "Fit it for " + Shop.price(cost) + (cost > have && !minecraft.player.hasInfiniteMaterials() ? " (you have " + have + ")" : "")));
	}

	/** The colour under the mouse in the list that starts at y (0: factory paint or no neon), or -1. */
	private static int swatch(double mx, double my, int y) {
		int i = (int) Math.floor((mx - X - 8) / SWATCH), j = (int) Math.floor((my - y) / SWATCH), n = j * 9 + i;
		return i < 0 || i > 8 || j < 0 || n > Tune.COLOURS.length ? -1 : n;
	}

	@Override
	public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean twice) {
		if (fit != null) {
			int paint = swatch(event.x(), event.y(), top() + 84), neon = swatch(event.x(), event.y(), top() + 136);
			if (paint >= 0 || neon >= 0) {
				want = new Tune(want.engine(), want.tyres(), paint >= 0 ? paint : want.paint(), neon >= 0 ? neon : want.neon());
				show();
				return true;
			}
		}
		return super.mouseClicked(event, twice);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
		int y = top();
		g.fill(X, y, X + W, y + H, 0xE6101016);
		g.fill(X, y, X + W, y + 2, 0xFFFF5FB8);
		g.fill(X, y + H - 2, X + W, y + H, 0xFF17C3B2);
		g.centeredText(font, title.getString(), X + W / 2, y + 9, 0xFFFF5FB8);
		if (fit == null) {
			g.textWithWordWrap(font, Component.literal(data.busy().isEmpty() ? "Drive your car in here, park it between the lights and talk to me again." : data.busy()), X + 10, y + 40, W - 20, 0xFFE0E0E8);
			super.extractRenderState(g, mx, my, delta);
			return;
		}
		for (int row = 0; row < 2; row++) {
			int stage = row == 0 ? want.engine() : want.tyres(), had = row == 0 ? now.engine() : now.tyres();
			g.text(font, row == 0 ? "Engine" : "Tyres", X + 9, y + 31 + row * 22, 0xFFE0E0E8, false);
			for (int i = 0; i < Tune.STAGES; i++) g.fill(X + 52 + i * 18, y + 31 + row * 22, X + 66 + i * 18, y + 38 + row * 22, i < had ? 0xFF17C3B2 : i < stage ? 0xFFFF5FB8 : 0xFF34343E);
			g.centeredText(font, "" + stage, X + W - 35, y + 31 + row * 22, 0xFFFFFFFF);
		}
		swatches(g, "Paint", y + 84, want.paint(), mx, my);
		swatches(g, "Neon", y + 136, want.neon(), mx, my);
		super.extractRenderState(g, mx, my, delta);
	}

	private void swatches(GuiGraphicsExtractor g, String name, int y, int on, int mx, int my) {
		g.text(font, name, X + 9, y - 11, 0xFFE0E0E8, false);
		int over = swatch(mx, my, y);
		for (int n = 0; n <= Tune.COLOURS.length; n++) {
			int x = X + 8 + n % 9 * SWATCH, at = y + n / 9 * SWATCH;
			if (n == on || n == over) g.fill(x, at, x + SWATCH - 2, at + SWATCH - 2, n == on ? 0xFFFFFFFF : 0xFF80808C);
			g.fill(x + 2, at + 2, x + SWATCH - 4, at + SWATCH - 4, n == 0 ? 0xFF24242C : 0xFF000000 | Tune.COLOURS[n - 1]);
			if (n == 0) g.centeredText(font, "x", x + SWATCH / 2 - 1, at + 3, 0xFFB0B0BC);
		}
	}

	@Override
	public void removed() {
		if (car != null) car.tryOn = -1;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float a) {
		// the car is to be seen
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
