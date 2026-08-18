package dev.lilkuzco.hirelings.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** A deterministic X-then-Z rail route with evenly distributed one-block slopes. */
public record RailRoute(BlockPos start, BlockPos end) {
	public static final int MAX_HORIZONTAL_STEPS = 4096;

	public int horizontalSteps() {
		return Math.abs(end.getX() - start.getX()) + Math.abs(end.getZ() - start.getZ());
	}

	public int railCount() {
		return horizontalSteps() + 1;
	}

	public boolean isValid() {
		int steps = horizontalSteps();
		return steps > 0 && steps <= MAX_HORIZONTAL_STEPS
				&& Math.abs(end.getY() - start.getY()) <= verticalTransitionCount();
	}

	public BlockPos positionAt(int index) {
		int steps = horizontalSteps();
		if (index < 0 || index > steps) {
			throw new IndexOutOfBoundsException("Rail route index " + index + " outside 0.." + steps);
		}
		int dx = end.getX() - start.getX();
		int dz = end.getZ() - start.getZ();
		int xSteps = Math.min(index, Math.abs(dx));
		int zSteps = index - xSteps;
		int x = start.getX() + Integer.signum(dx) * xSteps;
		int z = start.getZ() + Integer.signum(dz) * zSteps;
		int verticalSteps = verticalTransitionCount();
		int verticalProgress = verticalProgressAt(index);
		int yDelta = verticalSteps == 0 ? 0
				: (int) Math.round((double) (end.getY() - start.getY()) * verticalProgress / verticalSteps);
		return new BlockPos(x, start.getY() + yDelta, z);
	}

	private int verticalTransitionCount() {
		return horizontalSteps() - (hasCorner() ? 2 : 0);
	}

	private int verticalProgressAt(int index) {
		if (!hasCorner()) {
			return index;
		}
		int corner = Math.abs(end.getX() - start.getX());
		int progress = index;
		if (index >= corner) progress--;
		if (index >= corner + 1) progress--;
		return Math.max(0, progress);
	}

	private boolean hasCorner() {
		return start.getX() != end.getX() && start.getZ() != end.getZ();
	}

	public Direction directionAt(int index) {
		BlockPos from;
		BlockPos to;
		if (index < horizontalSteps()) {
			from = positionAt(index);
			to = positionAt(index + 1);
		} else {
			from = positionAt(index - 1);
			to = positionAt(index);
		}
		int dx = to.getX() - from.getX();
		return dx != 0 ? (dx > 0 ? Direction.EAST : Direction.WEST)
				: (to.getZ() > from.getZ() ? Direction.SOUTH : Direction.NORTH);
	}

	public boolean usesPoweredRail(int index) {
		int corner = Math.abs(end.getX() - start.getX());
		return index % 8 == 0 && !(hasCorner() && index == corner);
	}
}
