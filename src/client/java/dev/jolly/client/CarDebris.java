package dev.jolly.client;

import dev.jolly.JollyRegistry;
import dev.jolly.client.render.CarMesh;
import dev.jolly.entity.Car;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Parts flying off a crashed car: client-only copies of the car (ids nobody else uses) that each draw only the part that
 * broke off (see CarRenderer), thrown off the way the car was going, tumbling, bouncing and lying on the ground for 30
 * seconds. The car itself no longer draws them. The harder the crash, the more parts break off (the server decides).
 */
public final class CarDebris {
	private CarDebris() {}

	private static final int LIFETIME = 30 * 20;
	private static final Map<Car, Piece> PIECES = new IdentityHashMap<>();
	private static int nextId = -2_000_000;

	private static final class Piece {
		Vec3 velocity;
		float tumbleX, tumbleXO, tumbleY, tumbleYO, spinX, spinY;
		int age;
	}

	/** Car.clientDebris: this part just broke off this car. */
	public static void breakOff(Car car, int part) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null || car.debrisPart >= 0) return;
		RandomSource r = level.getRandom();
		if (part == Car.GLASS) { // the glass shatters rather than flying off whole
			for (int i = 0; i < 30; i++)
				level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.GLASS.defaultBlockState()), car.getX() + r.nextGaussian() * 0.6,
					car.getY() + 1 + r.nextFloat() * 0.4, car.getZ() + r.nextGaussian() * 0.6, r.nextGaussian() * 0.1, 0.15, r.nextGaussian() * 0.1);
		}
		Car copy = JollyRegistry.CAR.create(level, EntitySpawnReason.LOAD);
		if (copy == null) return;
		copy.setKind(car.kind());
		copy.setTune(car.tune().bits());
		copy.debrisPart = part;
		copy.setId(nextId--);
		copy.setUUID(UUID.randomUUID());
		// it starts where the part was on the car
		float[] c = CarMesh.of(car.kind(), false).centres[part];
		float yaw = car.getYRot();
		Vec3 at = new Vec3(-c[0], c[1], -c[2]).yRot(-yaw * Mth.DEG_TO_RAD).add(car.position());
		copy.snapTo(at.x, at.y, at.z, yaw, 0);
		level.addEntity(copy);
		Piece p = new Piece();
		// thrown off with the car's speed, outwards from its middle and up: a wheel rolls on, glass hardly goes anywhere
		float speed = Math.abs(car.clientSpeed);
		Vec3 out = at.subtract(car.position()).multiply(1, 0, 1);
		out = out.lengthSqr() > 0.01 ? out.normalize() : Vec3.ZERO;
		Vec3 forward = new Vec3(-Mth.sin(yaw * Mth.DEG_TO_RAD), 0, Mth.cos(yaw * Mth.DEG_TO_RAD));
		double heave = part == Car.GLASS ? 0.1 : 0.25 + r.nextFloat() * 0.25 + speed * 0.3;
		p.velocity = forward.scale(car.clientSpeed * 0.6).add(out.scale(0.15 + r.nextFloat() * 0.2 + speed * 0.2)).add(r.nextGaussian() * 0.05, heave, r.nextGaussian() * 0.05);
		p.spinX = (r.nextFloat() - 0.5F) * 50;
		p.spinY = (r.nextFloat() - 0.5F) * 40;
		if (Car.isWheel(part)) p.spinX *= 0.3F;
		PIECES.put(copy, p);
	}

	/** Wheels and doors stand upright on the car: they tumble sideways, until they lie down. */
	public static boolean onSide(int part) {
		return Car.isWheel(part) || part == Car.DOOR_L || part == Car.DOOR_R;
	}

	/** The renderer's tumble for a flying part: degrees about x (or z, see onSide) and y. */
	public static float[] tumble(Car car, float partialTicks) {
		Piece p = PIECES.get(car);
		return p == null ? new float[2] : new float[] {Mth.lerp(partialTicks, p.tumbleXO, p.tumbleX), Mth.lerp(partialTicks, p.tumbleYO, p.tumbleY)};
	}

	public static void tick() {
		ClientLevel level = Minecraft.getInstance().level;
		for (Iterator<Map.Entry<Car, Piece>> it = PIECES.entrySet().iterator(); it.hasNext(); ) {
			var e = it.next();
			Car car = e.getKey();
			Piece p = e.getValue();
			if (level == null || car.level() != level || car.isRemoved() || ++p.age > LIFETIME) {
				if (level != null && !car.isRemoved()) level.removeEntity(car.getId(), Entity.RemovalReason.DISCARDED);
				it.remove();
				continue;
			}
			p.tumbleXO = p.tumbleX;
			p.tumbleYO = p.tumbleY;
			p.velocity = p.velocity.add(0, -0.05, 0);
			car.move(MoverType.SELF, p.velocity);
			if (car.onGround()) {
				p.velocity = new Vec3(p.velocity.x * 0.6, Math.abs(p.velocity.y) > 0.15 ? -p.velocity.y * 0.35 : 0, p.velocity.z * 0.6);
				p.spinX *= 0.5F;
				p.spinY *= 0.5F;
				// it comes to rest lying flat (or on its side, for a wheel or a door)
				float rest = onSide(car.debrisPart) ? 90 : 0;
				if (Math.abs(p.spinX) < 2) p.tumbleX += (Math.round((p.tumbleX - rest) / 180F) * 180F + rest - p.tumbleX) * 0.3F;
			}
			if (car.horizontalCollision) p.velocity = new Vec3(-p.velocity.x * 0.3, p.velocity.y, -p.velocity.z * 0.3);
			p.tumbleX += p.spinX;
			p.tumbleY += p.spinY;
			if (p.age < 40 && p.age % 4 == 0) level.addParticle(ParticleTypes.SMOKE, car.getX(), car.getY() + 0.1, car.getZ(), 0, 0.02, 0);
		}
	}
}
