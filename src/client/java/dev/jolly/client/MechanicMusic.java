package dev.jolly.client;

import dev.jolly.JollyRegistry;
import dev.jolly.entity.Car;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import org.jetbrains.annotations.Nullable;

/** What the mechanic has on in his car while he sits in it: heard from far off, and through the dark between two places. */
public class MechanicMusic extends AbstractTickableSoundInstance {
	private static @Nullable MechanicMusic playing;
	private int alone;

	private MechanicMusic(Car car) {
		super(JollyRegistry.MECHANIC_MUSIC, SoundSource.RECORDS, SoundInstance.createUnseededRandom());
		looping = true;
		delay = 0;
		follow(car);
	}

	/** Every client tick: starts it for the nearest one there is. */
	public static void clientTick(Minecraft mc) {
		if (playing != null && (playing.isStopped() || !mc.getSoundManager().isActive(playing) && playing.alone++ > 100)) playing = null;
		if (playing != null || mc.level == null || mc.player == null) return;
		Car car = car(mc);
		if (car != null) mc.getSoundManager().play(playing = new MechanicMusic(car));
	}

	public static boolean on() {
		return playing != null;
	}

	private static @Nullable Car car(Minecraft mc) {
		Car best = null;
		for (var e : mc.level.entitiesForRendering())
			if (e instanceof Car car && car.mechanic() != null && (best == null || car.distanceToSqr(mc.player) < best.distanceToSqr(mc.player))) best = car;
		return best;
	}

	private void follow(Car car) {
		var me = Minecraft.getInstance().player;
		boolean inside = car.hasPassenger(me);
		x = inside ? me.getX() : car.getX();
		y = inside ? me.getEyeY() : car.getY() + 1;
		z = inside ? me.getZ() : car.getZ();
		volume = inside ? 0.5F : 0.9F;
	}

	@Override
	public void tick() {
		Minecraft mc = Minecraft.getInstance();
		Car car = mc.level == null || mc.player == null ? null : car(mc);
		if (car != null) {
			alone = 0;
			follow(car);
		} else if (mc.player == null || ++alone > (CityArrival.on() ? 400 : 20)) stop();
		else if (CityArrival.on()) { // between two places: it goes on
			x = mc.player.getX();
			y = mc.player.getEyeY();
			z = mc.player.getZ();
		} else volume *= 0.85F;
	}
}
