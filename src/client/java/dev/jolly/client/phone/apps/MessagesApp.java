package dev.jolly.client.phone.apps;

import dev.jolly.client.phone.PhoneApp;
import dev.jolly.client.phone.PhoneScreen;
import dev.jolly.client.phone.PhoneState;
import dev.jolly.client.phone.TextField;
import dev.jolly.client.phone.Ui;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import dev.jolly.client.phone.Canvas;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** iMessage-style chat with everyone on the server (group "Everyone") or one-to-one. */
public class MessagesApp extends PhoneApp {
	private String chat; // null = conversation list
	private final TextField input = new TextField("iMessage", 240);
	private double scroll, listScroll;

	public MessagesApp() {
		super("Messages", "messages", Ui.GREEN);
	}

	@Override
	public int badge() {
		return PhoneState.totalUnread();
	}

	public void openChat(String who) {
		chat = who;
		scroll = 0;
		input.focused = true;
		PhoneState.unread.remove(who);
		PhoneState.openConversation = who;
	}

	@Override
	public void close() {
		PhoneState.openConversation = null;
		input.focused = false;
	}

	@Override
	public void open() {
		if (chat != null) openChat(chat);
	}

	@Override
	public boolean back() {
		if (chat == null) return false;
		chat = null;
		PhoneState.openConversation = null;
		input.focused = false;
		return true;
	}

	private List<String> contacts() {
		Set<String> names = new LinkedHashSet<>();
		names.add(PhoneState.EVERYONE);
		List<String> withChats = new ArrayList<>(PhoneState.conversations.keySet());
		withChats.sort((a, b) -> Long.compare(last(b), last(a)));
		names.addAll(withChats);
		for (Net.RosterEntry e : PhoneState.roster) if (!e.name().equals(PhoneState.myName())) names.add(e.name());
		return new ArrayList<>(names);
	}

	private static long last(String key) {
		List<PhoneState.Message> m = PhoneState.conversations.get(key);
		return m == null || m.isEmpty() ? 0 : m.get(m.size() - 1).time();
	}

	private static String title(String key) {
		return key.isEmpty() ? "Everyone 🎄" : key;
	}

	static int avatarColor(String name) {
		int[] c = {Ui.RED, Ui.ORANGE, Ui.GREEN, Ui.TEAL, Ui.BLUE, Ui.INDIGO, Ui.PURPLE, Ui.PINK};
		return name.isEmpty() ? 0xFF34C759 : c[Math.floorMod(name.hashCode(), c.length)];
	}

	static void avatar(Canvas g, String name, int cx, int cy, int r) {
		Ui.circle(g, cx, cy, r, avatarColor(name));
		String initial = name.isEmpty() ? "★" : name.substring(0, 1).toUpperCase();
		Ui.centered(g, initial, cx + 0.5F, cy - r * 0.45F, 0xFFFFFFFF, r / 7F);
	}

