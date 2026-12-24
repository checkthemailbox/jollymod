package dev.jolly.client.phone;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.util.StringUtil;

/** A single-line text box drawn in phone coordinates (vanilla EditBox does not like our scaled phone). */
public class TextField {
	public String text = "";
	public final String placeholder;
	public final int maxLength;
	public boolean focused;
	private boolean typing;
	public int cursor;

	public TextField(String placeholder, int maxLength) {
		this.placeholder = placeholder;
		this.maxLength = maxLength;
	}

	public void set(String s) {
		text = s.length() > maxLength ? s.substring(0, maxLength) : s;
		cursor = text.length();
	}

	public void draw(Canvas g, int x, int y, int w, int h, int bg, int fg) {
		if (typing != focused) dev.jolly.client.VrPlayers.keyboard(typing = focused);
		Ui.round(g, x, y, w, h, h / 2, bg);
		float s = 0.9F;
		int ty = y + (h - 8) / 2 + 1;
		g.enableScissor(x + 6, y, x + w - 6, y + h);
		if (text.isEmpty() && !focused) {
			Ui.text(g, placeholder, x + 7, ty, Ui.GRAY, s);
		} else {
			String before = text.substring(0, cursor);
			// unfocused: show the start (like Safari's address bar); focused: keep the cursor in view
			int scroll = focused ? Math.max(0, Ui.width(before, s) - (w - 16)) : 0;
			Ui.text(g, text, x + 7 - scroll, ty, fg, s);
			if (focused && (System.currentTimeMillis() / 500) % 2 == 0) {
				int cx = x + 7 - scroll + Ui.width(before, s);
				g.fill(cx, y + 3, cx + 1, y + h - 3, Ui.BLUE);
			}
		}
		g.disableScissor();
	}

	public boolean charTyped(CharacterEvent e) {
		if (!focused || !e.isAllowedChatCharacter()) return false;
		insert(e.codepointAsString());
		return true;
	}

	private void insert(String s) {
		s = StringUtil.filterText(s);
		int room = maxLength - text.length();
		if (room <= 0) return;
		if (s.length() > room) s = s.substring(0, room);
		text = text.substring(0, cursor) + s + text.substring(cursor);
		cursor += s.length();
	}

	/** Returns true if the key was used. Enter is left to the owner. */
	public boolean keyPressed(KeyEvent e) {
		if (!focused) return false;
		if (e.isPaste()) {
			insert(Minecraft.getInstance().keyboardHandler.getClipboard());
			return true;
		}
		if (e.isCopy()) {
			Minecraft.getInstance().keyboardHandler.setClipboard(text);
			return true;
		}
		if (e.isSelectAll()) {
			cursor = text.length();
			return true;
		}
		switch (e.key()) {
			case InputConstants.KEY_BACKSPACE -> {
				if (cursor > 0) {
					int from = e.hasControlDown() ? text.lastIndexOf(' ', Math.max(0, cursor - 2)) + 1 : cursor - 1;
					text = text.substring(0, from) + text.substring(cursor);
					cursor = from;
				}
				return true;
			}
			case InputConstants.KEY_DELETE -> {
				if (cursor < text.length()) text = text.substring(0, cursor) + text.substring(cursor + 1);
				return true;
			}
			case InputConstants.KEY_LEFT -> { cursor = Math.max(0, cursor - 1); return true; }
			case InputConstants.KEY_RIGHT -> { cursor = Math.min(text.length(), cursor + 1); return true; }
			case InputConstants.KEY_HOME -> { cursor = 0; return true; }
			case InputConstants.KEY_END -> { cursor = text.length(); return true; }
			default -> { return e.key() != InputConstants.KEY_ESCAPE && e.key() != InputConstants.KEY_RETURN; }
		}
	}
}
