package dev.lilkuzco.hirelings.client;

import dev.lilkuzco.hirelings.entity.WorkerEntity;
import dev.lilkuzco.hirelings.entity.WorkerJob;
import java.util.Comparator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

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
			runSecurityBattery(context, world);
		}
	}

	private static void runSecurityBattery(ClientGameTestContext context, TestSingleplayerContext world) {
		var server = world.getServer();
		BlockPos stage = server.computeOnServer(mcServer ->
				mcServer.getPlayerList().getPlayers().getFirst().blockPosition().offset(0, 0, 10));
		server.runCommand("kill @e[type=!minecraft:player]");
		server.runCommand("difficulty normal");
		server.runCommand("gamemode survival @p");
		server.runCommand("fill " + coords(stage.offset(-8, -1, -4)) + " "
				+ coords(stage.offset(8, -1, 8)) + " minecraft:stone");
		server.runCommand("fill " + coords(stage.offset(-8, 0, -4)) + " "
				+ coords(stage.offset(8, 7, 8)) + " minecraft:air");
		server.runCommand("summon hirelings:worker " + coords(stage.offset(-2, 0, 4)));
		server.runCommand("summon hirelings:worker " + coords(stage.offset(2, 0, 4)));
		context.waitTicks(10);

		server.runOnServer(mcServer -> {
			var player = mcServer.getPlayerList().getPlayers().getFirst();
			var workers = player.level().getEntitiesOfClass(WorkerEntity.class,
					new AABB(stage.offset(-8, -2, -4)).expandTowards(16, 10, 16));
			workers.sort(Comparator.comparingDouble(WorkerEntity::getX));
			if (workers.size() != 2) {
				throw new AssertionError("Expected two workers for the security battery, found " + workers.size());
			}
			WorkerEntity guard = workers.getFirst();
			WorkerEntity laborer = workers.getLast();
			hire(player, guard);
			hire(player, laborer);
			laborer.setJob(WorkerJob.FARMER); // assigned workers hold their work center
			offerSecurityItem(player, guard, Items.SHIELD);
			offerSecurityItem(player, guard, Items.DIAMOND_SWORD);
			offerSecurityItem(player, guard, Items.DIAMOND_HELMET);
			offerSecurityItem(player, guard, Items.DIAMOND_CHESTPLATE);
			offerSecurityItem(player, guard, Items.DIAMOND_LEGGINGS);
			offerSecurityItem(player, guard, Items.DIAMOND_BOOTS);
			if (guard.getJob() != WorkerJob.SECURITY
					|| !guard.getMainHandItem().is(Items.DIAMOND_SWORD)
					|| !guard.getOffhandItem().is(Items.SHIELD)
					|| !guard.getItemBySlot(EquipmentSlot.HEAD).is(Items.DIAMOND_HELMET)
					|| !guard.getItemBySlot(EquipmentSlot.CHEST).is(Items.DIAMOND_CHESTPLATE)
					|| !guard.getItemBySlot(EquipmentSlot.LEGS).is(Items.DIAMOND_LEGGINGS)
					|| !guard.getItemBySlot(EquipmentSlot.FEET).is(Items.DIAMOND_BOOTS)) {
				throw new AssertionError("Security equipment was not accepted into the expected slots");
			}
		});
		server.runCommand("gamemode creative @p");
		server.runCommand("summon minecraft:husk " + coords(stage.offset(2, 0, 1)));

		// The hostile-mob mixin must make the husk acquire a worker without being
		// attacked first, and the guard must then intercept a hostile inside its area.
		server.waitFor(mcServer -> mcServer.overworld().getEntitiesOfClass(Mob.class,
				new AABB(stage.offset(-8, -2, -4)).expandTowards(16, 10, 16),
				mob -> mob instanceof Enemy).stream()
				.anyMatch(mob -> mob.getTarget() instanceof WorkerEntity), 200);
		server.waitFor(mcServer -> workersAround(mcServer, stage).stream()
				.anyMatch(worker -> worker.getJob() == WorkerJob.SECURITY
						&& worker.getTarget() instanceof Enemy), 200);
		server.waitFor(mcServer -> mcServer.overworld().getEntitiesOfClass(Mob.class,
				new AABB(stage.offset(-8, -2, -4)).expandTowards(16, 10, 16),
				mob -> mob instanceof Enemy).isEmpty(), 500);

		server.runOnServer(mcServer -> {
			var workers = workersAround(mcServer, stage);
			WorkerEntity guard = workers.stream().filter(worker -> worker.getJob() == WorkerJob.SECURITY)
					.findFirst().orElseThrow();
			WorkerEntity laborer = workers.stream().filter(worker -> worker != guard)
					.findFirst().orElseThrow();
			if (!guard.isAlive() || !laborer.isAlive()) {
				throw new AssertionError("Security worker did not keep the worker group alive");
			}
			guard.setTarget(laborer);
			guard.setNoAi(false);
		});
		context.waitTicks(3);
		server.runOnServer(mcServer -> {
			var workers = workersAround(mcServer, stage);
			WorkerEntity guard = workers.stream().filter(worker -> worker.getJob() == WorkerJob.SECURITY)
					.findFirst().orElseThrow();
			WorkerEntity laborer = workers.stream().filter(worker -> worker != guard)
					.findFirst().orElseThrow();
			if (guard.getTarget() == laborer) {
				throw new AssertionError("A security worker treated an allied worker as an enemy");
			}
			guard.setNoAi(true);
			laborer.setNoAi(true);
			guard.snapTo(stage.getX() - 1.5, stage.getY(), stage.getZ() + 4.5, 180.0F, 0.0F);
			laborer.snapTo(stage.getX() + 1.5, stage.getY(), stage.getZ() + 4.5, 180.0F, 0.0F);
		});
		server.runCommand("tp @p " + stage.getX() + " " + (stage.getY() + 1) + " "
				+ (stage.getZ() - 3) + " 0 8");
		server.runCommand("item replace entity @p weapon.mainhand with minecraft:air");
		context.waitTicks(40);
		context.takeScreenshot("hirelings_security_worker");
	}

	private static void hire(net.minecraft.server.level.ServerPlayer player, WorkerEntity worker) {
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.EMERALD, WorkerEntity.HIRE_COST));
		worker.mobInteract(player, InteractionHand.MAIN_HAND);
		if (!worker.isOwnedBy(player) || !player.getMainHandItem().isEmpty()) {
			throw new AssertionError("Survival hiring did not consume exactly the required emeralds");
		}
	}

	private static void offerSecurityItem(net.minecraft.server.level.ServerPlayer player,
			WorkerEntity guard, Item item) {
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
		guard.mobInteract(player, InteractionHand.MAIN_HAND);
		if (!player.getMainHandItem().isEmpty()) {
			throw new AssertionError("Security equipment was not consumed in survival: " + item);
		}
	}

	private static java.util.List<WorkerEntity> workersAround(net.minecraft.server.MinecraftServer server,
			BlockPos stage) {
		return server.overworld().getEntitiesOfClass(WorkerEntity.class,
				new AABB(stage).inflate(32.0));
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
		server.runOnServer(mcServer -> {
			var player = mcServer.getPlayerList().getPlayers().getFirst();
			WorkerEntity worker = ownedWorker(player);
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STONE_PICKAXE));
			worker.mobInteract(player, InteractionHand.MAIN_HAND);
			if (worker.getJob() != WorkerJob.RAIL_BUILDER || worker.getRailRoute() == null
					|| !worker.getMainHandItem().is(Items.STONE_PICKAXE)) {
				throw new AssertionError("A supplied pickaxe replaced the rail assignment instead of equipping");
			}
		});
		server.waitFor(mcServer -> {
			var player = mcServer.getPlayerList().getPlayers().getFirst();
			WorkerEntity worker = ownedWorker(player);
			return worker.getRailStatus().equals("tunneling_5x5")
					&& thirdStart.distToCenterSqr(worker.position()) <= 8.0 * 8.0;
		}, 300);
		server.runCommand("tp @p " + (thirdStart.getX() - 4) + " " + (railY + 2) + " "
				+ (thirdStart.getZ() + 0.5) + " -90 4");
		context.waitTicks(5);
		context.takeScreenshot("hirelings_tunnel_break_progress");
		server.runOnServer(mcServer -> {
			if (countTunnelStone(mcServer, thirdStart) != 75) {
				throw new AssertionError("Stone pickaxe broke a tunnel block faster than player timing");
			}
		});
		server.waitFor(mcServer -> countTunnelStone(mcServer, thirdStart) < 75, 30);

		// Replace the stone pick with an Efficiency V diamond pick. The exact enchanted
		// stack must stay on the rail builder and accelerate the remaining tunnel faces.
		server.runOnServer(mcServer -> {
			var player = mcServer.getPlayerList().getPlayers().getFirst();
			WorkerEntity worker = ownedWorker(player);
			ItemStack pickaxe = new ItemStack(Items.DIAMOND_PICKAXE);
			var enchantments = mcServer.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
			pickaxe.enchant(enchantments.getOrThrow(Enchantments.EFFICIENCY), 5);
			player.setItemInHand(InteractionHand.MAIN_HAND, pickaxe);
			worker.mobInteract(player, InteractionHand.MAIN_HAND);
		});
		context.waitTicks(2);
		server.runOnServer(mcServer -> {
			var player = mcServer.getPlayerList().getPlayers().getFirst();
			WorkerEntity worker = ownedWorker(player);
			var efficiency = mcServer.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
					.getOrThrow(Enchantments.EFFICIENCY);
			if (!worker.getMainHandItem().is(Items.DIAMOND_PICKAXE)
					|| EnchantmentHelper.getItemEnchantmentLevel(efficiency, worker.getMainHandItem()) != 5
					|| worker.getAttributeValue(Attributes.MINING_EFFICIENCY) < 25.0) {
				throw new AssertionError("Efficiency V was not preserved as worker mining speed");
			}
		});
		server.waitFor(mcServer -> {
			var player = mcServer.getPlayerList().getPlayers().getFirst();
			return player.level().getEntitiesOfClass(WorkerEntity.class,
					player.getBoundingBox().inflate(64.0)).stream()
					.anyMatch(worker -> worker.getJob() == WorkerJob.IDLE && worker.isOwnedBy(player));
		}, 1200);
		server.runOnServer(mcServer -> {
			var player = mcServer.getPlayerList().getPlayers().getFirst();
			WorkerEntity worker = ownedWorker(player);
			var efficiency = mcServer.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
					.getOrThrow(Enchantments.EFFICIENCY);
			if (!worker.getMainHandItem().isEmpty()
					|| worker.countInventory(stack -> stack.is(Items.DIAMOND_PICKAXE)
							&& stack.getDamageValue() > 0
							&& EnchantmentHelper.getItemEnchantmentLevel(efficiency, stack) == 5) != 1) {
				throw new AssertionError("Completed rail job did not preserve the used enchanted pickaxe");
			}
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
		server.runOnServer(mcServer -> {
			var player = mcServer.getPlayerList().getPlayers().getFirst();
			WorkerEntity worker = ownedWorker(player);
			BlockPos reuseStart = thirdEnd.offset(0, 0, 2);
			if (!worker.assignRailRoute(reuseStart, reuseStart.offset(1, 0, 0))
					|| !worker.getMainHandItem().is(Items.DIAMOND_PICKAXE)
					|| worker.getMainHandItem().getDamageValue() <= 0) {
				throw new AssertionError("A stored tunnel pickaxe was not reused for the next rail route");
			}
			worker.setJob(WorkerJob.IDLE);
		});
	}

	private static WorkerEntity ownedWorker(net.minecraft.server.level.ServerPlayer player) {
		return player.level().getEntitiesOfClass(WorkerEntity.class,
				player.getBoundingBox().inflate(64.0), worker -> worker.isOwnedBy(player)).getFirst();
	}

	private static int countTunnelStone(net.minecraft.server.MinecraftServer server, BlockPos start) {
		int count = 0;
		for (int depth = 3; depth <= 5; depth++) {
			BlockPos center = start.offset(depth, 0, 0);
			for (int width = -2; width <= 2; width++) {
				for (int height = 0; height < 5; height++) {
					if (server.overworld().getBlockState(center.offset(0, height, width)).is(Blocks.STONE)) {
						count++;
					}
				}
			}
		}
		return count;
	}

	private static String coords(BlockPos pos) {
		return pos.getX() + " " + pos.getY() + " " + pos.getZ();
	}
}
