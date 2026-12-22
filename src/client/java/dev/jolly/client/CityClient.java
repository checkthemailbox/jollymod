package dev.jolly.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import dev.jolly.JollyMod;
import dev.jolly.entity.Car;
import dev.jolly.entity.Motorist;
import dev.jolly.feature.City;
import dev.jolly.feature.Guns;
import dev.jolly.feature.Shop;
import dev.jolly.net.Net;
import dev.jolly.world.Calora;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/** Playing in Calora: the view over the shoulder, firing guns, and the stars, money, rounds and radar on the screen. */
public final class CityClient {
	private CityClient() {}

	private static final KeyMapping RELOAD = new KeyMapping("key.jollymod.reload", InputConstants.Type.KEYBOARD, InputConstants.KEY_R, KeyMapping.Category.GAMEPLAY);
	private static final Identifier STAR = JollyMod.id("textures/gui/city_star.png"), RADAR = JollyMod.id("dynamic/radar");
	/** The radar's picture, in pixels, and how many blocks one of them is. */
	private static final int MAP = 96;
	private static final float BLOCKS = 1.5F;

	private static boolean inside, wasDown, aiming;
	private static CameraType before = CameraType.FIRST_PERSON;
	private static int wait, stars;
	private static boolean seen;
	private static java.util.List<Net.Spot> spots = java.util.List.of();
	private static float kick, climb, aim, aimOld;
	private static @Nullable DynamicTexture radar;
	private static double mapX, mapZ;
	/** When somebody last fired, by entity: they hold the gun up for a while after it. */
	private static final Map<Integer, Long> fired = new HashMap<>();

	public static boolean inside() {
		return inside;
	}

	public static void init() {
		KeyMappingHelper.registerKeyMapping(RELOAD);
		ClientTickEvents.END_CLIENT_TICK.register(CityClient::tick);
		ClientPreAttackCallback.EVENT.register((mc, player, clicks) -> Guns.held(player) != null); // a gun fires instead
		ClientPlayNetworking.registerGlobalReceiver(Net.CityS2C.TYPE, (p, c) -> {
			stars = p.stars();
			seen = p.seen();
			spots = p.spots();
		});
		ClientPlayNetworking.registerGlobalReceiver(Net.ReloadS2C.TYPE, (p, c) -> reloads.put(p.who(), new long[] {c.player().level().getGameTime(), Math.max(1, p.ticks())}));
		ClientPlayNetworking.registerGlobalReceiver(Net.ShotS2C.TYPE, (p, c) -> shot(p));
		HudElementRegistry.addLast(JollyMod.id("city"), (g, delta) -> {
			if (!CityArrival.on()) draw(g);
		});
	}

	/** When somebody started to reload and for how long; and how far they had their gun raised, a tick ago and now. */
	private static final Map<Integer, long[]> reloads = new HashMap<>();
	private static final Map<Integer, float[]> raised = new HashMap<>();

	/** How somebody holds the gun in their hand, or null without one. */
	public static dev.jolly.client.render.@Nullable GunPose pose(LivingEntity who, float partialTicks) {
		Guns.Gun gun = Guns.held(who);
		if (gun == null) return null;
		float[] up = raised.getOrDefault(who.getId(), new float[2]);
		return new dev.jolly.client.render.GunPose(gun, Mth.lerp(partialTicks, up[0], up[1]), reloading(who, partialTicks), who.level().getGameTime() - fired.getOrDefault(who.getId(), -100L) + partialTicks);
	}

	/** How far somebody is with reloading, 0 to 1, or -1. */
	public static float reloading(LivingEntity who, float partialTicks) {
		long[] r = reloads.get(who.getId());
		float t = r == null ? 2 : (who.level().getGameTime() - r[0] + partialTicks) / r[1];
		return t >= 0 && t < 1 ? t : -1;
	}

