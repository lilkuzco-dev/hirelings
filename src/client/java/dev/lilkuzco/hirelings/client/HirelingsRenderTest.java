package dev.lilkuzco.hirelings.client;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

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
		}
	}
}
