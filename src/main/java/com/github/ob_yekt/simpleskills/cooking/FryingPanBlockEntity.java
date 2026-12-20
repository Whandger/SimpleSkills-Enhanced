package com.github.ob_yekt.simpleskills.cooking;

import com.github.ob_yekt.simpleskills.Skills;
import com.github.ob_yekt.simpleskills.utils.CraftingCommon;
import com.github.ob_yekt.simpleskills.managers.ConfigManager;
import com.github.ob_yekt.simpleskills.managers.DatabaseManager;
import com.github.ob_yekt.simpleskills.managers.XPManager;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jetbrains.annotations.Nullable;

/** Server-authoritative, two-sided Cooking minigame for the frying pan. */
public final class FryingPanBlockEntity extends BlockEntity {
    public static final int TARGET_FLIP_TICKS = 100;
    public static final int PERFECT_FLIP_WINDOW = 3;
    public static final int BURN_TICKS = 151;
    public static final int READY_BURN_TICKS = 100;
    public static final int FLIP_ANIMATION_TICKS = 14;
    /** Minimum ticks between two flips of the same pan (server side, every player). */
    public static final int FLIP_COOLDOWN_TICKS = 10;
    public static final int INSERT_ANIMATION_TICKS = 10;
    public static final int COLLECT_ANIMATION_TICKS = 10;
    public static final int FLIP_FEEDBACK_TICKS = 22;
    public static final int STAGE_PULSE_TICKS = 12;
    public static final int XP_POPUP_TICKS = 34;

    // Slot 0 = current active food, Slot 1 = cooked result template, Slot 2 = ghost stack for collect animation
    private final NonNullList<ItemStack> items = NonNullList.withSize(3, ItemStack.EMPTY);

    /** Ticks cooked on the side currently facing up. */
    private int cookTicks;
    private int flipAnimationTicks;
    private int insertAnimationTicks;
    private int collectAnimationTicks;
    private int flipFeedbackTicks;
    private int xpPopupTicks;
    private int lastAwardedXp;
    private boolean lastCollectedPerfect;
    private boolean lastFlipPerfect;
    private float collectDirX;
    private float collectDirZ;
    private int readyBurnTicks;
    private int cookingLevel;
    private boolean flipped;
    private boolean ready;
    private boolean perfectFlip;
    private boolean sideOneRecorded;
    private boolean sideTwoRecorded;
    private boolean sideOnePerfect;
    private boolean sideTwoPerfect;
    private boolean xpAwarded;
    private int baseXp;
    private int cookTimeMultiplier = 1;
    private String rawIngredientId = "";
    private FryingPanQuality quality = FryingPanQuality.RAW;
    private FryingPanQuality sideOneQuality = FryingPanQuality.RAW;
    private FryingPanQuality sideTwoQuality = FryingPanQuality.RAW;
    @Nullable private UUID cookOwner;
    /** Name for the "Cooked by" line: the cook may be offline when the food finishes. */
    private String cookOwnerName = "";
    /** Game time of the last accepted flip; one spatula click must not flip twice. */
    private long lastFlipGameTime = Long.MIN_VALUE / 2;

    // Client-only smooth visual state (stage transition pulse & client-side interpolation)
    private FryingPanQuality clientLastStage = FryingPanQuality.RAW;
    private int clientStagePulseTicks;

