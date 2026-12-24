package dev.jolly.feature;

import com.mojang.serialization.Codec;
import dev.jolly.JollyMod;
import dev.jolly.entity.Car;
import dev.jolly.entity.Motorist;
import dev.jolly.net.Net;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The guns: what they do, firing them (players and police), reloading, and the counter that sells them. */
public final class Guns {
	private Guns() {}

	public enum Gun {
		PISTOL(5, 1, 1.2, 80, 5, 12, 34, false, 8), SMG(3, 1, 2.6, 70, 2, 30, 44, true, 20), RIFLE(5, 1, 1.4, 130, 2, 30, 50, true, 40),
		SHOTGUN(3.5F, 8, 5, 40, 16, 6, 60, false, 25), SNIPER(24, 1, 0.15, 220, 28, 5, 60, false, 60);

		public final float damage;
		public final int pellets, every, magazine, reload, price;
		/** How far off a shot can go, in degrees (half of it when aiming), and how far it reaches. */
		public final double spread, range;
		public final boolean automatic;
		public GunItem item;
		public SoundEvent sound;

		Gun(float damage, int pellets, double spread, double range, int every, int magazine, int reload, boolean automatic, int price) {
			this.damage = damage;
			this.pellets = pellets;
			this.spread = spread;
			this.range = range;
			this.every = every;
			this.magazine = magazine;
			this.reload = reload;
			this.automatic = automatic;
			this.price = price;
		}

		public String id() {
			return name().toLowerCase(java.util.Locale.ROOT);
		}
	}

	public static final class GunItem extends Item {
		public final Gun gun;

		GunItem(Gun gun, Properties properties) {
			super(properties);
			this.gun = gun;
		}

		/** One round less is still the same gun: without this it would drop out of the hand with every shot in survival. */
		@Override
		public boolean allowComponentsUpdateAnimation(Player player, net.minecraft.world.InteractionHand hand, ItemStack before, ItemStack after) {
			return false;
		}

		@Override
		public boolean canDestroyBlock(ItemStack stack, BlockState state, Level level, BlockPos pos, LivingEntity user) {
			return false;
		}
	}

	/** How many rounds are in the gun. */
	public static DataComponentType<Integer> LOADED;
	public static Item BULLETS;
	public static SoundEvent RELOAD, EMPTY;
	/** Of a woman and of a man. */
	public static SoundEvent[] SCREAMS;
	private static final Map<UUID, Integer> next = new HashMap<>();

	private static SoundEvent sound(String name) {
		return Registry.register(BuiltInRegistries.SOUND_EVENT, JollyMod.id(name), SoundEvent.createVariableRangeEvent(JollyMod.id(name)));
	}

