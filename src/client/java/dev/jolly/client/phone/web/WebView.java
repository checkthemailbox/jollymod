package dev.jolly.client.phone.web;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;

/** A real web page inside the phone. Implemented by MCEF Modern (Chromium) when it is installed. */
public interface WebView {
	void resize(int pixelWidth, int pixelHeight);
	/** Draws the page into (x, y, w, h) in the current GUI pose. Returns false if no frame is ready yet. */
	boolean draw(GuiGraphicsExtractor g, int x, int y, int w, int h);
	void mouseMove(int px, int py);
	void mouseDown(int px, int py, int button, boolean doubled);
	void mouseUp(int px, int py, int button);
	void scroll(int px, int py, double amount);
	void key(KeyEvent e, boolean pressed);
	void character(CharacterEvent e);
	void focus(boolean focused);
	void load(String url);
	String url();
	boolean loading();
	void back();
	void forward();
	boolean canGoBack();
	boolean canGoForward();
	void reload();
	/** Runs a script in the page. */
	void run(String js);
	void close();
}