    public FryingPanBlockEntity(BlockPos pos, BlockState state) {
        super(FryingPanContent.BLOCK_ENTITY_TYPE, pos, state);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        items.set(0, ItemStack.EMPTY);
        items.set(1, ItemStack.EMPTY);
        items.set(2, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(input, items);
        cookTicks = Math.max(0, input.getIntOr("CookTicks", 0));
        flipAnimationTicks = Math.max(0, Math.min(FLIP_ANIMATION_TICKS,
                input.getIntOr("FlipAnimationTicks", 0)));
        insertAnimationTicks = Math.max(0, Math.min(INSERT_ANIMATION_TICKS,
                input.getIntOr("InsertAnimationTicks", 0)));
        collectAnimationTicks = Math.max(0, Math.min(COLLECT_ANIMATION_TICKS,
                input.getIntOr("CollectAnimationTicks", 0)));
        flipFeedbackTicks = Math.max(0, Math.min(FLIP_FEEDBACK_TICKS,
                input.getIntOr("FlipFeedbackTicks", 0)));
        xpPopupTicks = Math.max(0, Math.min(XP_POPUP_TICKS,
                input.getIntOr("XpPopupTicks", 0)));
        lastAwardedXp = Math.max(0, input.getIntOr("LastAwardedXp", 0));
        lastCollectedPerfect = input.getBooleanOr("LastCollectedPerfect", false);
        lastFlipPerfect = input.getBooleanOr("LastFlipPerfect", false);
        collectDirX = input.getFloatOr("CollectDirX", 0.0F);
        collectDirZ = input.getFloatOr("CollectDirZ", 0.0F);
        readyBurnTicks = Math.max(0, input.getIntOr("ReadyBurnTicks", 0));
        cookingLevel = Math.max(0, Math.min(99, input.getIntOr("CookingLevel", 0)));
        flipped = input.getBooleanOr("Flipped", false);
        ready = input.getBooleanOr("Ready", false);
        perfectFlip = input.getBooleanOr("PerfectFlip", false);
        sideOneRecorded = input.getBooleanOr("SideOneRecorded", flipped);
        sideTwoRecorded = input.getBooleanOr("SideTwoRecorded", false);
        sideOnePerfect = input.getBooleanOr("SideOnePerfect", false);
        sideTwoPerfect = input.getBooleanOr("SideTwoPerfect", false);
        xpAwarded = input.getBooleanOr("XPAwarded", false);
        baseXp = Math.max(0, input.getIntOr("BaseXP", 0));
        cookTimeMultiplier = Math.max(1, input.getIntOr("CookTimeMultiplier", 1));
        rawIngredientId = input.getStringOr("RawIngredient", "");
        quality = FryingPanQuality.byId(input.getStringOr("Quality", "raw"));
        sideOneQuality = FryingPanQuality.byId(input.getStringOr("SideOneQuality", quality.id()));
        sideTwoQuality = FryingPanQuality.byId(input.getStringOr("SideTwoQuality", "raw"));
        String owner = input.getStringOr("CookOwner", "");
        try {
            cookOwner = owner.isBlank() ? null : UUID.fromString(owner);
        } catch (IllegalArgumentException ignored) {
            cookOwner = null;
        }
        cookOwnerName = input.getStringOr("CookOwnerName", "");
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        ContainerHelper.saveAllItems(output, items);
        output.putInt("CookTicks", cookTicks);
        output.putInt("FlipAnimationTicks", flipAnimationTicks);
        output.putInt("InsertAnimationTicks", insertAnimationTicks);
        output.putInt("CollectAnimationTicks", collectAnimationTicks);
        output.putInt("FlipFeedbackTicks", flipFeedbackTicks);
        output.putInt("XpPopupTicks", xpPopupTicks);
        output.putInt("LastAwardedXp", lastAwardedXp);
        output.putBoolean("LastCollectedPerfect", lastCollectedPerfect);
        output.putBoolean("LastFlipPerfect", lastFlipPerfect);
        output.putFloat("CollectDirX", collectDirX);
        output.putFloat("CollectDirZ", collectDirZ);
        output.putInt("ReadyBurnTicks", readyBurnTicks);
        output.putInt("CookingLevel", cookingLevel);
        output.putBoolean("Flipped", flipped);
        output.putBoolean("Ready", ready);
        output.putBoolean("PerfectFlip", perfectFlip);
        output.putBoolean("SideOneRecorded", sideOneRecorded);
        output.putBoolean("SideTwoRecorded", sideTwoRecorded);
        output.putBoolean("SideOnePerfect", sideOnePerfect);
        output.putBoolean("SideTwoPerfect", sideTwoPerfect);
        output.putBoolean("XPAwarded", xpAwarded);
        output.putInt("BaseXP", baseXp);
        output.putInt("CookTimeMultiplier", getCookTimeMultiplier());
        if (!rawIngredientId.isBlank()) output.putString("RawIngredient", rawIngredientId);
        output.putString("Quality", quality.id());
        output.putString("SideOneQuality", sideOneQuality.id());
        output.putString("SideTwoQuality", sideTwoQuality.id());
        if (cookOwner != null) output.putString("CookOwner", cookOwner.toString());
        if (!cookOwnerName.isBlank()) output.putString("CookOwnerName", cookOwnerName);
    }

    @Override
    public net.minecraft.nbt.CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    public ItemStack getFoodStack() { return items.get(0); }
    public ItemStack getCollectGhostStack() { return items.get(2); }
    public boolean hasFood() { return !items.get(0).isEmpty(); }
    public boolean isCooking() { return hasFood() && !ready; }
    public boolean isReady() { return ready; }
    public boolean isFlipped() { return flipped; }
    public int getCookTicks() { return cookTicks; }
    public int getFlipAnimationTicks() { return flipAnimationTicks; }
    public int getInsertAnimationTicks() { return insertAnimationTicks; }
    public int getCollectAnimationTicks() { return collectAnimationTicks; }
    public int getFlipFeedbackTicks() { return flipFeedbackTicks; }
    public int getXpPopupTicks() { return xpPopupTicks; }
    public int getLastAwardedXp() { return lastAwardedXp; }
    public boolean wasLastCollectedPerfect() { return lastCollectedPerfect; }
    public boolean wasLastFlipPerfect() { return lastFlipPerfect; }
    public float getCollectDirX() { return collectDirX; }
    public float getCollectDirZ() { return collectDirZ; }
    public int getClientStagePulseTicks() { return clientStagePulseTicks; }
    public int getReadyBurnTicks() { return readyBurnTicks; }
    public boolean wasPerfectFlip() { return perfectFlip; }
    public FryingPanQuality getQuality() { return quality; }
    public FryingPanQuality getSideOneQuality() { return sideOneQuality; }
    public FryingPanQuality getSideTwoQuality() { return sideTwoQuality; }
    public boolean hasRecordedSideOne() { return sideOneRecorded; }
    public boolean hasRecordedSideTwo() { return sideTwoRecorded; }

    @Nullable
    public Item getRawIngredientItem() {
        if (!rawIngredientId.isBlank()) {
            Identifier id = Identifier.tryParse(rawIngredientId);
            if (id != null && BuiltInRegistries.ITEM.containsKey(id)) {
                return BuiltInRegistries.ITEM.getValue(id);
            }
        }
        return items.get(0).isEmpty() ? null : items.get(0).getItem();
    }

    /** Returns the visual doneness tier that should currently represent the food in the pan & 3D HUD. */
    public FryingPanQuality getLiveVisualQuality() {
        if (quality == FryingPanQuality.BURNT) return FryingPanQuality.BURNT;
        if (ready) return quality;
        FryingPanQuality s1 = getDisplaySideOneQuality();
        FryingPanQuality s2 = getDisplaySideTwoQuality();
        return moreCookedQuality(s1, s2);
    }

    /**
     * True when the stored result of the opposite side and the live cooking progress
     * of the side currently facing up are both at least Rare. The player chooses
     * exactly when to finish by right-clicking with the spatula.
     */
    public boolean canCollectNow() {
        if (!hasFood()) return false;
        if (ready) return true;
        if (cookTicks >= getCurrentBurnThreshold()) return false;

        FryingPanQuality liveSide = getCurrentSidePreviewQuality();
        FryingPanQuality otherSide = flipped ? sideOneQuality : sideTwoQuality;
        boolean otherSideRecorded = flipped ? sideOneRecorded : sideTwoRecorded;
        return liveSide != FryingPanQuality.RAW && liveSide != FryingPanQuality.BURNT
                && otherSideRecorded && otherSide != FryingPanQuality.RAW
                && otherSide != FryingPanQuality.BURNT;
    }

    public FryingPanQuality getDisplaySideOneQuality() {
        return !flipped ? getCurrentSidePreviewQuality() : sideOneQuality;
    }

    public FryingPanQuality getDisplaySideTwoQuality() {
        return flipped ? getCurrentSidePreviewQuality() : sideTwoQuality;
    }

    public boolean isDisplaySideOneRecorded() {
        return sideOneRecorded || (!flipped && getCurrentSidePreviewQuality() != FryingPanQuality.RAW);
    }

    public boolean isDisplaySideTwoRecorded() {
        return sideTwoRecorded || (flipped && getCurrentSidePreviewQuality() != FryingPanQuality.RAW);
    }

    private FryingPanQuality getCurrentSidePreviewQuality() {
        FryingPanQuality stored = flipped ? sideTwoQuality : sideOneQuality;
        FryingPanQuality live = FryingPanQuality.fromFlipTick(cookTicks, getCookingLevel(), getCookTimeMultiplier());
        return moreCookedQuality(stored, live);
    }

    /** Cached on the server when cooking starts and synchronized for client-side UI rendering. */
    public int getCookingLevel() { return cookingLevel; }
    public int getCookTimeMultiplier() { return Math.max(1, cookTimeMultiplier); }
    public int getTargetFlipTicks() { return TARGET_FLIP_TICKS * getCookTimeMultiplier(); }

    public int getCurrentBurnThreshold() {
        return FryingPanQuality.burnThreshold(getCookingLevel(), getCookTimeMultiplier());
    }

    public int getReadyBurnThreshold() {
        return (READY_BURN_TICKS + getCookingLevel() / 3) * getCookTimeMultiplier();
    }

    public boolean isInPerfectFlipWindow() {
        return !ready && FryingPanQuality.isPerfectFlip(cookTicks, getCookingLevel(), getCookTimeMultiplier());
    }

    /** Computes the world-space center of the skillet bowl based on block facing. */
    public static double[] bowlCenterOffset(BlockState state) {
        Direction facing = state.hasProperty(FryingPanBlock.FACING)
                ? state.getValue(FryingPanBlock.FACING)
                : Direction.NORTH;
        // Model bowl is centered at (8, 9) in North-facing local space (1px away from handle)
        return switch (facing) {
            case NORTH -> new double[]{0.5D, 0.5625D};
            case SOUTH -> new double[]{0.5D, 0.4375D};
            case EAST -> new double[]{0.4375D, 0.5D};
            case WEST -> new double[]{0.5625D, 0.5D};
            default -> new double[]{0.5D, 0.5625D};
        };
    }

    /** Insert one raw ingredient; slot one retains the cooked version as a result template. */
    public boolean insertFood(ItemStack heldStack, Player player) {
        if (level == null || level.isClientSide() || heldStack.isEmpty() || hasFood()) return false;
        FryingPanRecipes.Recipe recipe = FryingPanRecipes.get(heldStack.getItem());
        if (recipe == null) return false;

        Item rawItem = heldStack.getItem();
        ItemStack rawCopy = heldStack.copyWithCount(1);
        CookingMeatVisuals.applyDonenessModel(rawCopy, rawItem, FryingPanQuality.RAW);

        items.set(0, rawCopy);
        items.set(1, new ItemStack(recipe.cookedItem()));
        items.set(2, ItemStack.EMPTY);
        if (!player.getAbilities().instabuild) heldStack.shrink(1);

        rawIngredientId = BuiltInRegistries.ITEM.getKey(rawItem).toString();
        cookOwner = player.getUUID();
        cookOwnerName = player.getName().getString();
        cookingLevel = Math.max(0, XPManager.getSkillLevel(cookOwner.toString(), Skills.COOKING));
        cookTicks = 0;
        flipAnimationTicks = 0;
        insertAnimationTicks = INSERT_ANIMATION_TICKS;
        collectAnimationTicks = 0;
        flipFeedbackTicks = 0;
        lastFlipPerfect = false;
        readyBurnTicks = 0;
        flipped = false;
        ready = false;
        perfectFlip = false;
        sideOneRecorded = false;
        sideTwoRecorded = false;
        sideOnePerfect = false;
        sideTwoPerfect = false;
        xpAwarded = false;
        quality = FryingPanQuality.RAW;
        sideOneQuality = FryingPanQuality.RAW;
        sideTwoQuality = FryingPanQuality.RAW;

        int configuredXp = ConfigManager.getCookingXP(recipe.cookedItem().getDescriptionId(), Skills.COOKING);
        baseXp = configuredXp > 0 ? configuredXp : recipe.fallbackXp();
        cookTimeMultiplier = Math.max(1, recipe.cookTimeMultiplier());

        level.playSound(null, worldPosition, SoundEvents.FLINTANDSTEEL_USE,
                SoundSource.BLOCKS, 0.42F, 1.45F);
        if (level instanceof ServerLevel serverLevel && isHeatSourceActive(level, worldPosition)) {
            double[] offset = bowlCenterOffset(getBlockState());
            serverLevel.sendParticles(ParticleTypes.SMOKE,
                    worldPosition.getX() + offset[0], worldPosition.getY() + 0.18D,
                    worldPosition.getZ() + offset[1], 4, 0.10D, 0.02D, 0.10D, 0.012D);
        }
        setChanged();
        syncToClients();
        return true;
    }

    /** Called by the left-click attack event when the player hits the pan with the spatula. */
    public boolean tryFlip(Player player) {
        if (level == null || level.isClientSide() || !hasFood() || ready
                || !isHeatSourceActive(level, worldPosition)) {
            return false;
        }
        long now = level.getGameTime();
        if (now - lastFlipGameTime < FLIP_COOLDOWN_TICKS) return false;
        lastFlipGameTime = now;

        int levelSkill = getCookingLevel();
        int scale = getCookTimeMultiplier();
        FryingPanQuality turnedSide = FryingPanQuality.fromFlipTick(cookTicks, levelSkill, scale);
        boolean perfectSide = turnedSide == FryingPanQuality.MEDIUM
                && FryingPanQuality.isPerfectFlip(cookTicks, levelSkill, scale);

        if (turnedSide == FryingPanQuality.BURNT) {
            finishBurnt();
            return true;
        }

        if (!flipped) {
            sideOneRecorded = true;
            sideOneQuality = moreCookedQuality(sideOneQuality, turnedSide);
            sideOnePerfect |= perfectSide;
        } else {
            sideTwoRecorded = true;
            sideTwoQuality = moreCookedQuality(sideTwoQuality, turnedSide);
            sideTwoPerfect |= perfectSide;
        }

        // Update the display stack in slot 0 to reflect the newly seared crust.
        if (turnedSide != FryingPanQuality.RAW && !items.get(1).isEmpty()) {
            ItemStack visual = items.get(1).copy();
            CookingMeatVisuals.applyDonenessModel(visual, getRawIngredientItem(),
                    moreCookedQuality(sideOneQuality, sideTwoQuality));
            items.set(0, visual);
        }

        flipped = !flipped;
        cookTicks = 0;
        flipAnimationTicks = FLIP_ANIMATION_TICKS;
        flipFeedbackTicks = FLIP_FEEDBACK_TICKS;
        lastFlipPerfect = perfectSide;
        perfectFlip = sideOnePerfect && sideTwoPerfect;

        if (sideOneRecorded && sideTwoRecorded
                && sideOneQuality != FryingPanQuality.RAW
                && sideTwoQuality != FryingPanQuality.RAW) {
            quality = lessCookedQuality(sideOneQuality, sideTwoQuality);
        } else {
            quality = turnedSide;
        }

        level.playSound(null, worldPosition, SoundEvents.UI_BUTTON_CLICK.value(),
                SoundSource.BLOCKS, 0.75F, perfectSide ? 1.65F : 1.15F);
        level.playSound(null, worldPosition, SoundEvents.CAMPFIRE_CRACKLE,
                SoundSource.BLOCKS, 0.55F, perfectSide ? 1.45F : 1.1F);
        if (level instanceof ServerLevel serverLevel) {
            double[] offset = bowlCenterOffset(getBlockState());
            double cx = worldPosition.getX() + offset[0];
            double cy = worldPosition.getY() + 0.22D;
            double cz = worldPosition.getZ() + offset[1];
            serverLevel.sendParticles(ParticleTypes.SMOKE, cx, cy, cz, 5, 0.12D, 0.04D, 0.12D, 0.015D);
            serverLevel.sendParticles(ParticleTypes.CRIT, cx, cy + 0.05D, cz, 4, 0.10D, 0.06D, 0.10D, 0.04D);
            if (perfectSide) {
                serverLevel.sendParticles(ParticleTypes.HAPPY_VILLAGER, cx, cy + 0.10D, cz,
                        7, 0.16D, 0.08D, 0.16D, 0.02D);
            }
        }
        if (perfectSide) {
            level.playSound(null, worldPosition, SoundEvents.EXPERIENCE_ORB_PICKUP,
                    SoundSource.PLAYERS, 0.45F, 1.6F);
            sendActionBar(player, Component.translatable("message.simpleskills.frying_pan.perfect_flip"));
            if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                com.github.ob_yekt.simpleskills.advancements.RuneLegacyAdvancements.onPerfectFlip(serverPlayer);
            }
        }

        setChanged();
        syncToClients();
        return true;
    }

