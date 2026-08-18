package dev.lilkuzco.hirelings.entity.ai;

import dev.lilkuzco.hirelings.Hirelings;
import dev.lilkuzco.hirelings.entity.RailRoute;
import dev.lilkuzco.hirelings.entity.WorkerEntity;
import dev.lilkuzco.hirelings.entity.WorkerJob;
import java.util.EnumSet;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import org.jspecify.annotations.Nullable;

/** Builds a supplied cardinal rail route and returns to its start-side depot when supplies run out. */
public class RailBuildGoal extends Goal {
	public static final TagKey<Item> RAIL_SUPPORTS =
			TagKey.create(Registries.ITEM, Hirelings.id("rail_supports"));
	private static final int DEPOT_RADIUS = 4;
	private static final Predicate<ItemStack> SUPPORT_STACK =
			stack -> stack.is(RAIL_SUPPORTS) && stack.getItem() instanceof BlockItem;

	private final WorkerEntity worker;
	private @Nullable Requirement pendingRequirement;
	private int buildCooldown;
	private int restockCooldown;
	private @Nullable BlockPos activeTunnelTarget;
	private @Nullable BlockState activeTunnelState;
	private float tunnelBreakProgress;
	private int tunnelCrackStage = -1;

	public RailBuildGoal(WorkerEntity worker) {
		this.worker = worker;
		setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
	}

	@Override
	public boolean canUse() {
		return worker.isHired() && worker.getJob() == WorkerJob.RAIL_BUILDER
				&& worker.getRailRoute() != null && worker.getTarget() == null;
	}

	@Override
	public boolean canContinueToUse() {
		return canUse();
	}

	@Override
	public void tick() {
		if (!(worker.level() instanceof ServerLevel level)) {
			return;
		}
		RailRoute route = worker.getRailRoute();
		if (route == null) {
			return;
		}
		if (worker.getRailStep() >= route.railCount()) {
			worker.completeRailRoute();
			return;
		}
		if (!level.getGameRules().get(GameRules.MOB_GRIEFING)) {
			clearTunnelBreaking(level);
			worker.setRailStatus("mob_griefing_disabled");
			moveToDepot(route);
			return;
		}

		if (pendingRequirement != null) {
			handleRestock(level, route);
			return;
		}

		BlockPos railPos = route.positionAt(worker.getRailStep());
		if (!hasChunk(level, railPos)) {
			worker.setRailStatus("traveling");
			moveTo(railPos);
			return;
		}
		TunnelScan tunnel = scanTunnel(level, route, worker.getRailStep());
		if (tunnel.protectedBlock() != null) {
			clearTunnelBreaking(level);
			worker.setRailStatus("tunnel_blocked_at_" + tunnel.protectedBlock().toShortString());
			moveToDepot(route);
			return;
		}
		if (tunnel.target() != null) {
			tunnel(level, railPos, tunnel.target());
			return;
		}
		clearTunnelBreaking(level);
		if (worker.isTunnelingRailStep()) {
			worker.clearRailTunnelStep();
		}
		Requirement requirement = inspect(level, route, worker.getRailStep());
		if (requirement.blocked()) {
			worker.setRailStatus("blocked_at_" + railPos.toShortString());
			moveToDepot(route);
			return;
		}
		if (requirement.alreadyBuilt()) {
			worker.advanceRailStep();
			worker.setRailStatus("building");
			return;
		}
		if (!hasMaterials(requirement)) {
			pendingRequirement = requirement;
			worker.setRailStatus("returning_to_depot");
			moveToDepot(route);
			return;
		}
		if (railPos.distToCenterSqr(worker.position()) > 3.25 * 3.25) {
			worker.setRailStatus("traveling");
			moveTo(railPos);
			return;
		}
		worker.getNavigation().stop();
		worker.getLookControl().setLookAt(railPos.getX() + 0.5, railPos.getY() + 0.25,
				railPos.getZ() + 0.5);
		if (--buildCooldown > 0) {
			return;
		}
		buildCooldown = adjustedTickDelay(8);
		if (build(level, requirement)) {
			worker.advanceRailStep();
			worker.setRailStatus("building");
		} else {
			worker.setRailStatus("blocked_at_" + railPos.toShortString());
		}
	}

