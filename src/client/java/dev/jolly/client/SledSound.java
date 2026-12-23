package dev.jolly.client;

import dev.jolly.JollyRegistry;
import dev.jolly.entity.Sled;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;

/** A sled's runners on snow: louder and higher the faster it goes. */
final class SledSound extends AbstractTickableSoundInstance {
	private final Sled sled;
	private double x0, z0;

	private SledSound(Sled sled) {
		super(JollyRegistry.fx("sled_slide"), SoundSource.NEUTRAL, SoundInstance.createUnseededRandom());
		this.sled = sled;
		looping = true;
		delay = 0;
		volume = 0.01F;
		x = x0 = sled.getX();
		y = sled.getY();
		z = z0 = sled.getZ();
	}

	/** Sled.clientSounds */
	static void tick(Sled sled) {
		if (!sled.onSnow() || sled.position().subtract(sled.xo, sled.yo, sled.zo).horizontalDistance() < 0.05 || sled.sound instanceof SledSound running && !running.isStopped()) return;
		SledSound sound = new SledSound(sled);
		sled.sound = sound;
		Minecraft.getInstance().getSoundManager().play(sound);
	}

	@Override
	public void tick() {
		x = sled.getX();
		y = sled.getY();
		z = sled.getZ();
		float fast = (float) Math.min(1, Math.hypot(x - x0, z - z0) / 0.8);
		x0 = x;
		z0 = z;
		float target = sled.isRemoved() || !sled.onSnow() || fast < 0.05F ? 0 : 0.25F + fast * 0.75F;
		volume = Mth.lerp(0.25F, volume, target);
		pitch = 0.8F + fast * 0.4F;
		if (target == 0 && volume < 0.02F) stop();
	}

	@Override
	public boolean canStartSilent() {
		return true;
	}
}