	/** Raises and lowers everybody's guns, and lets their reloading be heard. */
	private static void hands(LocalPlayer me) {
		raised.keySet().removeIf(id -> !(me.level().getEntity(id) instanceof LivingEntity e) || Guns.held(e) == null);
		for (Entity e : ((net.minecraft.client.multiplayer.ClientLevel) me.level()).entitiesForRendering()) {
			if (!(e instanceof LivingEntity who) || Guns.held(who) == null) continue;
			float[] up = raised.computeIfAbsent(e.getId(), id -> new float[2]);
			up[0] = up[1];
			up[1] = Mth.clamp(up[1] + (raised(who) ? 0.3F : -0.15F), 0, 1);
		}
		reloads.entrySet().removeIf(entry -> {
			long[] r = entry.getValue();
			long t = me.level().getGameTime() - r[0];
			Entity who = me.level().getEntity(entry.getKey());
			if (who == null || t > r[1] || t < 0) return true;
			float pitch = t == r[1] * 3 / 10 ? 1.25F : t == r[1] * 13 / 20 ? 1 : t == r[1] * 17 / 20 ? 1.5F : 0; // out, in, and the slide
			if (pitch > 0) me.level().playLocalSound(who.getX(), who.getY(), who.getZ(), Guns.RELOAD, net.minecraft.sounds.SoundSource.PLAYERS, 0.8F, pitch, false);
			return false;
		});
	}

	/** Whether somebody holds their gun up. */
	public static boolean raised(LivingEntity who) {
		if (Guns.held(who) == null) return false;
		return who == Minecraft.getInstance().player && aim > 0 || who instanceof Motorist m && !m.isPassenger() || who.level().getGameTime() - fired.getOrDefault(who.getId(), -100L) < 30;
	}

	/** How far the player aims down the sights, from 0 to 1. */
	public static float aim(float partialTicks) {
		return Mth.lerp(partialTicks, aimOld, aim);
	}

	public static float zoom(float partialTicks) {
		LocalPlayer p = Minecraft.getInstance().player;
		Guns.Gun gun = p == null ? null : Guns.held(p);
		return gun == null ? 1 : Mth.lerp(aim(partialTicks), 1, gun == Guns.Gun.SNIPER ? 0.25F : 0.75F);
	}

	private static void tick(Minecraft mc) {
		CityArrival.tick(mc);
		LocalPlayer p = mc.player;
		boolean now = p != null && City.in(p.level());
		if (now != inside) {
			inside = now;
			stars = 0;
			if (now) {
				before = mc.options.getCameraType();
				mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
			} else mc.options.setCameraType(before);
		}
		aimOld = aim;
		if (p == null) {
			fired.clear();
			reloads.clear();
			raised.clear();
			aiming = false;
			return;
		}
		Guns.Gun gun = Guns.held(p);
		boolean free = mc.gui.screen() == null && !p.isSpectator() && p.isAlive();
		boolean aims = gun != null && free && mc.options.keyUse.isDown() && !(mc.hitResult instanceof EntityHitResult e && e.getEntity() instanceof Car);
		aim = Mth.clamp(aim + (aims ? 0.25F : -0.25F), 0, 1);
		if (wait > 0) wait--;
		if (aims != aiming && ClientPlayNetworking.canSend(Net.AimC2S.TYPE)) ClientPlayNetworking.send(new Net.AimC2S(aiming = aims));
		hands(p);
		kick *= 0.75F;
		p.setXRot(p.getXRot() + climb * 0.22F); // most of the recoil comes back down by itself
		climb *= 0.75F;
		if (radar == null || p.tickCount % 10 == 0 && inside) map(p);
		boolean down = mc.options.keyAttack.isDown();
		if (gun != null && free && ClientPlayNetworking.canSend(Net.ShootC2S.TYPE)) {
			ItemStack stack = p.getMainHandItem();
			while (RELOAD.consumeClick()) ClientPlayNetworking.send(new Net.ReloadC2S());
			if (down && wait == 0 && (gun.automatic || !wasDown) && !p.getCooldowns().isOnCooldown(stack)) {
				Vec3 at = target(mc, p, gun);
				ClientPlayNetworking.send(new Net.ShootC2S(at.x, at.y, at.z, aim > 0.5F));
				wait = gun.every;
				if (Guns.loaded(stack) > 0) {
					float up = gun == Guns.Gun.SNIPER ? 4 : gun == Guns.Gun.SHOTGUN ? 3 : gun.automatic ? 0.55F : 1.2F;
					up *= 1 - aim * 0.4F;
					p.setXRot(p.getXRot() - up);
					climb += up;
					p.setYRot(p.getYRot() + (p.getRandom().nextFloat() - 0.5F) * up * 0.6F);
					kick = Math.min(3, kick + up);
				} else ClientPlayNetworking.send(new Net.ReloadC2S());
			}
		}
		wasDown = down;
	}

