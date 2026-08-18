package dev.lilkuzco.hirelings.entity;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;

/** Adds workers to the target choices of every server-side hostile mob. */
public final class WorkerHostility {
	public static void init() {
		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof Mob && entity instanceof Enemy
					&& entity instanceof WorkerTargetingMob targetingMob) {
				targetingMob.hirelings$installWorkerTargetGoal();
			}
		});
	}

	private WorkerHostility() {
	}
}
