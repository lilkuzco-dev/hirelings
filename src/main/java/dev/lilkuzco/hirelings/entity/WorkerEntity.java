package dev.lilkuzco.hirelings.entity;

import dev.lilkuzco.hirelings.entity.ai.FarmGoal;
import dev.lilkuzco.hirelings.entity.ai.FishGoal;
import dev.lilkuzco.hirelings.entity.ai.FollowEmployerGoal;
import dev.lilkuzco.hirelings.entity.ai.MineGoal;
import dev.lilkuzco.hirelings.entity.ai.RailBuildGoal;
import dev.lilkuzco.hirelings.entity.ai.SecurityPatrolGoal;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * One persistent worker type. Ownership, job, work origin, and carried inventory are
 * data on the entity; job goals are small independent modules selected at runtime.
 */
public class WorkerEntity extends PathfinderMob {
	public static final int HIRE_COST = 8;
	public static final int INVENTORY_SIZE = 18;
	public static final int WORK_RADIUS = 16;

	private static final EntityDataAccessor<String> JOB =
			SynchedEntityData.defineId(WorkerEntity.class, EntityDataSerializers.STRING);

	private @Nullable UUID ownerUuid;
	private @Nullable BlockPos homePos;
	private @Nullable BlockPos railStart;
	private @Nullable BlockPos railEnd;
	private int railStep;
	private int railTunnelStep = -1;
	private String railStatus = "idle";
	private NonNullList<ItemStack> inventory = NonNullList.withSize(INVENTORY_SIZE, ItemStack.EMPTY);
	private boolean inventoryDropped;

	public WorkerEntity(EntityType<? extends WorkerEntity> type, Level level) {
		super(type, level);
		setCanPickUpLoot(false); // collection is routed through the private worker inventory
	}

	public static AttributeSupplier.Builder createAttributes() {
		return Mob.createMobAttributes()
				.add(Attributes.MAX_HEALTH, 24.0)
				.add(Attributes.MOVEMENT_SPEED, 0.32)
				.add(Attributes.ATTACK_DAMAGE, 4.0)
				.add(Attributes.FOLLOW_RANGE, 24.0)
				.add(Attributes.BLOCK_BREAK_SPEED)
				.add(Attributes.MINING_EFFICIENCY)
				.add(Attributes.SUBMERGED_MINING_SPEED);
	}

	public static boolean checkSpawnRules(EntityType<? extends Mob> type, LevelAccessor level,
			EntitySpawnReason reason, BlockPos pos, RandomSource random) {
		return level.getBlockState(pos.below()).is(BlockTags.ANIMALS_SPAWNABLE_ON)
				&& level.getRawBrightness(pos, 0) > 8;
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		builder.define(JOB, WorkerJob.IDLE.id());
	}

