package dev.lilkuzco.hirelings.client;

import dev.lilkuzco.hirelings.entity.WorkerEntity;
import dev.lilkuzco.hirelings.entity.WorkerJob;
import net.minecraft.core.BlockPos;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Blocks;

/**
 * Release render gate for the worker model and the mod's only item.
 *
 * <p>Runs only under {@code ./gradlew runGametest}; normal clients never invoke it.
 */
public class HirelingsRenderTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			context.waitTicks(80);
			var server = world.getServer();
			server.runCommand("time set noon");
			server.runCommand("gamemode creative @p");
			server.runCommand("difficulty peaceful");
			server.runCommand("kill @e[type=!minecraft:player]");

			// The gametest world starts near the world floor, so build upward from the
			// player's stable starting position instead of digging below it.
			server.runCommand("execute at @p run fill ~-10 ~-1 ~-3 ~10 ~-1 ~14 minecraft:stone");
			server.runCommand("execute at @p run fill ~-10 ~ ~-3 ~10 ~8 ~14 minecraft:air");
			server.runCommand("execute at @p run summon hirelings:worker ~-4 ~ ~8 {NoAI:1b,Rotation:[180.0f,0.0f]}");
			server.runCommand("execute at @p run summon hirelings:worker ~-2 ~ ~8 {NoAI:1b,Rotation:[180.0f,0.0f]}");
			server.runCommand("execute at @p run summon hirelings:worker ~0 ~ ~8 {NoAI:1b,Rotation:[180.0f,0.0f]}");
			server.runCommand("execute at @p run summon hirelings:worker ~2 ~ ~8 {NoAI:1b,Rotation:[180.0f,0.0f]}");
			server.runCommand("execute at @p run summon hirelings:worker ~4 ~ ~8 {NoAI:1b,Rotation:[180.0f,0.0f]}");
			server.runCommand("execute at @p run tp @p ~ ~1 ~ 0 8");
			context.waitTicks(50);
			context.takeScreenshot("hirelings_worker_lineup");

			server.runCommand("clear @p");
			server.runCommand("give @p hirelings:help_wanted_notice");
			context.waitTicks(20);
			context.takeScreenshot("hirelings_help_wanted_hotbar");
			context.getInput().pressKey(options -> options.keyInventory);
			context.waitTicks(30);
			context.takeScreenshot("hirelings_help_wanted_inventory");
			context.getInput().pressKey(options -> options.keyInventory);
			context.waitTicks(10);

			runRailBuilderBattery(context, world);
		}
	}

	private static void runRailBuilderBattery(ClientGameTestContext context, TestSingleplayerContext world) {
		var server = world.getServer();
		BlockPos playerPos = server.computeOnServer(mcServer ->
				mcServer.getPlayerList().getPlayers().getFirst().blockPosition());
		int railY = playerPos.getY() - 1;
		BlockPos firstStart = new BlockPos(playerPos.getX(), railY, playerPos.getZ() + 2);
		BlockPos firstEnd = firstStart.offset(10, 0, 0);
		BlockPos secondStart = firstStart.offset(0, 0, 3);
		BlockPos secondEnd = secondStart.offset(8, 0, 0);
		BlockPos gapSupport = secondStart.offset(4, -1, 0);
		BlockPos thirdStart = secondStart.offset(0, 0, 4);
		BlockPos thirdEnd = thirdStart.offset(8, 0, 0);
		BlockPos chest = firstStart.offset(-2, 0, 0);
		BlockPos tunnelChest = thirdStart.offset(-2, 0, 0);

		server.runCommand("kill @e[type=!minecraft:player]");
		context.waitTicks(25); // let the staged lineup finish its death/removal animation
		server.runCommand("fill " + coords(firstStart.offset(-4, -1, -3)) + " "
				+ coords(thirdEnd.offset(3, -1, 3)) + " minecraft:stone");
		server.runCommand("fill " + coords(firstStart.offset(-4, 0, -3)) + " "
				+ coords(thirdEnd.offset(3, 7, 3)) + " minecraft:air");
		server.runCommand("setblock " + coords(gapSupport) + " minecraft:air");
		server.runCommand("setblock " + coords(chest) + " minecraft:chest");
		server.runCommand("item replace block " + coords(chest) + " container.0 with minecraft:rail 9");
		server.runCommand("item replace block " + coords(chest) + " container.1 with minecraft:powered_rail 2");
		server.runCommand("item replace block " + coords(chest) + " container.2 with minecraft:redstone_torch 2");
		server.runCommand("summon hirelings:worker " + coords(firstStart.offset(0, 0, -1)));
		server.runCommand("item replace entity @p weapon.mainhand with minecraft:emerald 8");
		server.runOnServer(mcServer -> {
			var player = mcServer.getPlayerList().getPlayers().getFirst();
			WorkerEntity worker = player.level().getEntitiesOfClass(WorkerEntity.class,
					player.getBoundingBox().inflate(16.0)).getFirst();
			worker.mobInteract(player, InteractionHand.MAIN_HAND);
		});
		server.runCommand("execute as @p run hirelings rail start " + coords(firstStart));
		server.runCommand("execute as @p run hirelings rail end " + coords(firstEnd));
		context.waitTicks(120);
		server.runOnServer(mcServer -> {
			var player = mcServer.getPlayerList().getPlayers().getFirst();
			WorkerEntity worker = player.level().getEntitiesOfClass(WorkerEntity.class,
					player.getBoundingBox().inflate(64.0)).getFirst();
			if (!mcServer.overworld().getBlockState(firstStart).is(Blocks.POWERED_RAIL)) {
				throw new AssertionError("Rail builder stalled before its first block: status="
						+ worker.getRailStatus() + ", step=" + worker.getRailStep()
						+ ", inventory=" + worker.getInventoryItemCount()
						+ ", position=" + worker.blockPosition());
			}
		});
		server.waitFor(mcServer -> mcServer.overworld().getBlockState(firstEnd).is(Blocks.RAIL), 500);
		server.runOnServer(mcServer -> {
			if (!mcServer.overworld().getBlockState(firstStart).is(Blocks.POWERED_RAIL)
					|| !mcServer.overworld().getBlockState(firstStart.offset(8, 0, 0)).is(Blocks.POWERED_RAIL)) {
				throw new AssertionError("Rail builder did not honor the powered-rail cadence");
			}
		});

		// Assign a second route with the depot empty: the worker must return and wait,
		// then resume without being reassigned when the chest is replenished.
		server.runCommand("execute as @p run hirelings rail start " + coords(secondStart));
		server.runCommand("execute as @p run hirelings rail end " + coords(secondEnd));
		context.waitTicks(180);
		server.runOnServer(mcServer -> {
			var player = mcServer.getPlayerList().getPlayers().getFirst();
			WorkerEntity worker = player.level().getEntitiesOfClass(WorkerEntity.class,
					player.getBoundingBox().inflate(64.0)).getFirst();
			if (worker.getJob() != WorkerJob.RAIL_BUILDER
					|| !worker.getRailStatus().equals("waiting_for_materials")
					|| !mcServer.overworld().getBlockState(secondStart).isAir()) {
				throw new AssertionError("Rail builder did not wait at an empty depot");
			}
		});
		server.runCommand("item replace block " + coords(chest) + " container.0 with minecraft:rail 7");
		server.runCommand("item replace block " + coords(chest) + " container.1 with minecraft:powered_rail 2");
		server.runCommand("item replace block " + coords(chest) + " container.2 with minecraft:redstone_torch 2");
		server.runCommand("item replace block " + coords(chest) + " container.3 with minecraft:cobblestone 1");
		server.waitFor(mcServer -> mcServer.overworld().getBlockState(secondEnd).is(Blocks.POWERED_RAIL), 600);
		server.waitFor(mcServer -> {
			var player = mcServer.getPlayerList().getPlayers().getFirst();
			return player.level().getEntitiesOfClass(WorkerEntity.class,
					player.getBoundingBox().inflate(64.0)).stream()
					.anyMatch(worker -> worker.getJob() == WorkerJob.IDLE && worker.isOwnedBy(player));
		}, 100);
		server.runOnServer(mcServer -> {
			var player = mcServer.getPlayerList().getPlayers().getFirst();
			WorkerEntity worker = player.level().getEntitiesOfClass(WorkerEntity.class,
					player.getBoundingBox().inflate(64.0)).getFirst();
			if (worker.getJob() != WorkerJob.IDLE || worker.getRailRoute() != null
					|| !mcServer.overworld().getBlockState(gapSupport).is(Blocks.COBBLESTONE)) {
				throw new AssertionError("Rail builder did not complete and clear its assignment");
			}
		});

		server.runCommand("tp @p " + firstStart.getX() + " " + (railY + 3) + " "
				+ (firstStart.getZ() - 7) + " 0 18");
		server.runCommand("item replace entity @p weapon.mainhand with minecraft:air");
		context.waitTicks(40);
		context.takeScreenshot("hirelings_completed_rail_routes");

		// A three-block-deep stone barrier wider and taller than the requested bore.
		// The worker must leave a centered five-wide, five-high tunnel through it.
		server.runCommand("fill " + coords(thirdStart.offset(3, 0, -5)) + " "
				+ coords(thirdStart.offset(5, 7, 5)) + " minecraft:stone");
		server.runCommand("setblock " + coords(tunnelChest) + " minecraft:chest");
		server.runCommand("item replace block " + coords(tunnelChest) + " container.0 with minecraft:rail 7");
		server.runCommand("item replace block " + coords(tunnelChest) + " container.1 with minecraft:powered_rail 2");
		server.runCommand("item replace block " + coords(tunnelChest) + " container.2 with minecraft:redstone_torch 2");
		server.runCommand("execute as @p run hirelings rail start " + coords(thirdStart));
		server.runCommand("execute as @p run hirelings rail end " + coords(thirdEnd));
		server.waitFor(mcServer -> {
			var player = mcServer.getPlayerList().getPlayers().getFirst();
			return player.level().getEntitiesOfClass(WorkerEntity.class,
					player.getBoundingBox().inflate(64.0)).stream()
					.anyMatch(worker -> worker.getJob() == WorkerJob.IDLE && worker.isOwnedBy(player));
		}, 1200);
		server.runOnServer(mcServer -> {
			for (int depth = 3; depth <= 5; depth++) {
				BlockPos center = thirdStart.offset(depth, 0, 0);
				for (int width = -2; width <= 2; width++) {
					for (int height = 0; height < 5; height++) {
						var state = mcServer.overworld().getBlockState(center.offset(0, height, width));
						boolean expectedRail = width == 0 && height == 0;
						if (expectedRail ? !state.is(Blocks.RAIL) : !state.isAir()) {
							throw new AssertionError("5x5 tunnel clearance failed at "
									+ center.offset(0, height, width) + ": " + state);
						}
					}
				}
			}
		});
		server.runCommand("tp @p " + (thirdStart.getX() - 4) + " " + (railY + 2) + " "
				+ (thirdStart.getZ() + 0.5) + " -90 4");
		context.waitTicks(40);
		context.takeScreenshot("hirelings_5x5_rail_tunnel");
	}

	private static String coords(BlockPos pos) {
		return pos.getX() + " " + pos.getY() + " " + pos.getZ();
	}
}