    /** Right-clicking with the spatula finishes and collects the food with a smooth lift animation. */
    public void collectFood(Player player) {
        if (level == null || level.isClientSide() || !hasFood()) return;

        if (!ready) {
            if (cookTicks >= getCurrentBurnThreshold()) {
                finishBurnt();
            } else {
                recordCurrentSideFromTimer();
                if (!ready) {
                    if (!sideOneRecorded || !sideTwoRecorded
                            || sideOneQuality == FryingPanQuality.RAW
                            || sideTwoQuality == FryingPanQuality.RAW) {
                        setChanged();
                        syncToClients();
                        sendActionBar(player, Component.translatable("message.simpleskills.frying_pan.still_cooking"));
                        return;
                    }
                    quality = lessCookedQuality(sideOneQuality, sideTwoQuality);
                    perfectFlip = sideOnePerfect && sideTwoPerfect;
                    finishCooking();
                }
            }
        }

        boolean wasPerfect = perfectFlip;
        FryingPanQuality collectedQuality = quality;
        int awardedXp = (level instanceof ServerLevel serverLevel)
                ? awardCookingXpIfPossible(serverLevel, player) : 0;

        ItemStack result = items.get(0).copy();
        ItemStack ghost = result.copyWithCount(1);
        double dx = player.getX() - (worldPosition.getX() + 0.5D);
        double dz = player.getZ() - (worldPosition.getZ() + 0.5D);
        double len = Math.hypot(dx, dz);
        float dirX = len > 0.001D ? (float) (dx / len) : 0.0F;
        float dirZ = len > 0.001D ? (float) (dz / len) : 0.0F;

        player.getInventory().add(result);
        if (!result.isEmpty()) {
            ItemEntity overflow = new ItemEntity(level, player.getX(), player.getY() + 0.5D,
                    player.getZ(), result);
            overflow.setDefaultPickUpDelay();
            level.addFreshEntity(overflow);
        }

        Component qualityLabel = wasPerfect
                ? Component.translatable("tooltip.simpleskills.frying_pan.quality_perfect",
                        Component.translatable(collectedQuality.translationKey())).withStyle(ChatFormatting.GOLD)
                : Component.translatable(collectedQuality.translationKey());
        if (awardedXp > 0) {
            sendActionBar(player, Component.translatable(
                    "message.simpleskills.frying_pan.collected_xp", qualityLabel, awardedXp));
        } else {
            sendActionBar(player, Component.translatable(
                    "message.simpleskills.frying_pan.collected", qualityLabel));
        }
        level.playSound(null, worldPosition, SoundEvents.ITEM_PICKUP,
                SoundSource.PLAYERS, 0.65F, 1.15F);

        if (level instanceof ServerLevel serverLevel) {
            double[] offset = bowlCenterOffset(getBlockState());
            double cx = worldPosition.getX() + offset[0];
            double cy = worldPosition.getY() + 0.28D;
            double cz = worldPosition.getZ() + offset[1];
            serverLevel.sendParticles(
                    collectedQuality == FryingPanQuality.BURNT ? ParticleTypes.SMOKE : ParticleTypes.WAX_OFF,
                    cx, cy, cz, 5, 0.10D, 0.06D, 0.10D, 0.02D);
        }

        resetFood();
        // Start the smooth lift-out visual animation + 3D floating XP popup
        items.set(2, ghost);
        collectAnimationTicks = COLLECT_ANIMATION_TICKS;
        collectDirX = dirX;
        collectDirZ = dirZ;
        if (awardedXp > 0) {
            lastAwardedXp = awardedXp;
            xpPopupTicks = XP_POPUP_TICKS;
            lastCollectedPerfect = wasPerfect;
        } else {
            lastAwardedXp = 0;
            xpPopupTicks = 0;
            lastCollectedPerfect = false;
        }
        setChanged();
        syncToClients();
    }

