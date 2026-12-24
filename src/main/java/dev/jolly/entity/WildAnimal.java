package dev.jolly.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import org.jetbrains.annotations.Nullable;

/** The animals of the forests, swamps and caves. Those with an attack hit back instead of running away. */
public class WildAnimal extends ChristmasAnimal {
	private static final net.minecraft.world.item.component.SwingAnimation SWING = new net.minecraft.world.item.component.SwingAnimation(net.minecraft.world.item.SwingAnimationType.WHACK, 12);
	private final @Nullable SoundEvent attack;

	public WildAnimal(EntityType<? extends WildAnimal> type, Level level, Kind kind, @Nullable SoundEvent attack) {
		super(type, level, kind);
		this.attack = attack;
	}

	/** In a cave, whatever the light is. */
	public static boolean checkCaveSpawnRules(EntityType<? extends Mob> type, LevelAccessor level, EntitySpawnReason reason, BlockPos pos, RandomSource random) {
		return pos.getY() < 50 && !level.canSeeSky(pos) && checkMobSpawnRules(type, level, reason, pos, random);
	}

	/** Other animals are not put where it is dark. */
	@Override
	public float getWalkTargetValue(BlockPos pos, LevelReader level) {
		return getType().getCategory() == MobCategory.AMBIENT ? 0 : super.getWalkTargetValue(pos, level);
	}

	@Override
	protected void registerGoals() {
		super.registerGoals();
		if (!getAttributes().hasAttribute(Attributes.ATTACK_DAMAGE)) return;
		goalSelector.removeAllGoals(goal -> goal instanceof PanicGoal);
		goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.4, true));
		targetSelector.addGoal(1, new HurtByTargetGoal(this).setAlertOthers());
	}

	@Override
	public void swingForAttack(InteractionHand hand) {
		swing(hand, SWING, false);
	}

	/** Those of the caves come and go like bats, but not once somebody has fed them. */
	@Override
	public boolean removeWhenFarAway(double distance) {
		return getType().getCategory() == MobCategory.AMBIENT;
	}

	@Override
	public void setInLove(@Nullable Player player) {
		super.setInLove(player);
		setPersistenceRequired();
	}

	@Override
	public @Nullable AgeableMob getBreedOffspring(ServerLevel level, AgeableMob partner) {
		AgeableMob child = super.getBreedOffspring(level, partner);
		if (child != null) child.setPersistenceRequired();
		return child;
	}

	@Override
	protected void playAttackSound() {
		if (attack != null) playSound(attack, 1, getVoicePitch());
	}
}
