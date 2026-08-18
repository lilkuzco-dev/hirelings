package dev.lilkuzco.hirelings.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

class RailRouteTest {
	@Test
	void buildsXThenZAndIncludesBothEndpoints() {
		RailRoute route = new RailRoute(new BlockPos(10, 64, 10), new BlockPos(12, 64, 7));

		assertTrue(route.isValid());
		assertEquals(6, route.railCount());
		assertEquals(new BlockPos(10, 64, 10), route.positionAt(0));
		assertEquals(new BlockPos(12, 64, 10), route.positionAt(2));
		assertEquals(new BlockPos(12, 64, 7), route.positionAt(5));
		assertEquals(Direction.EAST, route.directionAt(0));
		assertEquals(Direction.NORTH, route.directionAt(2));
	}

	@Test
	void distributesLegalSlopesAndReachesExactHeight() {
		RailRoute route = new RailRoute(new BlockPos(0, 60, 0), new BlockPos(6, 63, 0));

		assertTrue(route.isValid());
		assertEquals(new BlockPos(0, 60, 0), route.positionAt(0));
		assertEquals(new BlockPos(1, 61, 0), route.positionAt(1));
		assertEquals(new BlockPos(6, 63, 0), route.positionAt(6));
		for (int i = 1; i < route.railCount(); i++) {
			assertTrue(Math.abs(route.positionAt(i).getY() - route.positionAt(i - 1).getY()) <= 1);
		}
	}

	@Test
	void keepsCornersFlatAndUsesARegularCurvedRail() {
		RailRoute route = new RailRoute(new BlockPos(0, 60, 0), new BlockPos(8, 64, 8));

		assertTrue(route.isValid());
		assertEquals(route.positionAt(7).getY(), route.positionAt(8).getY());
		assertEquals(route.positionAt(8).getY(), route.positionAt(9).getY());
		assertFalse(route.usesPoweredRail(8));
	}

	@Test
	void rejectsVerticalStationarySteepAndOversizedRoutes() {
		assertFalse(new RailRoute(BlockPos.ZERO, new BlockPos(0, 1, 0)).isValid());
		assertFalse(new RailRoute(BlockPos.ZERO, new BlockPos(2, 3, 0)).isValid());
		assertFalse(new RailRoute(BlockPos.ZERO, new BlockPos(1, 1, 1)).isValid());
		assertFalse(new RailRoute(BlockPos.ZERO,
				new BlockPos(RailRoute.MAX_HORIZONTAL_STEPS + 1, 0, 0)).isValid());
	}

	@Test
	void powersEveryEighthRailIncludingTheDepot() {
		RailRoute route = new RailRoute(BlockPos.ZERO, new BlockPos(16, 0, 0));

		assertTrue(route.usesPoweredRail(0));
		assertFalse(route.usesPoweredRail(1));
		assertTrue(route.usesPoweredRail(8));
		assertTrue(route.usesPoweredRail(16));
	}
}
