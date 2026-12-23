package dev.jolly.client;

import dev.jolly.entity.Car;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Right-click a working Jabba:
 * <ul>
 * <li>the gas station attendant asks if he should fill up your car or if you'd like to see the shop;</li>
 * <li>the mechanic asks which of your cars to fix, listing each with how damaged it is and what broke off, and fetches the
 * one you pick into his garage.</li>
 * </ul>
 */
public class WorkerScreen extends Screen {
	private static final int ROW = 24;
	private final Net.WorkerS2C data;
	private final boolean mechanic;

	private WorkerScreen(Net.WorkerS2C data) {
		super(Component.literal(data.role() == 1 ? "Jabba the Mechanic" : "Jolly Gas"));
		this.data = data;
		this.mechanic = data.role() == 1;
	}

	public static void open(Net.WorkerS2C data) {
		Minecraft mc = Minecraft.getInstance();
		if (data.role() == 2) {
			Car car = data.cars().isEmpty() || !(mc.level.getEntity(java.util.UUID.fromString(data.cars().getFirst().id())) instanceof Car c) ? null : c;
			mc.gui.setScreen(new TuningScreen(data, car));
		} else mc.gui.setScreen(new WorkerScreen(data));
	}

	private void act(int action, String car) {
		ClientPlayNetworking.send(new Net.WorkerC2S(data.worker(), action, car));
		onClose();
	}

	private int panelTop() {
		int rows = mechanic ? Math.max(1, Math.min(data.cars().size(), 7)) : 2;
		return height / 2 - (50 + rows * ROW) / 2;
	}

	@Override
	protected void init() {
		int w = 300, x = width / 2 - w / 2, y = panelTop() + 44;
		if (!mechanic) {
			addRenderableWidget(Button.builder(Component.literal("⛽ Fill up my car (free)"), b -> act(Net.FILL_UP, "")).bounds(x + 20, y, w - 40, 20).build());
			addRenderableWidget(Button.builder(Component.literal("🛒 Shop: candy, drinks & coal"), b -> act(Net.SHOP, "")).bounds(x + 20, y + ROW, w - 40, 20).build());
			return;
		}
		List<Net.CarEntry> cars = data.cars();
		for (int i = 0; i < Math.min(cars.size(), 7); i++) {
			Net.CarEntry e = cars.get(i);
			Car.Kind kind = Car.Kind.byName(e.kind());
			int damage = Math.round(e.wear() * 100);
			int broken = Integer.bitCount(e.lost() & Car.GONE), bent = Integer.bitCount(e.lost() >> Car.PARTS.length);
			String label = Component.translatable("item.jollymod." + kind.id).getString() + ": " + damage + "% damage"
				+ (broken > 0 ? ", " + broken + (broken == 1 ? " part" : " parts") + " off" : "") + (bent > 0 ? ", " + bent + " bent" : "");
			boolean fine = e.wear() <= 0 && e.lost() == 0;
			Button b = Button.builder(Component.literal(fine ? label + " ✔" : label), x2 -> act(Net.REPAIR, e.id())).bounds(x + 8, y + i * ROW, w - 16, 20).build();
			b.active = !fine && data.busy().isEmpty();
			addRenderableWidget(b);
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
		int w = 300, x = width / 2 - w / 2, top = panelTop();
		int rows = mechanic ? Math.max(1, Math.min(data.cars().size(), 7)) : 2;
		int h = 54 + rows * ROW;
		g.fill(0, 0, width, height, 0x80000000);
		g.fill(x, top, x + w, top + h, 0xF0141418);
		int accent = mechanic ? 0xFFF2C230 : 0xFF3FAE49;
		g.fill(x, top, x + w, top + 3, accent);
		g.centeredText(font, title.getString(), width / 2, top + 9, accent);
		String line = mechanic
			? data.cars().isEmpty() ? "You don't have any cars yet. Drive one and it's yours!" : "Which car should I fix? (free, about 20 s)"
			: "Hi there! What can I do for you?";
		if (!data.busy().isEmpty()) line = data.busy();
		g.centeredText(font, line, width / 2, top + 24, 0xFFD0D0D8);
		if (mechanic && !data.cars().isEmpty()) {
			for (int i = 0; i < Math.min(data.cars().size(), 7); i++) {
				Net.CarEntry e = data.cars().get(i);
				g.text(font, e.where(), x + w + 6, top + 44 + i * ROW + 6, 0xFF8E8E93, true);
			}
		}
		super.extractRenderState(g, mouseX, mouseY, delta);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
		// drawn in extractRenderState
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