	public static void register(List<Item> tab) {
		LOADED = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, JollyMod.id("loaded"), DataComponentType.<Integer>builder().persistent(Codec.intRange(0, 999)).networkSynchronized(ByteBufCodecs.VAR_INT).build());
		for (Gun gun : Gun.values()) {
			ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, JollyMod.id(gun.id()));
			gun.item = Registry.register(BuiltInRegistries.ITEM, key, new GunItem(gun, new Item.Properties().setId(key).stacksTo(1).component(LOADED, gun.magazine)));
			gun.sound = sound("gun." + gun.id());
			tab.add(gun.item);
		}
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, JollyMod.id("bullets"));
		BULLETS = Registry.register(BuiltInRegistries.ITEM, key, new Item(new Item.Properties().setId(key)));
		tab.add(BULLETS);
		RELOAD = sound("gun.reload");
		EMPTY = sound("gun.empty");
		SCREAMS = new SoundEvent[] {sound("scream.female"), sound("scream.male")};
	}

	public static void init() {
		ServerPlayNetworking.registerGlobalReceiver(Net.ShootC2S.TYPE, (p, c) -> shoot(c.player(), new Vec3(p.x(), p.y(), p.z()), p.aimed()));
		ServerPlayNetworking.registerGlobalReceiver(Net.AimC2S.TYPE, (p, c) -> City.aims(c.player(), p.on()));
		ServerPlayNetworking.registerGlobalReceiver(Net.ReloadC2S.TYPE, (p, c) -> reload(c.player()));
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(s -> next.clear());
	}

	public static @Nullable Gun held(LivingEntity who) {
		return who.getMainHandItem().getItem() instanceof GunItem g ? g.gun : null;
	}

	public static int loaded(ItemStack stack) {
		return stack.getOrDefault(LOADED, 0);
	}

	private static void shoot(ServerPlayer player, Vec3 at, boolean aimed) {
		Gun gun = held(player);
		int now = player.level().getServer().getTickCount();
		if (gun == null || !player.isAlive() || player.isSpectator() || !at.isFinite() || now < next.getOrDefault(player.getUUID(), 0) - 1 || player.getCooldowns().isOnCooldown(player.getMainHandItem())) return;
		next.put(player.getUUID(), Math.max(now, next.getOrDefault(player.getUUID(), 0)) + gun.every); // a shot that came a tick early makes the next one wait
		ItemStack stack = player.getMainHandItem();
		if (loaded(stack) <= 0) {
			player.level().playSound(null, player.getX(), player.getY(), player.getZ(), EMPTY, SoundSource.PLAYERS, 0.6F, 1);
			return;
		}
		if (!player.hasInfiniteMaterials()) stack.set(LOADED, loaded(stack) - 1);
		Vec3 aim = at.subtract(player.getEyePosition());
		if (aim.lengthSqr() < 1 || !VrRelay.on(player) && aim.normalize().dot(player.getLookAngle()) < 0.7) aim = VrRelay.aim(player); // only where they look; a hand in VR points anywhere
		fire(player.level(), player, gun, aim.normalize(), aimed ? 0.4 : 1, 1);
		City.shotHeard(player);
	}

	private static void reload(ServerPlayer player) {
		Gun gun = held(player);
		if (gun == null || player.isSpectator()) return;
		ItemStack stack = player.getMainHandItem();
		int wants = gun.magazine - loaded(stack);
		if (wants <= 0 || player.getCooldowns().isOnCooldown(stack)) return;
		int got = player.hasInfiniteMaterials() ? wants : player.getInventory().clearOrCountMatchingItems(s -> s.is(BULLETS), false, wants, player.inventoryMenu.getCraftSlots());
		if (got == 0) {
			player.sendOverlayMessage(Component.literal("No bullets left. Gun shops sell them"));
			return;
		}
		stack.set(LOADED, loaded(stack) + got);
		player.getCooldowns().addCooldown(stack, gun.reload);
		Net.ReloadS2C seen = new Net.ReloadS2C(player.getId(), gun.reload); // they see and hear it as an animation
		for (ServerPlayer p : PlayerLookup.around(player.level(), player.position(), 64)) if (ServerPlayNetworking.canSend(p, Net.ReloadS2C.TYPE)) ServerPlayNetworking.send(p, seen);
	}

	/** Fires once. wild: how much of the gun's spread it has; power: how much of its damage it does. */
	public static void fire(ServerLevel level, LivingEntity shooter, Gun gun, Vec3 aim, double wild, float power) {
		Vec3 from = shooter.getEyePosition();
		var random = level.getRandom();
		Map<Entity, Float> hurt = new HashMap<>();
		Vec3 first = null;
		for (int i = 0; i < gun.pellets; i++) {
			double off = Math.tan(gun.spread * wild * Mth.DEG_TO_RAD);
			Vec3 way = aim.add(random.nextGaussian() * off * 0.5, random.nextGaussian() * off * 0.5, random.nextGaussian() * off * 0.5).normalize();
			Vec3 to = from.add(way.scale(gun.range));
			BlockHitResult wall = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter));
			// a window breaks and the bullet goes on
			for (int panes = 0; panes < 2 && City.in(level) && wall.getType() == HitResult.Type.BLOCK && level.getBlockState(wall.getBlockPos()).getSoundType() == SoundType.GLASS && level.getBlockState(wall.getBlockPos()).getLightEmission() == 0
				&& (!(shooter instanceof Player p) || level.mayInteract(p, wall.getBlockPos()) && p.mayBuild()); panes++) {
				level.destroyBlock(wall.getBlockPos(), false, shooter);
				wall = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter));
			}
			Vec3 end = wall.getLocation();
			EntityHitResult body = ProjectileUtil.getEntityHitResult(level, shooter, from, end, shooter.getBoundingBox().expandTowards(end.subtract(from)).inflate(1),
				e -> !e.isSpectator() && e.isPickable() && e != shooter && e != shooter.getVehicle() && !(e.getVehicle() != null && e.getVehicle() == shooter.getVehicle()), 0.1F);
			if (body != null) {
				end = body.getLocation();
				Entity e = body.getEntity();
				boolean head = e instanceof LivingEntity l && end.y > l.getEyeY() - 0.3;
				hurt.merge(e, gun.damage * power * (head ? 2 : 1), Float::sum);
			} else if (wall.getType() == HitResult.Type.BLOCK) {
				level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, level.getBlockState(wall.getBlockPos())), end.x, end.y, end.z, 5, 0.05, 0.05, 0.05, 0.05);
			}
			if (first == null) first = end;
		}
		level.playSound(null, from.x, from.y, from.z, gun.sound, shooter instanceof Player ? SoundSource.PLAYERS : SoundSource.HOSTILE, gun == Gun.SNIPER ? 6 : 4, 0.95F + random.nextFloat() * 0.1F);
		Net.ShotS2C seen = new Net.ShotS2C(shooter.getId(), first.x, first.y, first.z);
		for (ServerPlayer p : PlayerLookup.around(level, from, 160)) if (ServerPlayNetworking.canSend(p, Net.ShotS2C.TYPE)) ServerPlayNetworking.send(p, seen);
		hurt.forEach((e, damage) -> hit(level, shooter, e, damage, aim));
	}

	private static void hit(ServerLevel level, LivingEntity shooter, Entity target, float damage, Vec3 aim) {
		if (target instanceof Car car) {
			if (car.locked()) return;
			boolean before = car.wrecked();
			car.setWear(car.wear() + damage * 0.012F);
			level.playSound(null, car.getX(), car.getY(), car.getZ(), SoundEvents.ANVIL_LAND, SoundSource.NEUTRAL, 0.25F, 1.8F);
			if (!before && car.wrecked()) level.sendParticles(ParticleTypes.LARGE_SMOKE, car.getX(), car.getY() + 1, car.getZ(), 30, 0.6, 0.4, 0.6, 0.02);
			if (car.getFirstPassenger() instanceof Motorist m && shooter instanceof ServerPlayer p) City.crime(p, m, m.isPolice() ? 1 : 0.4);
			return;
		}
		if (target instanceof Player other && shooter instanceof Player player && !player.canHarmPlayer(other)) return;
		if (shooter instanceof Motorist && target instanceof Motorist m && m.isPolice()) return;
		target.setInvulnerableTime(0); // every bullet counts
		target.hurtServer(level, shooter instanceof Player p ? level.damageSources().playerAttack(p) : level.damageSources().mobAttack(shooter), damage);
		target.push(aim.x * 0.08, 0.02, aim.z * 0.08);
	}

	// ---------- the shop ----------

	static void give(ServerPlayer p, ItemStack stack) {
		if (!p.getInventory().add(stack)) p.spawnAtLocation(p.level(), stack);
	}

	record Good(ItemStack stack, int price) {}

	static List<Good> goods() {
		java.util.ArrayList<Good> out = new java.util.ArrayList<>();
		for (Gun gun : Gun.values()) out.add(new Good(new ItemStack(gun.item), gun.price));
		out.add(new Good(new ItemStack(BULLETS, 32), 2));
		out.add(new Good(new ItemStack(Items.IRON_CHESTPLATE), 12));
		return out;
	}

	/** The counter in a gun shop. */
	public static final class Counter extends Block {
		public Counter(Properties properties) {
			super(properties);
		}

		@Override
		protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
			if (held(player) != null) return InteractionResult.PASS; // whoever aims does not shop
			if (player instanceof ServerPlayer p) sell(p, "Gun shop", goods(), who -> who.level().getBlockState(pos).getBlock() instanceof Counter && who.distanceToSqr(Vec3.atCenterOf(pos)) < 64);
			return InteractionResult.SUCCESS;
		}
	}

	/** Shows a player what is for sale, for as long as it is open to them. */
	static void sell(ServerPlayer p, String shop, List<Good> goods, java.util.function.Predicate<Player> open) {
		p.openMenu(new SimpleMenuProvider((id, inventory, who) -> new Menu(id, inventory, goods, open), Component.literal(shop)));
	}

	private static final class Menu extends ChestMenu {
		private final List<Good> goods;
		private final java.util.function.Predicate<Player> open;

		Menu(int id, Inventory inventory, List<Good> goods, java.util.function.Predicate<Player> open) {
			super(goods.size() > 9 ? MenuType.GENERIC_9x2 : MenuType.GENERIC_9x1, id, inventory, new SimpleContainer(goods.size() > 9 ? 18 : 9), goods.size() > 9 ? 2 : 1);
			this.goods = goods;
			this.open = open;
			for (int i = 0; i < goods.size(); i++) {
				ItemStack shown = goods.get(i).stack.copy();
				shown.set(DataComponents.LORE, new ItemLore(List.of(Component.literal(goods.get(i).price + " emeralds").withStyle(s -> s.withColor(ChatFormatting.GREEN).withItalic(false)))));
				getContainer().setItem(i, shown);
			}
		}

		@Override
		public boolean stillValid(Player player) {
			return open.test(player);
		}

		/** Nothing moves in this chest: a click buys. */
		@Override
		public void clicked(int slot, int button, ContainerInput input, Player player) {
			if (slot >= 0 && slot < goods.size() && input == ContainerInput.PICKUP && player instanceof ServerPlayer p) {
				Good good = goods.get(slot);
				boolean free = p.hasInfiniteMaterials();
				if (!free && Shop.emeralds(p) < good.price) {
					p.sendOverlayMessage(Component.literal("That costs " + good.price + " emeralds"));
					p.level().playSound(null, p.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.BLOCKS, 1, 1);
				} else {
					if (!free) p.getInventory().clearOrCountMatchingItems(s -> s.is(Items.EMERALD), false, good.price, p.inventoryMenu.getCraftSlots());
					give(p, good.stack.copy());
					p.level().playSound(null, p.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.BLOCKS, 1, 1);
				}
			}
			sendAllDataToRemote();
		}

		@Override
		public ItemStack quickMoveStack(Player player, int slot) {
			return ItemStack.EMPTY;
		}
	}
}