    private void recordCurrentSideFromTimer() {
        int scale = getCookTimeMultiplier();
        FryingPanQuality liveSide = FryingPanQuality.fromFlipTick(cookTicks, getCookingLevel(), scale);
        if (liveSide == FryingPanQuality.BURNT) {
            finishBurnt();
            return;
        }

        boolean perfectSide = liveSide == FryingPanQuality.MEDIUM
                && FryingPanQuality.isPerfectFlip(cookTicks, getCookingLevel(), scale);
        if (!flipped) {
            sideOneRecorded |= liveSide != FryingPanQuality.RAW;
            sideOneQuality = moreCookedQuality(sideOneQuality, liveSide);
            sideOnePerfect |= perfectSide;
        } else {
            sideTwoRecorded |= liveSide != FryingPanQuality.RAW;
            sideTwoQuality = moreCookedQuality(sideTwoQuality, liveSide);
            sideTwoPerfect |= perfectSide;
        }
    }

    /** Doneness never goes backwards when a side is flipped repeatedly. */
    private static FryingPanQuality moreCookedQuality(FryingPanQuality first, FryingPanQuality second) {
        return first.ordinal() >= second.ordinal() ? first : second;
    }

    /** Final food quality follows the less favorable of the two sides. */
    private static FryingPanQuality lessCookedQuality(FryingPanQuality first, FryingPanQuality second) {
        return first.foodMultiplier() <= second.foodMultiplier() ? first : second;
    }