	private static String clock(long time) {
		return Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern(PhoneState.settings.clock24h ? "HH:mm" : "h:mm a"));
	}

	@Override
	public void draw(Canvas g, int w, int h, double mx, double my, float delta) {
		if (chat == null) drawList(g, w, h, mx, my);
		else drawChat(g, w, h, mx, my);
	}

	private void drawList(Canvas g, int w, int h, double mx, double my) {
		int top = header(g, w, "Messages", null);
		if (PhoneState.settings.airplaneMode) {
			Ui.centered(g, "Airplane Mode is on", w / 2F, top + 20, Ui.sub(), 0.85F);
			return;
		}
		g.enableScissor(0, top, w, h - 14);
		int y = top - (int) listScroll;
		for (String c : contacts()) {
			boolean hover = Ui.in(mx, my, 0, y, w, 40);
			if (hover) g.fill(0, y, w, y + 40, Ui.alpha(Ui.sep(), 0.5F));
			int unread = PhoneState.unread.getOrDefault(c, 0);
			if (unread > 0) Ui.circle(g, 6, y + 20, 3, Ui.BLUE);
			avatar(g, c, 28, y + 20, 14);
			Ui.text(g, Ui.ellipsize(title(c), w - 110, 0.95F), 50, y + 8, Ui.text(), 0.95F);
			List<PhoneState.Message> msgs = PhoneState.conversations.get(c);
			String preview = msgs == null || msgs.isEmpty() ? (c.isEmpty() ? "Group chat with everyone online" : "Say hi 👋")
				: (msgs.get(msgs.size() - 1).mine() ? "You: " : c.isEmpty() ? msgs.get(msgs.size() - 1).from() + ": " : "") + msgs.get(msgs.size() - 1).text();
			Ui.text(g, Ui.ellipsize(preview, w - 60, 0.75F), 50, y + 22, Ui.sub(), 0.75F);
			if (msgs != null && !msgs.isEmpty()) {
				String t = clock(msgs.get(msgs.size() - 1).time());
				Ui.text(g, t, w - 8 - Ui.width(t, 0.65F), y + 9, Ui.sub(), 0.65F);
			}
			g.fill(50, y + 39, w, y + 40, Ui.sep());
			y += 40;
		}
		g.disableScissor();
	}

	private void drawChat(Canvas g, int w, int h, double mx, double my) {
		int barH = 46;
		// top bar
		g.fill(0, 0, w, PhoneScreen.STATUS_H + barH, Ui.alpha(Ui.card(), 0.96F));
		Ui.text(g, "‹", 8, PhoneScreen.STATUS_H + 10, Ui.BLUE, 2F);
		avatar(g, chat, w / 2, PhoneScreen.STATUS_H + 16, 11);
		Ui.centered(g, title(chat), w / 2F, PhoneScreen.STATUS_H + 31, Ui.text(), 0.7F);
		g.fill(0, PhoneScreen.STATUS_H + barH, w, PhoneScreen.STATUS_H + barH + 1, Ui.sep());

		int inputY = h - 36;
		int areaTop = PhoneScreen.STATUS_H + barH + 1, areaBottom = inputY - 4;
		List<PhoneState.Message> msgs = PhoneState.conversations.getOrDefault(chat, List.of());
		g.enableScissor(0, areaTop, w, areaBottom);
		int maxBubble = w * 2 / 3;
		int y = areaBottom + (int) scroll;
		for (int i = msgs.size() - 1; i >= 0; i--) {
			PhoneState.Message m = msgs.get(i);
			List<String> lines = Ui.wrap(m.text(), maxBubble - 14, 0.85F);
			int bw = 0;
			for (String l : lines) bw = Math.max(bw, Ui.width(l, 0.85F));
			bw += 14;
			int bh = lines.size() * 9 + 8;
			y -= bh + 4;
			boolean showName = chat.isEmpty() && !m.mine() && (i == 0 || !msgs.get(i - 1).from().equals(m.from()));
			int x = m.mine() ? w - 8 - bw : 8;
			int color = m.mine() ? Ui.BLUE : (Ui.dark() ? 0xFF26252A : 0xFFE9E9EB);
			Ui.round(g, x, y, bw, bh, 9, color);
			int ty = y + 4;
			for (String l : lines) {
				Ui.text(g, l, x + 7, ty, m.mine() ? 0xFFFFFFFF : Ui.text(), 0.85F);
				ty += 9;
			}
			if (showName) {
				y -= 9;
				Ui.text(g, m.from(), x + 6, y + 1, Ui.sub(), 0.6F);
			}
			if (y < areaTop - 400) break;
		}
		if (msgs.isEmpty()) Ui.centered(g, chat.isEmpty() ? "Messages here go to everyone online" : "No messages yet", w / 2F, (areaTop + areaBottom) / 2F, Ui.sub(), 0.75F);
		g.disableScissor();

		// input bar
		g.fill(0, inputY - 4, w, h, Ui.alpha(Ui.card(), 0.96F));
		input.draw(g, 10, inputY, w - 46, 22, Ui.dark() ? 0xFF1C1C1E : 0xFFFFFFFF, Ui.text());
		if (!Ui.dark()) Ui.round(g, 10, inputY, w - 46, 22, 11, 0x00000000);
		boolean can = !input.text.isBlank();
		Ui.circle(g, w - 22, inputY + 11, 10, can ? Ui.BLUE : Ui.GRAY);
		Ui.centered(g, "↑", w - 21.5F, inputY + 6, 0xFFFFFFFF, 1.1F);
	}

	private void send() {
		String text = input.text.strip();
		if (text.isEmpty() || chat == null) return;
		if (ClientPlayNetworking.canSend(Net.PhoneMsgC2S.TYPE)) {
			ClientPlayNetworking.send(new Net.PhoneMsgC2S(chat, text));
		} else {
			PhoneState.notify("Messages", "Not delivered", "This server doesn't have Jolly Mod.");
		}
		input.set("");
		scroll = 0;
		PhoneState.click();
	}

	@Override
	public boolean click(double mx, double my, int button) {
		int w = PhoneScreen.W, h = PhoneScreen.H;
		if (chat == null) {
			int top = PhoneScreen.STATUS_H + 34;
			if (my < top) return true;
			int idx = (int) ((my - top + listScroll) / 40);
			List<String> c = contacts();
			if (idx >= 0 && idx < c.size()) {
				openChat(c.get(idx));
				PhoneState.click();
			}
			return true;
		}
		if (my < PhoneScreen.STATUS_H + 46 && mx < 40) return back();
		int inputY = h - 36;
		if (Ui.in(mx, my, w - 34, inputY, 26, 24)) { send(); return true; }
		input.focused = Ui.in(mx, my, 10, inputY, w - 46, 22) || input.focused && my > inputY - 4;
		return true;
	}

	@Override
	public boolean scroll(double mx, double my, double amount) {
		if (chat == null) listScroll = Math.max(0, Math.min(Math.max(0, contacts().size() * 40 - 300), listScroll - amount * 20));
		else scroll = Math.max(0, scroll + amount * 20);
		return true;
	}

	@Override
	public boolean key(KeyEvent e) {
		if (chat == null) return false;
		if (e.isConfirmation()) { send(); return true; }
		if (e.isEscape()) return false;
		return input.keyPressed(e);
	}

	@Override
	public boolean charTyped(CharacterEvent e) {
		if (chat == null) return false;
		input.focused = true;
		return input.charTyped(e);
	}
}
