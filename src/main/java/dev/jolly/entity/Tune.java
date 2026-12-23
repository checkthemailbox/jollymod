package dev.jolly.entity;

/**
 * What a tuning shop did to a car: engine and tyres in stages, a paint and a neon light under it (0: as it came from the factory,
 * or none; else one of COLOURS, counted from 1). It is kept, sent and saved as one number.
 */
public record Tune(int engine, int tyres, int paint, int neon) {
	public static final int[] COLOURS = {0xF4F5F7, 0x9AA1AB, 0x4A4E57, 0x15161A, 0xC4121B, 0xE8501E, 0xF2C21A, 0x6FC51F, 0x0E8A45, 0x17C3B2, 0x3AA0FF, 0x1746C8, 0x6A2BD9, 0xC030E0, 0xFF5FB8, 0x7A4526};
	private static final int[] ENGINE = {10, 20, 36}, TYRES = {8, 14, 24};
	public static final int STAGES = 3, PAINT = 6, NEON = 10;

	public static Tune of(int bits) {
		return new Tune(bits & 3, bits >> 2 & 3, Math.min(bits >> 4 & 31, COLOURS.length), Math.min(bits >> 9 & 31, COLOURS.length));
	}

	public int bits() {
		return engine | tyres << 2 | paint << 4 | neon << 9;
	}

	/** How many times harder it pulls, faster it goes and better it holds the road than from the factory. */
	public double pull() {
		return 1 + 0.15 * engine;
	}

	public double top() {
		return 1 + 0.06 * engine;
	}

	public double grip() {
		return 1 + 0.1 * tyres;
	}

	/** What it costs in emeralds to make it like that, or -1: better parts are not taken out again. */
	public int cost(Tune to) {
		if (to.engine < engine || to.tyres < tyres) return -1;
		int cost = (to.paint != paint ? PAINT : 0) + (to.neon != neon && to.neon > 0 ? NEON : 0);
		for (int i = engine; i < to.engine; i++) cost += ENGINE[i];
		for (int i = tyres; i < to.tyres; i++) cost += TYRES[i];
		return cost;
	}
}
