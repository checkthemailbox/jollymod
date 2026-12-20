package dev.jolly.client;

import dev.jolly.JollyRegistry;
import dev.jolly.entity.Car;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;

/**
 * The tyres screeching while a car slides sideways (a drift, or a hard turn at speed): a looping squeal
 * (sounds/car/tire_screech.ogg, made by blender/build_car_sounds.py) that gets louder and higher the harder it slides,
 * and fades out when the tyres grip again.
 */
public final class CarScreechSound extends AbstractTickableSoundInstance {
	private static final double HEARD_FROM = 40;
	/** Sideways speed (blocks per tick) where the squeal starts, and where it is at its loudest. */
	private static final float START = 0.07F, FULL = 0.35F;
	private final Car car;
	private final boolean inside;

	private CarScreechSound(Car car, boolean inside) {
		super(JollyRegistry.CAR_TIRE_SCREECH, SoundSource.NEUTRAL, SoundInstance.createUnseededRandom());
		this.car = car;
		this.inside = inside;
		this.looping = true;
		this.delay = 0;
		this.relative = inside;
		this.attenuation = inside ? SoundInstance.Attenuation.NONE : SoundInstance.Attenuation.LINEAR;
		this.volume = 0.01F;
		follow();
	}

	/** Car.clientSounds: starts the squeal when a car near enough to hear starts sliding. */
	public static void tick(Car car) {
		Minecraft mc = Minecraft.getInstance();
		if (car.clientSlip < START || mc.player == null || car.distanceToSqr(mc.player) > HEARD_FROM * HEARD_FROM) return;
		boolean inside = car.hasPassenger(mc.player);
		if (car.screechSound instanceof CarScreechSound running && !running.isStopped() && running.inside == inside) return;
		if (car.screechSound instanceof CarScreechSound old) old.stop();
		CarScreechSound sound = new CarScreechSound(car, inside);
		car.screechSound = sound;
		mc.getSoundManager().play(sound);
	}

	private void follow() {
		if (!relative) {
			x = car.getX();
			y = car.getY() + 0.2;
			z = car.getZ();
		} else x = y = z = 0;
	}

	@Override
	public void tick() {
		Minecraft mc = Minecraft.getInstance();
		follow();
		float hard = Mth.clamp((car.clientSlip - START) / (FULL - START), 0, 1);
		boolean gone = car.isRemoved() || inside != (mc.player != null && car.hasPassenger(mc.player));
		float target = gone || car.clientSlip < START ? 0 : 0.35F + 0.75F * hard;
		volume += (target - volume) * (target < volume ? 0.3F : 0.5F);
		pitch = 0.85F + 0.35F * hard + 0.05F * Mth.sin(car.tickCount * 0.7F); // the squeal wavers as the tyres skip
		if (target == 0 && volume < 0.03F) {
			stop();
			if (car.screechSound == this) car.screechSound = null;
		}
	}

	@Override
	public boolean canStartSilent() {
		return true;
	}

	@Override
	public boolean canPlaySound() {
		return !car.isSilent();
	}

	/** For the test: how loud the squeal is now. */
	public float volume() {
		return volume;
	}
}
