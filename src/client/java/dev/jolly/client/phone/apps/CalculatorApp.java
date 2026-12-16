package dev.jolly.client.phone.apps;

import dev.jolly.client.phone.PhoneApp;
import dev.jolly.client.phone.PhoneScreen;
import dev.jolly.client.phone.PhoneState;
import dev.jolly.client.phone.Ui;
import dev.jolly.client.phone.Canvas;
import net.minecraft.client.input.CharacterEvent;

import java.math.BigDecimal;
import java.math.MathContext;

/** iOS calculator layout. Keyboard digits and + - * / = work too. */
public class CalculatorApp extends PhoneApp {
	private static final String[][] KEYS = {
		{"AC", "+/-", "%", "÷"}, {"7", "8", "9", "×"}, {"4", "5", "6", "-"}, {"1", "2", "3", "+"}, {"0", "", ".", "="}};
	private String display = "0";
	private BigDecimal acc;
	private String op;
	private boolean fresh = true;

	public CalculatorApp() {
		super("Calculator", "calculator", 0xFF1C1C1E);
	}

	@Override
	public boolean lightStatusBar() {
		return true;
	}

	@Override
	public void draw(Canvas g, int w, int h, double mx, double my, float delta) {
		g.fill(0, 0, w, h, 0xFF000000);
		float scale = display.length() > 9 ? 2.2F : 3.4F;
		Ui.text(g, display, w - 14 - Ui.width(display, scale), 150 - scale * 8, 0xFFFFFFFF, scale);
		int size = (w - 50) / 4;
		for (int r = 0; r < 5; r++) {
			for (int c = 0; c < 4; c++) {
				String k = KEYS[r][c];
				if (k.isEmpty()) continue;
				int x = 10 + c * (size + 10), y = 170 + r * (size + 10);
				int bw = k.equals("0") ? size * 2 + 10 : size;
				int color = c == 3 ? (k.equals(op) && fresh ? 0xFFFFFFFF : Ui.ORANGE) : r == 0 ? 0xFFA5A5A5 : 0xFF333333;
				if (Ui.in(mx, my, x, y, bw, size)) color = Ui.mix(color, 0xFFFFFFFF, 0.25F);
				Ui.round(g, x, y, bw, size, size / 2, color);
				int tc = c == 3 && k.equals(op) && fresh ? Ui.ORANGE : r == 0 && c < 3 ? 0xFF000000 : 0xFFFFFFFF;
				Ui.centered(g, k, k.equals("0") ? x + size / 2F : x + bw / 2F, y + size / 2F - 6, tc, 1.4F);
			}
		}
	}

	private void press(String k) {
		PhoneState.click();
		switch (k) {
			case "AC" -> { display = "0"; acc = null; op = null; fresh = true; }
			case "+/-" -> display = display.startsWith("-") ? display.substring(1) : "-" + display;
			case "%" -> display = fmt(new BigDecimal(display).divide(BigDecimal.valueOf(100)));
			case "÷", "×", "-", "+" -> { apply(); op = k; fresh = true; }
			case "=" -> { apply(); op = null; fresh = true; }
			case "." -> { if (fresh) { display = "0."; fresh = false; } else if (!display.contains(".")) display += "."; }
			default -> {
				if (fresh || display.equals("0")) display = k;
				else if (display.length() < 12) display += k;
				fresh = false;
			}
		}
	}

	private void apply() {
		BigDecimal cur = new BigDecimal(display);
		if (acc == null || op == null || fresh) { acc = cur; return; }
		try {
			acc = switch (op) {
				case "+" -> acc.add(cur);
				case "-" -> acc.subtract(cur);
				case "×" -> acc.multiply(cur);
				default -> acc.divide(cur, MathContext.DECIMAL64);
			};
			display = fmt(acc);
		} catch (ArithmeticException e) {
			display = "Error";
			acc = null;
		}
	}

	private static String fmt(BigDecimal d) {
		String s = d.round(new MathContext(10)).stripTrailingZeros().toPlainString();
		return s.length() > 12 ? d.round(new MathContext(6)).toString() : s;
	}

	@Override
	public boolean click(double mx, double my, int button) {
		int size = (PhoneScreen.W - 50) / 4;
		int r = (int) ((my - 170) / (size + 10)), c = (int) ((mx - 10) / (size + 10));
		if (my < 170 || r < 0 || r > 4 || c < 0 || c > 3) return true;
		String k = KEYS[r][c];
		if (k.isEmpty()) k = "0";
		if (display.equals("Error") && !k.equals("AC")) press("AC");
		press(k);
		return true;
	}

	@Override
	public boolean charTyped(CharacterEvent e) {
		String s = e.codepointAsString();
		switch (s) {
			case "*" -> press("×");
			case "/" -> press("÷");
			case "=", "\n" -> press("=");
			case "c", "C" -> press("AC");
			default -> { if ("0123456789.+-%".contains(s)) press(s); }
		}
		return true;
	}
}