    private static void sendActionBar(Player player, Component message) {
        if (player instanceof ServerPlayer serverPlayer) serverPlayer.sendSystemMessage(message, true);
        else player.sendSystemMessage(message);
    }

    private void resetFood() {
        items.set(0, ItemStack.EMPTY);
        items.set(1, ItemStack.EMPTY);
        cookTicks = 0;
        flipAnimationTicks = 0;
        insertAnimationTicks = 0;
        flipFeedbackTicks = 0;
        lastFlipPerfect = false;
        readyBurnTicks = 0;
        flipped = false;
        ready = false;
        perfectFlip = false;
        sideOneRecorded = false;
        sideTwoRecorded = false;
        sideOnePerfect = false;
        sideTwoPerfect = false;
        xpAwarded = false;
        baseXp = 0;
        cookTimeMultiplier = 1;
        cookingLevel = 0;
        rawIngredientId = "";
        quality = FryingPanQuality.RAW;
        sideOneQuality = FryingPanQuality.RAW;
        sideTwoQuality = FryingPanQuality.RAW;
        cookOwner = null;
        cookOwnerName = "";
        setChanged();
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, FryingPanBlockEntity pan) {
        if (pan.clientStagePulseTicks > 0) pan.clientStagePulseTicks--;

        double[] offset = bowlCenterOffset(state);
        double cx = pos.getX() + offset[0];
        double cy = pos.getY() + 0.16D;
        double cz = pos.getZ() + offset[1];
        long time = level.getGameTime();
        boolean hot = isHeatSourceActive(level, pos);

        // Subtle heat shimmer/smoke even on an empty heated pan (very light)
        if (!pan.hasFood()) {
            pan.clientLastStage = FryingPanQuality.RAW;
            if (hot && time % 28L == 0L) {
                level.addParticle(ParticleTypes.SMOKE, cx, cy + 0.05D, cz, 0.0D, 0.015D, 0.0D);
            }
            return;
        }

        // Detect live doneness stage advancement for subtle visual & particle reaction
        FryingPanQuality currentStage = pan.getLiveVisualQuality();
        if (currentStage != pan.clientLastStage) {
            if (currentStage.ordinal() > pan.clientLastStage.ordinal()) {
                pan.clientStagePulseTicks = STAGE_PULSE_TICKS;
                if (hot) {
                    if (currentStage == FryingPanQuality.MEDIUM) {
                        for (int i = 0; i < 4; i++) {
                            double a = i * (Math.PI * 0.5D) + (time * 0.1D);
                            level.addParticle(ParticleTypes.HAPPY_VILLAGER,
                                    cx + Math.cos(a) * 0.14D, cy + 0.12D, cz + Math.sin(a) * 0.14D,
                                    0.0D, 0.025D, 0.0D);
                        }
                    } else if (currentStage != FryingPanQuality.BURNT) {
                        level.addParticle(ParticleTypes.SMOKE, cx, cy + 0.10D, cz, 0.0D, 0.03D, 0.0D);
                    }
                }
            }
            pan.clientLastStage = currentStage;
        }

        if (!hot) return;

        boolean burnt = pan.quality == FryingPanQuality.BURNT;
        float progress = pan.ready
                ? pan.readyBurnTicks / (float) Math.max(1, pan.getReadyBurnThreshold())
                : pan.cookTicks / (float) Math.max(1, pan.getCurrentBurnThreshold());
        boolean nearBurn = !burnt && ((pan.ready && progress > 0.58F) || (!pan.ready && progress > 0.78F));

        // 1. Rising cooking steam / smoke (gentle & performance-friendly)
        if (burnt) {
            if (time % 7L == 0L) {
                level.addParticle(ParticleTypes.LARGE_SMOKE,
                        cx + (Math.sin(time * 0.3D) * 0.07D), cy + 0.12D,
                        cz + (Math.cos(time * 0.3D) * 0.07D),
                        0.0D, 0.032D, 0.0D);
            }
            if (time % 18L == 0L) {
                level.addParticle(ParticleTypes.ASH, cx, cy + 0.14D, cz, 0.0D, 0.015D, 0.0D);
            }
        } else if (nearBurn) {
            if (time % 6L == 0L) {
                level.addParticle(ParticleTypes.SMOKE,
                        cx + Math.cos(time * 0.4D) * 0.09D, cy + 0.11D,
                        cz + Math.sin(time * 0.4D) * 0.09D,
                        0.0D, 0.040D, 0.0D);
            }
            if (time % 11L == 0L) {
                level.addParticle(ParticleTypes.SMALL_FLAME,
                        cx + Math.sin(time * 0.5D) * 0.15D, cy + 0.03D,
                        cz + Math.cos(time * 0.5D) * 0.15D,
                        0.0D, 0.018D, 0.0D);
            }
        } else if (time % 10L == 0L) {
            level.addParticle(ParticleTypes.SMOKE,
                    cx + Math.cos(time * 0.25D) * 0.08D, cy + 0.09D,
                    cz + Math.sin(time * 0.25D) * 0.08D,
                    0.0D, 0.025D, 0.0D);
        }

        // 2. Subtle frying sizzle pops around the meat surface
        if (!burnt && time % 12L == 0L) {
            double angle = time * 0.29D;
            level.addParticle(ParticleTypes.CRIT,
                    cx + Math.cos(angle) * 0.13D, cy + 0.04D, cz + Math.sin(angle) * 0.13D,
                    Math.cos(angle) * 0.010D, 0.016D, Math.sin(angle) * 0.010D);
        }

        // 3. Subtle rim heat glow ember
        if (!burnt && time % 22L == 0L) {
            double angle = time * 0.41D;
            level.addParticle(ParticleTypes.FLAME,
                    cx + Math.cos(angle) * 0.19D, cy - 0.02D, cz + Math.sin(angle) * 0.19D,
                    0.0D, 0.008D, 0.0D);
        }

        // 4. Ideal flip window / ready-to-collect gentle golden reaction
        if (!pan.ready && pan.isInPerfectFlipWindow() && time % 6L == 0L) {
            double angle = time * 0.35D;
            level.addParticle(ParticleTypes.HAPPY_VILLAGER,
                    cx + Math.cos(angle) * 0.14D, cy + 0.14D, cz + Math.sin(angle) * 0.14D,
                    0.0D, 0.022D, 0.0D);
        } else if (pan.canCollectNow() && !burnt && !nearBurn && time % 16L == 0L) {
            level.addParticle(ParticleTypes.WAX_ON,
                    cx + Math.sin(time * 0.2D) * 0.12D, cy + 0.15D, cz + Math.cos(time * 0.2D) * 0.12D,
                    0.0D, 0.018D, 0.0D);
        }
    }

