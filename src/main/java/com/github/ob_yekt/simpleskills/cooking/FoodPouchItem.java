package com.github.ob_yekt.simpleskills.cooking;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.ItemUseAnimation;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Medieval adventurer's Food Pouch: stores up to 27 sorted food stacks, opens on left-click,
 * and continuously retrieves & consumes the highest-priority edible food while right-click is held.
 */
public final class FoodPouchItem extends Item {
    /** Extra ticks at the start of each bite for the retrieve-from-pouch animation phase. */
    public static final int RETRIEVE_LEAD_TICKS = 6;

    public FoodPouchItem(Properties properties) {
        super(properties);
    }

    /** Opens the Food Pouch screen server-side for the pouch held in main hand (or offhand). */
    public static void openForPlayer(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator()) return;
        int slot = findHeldPouchSlot(player);
        if (slot < 0) return;

        ItemStack pouchStack = player.getInventory().getItem(slot);
        FoodPouchInventory inventory = new FoodPouchInventory(player, slot);
        player.level().playSound(null, player.blockPosition(),
                SoundEvents.BUNDLE_INSERT, SoundSource.PLAYERS, 0.55F, 1.15F);

        player.openMenu(new SimpleMenuProvider(
                (containerId, playerInv, p) -> new FoodPouchMenu(containerId, playerInv, inventory),
                pouchStack.getHoverName()));
    }

    private static int findHeldPouchSlot(Player player) {
        Inventory inv = player.getInventory();
        if (player.getMainHandItem().is(FryingPanContent.FOOD_POUCH)) {
            return inv.getSelectedSlot();
        }
        if (player.getOffhandItem().is(FryingPanContent.FOOD_POUCH)) {
            return Inventory.SLOT_OFFHAND;
        }
        return -1;
    }

    /** Returns the highest-priority food currently stored in the pouch that the player can legally eat. */
    public static ItemStack findBestEdibleFood(ItemStack pouchStack, @Nullable Player player) {
        int idx = findBestEdibleIndex(readSortedSlots(pouchStack), player);
        if (idx < 0) return ItemStack.EMPTY;
        return readSortedSlots(pouchStack).get(idx);
    }

    public static boolean isPouchEmpty(ItemStack pouchStack) {
        ItemContainerContents contents = pouchStack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        return contents.copyOne().isEmpty();
    }

    private static NonNullList<ItemStack> readSortedSlots(ItemStack pouchStack) {
        NonNullList<ItemStack> list = NonNullList.withSize(FoodPouchInventory.SLOT_COUNT, ItemStack.EMPTY);
        ItemContainerContents contents = pouchStack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        contents.copyInto(list);
        return list;
    }

    private static int findBestEdibleIndex(List<ItemStack> slots, @Nullable Player player) {
        int bestIndex = -1;
        ItemStack bestStack = ItemStack.EMPTY;
        for (int i = 0; i < slots.size(); i++) {
            ItemStack candidate = slots.get(i);
            if (!FoodPriorityEvaluator.isStoreableFood(candidate)) continue;
            if (player != null && !FoodPriorityEvaluator.canPlayerEatNow(player, candidate)) continue;
            if (bestIndex == -1 || FoodPriorityEvaluator.COMPARATOR.compare(candidate, bestStack) < 0) {
                bestIndex = i;
                bestStack = candidate;
            }
        }
        return bestIndex;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack pouchStack = player.getItemInHand(hand);
        if (isPouchEmpty(pouchStack)) {
            if (!level.isClientSide() && player instanceof ServerPlayer sp) {
                sp.sendSystemMessage(Component.translatable("message.simpleskills.food_pouch.empty")
                        .withStyle(ChatFormatting.GRAY), true);
                level.playSound(null, player.blockPosition(),
                        SoundEvents.BUNDLE_DROP_CONTENTS, SoundSource.PLAYERS, 0.4F, 0.75F);
            }
            return InteractionResult.FAIL;
        }

        ItemStack candidate = findBestEdibleFood(pouchStack, player);
        if (candidate.isEmpty()) {
            if (!level.isClientSide() && player instanceof ServerPlayer sp) {
                sp.sendSystemMessage(Component.translatable("message.simpleskills.food_pouch.full")
                        .withStyle(ChatFormatting.YELLOW), true);
            }
            return InteractionResult.PASS;
        }

        // Start eating (soft pouch-open rustle on start)
        if (!level.isClientSide()) {
            level.playSound(null, player.blockPosition(),
                    SoundEvents.BUNDLE_REMOVE_ONE, SoundSource.PLAYERS, 0.45F, 1.25F);
        }
        player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public int getUseDuration(ItemStack pouchStack, LivingEntity user) {
        Player player = user instanceof Player p ? p : null;
        ItemStack food = findBestEdibleFood(pouchStack, player);
        int baseTicks = 32;
        if (!food.isEmpty()) {
            Consumable consumable = food.get(DataComponents.CONSUMABLE);
            if (consumable != null && consumable.consumeTicks() > 0) {
                baseTicks = consumable.consumeTicks();
            }
        }
        return Math.max(16, baseTicks + RETRIEVE_LEAD_TICKS);
    }

    @Override
    public ItemUseAnimation getUseAnimation(ItemStack pouchStack) {
        return ItemUseAnimation.EAT;
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack pouchStack, int remainingUseDuration) {
        if (!(entity instanceof Player player)) return;
        int totalDuration = getUseDuration(pouchStack, entity);
        int elapsed = totalDuration - remainingUseDuration;
        // Phase 1 & 2 (retrieve + bring to mouth): silent & smooth; Phase 3 (eating): sound + crumbs
        if (elapsed < RETRIEVE_LEAD_TICKS + 4) return;
        if ((elapsed - RETRIEVE_LEAD_TICKS) % 4 != 0) return;

        ItemStack food = findBestEdibleFood(pouchStack, player);
        if (food.isEmpty()) return;

        Consumable consumable = food.get(DataComponents.CONSUMABLE);
        if (consumable != null) {
            level.playSound(null, entity.getX(), entity.getY(), entity.getZ(),
                    consumable.sound().value(), SoundSource.PLAYERS,
                    0.5F + 0.5F * entity.getRandom().nextInt(2),
                    (entity.getRandom().nextFloat() - entity.getRandom().nextFloat()) * 0.2F + 1.0F);
        } else {
            level.playSound(null, entity.getX(), entity.getY(), entity.getZ(),
                    SoundEvents.GENERIC_EAT.value(), SoundSource.PLAYERS, 0.5F,
                    0.9F + entity.getRandom().nextFloat() * 0.2F);
        }

        if (level.isClientSide() && (consumable == null || consumable.hasConsumeParticles())) {
            spawnEatingParticles(level, entity, food);
        }
    }

    private static void spawnEatingParticles(Level level, LivingEntity entity, ItemStack food) {
        ItemParticleOption particle = new ItemParticleOption(
                ParticleTypes.ITEM, ItemStackTemplate.fromNonEmptyStack(food));
        Vec3 look = entity.getLookAngle();
        for (int i = 0; i < 4; i++) {
            Vec3 vel = new Vec3(
                    (entity.getRandom().nextFloat() - 0.5D) * 0.1D,
                    Math.random() * 0.1D + 0.08D,
                    (entity.getRandom().nextFloat() - 0.5D) * 0.1D);
            vel = vel.xRot(-entity.getXRot() * Mth.DEG_TO_RAD).yRot(-entity.getYRot() * Mth.DEG_TO_RAD);
            double px = entity.getX() + look.x * 0.35D + (entity.getRandom().nextDouble() - 0.5D) * 0.12D;
            double py = entity.getEyeY() - 0.14D + (entity.getRandom().nextDouble() - 0.5D) * 0.08D;
            double pz = entity.getZ() + look.z * 0.35D + (entity.getRandom().nextDouble() - 0.5D) * 0.12D;
            level.addParticle(particle, px, py, pz, vel.x, vel.y + 0.04D, vel.z);
        }
    }

    @Override
    public ItemStack finishUsingItem(ItemStack pouchStack, Level level, LivingEntity entity) {
        if (!(entity instanceof Player player)) return pouchStack;
        if (level.isClientSide()) return pouchStack;

        NonNullList<ItemStack> slots = readSortedSlots(pouchStack);
        int bestIndex = findBestEdibleIndex(slots, player);
        if (bestIndex < 0) return pouchStack;

        ItemStack sourceStack = slots.get(bestIndex);
        boolean wasPerfect = CookingQualityData.isPerfect(sourceStack);
        boolean hadBeneficial = FoodPriorityEvaluator.hasBeneficialEffect(sourceStack);

        // Remove exactly one item from the stack and re-sort the pouch
        ItemStack singleFood = sourceStack.split(1);
        if (sourceStack.isEmpty()) {
            slots.set(bestIndex, ItemStack.EMPTY);
        }
        List<ItemStack> reSorted = FoodPriorityEvaluator.compactAndSort(slots, FoodPouchInventory.SLOT_COUNT);
        pouchStack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(reSorted));

        // Execute the food's native server-authoritative consumption (nutrition, saturation,
        // Perfect Cooking potion buffs, Golden Apple effects, advancements, stats, bowl remainders)
        ItemStack remainder = singleFood.finishUsingItem(level, entity);
        if (!remainder.isEmpty()) {
            if (!player.getInventory().add(remainder)) {
                ItemEntity drop = new ItemEntity(level, player.getX(), player.getY() + 0.5D,
                        player.getZ(), remainder);
                drop.setDefaultPickUpDelay();
                level.addFreshEntity(drop);
            }
        }

        // Subtle celebratory feedback when consuming Perfect Cooking food with beneficial effects
        if (wasPerfect && hadBeneficial && level instanceof ServerLevel serverLevel) {
            level.playSound(null, player.blockPosition(),
                    SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.45F, 1.45F);
            serverLevel.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                    player.getX(), player.getEyeY() - 0.1D, player.getZ(),
                    8, 0.28D, 0.22D, 0.28D, 0.03D);
        }

        // Visual cue on action bar if a next edible food is queued or pouch just became empty
        if (player instanceof ServerPlayer sp) {
            if (reSorted.isEmpty()) {
                sp.sendSystemMessage(Component.translatable("message.simpleskills.food_pouch.empty")
                        .withStyle(ChatFormatting.GRAY), true);
            } else {
                ItemStack next = findBestEdibleFood(pouchStack, player);
                if (!next.isEmpty()) {
                    sp.sendSystemMessage(Component.translatable("message.simpleskills.food_pouch.next_food",
                            next.getHoverName()).withStyle(ChatFormatting.GOLD), true);
                }
            }
        }

        return pouchStack;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltipAdder, TooltipFlag flag) {
        ItemContainerContents contents = stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        List<ItemStack> stored = new ArrayList<>();
        contents.nonEmptyItemCopyStream().forEach(stored::add);

        int usedSlots = stored.size();
        int totalItems = 0;
        for (ItemStack s : stored) totalItems += s.getCount();

        tooltipAdder.accept(Component.translatable("item.simpleskills.food_pouch.capacity",
                usedSlots, FoodPouchInventory.SLOT_COUNT, totalItems).withStyle(ChatFormatting.GOLD));

        if (!stored.isEmpty()) {
            List<ItemStack> sorted = FoodPriorityEvaluator.compactAndSort(stored, FoodPouchInventory.SLOT_COUNT);
            if (!sorted.isEmpty()) {
                ItemStack top = sorted.get(0);
                tooltipAdder.accept(Component.translatable("item.simpleskills.food_pouch.next",
                        top.getHoverName()).withStyle(ChatFormatting.GREEN));
            }
        } else {
            tooltipAdder.accept(Component.translatable("item.simpleskills.food_pouch.empty_hint")
                    .withStyle(ChatFormatting.DARK_GRAY));
        }

        tooltipAdder.accept(Component.translatable("item.simpleskills.food_pouch.hint.open")
                .withStyle(ChatFormatting.YELLOW));
        tooltipAdder.accept(Component.translatable("item.simpleskills.food_pouch.hint.eat")
                .withStyle(ChatFormatting.GRAY));
        tooltipAdder.accept(Component.translatable("item.simpleskills.food_pouch.hint.sort")
                .withStyle(ChatFormatting.DARK_GRAY));
    }
}
