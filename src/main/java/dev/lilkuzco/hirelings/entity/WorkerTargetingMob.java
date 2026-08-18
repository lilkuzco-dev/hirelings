package dev.lilkuzco.hirelings.entity;

/** Implemented on vanilla mobs by the common mixin so hostile mobs can acquire workers. */
public interface WorkerTargetingMob {
	void hirelings$installWorkerTargetGoal();
}
