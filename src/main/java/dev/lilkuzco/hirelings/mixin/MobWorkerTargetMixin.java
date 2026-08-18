package dev.lilkuzco.hirelings.mixin;

import dev.lilkuzco.hirelings.entity.WorkerEntity;
import dev.lilkuzco.hirelings.entity.WorkerTargetingMob;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(Mob.class)
public abstract class MobWorkerTargetMixin implements WorkerTargetingMob {
	@Shadow @Final protected GoalSelector targetSelector;
	@Unique private boolean hirelings$workerTargetGoalInstalled;

	@Override
	public void hirelings$installWorkerTargetGoal() {
		if (hirelings$workerTargetGoalInstalled) {
			return;
		}
		hirelings$workerTargetGoalInstalled = true;
		Mob mob = (Mob) (Object) this;
		targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(mob, WorkerEntity.class, true));
	}
}