	private TunnelScan scanTunnel(ServerLevel level, RailRoute route, int index) {
		BlockPos railPos = route.positionAt(index);
		if (!worker.isTunnelingRailStep() && !hasCentralBarrier(level, railPos)) {
			return TunnelScan.CLEAR;
		}
		worker.markRailStepForTunneling();
		Direction side = route.directionAt(index).getClockWise();
		BlockPos protectedBlock = null;
		BlockPos sideTarget = null;
		BlockPos centerTarget = null;
		BlockPos floorTarget = null;
		double sideDistance = Double.MAX_VALUE;
		double centerDistance = Double.MAX_VALUE;
		for (int width = -2; width <= 2; width++) {
			for (int height = 0; height < 5; height++) {
				BlockPos pos = railPos.relative(side, width).above(height);
				BlockState state = level.getBlockState(pos);
				if (isTunnelClearance(state)) {
					continue;
				}
				if (isProtectedTunnelBlock(level, pos, state)) {
					protectedBlock = pos.immutable();
					continue;
				}
				double distance = pos.distToCenterSqr(worker.position());
				if (width != 0 && distance < sideDistance) {
					sideTarget = pos.immutable();
					sideDistance = distance;
				} else if (width == 0 && height > 0 && distance < centerDistance) {
					centerTarget = pos.immutable();
					centerDistance = distance;
				} else if (width == 0 && height == 0) {
					floorTarget = pos.immutable();
				}
			}
		}
		if (protectedBlock != null) {
			return new TunnelScan(null, protectedBlock);
		}
		// Keep the center floor as a persistent marker until the whole cross-section is clear.
		return new TunnelScan(sideTarget != null ? sideTarget
				: centerTarget != null ? centerTarget : floorTarget, null);
	}

	private static boolean hasCentralBarrier(ServerLevel level, BlockPos railPos) {
		for (int height = 0; height < 5; height++) {
			if (!isTunnelClearance(level.getBlockState(railPos.above(height)))) {
				return true;
			}
		}
		return false;
	}

	private static boolean isTunnelClearance(BlockState state) {
		return state.isAir() || state.is(BlockTags.RAILS) || state.is(Blocks.REDSTONE_TORCH);
	}

	private static boolean isProtectedTunnelBlock(ServerLevel level, BlockPos pos, BlockState state) {
		return level.getBlockEntity(pos) != null || state.getDestroySpeed(level, pos) < 0
				|| !state.getFluidState().isEmpty();
	}

	private void tunnel(ServerLevel level, BlockPos railPos, BlockPos target) {
		worker.setRailStatus("tunneling_5x5");
		worker.getLookControl().setLookAt(target.getX() + 0.5, target.getY() + 0.5,
				target.getZ() + 0.5);
		// The far upper corner of a 5x5 face is just over five blocks from a
		// centered worker, and pathfinding may stand it one block off-center.
		if (target.distToCenterSqr(worker.position()) > 6.5 * 6.5) {
			moveTo(railPos);
			return;
		}
		worker.getNavigation().stop();
		BlockState state = level.getBlockState(target);
		if (!target.equals(activeTunnelTarget) || !state.equals(activeTunnelState)) {
			clearTunnelBreaking(level);
			activeTunnelTarget = target.immutable();
			activeTunnelState = state;
		}
		if (worker.tickCount % 5 == 0) {
			worker.swing(InteractionHand.MAIN_HAND);
		}
		tunnelBreakProgress += WorkerBlockBreaking.progressPerTick(worker, state, level, target);
		int crackStage = Math.min(9, (int) (tunnelBreakProgress * 10.0F));
		if (crackStage != tunnelCrackStage) {
			tunnelCrackStage = crackStage;
			level.destroyBlockProgress(worker.getId(), target, crackStage);
		}
		if (tunnelBreakProgress < 1.0F) {
			return;
		}

		ItemStack tool = worker.getMainHandItem();
		List<ItemStack> drops = Block.getDrops(state, level, target, level.getBlockEntity(target), worker,
				tool.copy());
		if (level.destroyBlock(target, false, worker)) {
			for (ItemStack drop : drops) {
				Block.popResource(level, target, drop);
			}
			tool.getItem().mineBlock(tool, level, state, target, worker);
		}
		clearTunnelBreaking(level);
	}

