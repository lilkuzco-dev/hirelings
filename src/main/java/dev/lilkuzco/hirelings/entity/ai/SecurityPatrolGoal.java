package dev.lilkuzco.hirelings.entity.ai;

import dev.lilkuzco.hirelings.entity.WorkerEntity;
import dev.lilkuzco.hirelings.entity.WorkerJob;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;

/** Keeps guards moving through their work area while no hostile target needs attention. */
public final class SecurityPatrolGoal extends Goal {
	private final WorkerEntity worker;
	private double targetX;
	private double targetY;
	private double targetZ;

	public SecurityPatrolGoal(WorkerEntity worker) {
		this.worker = worker;
		setFlags(EnumSet.of(Flag.MOVE));
	}

	@Override
	public boolean canUse() {
		if (worker.getJob() != WorkerJob.SECURITY || worker.getTarget() != null
				|| worker.getHomePos() == null || worker.getRandom().nextInt(60) != 0) {
			return false;
		}
		BlockPos home = worker.getHomePos();
		if (!worker.isWithinWorkArea(worker.blockPosition())) {
			targetX = home.getX() + 0.5;
			targetY = home.getY();
			targetZ = home.getZ() + 0.5;
		} else {
			targetX = home.getX() + 0.5 + worker.getRandom().nextInt(21) - 10;
			targetY = home.getY();
			targetZ = home.getZ() + 0.5 + worker.getRandom().nextInt(21) - 10;
		}
		return true;
	}

	@Override
	public boolean canContinueToUse() {
		return worker.getJob() == WorkerJob.SECURITY && worker.getTarget() == null
				&& !worker.getNavigation().isDone();
	}

	@Override
	public void start() {
		worker.getNavigation().moveTo(targetX, targetY, targetZ, 0.85);
	}

	@Override
	public void stop() {
		worker.getNavigation().stop();
	}
}
