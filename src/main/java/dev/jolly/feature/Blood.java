package dev.jolly.feature;

import dev.jolly.JollyMod;
import dev.jolly.JollyRegistry;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;

import java.util.Set;

/** Whoever is made of flesh bleeds when hit: drops that fly, fall and leave stains for a while (the client's BloodParticle). */
public final class Blood {
	private Blood() {}

	/** Bones, metal, slime, ghosts, plants, gingerbread: nothing to bleed. */
	private static final Set<String> BLOODLESS = Set.of("armor_stand", "skeleton", "stray", "bogged", "parched", "wither_skeleton", "skeleton_horse", "wither", "iron_golem", "snow_golem", "copper_golem",
		"slime", "magma_cube", "sulfur_cube", "blaze", "breeze", "ghast", "happy_ghast", "vex", "allay", "shulker", "creaking", "warden", "phantom", "creeper", "enderman", "endermite", "ender_dragon", "strider",
		"gingerbread_man", "nutcracker", "evergrim", "hollow_knight", "frozen_king", "bark_walker", "thorn_stalker", "elder_root", "crystal_golem", "crystal_spider", "glow_beetle", "crystal_titan", "ash_knight", "ash_wraith", "lord_of_ash");

	public static void init() {
		ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, dealt, taken, blocked) -> {
			if (!blocked && taken > 0) bleed(entity, source, (int) Math.min(40, 4 + taken * 2.5));
		});
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> bleed(entity, source, 45));
	}

	private static void bleed(LivingEntity entity, DamageSource source, int drops) {
		if (!JollyMod.config.blood || !(entity.level() instanceof ServerLevel level) || BLOODLESS.contains(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath())) return;
		boolean wound = source.getDirectEntity() != null || source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypeTags.IS_EXPLOSION) || source.is(DamageTypes.FLY_INTO_WALL);
		if (!wound || source.is(DamageTypeTags.IS_FIRE) || source.is(DamageTypes.MAGIC) || source.is(DamageTypes.INDIRECT_MAGIC)) return;
		level.sendParticles(JollyRegistry.BLOOD, entity.getX(), entity.getY() + entity.getBbHeight() * 0.6, entity.getZ(), drops,
			entity.getBbWidth() * 0.2, entity.getBbHeight() * 0.15, entity.getBbWidth() * 0.2, 0.12);
	}
}
