package dev.jolly.client.phone;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;

/** One app on the JollyPhone. Coordinates are phone-screen pixels: (0,0) top-left, W x H. */
public abstract class PhoneApp {
	public final String name, glyph;
	public final int color;
	protected PhoneScreen phone;

	protected PhoneApp(String name, String glyph, int color) {
		this.name = name;
		this.glyph = glyph;
		this.color = color;
	}

	public void attach(PhoneScreen phone) { this.phone = phone; }
	public void open() {}
	public void close() {}
	public void tick() {}
	public int badge() { return 0; }
	/** Light status bar text on this app's top? (dark backgrounds) */
	public boolean lightStatusBar() { return Ui.dark(); }

	public abstract void draw(Canvas g, int w, int h, double mx, double my, float delta);

	/** Content only the GPU can draw (web page, camera feed), on top of {@link #draw}. Same coordinates. */
	public void drawGpu(GuiGraphicsExtractor g, int w, int h) {}

	public boolean click(double mx, double my, int button) { return false; }
	public boolean release(double mx, double my, int button) { return false; }
	public boolean drag(double mx, double my, double dx, double dy) { return false; }
	public boolean scroll(double mx, double my, double amount) { return false; }
	public void mouseMoved(double mx, double my) {}
	public boolean key(KeyEvent e) { return false; }
	public boolean keyReleased(KeyEvent e) { return false; }
	public boolean charTyped(CharacterEvent e) { return false; }
	/** Back gesture/escape. Return true if handled inside the app (e.g. leave a sub page). */
	public boolean back() { return false; }

	/** Standard large iOS title + optional back chevron. Returns the y below it. */
	protected int header(Canvas g, int w, String title, String backLabel) {
		int y = PhoneScreen.STATUS_H + 2;
		if (backLabel != null) Ui.text(g, "‹ " + backLabel, 8, y + 2, Ui.BLUE, 0.95F);
		Ui.text(g, title, 12, y + 14, Ui.text(), 1.75F);
		return y + 32;
	}
}
