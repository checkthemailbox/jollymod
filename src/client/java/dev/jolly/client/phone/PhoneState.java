package dev.jolly.client.phone;

import dev.jolly.net.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Live phone data for this session: conversations, contacts, notifications, battery and Santa. */
public final class PhoneState {
	private PhoneState() {}

	public static final String EVERYONE = "";
	public static PhoneSettings settings = PhoneSettings.load();

	/** image is null for text messages; for photos text is "📷 Photo" (used in previews and notifications). */
	public record Message(String from, String text, long time, boolean mine, java.awt.image.@org.jetbrains.annotations.Nullable BufferedImage image) {}
	public record Notification(String app, String title, String body, long shownAt) {}

	/** conversation key ("" = Everyone, otherwise the other player's name) -> messages, oldest first. */
	public static final Map<String, List<Message>> conversations = new LinkedHashMap<>();
	public static final Map<String, Integer> unread = new LinkedHashMap<>();
	public static List<Net.RosterEntry> roster = List.of();
	public static List<Net.JabbaEntry> jabbas = List.of();
	/** The nearest gas station and garage, from the server once a second (null until the first arrives). */
	/** What the City Life app shows, or null until the server has told. */
	public static Net.CityLifeS2C cityLife;
	public static Net.RaceS2C race;
	public static Net.RoadsideS2C roadside;
	public static Net.JabbaBagS2C jabbaBag;
	public static int santaState, santaX, santaZ;
	public static final Deque<Notification> banners = new ArrayDeque<>();
	public static final List<Notification> history = new ArrayList<>();
	public static String pendingTpaFrom = null;
	public static boolean pendingTpaHere;
	public static float battery = 0.87F;
	public static String openConversation = null;

	public static void reset() {
		conversations.clear();
		unread.clear();
		roster = List.of();
		jabbas = List.of();
		jabbaBag = null;
		banners.clear();
		history.clear();
		pendingTpaFrom = null;
		santaState = 0;
	}

	public static String myName() {
		Minecraft mc = Minecraft.getInstance();
		return mc.player == null ? "" : mc.player.getGameProfile().name();
	}

	public static int totalUnread() {
		int n = 0;
		for (int v : unread.values()) n += v;
		return n;
	}

	public static void onMessage(Net.PhoneMsgS2C m) {
		add(m.from(), m.to(), m.text(), m.time(), null);
	}

	public static void onImage(Net.PhoneImageS2C m) {
		java.awt.image.BufferedImage img = PhoneImages.decode(m.jpeg());
		if (img != null) add(m.from(), m.to(), "📷 Photo", m.time(), img);
	}

	private static void add(String from, String to, String text, long time, java.awt.image.BufferedImage image) {
		if (settings.airplaneMode) return;
		boolean mine = from.equals(myName());
		String key = to.isEmpty() ? EVERYONE : mine ? to : from;
		conversations.computeIfAbsent(key, k -> new ArrayList<>()).add(new Message(from, text, time, mine, image));
		if (!mine && !key.equals(openConversation)) {
			unread.merge(key, 1, Integer::sum);
			notify("Messages", key.isEmpty() ? from + " (Everyone)" : from, text);
		}
	}

	public static void notify(String app, String title, String body) {
		Notification n = new Notification(app, title, body, System.currentTimeMillis());
		history.add(0, n);
		while (history.size() > 30) history.remove(history.size() - 1);
		if (!settings.notifications || settings.doNotDisturb) return;
		banners.add(n);
		if (settings.sounds) {
			Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.6F, 0.6F));
			Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL.value(), 2.0F, 0.4F));
		}
	}

	public static void click() {
		if (settings.haptics) Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.8F, 0.25F));
	}

	/** Battery drains while the phone is open (and the browser drains it faster), charges while pocketed. */
	public static void tick(boolean open, boolean browsing) {
		battery += open ? (browsing ? -0.00012F : -0.00005F) : 0.0002F;
		battery = Math.max(0.05F, Math.min(1F, battery));
	}
}