	private void clearTunnelBreaking(ServerLevel level) {
		if (activeTunnelTarget != null) {
			level.destroyBlockProgress(worker.getId(), activeTunnelTarget, -1);
		}
		activeTunnelTarget = null;
		activeTunnelState = null;
		tunnelBreakProgress = 0.0F;
		tunnelCrackStage = -1;
	}

	private void handleRestock(ServerLevel level, RailRoute route) {
		if (route.start().distToCenterSqr(worker.position()) > 4.0 * 4.0) {
			worker.setRailStatus("returning_to_depot");
			moveToDepot(route);
			return;
		}
		worker.getNavigation().stop();
		if (--restockCooldown > 0) {
			return;
		}
		restockCooldown = adjustedTickDelay(20);
		restock(level, route.start());
		if (pendingRequirement != null && hasMaterials(pendingRequirement)) {
			pendingRequirement = null;
			worker.setRailStatus("building");
		} else {
			worker.setRailStatus("waiting_for_materials");
		}
	}

	private Requirement inspect(ServerLevel level, RailRoute route, int index) {
		BlockPos railPos = route.positionAt(index);
		BlockState current = level.getBlockState(railPos);
		if (current.is(Blocks.RAIL) || current.is(Blocks.POWERED_RAIL)) {
			return Requirement.complete(railPos);
		}
		if (!current.canBeReplaced()) {
			return Requirement.obstruction(railPos);
		}
		int supports = isSturdyTop(level, railPos.below()) ? 0 : 1;
		if (supports > 0 && !level.getBlockState(railPos.below()).canBeReplaced()) {
			return Requirement.obstruction(railPos);
		}
		boolean powered = route.usesPoweredRail(index);
		BlockPos torchPos = null;
		if (powered && !level.hasNeighborSignal(railPos) && !hasAdjacentRedstoneTorch(level, railPos)) {
			torchPos = findTorchPosition(level, route, index);
			if (torchPos == null) {
				return Requirement.obstruction(railPos);
			}
			if (!isSturdyTop(level, torchPos.below())) {
				if (!level.getBlockState(torchPos.below()).canBeReplaced()) {
					return Requirement.obstruction(railPos);
				}
				supports++;
			}
		}
		return new Requirement(railPos, powered ? Items.POWERED_RAIL : Items.RAIL,
				supports, torchPos, false, false);
	}

	private static boolean hasAdjacentRedstoneTorch(ServerLevel level, BlockPos railPos) {
		for (Direction direction : Direction.Plane.HORIZONTAL) {
			if (level.getBlockState(railPos.relative(direction)).is(Blocks.REDSTONE_TORCH)) {
				return true;
			}
		}
		return false;
	}

	private @Nullable BlockPos findTorchPosition(ServerLevel level, RailRoute route, int index) {
		Direction direction = route.directionAt(index);
		for (Direction side : new Direction[] {direction.getClockWise(), direction.getCounterClockWise()}) {
			BlockPos candidate = route.positionAt(index).relative(side);
			if (isRouteNeighbor(route, index, candidate)) {
				continue;
			}
			BlockState state = level.getBlockState(candidate);
			if (state.canBeReplaced()) {
				return candidate.immutable();
			}
		}
		return null;
	}

	private static boolean isRouteNeighbor(RailRoute route, int index, BlockPos candidate) {
		return index > 0 && route.positionAt(index - 1).equals(candidate)
				|| index + 1 < route.railCount() && route.positionAt(index + 1).equals(candidate);
	}

	private boolean hasMaterials(Requirement requirement) {
		return requirement.railItem() == null
				|| worker.countInventory(stack -> stack.is(requirement.railItem())) >= 1
				&& worker.countInventory(SUPPORT_STACK) >= requirement.supportCount()
				&& (requirement.torchPos() == null
						|| worker.countInventory(stack -> stack.is(Items.REDSTONE_TORCH)) >= 1);
	}

