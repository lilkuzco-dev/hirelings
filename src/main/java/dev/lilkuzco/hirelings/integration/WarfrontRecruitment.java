package dev.lilkuzco.hirelings.integration;

import dev.lilkuzco.hirelings.Hirelings;
import dev.lilkuzco.hirelings.entity.WorkerEntities;
import dev.lilkuzco.hirelings.entity.WorkerEntity;
import java.lang.reflect.InvocationTargetException;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Optional bridge that turns an embodied War Front citizen into a persistent hired worker. */
public final class WarfrontRecruitment {
	private static final Identifier WARFRONT_CITIZEN =
			Identifier.fromNamespaceAndPath("warfront", "citizen");
	private static final String CITIZEN_CLASS =
			"io.github.lilkuzcodev.warfront.entity.CitizenEntity";
	private static final String CIVILIZATION_MANAGER =
			"io.github.lilkuzcodev.warfront.civilization.CivilizationManager";

	public static void init() {
		if (!FabricLoader.getInstance().isModLoaded("warfront")) {
			return;
		}
		UseEntityCallback.EVENT.register((player, level, hand, target, hitResult) -> {
			if (hand != InteractionHand.MAIN_HAND || !player.isSecondaryUseActive()
					|| !isWarfrontCitizen(target)) {
				return InteractionResult.PASS;
			}
			ItemStack payment = player.getItemInHand(hand);
			if (!payment.is(Items.EMERALD)) {
				return InteractionResult.PASS;
			}
			if (payment.getCount() < WorkerEntity.HIRE_COST) {
				if (!level.isClientSide()) {
					player.sendSystemMessage(Component.translatable(
							"message.hirelings.city_cost", WorkerEntity.HIRE_COST));
				}
				return InteractionResult.SUCCESS;
			}
			if (level.isClientSide()) {
				return InteractionResult.SUCCESS;
			}
			if (!(level instanceof ServerLevel serverLevel)) {
				return InteractionResult.PASS;
			}
			return recruit(serverLevel, player, target, payment)
					? InteractionResult.SUCCESS : InteractionResult.FAIL;
		});
		Hirelings.LOGGER.info("War Front city-citizen recruitment enabled");
	}

	private static boolean recruit(ServerLevel level, net.minecraft.world.entity.player.Player player,
			Entity citizen, ItemStack payment) {
		WorkerEntity worker = WorkerEntities.WORKER.create(level, EntitySpawnReason.EVENT);
		if (worker == null) {
			return false;
		}
		worker.snapTo(citizen.getX(), citizen.getY(), citizen.getZ(), citizen.getYRot(), citizen.getXRot());
		if (citizen.hasCustomName()) {
			worker.setCustomName(citizen.getCustomName());
		}
		if (!level.addFreshEntity(worker)) {
			return false;
		}
		if (!retireCitizenRecord(level, citizen)) {
			worker.discard();
			player.sendSystemMessage(Component.translatable("message.hirelings.city_failed"));
			return false;
		}

		citizen.discard();
		if (!player.isCreative()) {
			payment.shrink(WorkerEntity.HIRE_COST);
		}
		worker.hire(player);
		player.sendSystemMessage(Component.translatable("message.hirelings.city_recruited"));
		return true;
	}

	private static boolean isWarfrontCitizen(Entity entity) {
		return WARFRONT_CITIZEN.equals(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()))
				&& CITIZEN_CLASS.equals(entity.getClass().getName());
	}

	/**
	 * These are public War Front APIs. Reflection keeps the integration optional, so Hirelings
	 * still loads in a pack that does not install War Front.
	 */
	private static boolean retireCitizenRecord(ServerLevel level, Entity citizen) {
		try {
			Class<?> citizenClass = Class.forName(CITIZEN_CLASS);
			String cityId = (String) citizenClass.getMethod("cityId").invoke(citizen);
			long serial = (long) citizenClass.getMethod("serial").invoke(citizen);
			Class<?> manager = Class.forName(CIVILIZATION_MANAGER);
			manager.getMethod("onCitizenDeath", ServerLevel.class, String.class, long.class)
					.invoke(null, level, cityId, serial);
			return true;
		} catch (ClassNotFoundException | NoSuchMethodException | IllegalAccessException
				| InvocationTargetException | ClassCastException exception) {
			Hirelings.LOGGER.error("Could not retire War Front citizen during recruitment", exception);
			return false;
		}
	}

	private WarfrontRecruitment() {
	}
}
