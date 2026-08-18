package dev.lilkuzco.hirelings.entity.ai;

import dev.lilkuzco.hirelings.entity.WorkerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffectUtil;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/** Player-equivalent survival block-breaking progress for a worker's held tool. */
public final class WorkerBlockBreaking {
	public static float progressPerTick(WorkerEntity worker, BlockState state,
			BlockGetter level, BlockPos pos) {
		float hardness = state.getDestroySpeed(level, pos);
		if (hardness < 0.0F) {
			return 0.0F;
		}
		if (hardness == 0.0F) {
			return 1.0F;
		}

		ItemStack tool = worker.getMainHandItem();
		float speed = tool.getDestroySpeed(state);
		if (speed > 1.0F) {
			speed += (float) worker.getAttributeValue(Attributes.MINING_EFFICIENCY);
		}
		if (MobEffectUtil.hasDigSpeed(worker)) {
			speed *= 1.0F + (MobEffectUtil.getDigSpeedAmplification(worker) + 1) * 0.2F;
		}
		if (worker.hasEffect(MobEffects.MINING_FATIGUE)) {
			int amplifier = worker.getEffect(MobEffects.MINING_FATIGUE).getAmplifier();
			speed *= switch (amplifier) {
				case 0 -> 0.3F;
				case 1 -> 0.09F;
				case 2 -> 0.0027F;
				default -> 0.00081F;
			};
		}
		speed *= (float) worker.getAttributeValue(Attributes.BLOCK_BREAK_SPEED);
		if (worker.isEyeInFluid(FluidTags.WATER)) {
			speed *= (float) worker.getAttributeValue(Attributes.SUBMERGED_MINING_SPEED);
		}
		if (!worker.onGround()) {
			speed /= 5.0F;
		}

		boolean correctTool = !state.requiresCorrectToolForDrops() || tool.isCorrectToolForDrops(state);
		return speed / hardness / (correctTool ? 30.0F : 100.0F);
	}

	private WorkerBlockBreaking() {
	}
}
