package dev.jolly.client.phone.apps;

import com.mojang.blaze3d.platform.InputConstants;
import dev.jolly.client.phone.PhoneApp;
import dev.jolly.client.phone.PhoneScreen;
import dev.jolly.client.phone.PhoneState;
import dev.jolly.client.phone.Ui;
import net.minecraft.client.Minecraft;
import dev.jolly.client.phone.Canvas;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.util.StringUtil;

import java.util.List;

/** Notes saved on your computer (config/jollymod-phone.json). */
public class NotesApp extends PhoneApp {
	private int editing = -1;

	public NotesApp() {
		super("Notes", "notes", 0xFFFFD60A);
	}

	private List<String> notes() {
		return PhoneState.settings.notes;
	}

	@Override
	public boolean back() {
		if (editing < 0) return false;
		if (editing < notes().size() && notes().get(editing).isBlank()) notes().remove(editing);
		editing = -1;
		PhoneState.settings.save();
		return true;
	}

	@Override
	public void close() {
		if (editing >= 0) back();
	}

	@Override
	public void draw(Canvas g, int w, int h, double mx, double my, float delta) {
		if (editing >= 0 && editing < notes().size()) {
			Ui.text(g, "‹ Notes", 8, PhoneScreen.STATUS_H + 4, Ui.ORANGE, 0.9F);
			Ui.text(g, "Done", w - 32, PhoneScreen.STATUS_H + 4, Ui.ORANGE, 0.9F);
			String text = notes().get(editing);
			int y = PhoneScreen.STATUS_H + 22;
			int lineY = y;
			for (String para : text.split("\n", -1)) {
				for (String l : Ui.wrap(para, w - 24, 0.9F)) {
					Ui.text(g, l, 12, lineY, Ui.text(), 0.9F);
					lineY += 10;
				}
			}
			if ((System.currentTimeMillis() / 500) % 2 == 0) {
				String lastPara = text.substring(text.lastIndexOf('\n') + 1);
				List<String> last = Ui.wrap(lastPara, w - 24, 0.9F);
				int cx = 12 + Ui.width(last.get(last.size() - 1), 0.9F);
				g.fill(cx, lineY - 10, cx + 1, lineY - 2, Ui.ORANGE);
			}
			return;
		}
		int y = header(g, w, "Notes", null);
		Ui.round(g, 10, y, w - 20, Math.max(30, notes().size() * 34), 12, Ui.card());
		for (int i = 0; i < notes().size(); i++) {
			String n = notes().get(i);
			String title = n.split("\n", 2)[0];
			String rest = n.contains("\n") ? n.substring(n.indexOf('\n') + 1).replace('\n', ' ') : "No additional text";
			Ui.text(g, Ui.ellipsize(title.isEmpty() ? "New Note" : title, w - 40, 0.9F), 18, y + 7, Ui.text(), 0.9F);
			Ui.text(g, Ui.ellipsize(rest, w - 40, 0.7F), 18, y + 20, Ui.sub(), 0.7F);
			if (i < notes().size() - 1) g.fill(18, y + 33, w - 10, y + 34, Ui.sep());
			y += 34;
		}
		Ui.text(g, notes().size() + " Notes", w / 2F - 16, h - 36, Ui.sub(), 0.7F);
		Ui.text(g, "✎", w - 30, h - 40, Ui.ORANGE, 1.4F);
	}

	@Override
	public boolean click(double mx, double my, int button) {
		int w = PhoneScreen.W, h = PhoneScreen.H;
		if (editing >= 0) {
			if (my < PhoneScreen.STATUS_H + 16) back();
			return true;
		}
		if (Ui.in(mx, my, w - 40, h - 48, 34, 30)) {
			notes().add(0, "");
			editing = 0;
			PhoneState.click();
			return true;
		}
		int top = PhoneScreen.STATUS_H + 34;
		int idx = (int) ((my - top) / 34);
		if (my >= top && idx >= 0 && idx < notes().size()) {
			editing = idx;
			PhoneState.click();
		}
		return true;
	}

	@Override
	public boolean key(KeyEvent e) {
		if (editing < 0 || editing >= notes().size()) return false;
		String t = notes().get(editing);
		if (e.isEscape()) return false;
		if (e.isPaste()) t += StringUtil.filterText(Minecraft.getInstance().keyboardHandler.getClipboard());
		else if (e.key() == InputConstants.KEY_BACKSPACE && !t.isEmpty()) t = t.substring(0, t.length() - 1);
		else if (e.isConfirmation()) t += "\n";
		else return true;
		notes().set(editing, t.length() > 4000 ? t.substring(0, 4000) : t);
		return true;
	}

	@Override
	public boolean charTyped(CharacterEvent e) {
		if (editing < 0 || editing >= notes().size() || !e.isAllowedChatCharacter()) return false;
		String t = notes().get(editing) + e.codepointAsString();
		notes().set(editing, t.length() > 4000 ? t.substring(0, 4000) : t);
		return true;
	}
}