	@Override
	protected void registerGoals() {
		goalSelector.addGoal(0, new FloatGoal(this));
		goalSelector.addGoal(1, new MeleeAttackGoal(this, 1.15, true));
		goalSelector.addGoal(2, new FollowEmployerGoal(this, 1.1));
		goalSelector.addGoal(3, new MineGoal(this));
		goalSelector.addGoal(3, new FarmGoal(this));
		goalSelector.addGoal(3, new FishGoal(this));
		goalSelector.addGoal(3, new RailBuildGoal(this));
		goalSelector.addGoal(6, new SecurityPatrolGoal(this));
		goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 0.7) {
			@Override
			public boolean canUse() {
				return (!isHired() || getJob() == WorkerJob.IDLE) && super.canUse();
			}
		});
		goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8.0F));
		goalSelector.addGoal(9, new RandomLookAroundGoal(this));

		targetSelector.addGoal(1, new HurtByTargetGoal(this) {
			@Override
			public boolean canUse() {
				return getLastHurtByMob() != null && !isFriendly(getLastHurtByMob()) && super.canUse();
			}
		});
		// Guards intercept an enemy already threatening any nearby worker before
		// considering the rest of their patrol area.
		targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Mob.class, true,
				(target, level) -> isHired() && getJob() == WorkerJob.SECURITY
						&& target instanceof Enemy && target instanceof Mob hostile
						&& hostile.getTarget() instanceof WorkerEntity
						&& isWithinWorkArea(target.blockPosition())));
		targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Mob.class, true,
				(target, level) -> isHired()
						&& (getJob() == WorkerJob.HUNTER || getJob() == WorkerJob.SECURITY)
						&& target instanceof Enemy && isWithinWorkArea(target.blockPosition())));
		targetSelector.addGoal(4, new NearestAttackableTargetGoal<>(this, Animal.class, true,
				(target, level) -> isHired() && getJob() == WorkerJob.HUNTER
						&& isWithinWorkArea(target.blockPosition())
						&& target instanceof Animal animal && !animal.isBaby() && isHuntableAnimal(animal)));
	}

	private static boolean isHuntableAnimal(Animal animal) {
		return animal instanceof Chicken || animal instanceof Cow || animal instanceof Pig
				|| animal instanceof Rabbit || animal instanceof Sheep;
	}

	@Override
	protected void customServerAiStep(ServerLevel level) {
		super.customServerAiStep(level);
		if (getTarget() != null && (isFriendly(getTarget())
				|| getLastHurtByMob() != getTarget() && !canProactivelyTarget(getTarget()))) {
			setTarget(null);
		}
		if (isHired() && getJob() != WorkerJob.RAIL_BUILDER && tickCount % 10 == 0) {
			collectNearbyDrops(level);
		}
	}

	private boolean canProactivelyTarget(LivingEntity target) {
		if (!isWithinWorkArea(target.blockPosition())) {
			return false;
		}
		if (getJob() == WorkerJob.SECURITY) {
			return target instanceof Enemy;
		}
		if (getJob() == WorkerJob.HUNTER) {
			return target instanceof Enemy || target instanceof Animal animal
					&& !animal.isBaby() && isHuntableAnimal(animal);
		}
		return false;
	}

	private void collectNearbyDrops(ServerLevel level) {
		for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, getBoundingBox().inflate(2.0),
				ItemEntity::isAlive)) {
			ItemStack remainder = store(item.getItem().copy());
			if (remainder.isEmpty()) {
				item.discard();
			} else {
				item.setItem(remainder);
			}
		}
	}

	// ---------- ownership and assignment ----------
	public boolean isHired() {
		return ownerUuid != null;
	}

	public boolean isOwnedBy(Player player) {
		return ownerUuid != null && ownerUuid.equals(player.getUUID());
	}

	/** Assigns this available worker to a player without charging them. Callers own payment. */
	public boolean hire(Player player) {
		if (isHired()) {
			return false;
		}
		ownerUuid = player.getUUID();
		homePos = blockPosition();
		setPersistenceRequired();
		if (!level().isClientSide()) {
			player.sendSystemMessage(Component.translatable("message.hirelings.hired", getDisplayName()));
			player.sendSystemMessage(Component.translatable("message.hirelings.hired_help"));
		}
		return true;
	}

	public boolean isFriendly(Entity entity) {
		if (ownerUuid == null) return false;
		return entity instanceof Player player && ownerUuid.equals(player.getUUID())
				|| entity instanceof WorkerEntity worker && ownerUuid.equals(worker.ownerUuid);
	}

	public @Nullable ServerPlayer getEmployer() {
		if (ownerUuid == null || !(level() instanceof ServerLevel serverLevel)) {
			return null;
		}
		return serverLevel.getServer().getPlayerList().getPlayer(ownerUuid);
	}

	public WorkerJob getJob() {
		return WorkerJob.byId(entityData.get(JOB));
	}

	public void setJob(WorkerJob job) {
		WorkerJob previousJob = getJob();
		ItemStack preservedRailTool = previousJob == WorkerJob.RAIL_BUILDER
				&& job == WorkerJob.RAIL_BUILDER && isPickaxe(getMainHandItem())
				? getMainHandItem().copy() : ItemStack.EMPTY;
		if ((previousJob == WorkerJob.SECURITY && job != WorkerJob.SECURITY)
				|| (previousJob == WorkerJob.RAIL_BUILDER && job != WorkerJob.RAIL_BUILDER
						&& isPickaxe(getMainHandItem()))) {
			stowSuppliedMainHand();
		}
		entityData.set(JOB, job.id());
		setTarget(null);
		getNavigation().stop();
		setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, switch (job) {
			case MINER -> new ItemStack(Items.IRON_PICKAXE);
			case FARMER -> new ItemStack(Items.IRON_HOE);
			case FISHER -> new ItemStack(Items.FISHING_ROD);
			case HUNTER -> new ItemStack(Items.IRON_SWORD);
			case SECURITY -> ItemStack.EMPTY;
			case RAIL_BUILDER -> preservedRailTool;
			case IDLE -> ItemStack.EMPTY;
		});
		if (job == WorkerJob.RAIL_BUILDER && !preservedRailTool.isEmpty()) {
			setGuaranteedDrop(EquipmentSlot.MAINHAND);
		} else {
			setDropChance(EquipmentSlot.MAINHAND, 0.0F);
		}
		if (job != WorkerJob.IDLE) {
			homePos = blockPosition();
		}
		if (job != WorkerJob.RAIL_BUILDER) {
			railStart = null;
			railEnd = null;
			railStep = 0;
			railTunnelStep = -1;
			railStatus = "idle";
		}
	}

	private void stowSuppliedMainHand() {
		ItemStack remainder = store(getMainHandItem().copy());
		if (!remainder.isEmpty() && !level().isClientSide()) {
			net.minecraft.world.level.block.Block.popResource(level(), blockPosition(), remainder);
		}
	}

	public boolean assignRailRoute(BlockPos start, BlockPos end) {
		RailRoute route = new RailRoute(start.immutable(), end.immutable());
		if (!route.isValid()) {
			return false;
		}
		ItemStack storedPickaxe = getJob() == WorkerJob.RAIL_BUILDER
				? ItemStack.EMPTY : takeStoredPickaxe();
		setJob(WorkerJob.RAIL_BUILDER);
		if (getMainHandItem().isEmpty() && !storedPickaxe.isEmpty()) {
			setItemSlot(EquipmentSlot.MAINHAND, storedPickaxe);
			setGuaranteedDrop(EquipmentSlot.MAINHAND);
		}
		railStart = route.start();
		railEnd = route.end();
		railStep = 0;
		railTunnelStep = -1;
		railStatus = "returning_to_depot";
		homePos = route.start();
		return true;
	}

	public @Nullable RailRoute getRailRoute() {
		if (railStart == null || railEnd == null) {
			return null;
		}
		RailRoute route = new RailRoute(railStart, railEnd);
		return route.isValid() ? route : null;
	}

	public int getRailStep() {
		return railStep;
	}

	public void advanceRailStep() {
		railStep++;
	}

	public boolean isTunnelingRailStep() {
		return railTunnelStep == railStep;
	}

	public void markRailStepForTunneling() {
		railTunnelStep = railStep;
	}

	public void clearRailTunnelStep() {
		railTunnelStep = -1;
	}

	public String getRailStatus() {
		return railStatus;
	}

	public void setRailStatus(String status) {
		railStatus = status;
	}

	public void completeRailRoute() {
		ServerPlayer employer = getEmployer();
		if (employer != null) {
			employer.sendSystemMessage(Component.translatable("message.hirelings.rail_complete",
					railEnd == null ? "?" : railEnd.toShortString()));
		}
		setJob(WorkerJob.IDLE);
	}

	public @Nullable BlockPos getHomePos() {
		return homePos;
	}

	public void setHomePos(BlockPos pos) {
		homePos = pos.immutable();
	}

	public boolean isWithinWorkArea(BlockPos pos) {
		return homePos == null || homePos.closerThan(pos, WORK_RADIUS + 0.5);
	}

	@Override
	public boolean removeWhenFarAway(double distanceToClosestPlayer) {
		return !isHired() && super.removeWhenFarAway(distanceToClosestPlayer);
	}

	@Override
	public InteractionResult mobInteract(Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (!isHired()) {
			if (stack.is(Items.EMERALD) && stack.getCount() >= HIRE_COST) {
				if (!level().isClientSide()) {
					if (!player.isCreative()) {
						stack.shrink(HIRE_COST);
					}
					hire(player);
				}
				return InteractionResult.SUCCESS;
			}
			if (!level().isClientSide()) {
				player.sendSystemMessage(Component.translatable("message.hirelings.cost", HIRE_COST));
			}
			return InteractionResult.SUCCESS;
		}

		if (!isOwnedBy(player)) {
			if (!level().isClientSide()) {
				player.sendSystemMessage(Component.translatable("message.hirelings.not_owner"));
			}
			return InteractionResult.SUCCESS;
		}

		if (getJob() == WorkerJob.RAIL_BUILDER && isPickaxe(stack)) {
			if (!level().isClientSide()) {
				equipRailBuilderPickaxe(player, stack);
			}
			return InteractionResult.SUCCESS;
		}

		EquipmentSlot securitySlot = securityEquipmentSlot(stack);
		if (securitySlot != null && (getJob() == WorkerJob.SECURITY || stack.is(Items.SHIELD))) {
			if (!level().isClientSide()) {
				boolean newlyAssigned = getJob() != WorkerJob.SECURITY;
				if (newlyAssigned) {
					setJob(WorkerJob.SECURITY);
					player.sendSystemMessage(Component.translatable("message.hirelings.assigned",
							WorkerJob.SECURITY.id(), homePos == null ? "?" : homePos.toShortString()));
				}
				equipSecurityItem(player, stack, securitySlot);
			}
			return InteractionResult.SUCCESS;
		}

		WorkerJob assignment = jobFor(stack);
		if (assignment != null) {
			if (!level().isClientSide()) {
				setJob(assignment);
				player.sendSystemMessage(Component.translatable("message.hirelings.assigned", assignment.id(),
						homePos == null ? "?" : homePos.toShortString()));
			}
			return InteractionResult.SUCCESS;
		}

		if (stack.isEmpty()) {
			if (!level().isClientSide()) {
				if (player.isSecondaryUseActive()) {
					int transferred = transferInventoryTo(player);
					player.sendSystemMessage(Component.translatable("message.hirelings.collected", transferred));
				} else {
					player.sendSystemMessage(Component.translatable("message.hirelings.status", getJob().id(),
							getInventoryItemCount(), homePos == null ? "unset" : homePos.toShortString()));
				}
			}
			return InteractionResult.SUCCESS;
		}
		return super.mobInteract(player, hand);
	}

	private void equipRailBuilderPickaxe(Player player, ItemStack offered) {
		ItemStack previous = isPickaxe(getMainHandItem()) ? getMainHandItem().copy() : ItemStack.EMPTY;
		ItemStack equipped = offered.copyWithCount(1);
		setItemSlot(EquipmentSlot.MAINHAND, equipped);
		setGuaranteedDrop(EquipmentSlot.MAINHAND);
		if (!player.isCreative()) {
			offered.shrink(1);
		}
		if (!previous.isEmpty()) {
			ItemStack returning = previous.copy();
			player.getInventory().add(returning);
			if (!returning.isEmpty()) {
				player.drop(returning, false);
			}
		}
		player.sendSystemMessage(Component.translatable(previous.isEmpty()
				? "message.hirelings.rail_tool_equipped" : "message.hirelings.rail_tool_replaced",
				equipped.getHoverName()));
	}

	private void equipSecurityItem(Player player, ItemStack offered, EquipmentSlot slot) {
		ItemStack previous = getItemBySlot(slot).copy();
		ItemStack equipped = offered.copyWithCount(1);
		setItemSlot(slot, equipped);
		setGuaranteedDrop(slot);
		if (!player.isCreative()) {
			offered.shrink(1);
		}
		if (!previous.isEmpty()) {
			ItemStack returning = previous.copy();
			player.getInventory().add(returning);
			if (!returning.isEmpty()) {
				player.drop(returning, false);
			}
		}
		player.sendSystemMessage(Component.translatable(previous.isEmpty()
				? "message.hirelings.security_equipped" : "message.hirelings.security_replaced",
				equipped.getHoverName()));
	}

	private static @Nullable EquipmentSlot securityEquipmentSlot(ItemStack stack) {
		if (stack.is(Items.SHIELD)) {
			return EquipmentSlot.OFFHAND;
		}
		var equippable = stack.get(DataComponents.EQUIPPABLE);
		if (equippable != null && equippable.slot().isArmor()) {
			return equippable.slot();
		}
		if (isAny(stack, Items.WOODEN_SWORD, Items.STONE_SWORD, Items.IRON_SWORD,
				Items.GOLDEN_SWORD, Items.DIAMOND_SWORD, Items.NETHERITE_SWORD,
				Items.WOODEN_AXE, Items.STONE_AXE, Items.IRON_AXE, Items.GOLDEN_AXE,
				Items.DIAMOND_AXE, Items.NETHERITE_AXE, Items.MACE, Items.TRIDENT)) {
			return EquipmentSlot.MAINHAND;
		}
		return null;
	}

	private static @Nullable WorkerJob jobFor(ItemStack stack) {
		if (isPickaxe(stack)) {
			return WorkerJob.MINER;
		}
		if (isAny(stack, Items.WOODEN_HOE, Items.STONE_HOE, Items.IRON_HOE,
				Items.GOLDEN_HOE, Items.DIAMOND_HOE, Items.NETHERITE_HOE)) {
			return WorkerJob.FARMER;
		}
		if (stack.is(Items.FISHING_ROD)) {
			return WorkerJob.FISHER;
		}
		if (isAny(stack, Items.WOODEN_SWORD, Items.STONE_SWORD, Items.IRON_SWORD,
				Items.GOLDEN_SWORD, Items.DIAMOND_SWORD, Items.NETHERITE_SWORD,
				Items.WOODEN_AXE, Items.STONE_AXE, Items.IRON_AXE, Items.GOLDEN_AXE,
				Items.DIAMOND_AXE, Items.NETHERITE_AXE, Items.BOW, Items.CROSSBOW)) {
			return WorkerJob.HUNTER;
		}
		if (stack.is(Items.CLOCK)) {
			return WorkerJob.IDLE;
		}
		return null;
	}

	private static boolean isPickaxe(ItemStack stack) {
		return isAny(stack, Items.WOODEN_PICKAXE, Items.STONE_PICKAXE, Items.IRON_PICKAXE,
				Items.GOLDEN_PICKAXE, Items.DIAMOND_PICKAXE, Items.NETHERITE_PICKAXE);
	}

	private static boolean isAny(ItemStack stack, net.minecraft.world.item.Item... items) {
		for (net.minecraft.world.item.Item item : items) {
			if (stack.is(item)) {
				return true;
			}
		}
		return false;
	}

	// ---------- private carried inventory ----------
	public ItemStack store(ItemStack stack) {
		for (int i = 0; i < inventory.size() && !stack.isEmpty(); i++) {
			ItemStack existing = inventory.get(i);
			if (!existing.isEmpty() && ItemStack.isSameItemSameComponents(existing, stack)) {
				int moved = Math.min(existing.getMaxStackSize() - existing.getCount(), stack.getCount());
				existing.grow(moved);
				stack.shrink(moved);
			}
		}
		for (int i = 0; i < inventory.size() && !stack.isEmpty(); i++) {
			if (inventory.get(i).isEmpty()) {
				int moved = Math.min(stack.getCount(), stack.getMaxStackSize());
				inventory.set(i, stack.copyWithCount(moved));
				stack.shrink(moved);
			}
		}
		return stack;
	}

	public int getInventoryItemCount() {
		return inventory.stream().mapToInt(ItemStack::getCount).sum();
	}

	public int countInventory(Predicate<ItemStack> predicate) {
		return inventory.stream().filter(predicate).mapToInt(ItemStack::getCount).sum();
	}

	public boolean consumeInventory(Predicate<ItemStack> predicate, int amount) {
		if (countInventory(predicate) < amount) {
			return false;
		}
		int remaining = amount;
		for (int i = 0; i < inventory.size() && remaining > 0; i++) {
			ItemStack stack = inventory.get(i);
			if (!stack.isEmpty() && predicate.test(stack)) {
				int taken = Math.min(remaining, stack.getCount());
				stack.shrink(taken);
				remaining -= taken;
				if (stack.isEmpty()) {
					inventory.set(i, ItemStack.EMPTY);
				}
			}
		}
		return true;
	}

	public @Nullable Item consumeOneMatching(Predicate<ItemStack> predicate) {
		for (int i = 0; i < inventory.size(); i++) {
			ItemStack stack = inventory.get(i);
			if (!stack.isEmpty() && predicate.test(stack)) {
				Item item = stack.getItem();
				stack.shrink(1);
				if (stack.isEmpty()) {
					inventory.set(i, ItemStack.EMPTY);
				}
				return item;
			}
		}
		return null;
	}

	private ItemStack takeStoredPickaxe() {
		for (int i = 0; i < inventory.size(); i++) {
			ItemStack stack = inventory.get(i);
			if (isPickaxe(stack)) {
				ItemStack pickaxe = stack.split(1);
				if (stack.isEmpty()) {
					inventory.set(i, ItemStack.EMPTY);
				}
				return pickaxe;
			}
		}
		return ItemStack.EMPTY;
	}

	private int transferInventoryTo(Player player) {
		int transferred = 0;
		for (int i = 0; i < inventory.size(); i++) {
			ItemStack moving = inventory.get(i).copy();
			if (moving.isEmpty()) {
				continue;
			}
			transferred += moving.getCount();
			player.getInventory().add(moving);
			if (!moving.isEmpty()) {
				player.drop(moving, false);
			}
			inventory.set(i, ItemStack.EMPTY);
		}
		return transferred;
	}

	private void dropInventory() {
		if (inventoryDropped || level().isClientSide()) {
			return;
		}
		inventoryDropped = true;
		for (ItemStack stack : inventory) {
			if (!stack.isEmpty()) {
				net.minecraft.world.level.block.Block.popResource(level(), blockPosition(), stack.copy());
			}
		}
		inventory.clear();
	}

	@Override
	public void die(DamageSource source) {
		dropInventory();
		super.die(source);
	}

	// ---------- persistence ----------
	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		super.addAdditionalSaveData(output);
		output.putString("hirelings_owner", ownerUuid == null ? "" : ownerUuid.toString());
		output.putString("hirelings_job", getJob().id());
		output.storeNullable("hirelings_home", BlockPos.CODEC, homePos);
		output.storeNullable("hirelings_rail_start", BlockPos.CODEC, railStart);
		output.storeNullable("hirelings_rail_end", BlockPos.CODEC, railEnd);
		output.putInt("hirelings_rail_step", railStep);
		output.putInt("hirelings_rail_tunnel_step", railTunnelStep);
		ContainerHelper.saveAllItems(output, inventory);
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		super.readAdditionalSaveData(input);
		String owner = input.getStringOr("hirelings_owner", "");
		try {
			ownerUuid = owner.isEmpty() ? null : UUID.fromString(owner);
		} catch (IllegalArgumentException ignored) {
			ownerUuid = null;
		}
		entityData.set(JOB, WorkerJob.byId(input.getStringOr("hirelings_job", "idle")).id());
		homePos = input.read("hirelings_home", BlockPos.CODEC).orElse(null);
		railStart = input.read("hirelings_rail_start", BlockPos.CODEC).orElse(null);
		railEnd = input.read("hirelings_rail_end", BlockPos.CODEC).orElse(null);
		railStep = Math.max(0, input.getIntOr("hirelings_rail_step", 0));
		railTunnelStep = input.getIntOr("hirelings_rail_tunnel_step", -1);
		if (railTunnelStep != railStep) {
			railTunnelStep = -1;
		}
		railStatus = getJob() == WorkerJob.RAIL_BUILDER ? "resuming" : "idle";
		RailRoute route = getRailRoute();
		if (getJob() == WorkerJob.RAIL_BUILDER && (route == null || railStep >= route.railCount())) {
			entityData.set(JOB, WorkerJob.IDLE.id());
			railStart = null;
			railEnd = null;
			railStep = 0;
			railTunnelStep = -1;
			railStatus = "idle";
		}
		inventory = NonNullList.withSize(INVENTORY_SIZE, ItemStack.EMPTY);
		ContainerHelper.loadAllItems(input, inventory);
		if (isHired()) {
			setPersistenceRequired();
		}
	}
}