	/** What the crosshair is on: the line goes from the camera, but starts beside the player, not behind them. */
	private static Vec3 target(Minecraft mc, LocalPlayer p, Guns.Gun gun) {
		var camera = mc.gameRenderer.mainCamera();
		Vec3 way = new Vec3(camera.forwardVector()), from = camera.position();
		from = from.add(way.scale(Math.max(0, p.getEyePosition().subtract(from).dot(way) + 0.5)));
		Vec3 to = from.add(way.scale(gun.range));
		HitResult wall = p.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
		if (wall.getType() != HitResult.Type.MISS) to = wall.getLocation();
		EntityHitResult body = ProjectileUtil.getEntityHitResult(p.level(), p, from, to, new AABB(from, to).inflate(1), e -> !e.isSpectator() && e.isPickable() && e != p.getVehicle(), 0.1F);
		return body != null ? body.getLocation() : to;
	}

	/** The flash at the barrel and the streak to where it hit. */
	private static void shot(Net.ShotS2C p) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || !(mc.level.getEntity(p.shooter()) instanceof LivingEntity who)) return;
		fired.put(who.getId(), mc.level.getGameTime());
		Vec3 to = new Vec3(p.x(), p.y(), p.z()), eye = who.getEyePosition(), way = to.subtract(eye).normalize();
		Vec3 barrel = eye.add(way.scale(1.1)).add(new Vec3(-way.z, 0, way.x).scale(0.3)).add(0, -0.25, 0), line = to.subtract(barrel);
		if (who == mc.player && mc.options.getCameraType().isFirstPerson()) barrel = barrel.add(way.scale(0.5));
		mc.level.addParticle(ParticleTypes.SMALL_FLAME, barrel.x, barrel.y, barrel.z, way.x * 0.05, way.y * 0.05, way.z * 0.05);
		mc.level.addParticle(ParticleTypes.SMOKE, barrel.x, barrel.y, barrel.z, way.x * 0.05, 0.02, way.z * 0.05);
		double length = line.length();
		for (double d = 1; d < Math.min(length, 60); d += 2.5) {
			Vec3 at = barrel.add(line.scale(d / length));
			mc.level.addParticle(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, way.x * 0.5, way.y * 0.5, way.z * 0.5);
		}
	}

	// ---------- the screen ----------

	private static void draw(GuiGraphicsExtractor g) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer p = mc.player;
		if (p == null || mc.gui.screen() instanceof dev.jolly.client.phone.PhoneScreen) return;
		Guns.Gun gun = Guns.held(p);
		int w = g.guiWidth(), h = g.guiHeight();
		if ((inside || gun != null) && !mc.options.getCameraType().isFirstPerson() && !p.isSpectator() && (gun != null || !p.isPassenger())) crosshair(g, w / 2, h / 2, gun);
		if (gun != null) {
			String rounds = Guns.loaded(p.getMainHandItem()) + " / " + (p.hasInfiniteMaterials() ? "∞" : p.getInventory().countItem(Guns.BULLETS));
			g.text(mc.font, rounds, w - 10 - mc.font.width(rounds), 44, Guns.loaded(p.getMainHandItem()) == 0 ? 0xFFFF4A5E : 0xFFFFFFFF, true);
		}
		if (!inside) return;
		for (int i = 0; i < 6; i++) {
			boolean on = i < stars && (seen || p.tickCount / 8 % 2 == 0); // they blink while nobody sees you
			g.blit(RenderPipelines.GUI_TEXTURED, STAR, w - 104 + i * 16, 8, on ? 0 : 16, 0, 15, 15, 16, 16, 32, 16);
		}
		String money = "$ " + Shop.emeralds(p);
		g.text(mc.font, money, w - 10 - mc.font.width(money), 30, 0xFF7DFFB0, true);
		radar(g, p);
	}

	private static void crosshair(GuiGraphicsExtractor g, int x, int y, Guns.@Nullable Gun gun) {
		g.fill(x, y, x + 1, y + 1, 0xFFFFFFFF);
		if (gun == null) return;
		int gap = Math.round(3 + (float) gun.spread * (1 - aim * 0.6F) + kick * 2), c = 0xE0FFFFFF;
		g.fill(x - gap - 3, y, x - gap, y + 1, c);
		g.fill(x + gap + 1, y, x + gap + 4, y + 1, c);
		g.fill(x, y - gap - 3, x + 1, y - gap, c);
		g.fill(x, y + gap + 1, x + 1, y + gap + 4, c);
	}

	/** Paints the land around the player, seen from above. */
	private static void map(LocalPlayer p) {
		if (radar == null) {
			radar = new DynamicTexture(() -> "jollymod radar", new NativeImage(MAP, MAP, false));
			Minecraft.getInstance().getTextureManager().register(RADAR, radar);
		}
		NativeImage image = radar.getPixels();
		if (image == null || !inside) return;
		mapX = p.getX();
		mapZ = p.getZ();
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		for (int x = 0; x < MAP; x++) for (int z = 0; z < MAP; z++) {
			int bx = Mth.floor(mapX + (x - MAP / 2F) * BLOCKS), bz = Mth.floor(mapZ + (z - MAP / 2F) * BLOCKS), colour = 0xFF14141C;
			if (p.level().hasChunk(bx >> 4, bz >> 4)) {
				int y = p.level().getHeight(Heightmap.Types.WORLD_SURFACE, bx, bz) - 1;
				at.set(bx, y, bz);
				boolean tall = y > Calora.GROUND + 3;
				MapColor c = p.level().getBlockState(at).getMapColor(p.level(), at);
				colour = c == MapColor.NONE ? 0xFF14141C : c.calculateARGBColor(tall ? MapColor.Brightness.LOW : MapColor.Brightness.HIGH);
			}
			image.setPixel(x, z, colour);
		}
		radar.upload();
	}

	private static void radar(GuiGraphicsExtractor g, LocalPlayer p) {
		int x = 8, y = 8, size = 84, cx = x + size / 2, cy = y + size / 2;
		g.fill(x - 2, y - 2, x + size + 2, y + size + 2, 0xC0101018);
		// the picture is a few ticks old: it slides under the player until the next one
		g.enableScissor(x, y, x + size, y + size);
		float px = size / (MAP * BLOCKS);
		int sx = Math.round((float) (mapX - p.getX()) * px), sz = Math.round((float) (mapZ - p.getZ()) * px);
		g.blit(RenderPipelines.GUI_TEXTURED, RADAR, x + sx, y + sz, 0, 0, size, size, MAP, MAP, MAP, MAP);
		for (Entity e : p.level().getEntities(p, p.getBoundingBox().inflate(70), e -> e instanceof Motorist m && m.isPolice()))
			dot(g, cx + (float) (e.getX() - p.getX()) * px, cy + (float) (e.getZ() - p.getZ()) * px, 1, p.tickCount / 5 % 2 == 0 ? 0xFFFF3048 : 0xFF3C78FF);
		g.disableScissor();
		for (Net.Spot s : spots) { // too far away: at the edge
			float dx = Mth.clamp((float) (s.x() - p.getX()) * px, -size / 2F + 4, size / 2F - 4), dz = Mth.clamp((float) (s.z() - p.getZ()) * px, -size / 2F + 4, size / 2F - 4);
			String letter = s.zone() < 0 ? "E" : switch (Calora.Zone.values()[Mth.clamp(s.zone(), 0, Calora.Zone.values().length - 1)]) {
				case POLICE -> "P";
				case HOSPITAL -> "H";
				case GUNS -> "G";
				default -> "F";
			};
			int colour = letter.equals("P") ? 0xFF3C78FF : letter.equals("H") ? 0xFFFF3048 : letter.equals("G") ? 0xFFFFA030 : letter.equals("E") ? 0xFFFF5FB8 : 0xFF3CC86A;
			dot(g, cx + dx, cy + dz, 4, colour);
			g.text(Minecraft.getInstance().font, letter, Math.round(cx + dx) - 2, Math.round(cy + dz) - 3, 0xFFFFFFFF, false);
		}
		g.pose().pushMatrix();
		g.pose().translate(cx, cy);
		g.pose().rotate((p.getYRot() + 180) * Mth.DEG_TO_RAD);
		for (int i = 0; i < 6; i++) g.fill(-i / 2 - 1, i - 4, i / 2 + 1, i - 3, 0xFFFFFFFF);
		g.pose().popMatrix();
	}

	private static void dot(GuiGraphicsExtractor g, float x, float y, int r, int colour) {
		g.fill(Math.round(x) - r, Math.round(y) - r, Math.round(x) + r + 1, Math.round(y) + r + 1, colour);
	}
}