    public static void serverTick(Level world, BlockPos pos, BlockState state, FryingPanBlockEntity pan) {
        if (!(world instanceof ServerLevel level)) return;
        boolean animChanged = false;
        if (pan.flipAnimationTicks > 0) {
            pan.flipAnimationTicks--;
            animChanged = true;
        }
        if (pan.insertAnimationTicks > 0) {
            pan.insertAnimationTicks--;
            animChanged = true;
        }
        if (pan.collectAnimationTicks > 0) {
            pan.collectAnimationTicks--;
            if (pan.collectAnimationTicks == 0) {
                pan.items.set(2, ItemStack.EMPTY);
            }
            animChanged = true;
        }
        if (pan.flipFeedbackTicks > 0) {
            pan.flipFeedbackTicks--;
            if (pan.flipFeedbackTicks == 0) pan.lastFlipPerfect = false;
            animChanged = true;
        }
        if (pan.xpPopupTicks > 0) {
            pan.xpPopupTicks--;
            if (pan.xpPopupTicks == 0) {
                pan.lastAwardedXp = 0;
                pan.lastCollectedPerfect = false;
            }
            animChanged = true;
        }
        if (animChanged) {
            pan.setChanged();
            pan.syncToClients();
        }
        if (!pan.hasFood()) return;

        if (!isHeatSourceActive(world, pos)) return;

        if (pan.ready) {
            if (pan.quality != FryingPanQuality.BURNT) {
                pan.readyBurnTicks++;
                if (pan.readyBurnTicks >= pan.getReadyBurnThreshold()) {
                    pan.finishBurnt();
                    return;
                }
                if (world.getGameTime() % 20L == 0L) pan.setChanged();
                if (world.getGameTime() % 4L == 0L) pan.syncToClients();
            }
            return;
        }

        pan.cookTicks++;
        if (pan.cookTicks >= pan.getCurrentBurnThreshold()) {
            pan.finishBurnt();
            return;
        }
        if (pan.cookTicks == pan.getTargetFlipTicks()) {
            level.playSound(null, pos, SoundEvents.CAMPFIRE_CRACKLE,
                    SoundSource.BLOCKS, 0.7F, 1.5F);
        }
        if (world.getGameTime() % 20L == 0L) pan.setChanged();
        if (world.getGameTime() % 4L == 0L) pan.syncToClients();
    }