	private boolean build(ServerLevel level, Requirement requirement) {
		BlockPos railPos = requirement.railPos();
		if (requirement.supportCount() > 0 && !isSturdyTop(level, railPos.below())
				&& !placeSupport(level, railPos.below())) {
			return false;
		}
		if (requirement.torchPos() != null && !isSturdyTop(level, requirement.torchPos().below())
				&& !placeSupport(level, requirement.torchPos().below())) {
			return false;
		}
		if (!worker.consumeInventory(stack -> stack.is(requirement.railItem()), 1)) {
			return false;
		}
		Block railBlock = requirement.railItem() == Items.POWERED_RAIL ? Blocks.POWERED_RAIL : Blocks.RAIL;
		if (!level.setBlockAndUpdate(railPos, railBlock.defaultBlockState())) {
			return false;
		}
		if (requirement.torchPos() != null) {
			if (!worker.consumeInventory(stack -> stack.is(Items.REDSTONE_TORCH), 1)) {
				return false;
			}
			if (!level.setBlockAndUpdate(requirement.torchPos(), Blocks.REDSTONE_TORCH.defaultBlockState())) {
				return false;
			}
		}
		return true;
	}

	private boolean placeSupport(ServerLevel level, BlockPos pos) {
		Item item = worker.consumeOneMatching(SUPPORT_STACK);
		if (!(item instanceof BlockItem blockItem)) {
			return false;
		}
		return level.setBlockAndUpdate(pos, blockItem.getBlock().defaultBlockState());
	}

	private void restock(ServerLevel level, BlockPos start) {
		for (BlockPos pos : BlockPos.betweenClosed(start.offset(-DEPOT_RADIUS, -2, -DEPOT_RADIUS),
				start.offset(DEPOT_RADIUS, 2, DEPOT_RADIUS))) {
			if (!(level.getBlockEntity(pos) instanceof ChestBlockEntity chest)) {
				continue;
			}
			transferMatching(chest, stack -> stack.is(Items.RAIL), 32);
			transferMatching(chest, stack -> stack.is(Items.POWERED_RAIL), 8);
			transferMatching(chest, stack -> stack.is(Items.REDSTONE_TORCH), 8);
			transferMatching(chest, SUPPORT_STACK, 32);
			chest.setChanged();
		}
	}

	private void transferMatching(Container container, Predicate<ItemStack> predicate, int targetCount) {
		int wanted = targetCount - worker.countInventory(predicate);
		for (int slot = 0; slot < container.getContainerSize() && wanted > 0; slot++) {
			ItemStack source = container.getItem(slot);
			if (source.isEmpty() || !predicate.test(source)) {
				continue;
			}
			int offered = Math.min(wanted, source.getCount());
			ItemStack moving = source.copyWithCount(offered);
			ItemStack remainder = worker.store(moving);
			int moved = offered - remainder.getCount();
			source.shrink(moved);
			wanted -= moved;
			if (moved == 0) {
				return;
			}
		}
	}

	private static boolean isSturdyTop(ServerLevel level, BlockPos pos) {
		return level.getBlockState(pos).isFaceSturdy(level, pos, Direction.UP);
	}

	private static boolean hasChunk(ServerLevel level, BlockPos pos) {
		return level.hasChunk(pos.getX() >> 4, pos.getZ() >> 4);
	}

	private void moveToDepot(RailRoute route) {
		moveTo(route.start());
	}

	private void moveTo(BlockPos pos) {
		if (worker.getNavigation().isDone() || worker.tickCount % 30 == 0) {
			worker.getNavigation().moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 1.0);
		}
	}

	@Override
	public void stop() {
		pendingRequirement = null;
		if (worker.level() instanceof ServerLevel level) {
			clearTunnelBreaking(level);
		}
		worker.getNavigation().stop();
	}

	private record Requirement(BlockPos railPos, @Nullable Item railItem, int supportCount,
			@Nullable BlockPos torchPos, boolean blocked, boolean alreadyBuilt) {
		static Requirement complete(BlockPos pos) {
			return new Requirement(pos, null, 0, null, false, true);
		}

		static Requirement obstruction(BlockPos pos) {
			return new Requirement(pos, null, 0, null, true, false);
		}
	}

	private record TunnelScan(@Nullable BlockPos target, @Nullable BlockPos protectedBlock) {
		private static final TunnelScan CLEAR = new TunnelScan(null, null);
	}
}
