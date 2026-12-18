package dev.jolly.client.krampus;

import dev.jolly.JollyRegistry;
import dev.jolly.entity.Krampus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.jetbrains.annotations.Nullable;

/** The warped music box that tells you Krampus is near: louder the closer he is, gone with him. */
public class KrampusMusic extends AbstractTickableSoundInstance {
	public static final double RANGE = 40;
	private static @Nullable KrampusMusic playing;
	private final Krampus krampus;

	private KrampusMusic(Krampus krampus) {
		super(JollyRegistry.KRAMPUS_MUSIC, SoundSource.HOSTILE, RandomSource.create());
		this.krampus = krampus;
		this.looping = true;
		this.delay = 0;
		this.attenuation = Attenuation.NONE; // the volume below fades it with distance instead
		this.volume = 0.01F;
		tick();
	}

	/** Every client tick: start the music for the nearest Krampus in range. */
	public static void clientTick(Minecraft mc) {
		if (mc.level == null || mc.player == null) return;
		if (playing != null && !playing.isStopped()) return;
		playing = null;
		for (var e : mc.level.entitiesForRendering()) {
			if (e instanceof Krampus k && k.distanceTo(mc.player) < RANGE) {
				playing = new KrampusMusic(k);
				mc.getSoundManager().play(playing);
				return;
			}
		}
	}

	@Override
	public void tick() {
		var player = Minecraft.getInstance().player;
		if (krampus.isRemoved() || player == null || krampus.distanceTo(player) > RANGE + 4) {
			stop();
			return;
		}
		x = krampus.getX();
		y = krampus.getY();
		z = krampus.getZ();
		volume = (float) Mth.clamp(1.15 - krampus.distanceTo(player) / RANGE, 0.05, 1);
		pitch = krampus.state() == Krampus.CHASING ? 0.85F : 1F;
	}
}