    private void finishCooking() {
        if (ready || !hasFood() || level == null) return;
        Item rawItem = getRawIngredientItem();
        ItemStack result = !items.get(1).isEmpty() ? items.get(1).copy() : items.get(0).copy();
        if (quality != FryingPanQuality.BURNT) {
            FoodProperties originalFood = result.get(DataComponents.FOOD);
            if (originalFood != null) {
                float qualityMultiplier = perfectFlip ? 2.0F : quality.foodMultiplier();
                float skillMultiplier = ConfigManager.getCookingMultiplier(getCookingLevel());
                float multiplier = qualityMultiplier * skillMultiplier;
                int nutrition = Math.max(1, Math.round(originalFood.nutrition() * multiplier));
                float saturation = Math.min(40.0F, Math.max(0.1F, originalFood.saturation() * multiplier));
                result.set(DataComponents.FOOD,
                        new FoodProperties(nutrition, saturation, perfectFlip || originalFood.canAlwaysEat()));
            }
        }
        CookingMeatVisuals.applyDonenessModel(result, rawItem, quality);
        CookingQualityData.write(result, quality, perfectFlip, getCookingLevel());
        addQualityLore(result);
        if (quality != FryingPanQuality.BURNT) {
            // Same "Cooked by <cook> (<tier> Cook)" line furnace food gets; it goes above the quality line.
            CraftingCommon.applyCookingLore(result, cookOwnerName, getCookingLevel());
        }
        if (perfectFlip && quality != FryingPanQuality.BURNT) {
            CookingPerfectBuffs.applyRandomPerfectBuff(result, getCookingLevel(), level.getRandom());
        }
        items.set(0, result);
        items.set(1, ItemStack.EMPTY);

        ready = true;
        readyBurnTicks = 0;
        level.playSound(null, worldPosition, SoundEvents.CAMPFIRE_CRACKLE,
                SoundSource.BLOCKS, 0.9F, quality == FryingPanQuality.WELL_DONE ? 0.75F : 1.1F);
        if (level instanceof ServerLevel serverLevel) {
            double[] offset = bowlCenterOffset(getBlockState());
            serverLevel.sendParticles(ParticleTypes.SMOKE,
                    worldPosition.getX() + offset[0], worldPosition.getY() + 0.28D,
                    worldPosition.getZ() + offset[1], 4, 0.12D, 0.04D, 0.12D, 0.01D);
            if (perfectFlip) {
                serverLevel.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                        worldPosition.getX() + offset[0], worldPosition.getY() + 0.34D,
                        worldPosition.getZ() + offset[1], 8, 0.18D, 0.08D, 0.18D, 0.02D);
            }
        }
        setChanged();
        syncToClients();
    }

    private void finishBurnt() {
        if ((ready && quality == FryingPanQuality.BURNT) || !hasFood() || level == null) return;
        Item rawItem = getRawIngredientItem();
        ItemStack burntStack = new ItemStack(FryingPanContent.BURNT_FOOD);
        CookingMeatVisuals.applyDonenessModel(burntStack, rawItem, FryingPanQuality.BURNT);
        CookingQualityData.write(burntStack, FryingPanQuality.BURNT, false, getCookingLevel());
        items.set(0, burntStack);
        items.set(1, ItemStack.EMPTY);
        quality = FryingPanQuality.BURNT;
        addQualityLore(items.get(0));
        perfectFlip = false;
        ready = true;
        readyBurnTicks = 0;
        baseXp = 0;
        xpAwarded = true;
        level.playSound(null, worldPosition, SoundEvents.FIRE_EXTINGUISH,
                SoundSource.BLOCKS, 0.8F, 0.65F);
        if (level instanceof ServerLevel serverLevel) {
            double[] offset = bowlCenterOffset(getBlockState());
            serverLevel.sendParticles(ParticleTypes.LARGE_SMOKE,
                    worldPosition.getX() + offset[0], worldPosition.getY() + 0.30D,
                    worldPosition.getZ() + offset[1], 10, 0.16D, 0.08D, 0.16D, 0.025D);
        }
        setChanged();
        syncToClients();
    }

    private void addQualityLore(ItemStack stack) {
        if (stack.isEmpty()) return;
        ItemLore current = stack.getOrDefault(DataComponents.LORE, new ItemLore(List.of()));
        List<Component> lines = new ArrayList<>(current.lines());
        Component qualityLabel = perfectFlip
                ? Component.translatable("tooltip.simpleskills.frying_pan.quality_perfect",
                        Component.translatable(quality.translationKey()))
                : Component.translatable(quality.translationKey());
        lines.add(Component.translatable("tooltip.simpleskills.frying_pan.quality", qualityLabel));
        stack.set(DataComponents.LORE, new ItemLore(lines));
    }

    private int awardCookingXpIfPossible(ServerLevel level, @Nullable Player collector) {
        if (xpAwarded || !ready || baseXp <= 0 || quality == FryingPanQuality.BURNT) return 0;
        ServerPlayer recipient = cookOwner != null
                ? level.getServer().getPlayerList().getPlayer(cookOwner)
                : null;
        if (recipient == null && collector instanceof ServerPlayer sp) {
            recipient = sp;
        }
        if (recipient == null) return 0;

        float perfectMultiplier = perfectFlip ? 1.5F : 1.0F;
        int xp = Math.max(1, Math.round(baseXp * 2.0F * quality.xpMultiplier() * perfectMultiplier));
        String uuid = recipient.getStringUUID();
        DatabaseManager db = DatabaseManager.getInstance();
        db.ensurePlayerInitialized(uuid);
        DatabaseManager.SkillData before = db.getAllSkills(uuid).get(Skills.COOKING.getId());
        int beforeXp = before != null ? before.xp() : 0;

        // Grant XP and keep level-up effects without clobbering our combined collection + XP actionbar message
        XPManager.addXPWithoutGainNotification(recipient, Skills.COOKING, xp);

        DatabaseManager.SkillData after = db.getAllSkills(uuid).get(Skills.COOKING.getId());
        int gained = after != null ? Math.max(0, after.xp() - beforeXp) : xp;
        xpAwarded = true;
        setChanged();
        return gained;
    }

    public static boolean isHeatSourceActive(Level level, BlockPos panPos) {
        BlockState support = level.getBlockState(panPos.below());
        boolean heatBlock = support.getBlock() instanceof AbstractFurnaceBlock
                || support.getBlock() instanceof CampfireBlock;
        return heatBlock && support.hasProperty(BlockStateProperties.LIT)
                && support.getValue(BlockStateProperties.LIT);
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (level == null || level.isClientSide() || !hasFood()) return;
        Block.popResource(level, pos, items.get(0).copy());
        items.set(0, ItemStack.EMPTY);
        items.set(1, ItemStack.EMPTY);
        items.set(2, ItemStack.EMPTY);
    }

    private void syncToClients() {
        if (level == null || level.isClientSide()) return;
        BlockState state = getBlockState();
        level.sendBlockUpdated(worldPosition, state, state, 3);
    }
}
