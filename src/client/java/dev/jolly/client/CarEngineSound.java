package dev.jolly.client;

import dev.jolly.JollyRegistry;
import dev.jolly.entity.Car;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;

/**
 * A car's running engine: its own loop (sounds/car/engine_SOUND.ogg, made by blender/build_car_sounds.py), pitched
 * with the revs. The driver shifts by hand (Car's gearbox): the revs climb with the speed in each gear and drop when
 * you shift up, rise when you shift down, run free in neutral, fall off the gas, and flare when the wheels spin in a
 * drift. The pitch stays low and the volume moderate, so a long drive doesn't grate. The engine starts (with its own sound) when someone takes the wheel and dies
 * away when they get out (an electric car just hums into life). Whoever rides in the car hears it from inside, without
 * it panning round their head.
 */
public final class CarEngineSound extends AbstractTickableSoundInstance {
	private static final double HEARD_FROM = 48;
	private final Car car;
	private final boolean inside;
	/** 0 = idle, 1 = the red line. */
	private float revs = 0.12F;
	private int age;

	private CarEngineSound(Car car, boolean inside) {
		super(car.kind().engine, SoundSource.NEUTRAL, SoundInstance.createUnseededRandom());
		this.car = car;
		this.inside = inside;
		this.looping = true;
		this.delay = 0;
		this.relative = inside;
		this.attenuation = inside ? SoundInstance.Attenuation.NONE : SoundInstance.Attenuation.LINEAR;
		this.volume = 0.6F;
		this.pitch = pitchFor(revs);
		follow();
	}

	/** Car.clientSounds: starts the engine of a car that has a driver (and is near enough to hear), once. */
	public static void tick(Car car) {
		Minecraft mc = Minecraft.getInstance();
		if (!car.engineOn() || mc.player == null || car.distanceToSqr(mc.player) > HEARD_FROM * HEARD_FROM) return;
		boolean inside = car.hasPassenger(mc.player);
		if (car.engineSound instanceof CarEngineSound running && !running.isStopped() && running.inside == inside
			&& (running.age < 10 || mc.getSoundManager().isActive(running))) return;
		boolean starting = car.engineSound == null;
		if (car.engineSound instanceof CarEngineSound old) old.stop();
		CarEngineSound sound = new CarEngineSound(car, inside);
		car.engineSound = sound;
		if (starting && !car.kind().electric()) {
			// the starter cranks for about 0.8 s before the engine catches and the running loop takes over
			car.level().playLocalSound(car.getX(), car.getY(), car.getZ(), JollyRegistry.CAR_ENGINE_START, SoundSource.NEUTRAL, 0.9F, 1F, false);
			mc.getSoundManager().playDelayed(sound, 16);
		} else mc.getSoundManager().play(sound);
	}

	private static float pitchFor(float revs) {
		return 0.6F + revs * 0.72F; // a deep idle up to a little over the recording's own pitch at the red line
	}

	private void follow() {
		if (!relative) {
			x = car.getX();
			y = car.getY() + 0.6;
			z = car.getZ();
		} else x = y = z = 0;
	}

	@Override
	public void tick() {
		age++;
		Minecraft mc = Minecraft.getInstance();
		boolean driven = !car.isRemoved() && car.engineOn();
		if (!driven || inside != (mc.player != null && car.hasPassenger(mc.player))) {
			// the driver got out (or we got in or out): the engine dies away; a new sound takes over if it still runs
			volume -= 0.12F;
			pitch = Math.max(0.5F, pitch - 0.02F);
			if (volume <= 0.05F) {
				stop();
				if (!driven && car.engineSound == this) car.engineSound = null;
			}
			return;
		}
		follow();
		Car.Kind kind = car.kind();
		float speed = Math.abs(car.clientSpeed);
		int gear = car.gear();
		float target;
		if (gear == Car.NEUTRAL) target = car.clientThrottle ? 0.85F : 0.1F; // revs freely
		else {
			// how far through this gear's speeds it is: shifting up drops the revs, shifting down raises them
			float inGear = speed / (float) kind.gearTop(gear);
			target = 0.1F + 0.85F * Math.min(inGear, 1.1F);
			if (car.clientThrottle && speed < 0.03F) target = 0.35F; // pulling away, or gas against a wall
			if (!car.clientThrottle) target *= 0.85F;
		}
		if (car.clientSliding) target = Math.min(1F, target + 0.25F);
		revs += (target - revs) * (target < revs ? 0.35F : 0.18F);
		pitch = pitchFor(revs);
		volume = Mth.clamp(0.35F + (car.clientThrottle ? 0.15F : 0F) + revs * 0.2F, 0, 0.75F) * (age < 8 ? age / 8F : 1F);
	}

	@Override
	public boolean canStartSilent() {
		return true;
	}

	@Override
	public boolean canPlaySound() {
		return !car.isSilent();
	}

	/** For the test: the engine's current pitch and gear-change behaviour. */
	public float pitch() {
		return pitch;
	}
}
