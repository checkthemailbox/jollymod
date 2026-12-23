package dev.jolly.entity;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

/** The monsters of the new biomes and caves. They fight hand to hand, and most leave something behind: poison, cold, fire. */
public class WildMonster extends ChristmasMonster {
	private final SoundEvent attack;
	private final Consumer<LivingEntity> bite;

	public WildMonster(EntityType<? extends WildMonster> type, Level level, Kind kind, SoundEvent attack, Consumer<LivingEntity> bite) {
		super(type, level, kind);
		this.attack = attack;
		this.bite = bite;
	}

	@Override
	public boolean doHurtTarget(ServerLevel level, Entity target) {
		boolean hurt = super.doHurtTarget(level, target);
		if (hurt && target instanceof LivingEntity living) bite.accept(living);
		return hurt;
	}

	@Override
	protected void playAttackSound() {
		playSound(attack, 1, getVoicePitch());
	}
}
