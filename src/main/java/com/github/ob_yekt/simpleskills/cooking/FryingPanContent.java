package com.github.ob_yekt.simpleskills.cooking;

import com.github.ob_yekt.simpleskills.Simpleskills;
import java.util.Set;
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import org.jetbrains.annotations.Nullable;

/** Registry entries for the Cooking profession's frying pan workstation and tools. */
public final class FryingPanContent {
    private static final ResourceKey<Block> BLOCK_KEY = ResourceKey.create(
            Registries.BLOCK, Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "frying_pan"));
    private static final ResourceKey<Item> ITEM_KEY = ResourceKey.create(
            Registries.ITEM, Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "frying_pan"));
    private static final ResourceKey<Item> SPATULA_KEY = ResourceKey.create(
            Registries.ITEM, Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "spatula"));
    private static final ResourceKey<Item> FRIED_EGG_KEY = ResourceKey.create(
            Registries.ITEM, Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "fried_egg"));
    private static final ResourceKey<Item> BURNT_FOOD_KEY = ResourceKey.create(
            Registries.ITEM, Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "burnt_food"));
    private static final ResourceKey<Item> FOOD_POUCH_KEY = ResourceKey.create(
            Registries.ITEM, Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "food_pouch"));

    public static Block BLOCK;
    public static Item ITEM;
    public static Item SPATULA;
    public static Item FRIED_EGG;
    public static Item BURNT_FOOD;
    public static Item FOOD_POUCH;
    public static BlockEntityType<FryingPanBlockEntity> BLOCK_ENTITY_TYPE;
    public static MenuType<FoodPouchMenu> FOOD_POUCH_MENU_TYPE;

    /** Client-only listener for triggering the custom first-person spatula flip/collect motion. */
    @Nullable
    private static BiConsumer<InteractionHand, Boolean> clientSpatulaActionListener;

    private static boolean registered;
    /** Client side: set by a flip, cleared when the attack button is released, so one click flips once. */
    private static boolean clientFlipLatched;

    private FryingPanContent() {}

    public static void setClientSpatulaActionListener(@Nullable BiConsumer<InteractionHand, Boolean> listener) {
        clientSpatulaActionListener = listener;
    }

    public static void notifySpatulaFlip(InteractionHand hand) {
        if (clientSpatulaActionListener != null) clientSpatulaActionListener.accept(hand, true);
    }

    /** Called every client tick while the attack button is up. */
    public static void releaseClientFlipLatch() {
        clientFlipLatched = false;
    }

    public static void notifySpatulaCollect(InteractionHand hand) {
        if (clientSpatulaActionListener != null) clientSpatulaActionListener.accept(hand, false);
    }

    public static synchronized void register() {
        if (registered) return;
        registered = true;

        BLOCK = Registry.register(BuiltInRegistries.BLOCK, BLOCK_KEY,
                new FryingPanBlock(BlockBehaviour.Properties.of()
                        .mapColor(MapColor.COLOR_GRAY)
                        .strength(0.5F, 1.0F)
                        .sound(SoundType.METAL)
                        .noOcclusion()
                        .setId(BLOCK_KEY)));

        BlockItem blockItem = new BlockItem(BLOCK,
                new Item.Properties().setId(ITEM_KEY).useBlockDescriptionPrefix());
        blockItem.registerBlocks(Item.BY_BLOCK, blockItem);
        ITEM = Registry.register(BuiltInRegistries.ITEM, ITEM_KEY, blockItem);

        SPATULA = Registry.register(BuiltInRegistries.ITEM, SPATULA_KEY,
                new SpatulaItem(new Item.Properties().setId(SPATULA_KEY).stacksTo(1)));
        FRIED_EGG = registerFood(FRIED_EGG_KEY, 4, 5.0F);
        BURNT_FOOD = registerFood(BURNT_FOOD_KEY, 1, 0.1F);
        FOOD_POUCH = Registry.register(BuiltInRegistries.ITEM, FOOD_POUCH_KEY,
                new FoodPouchItem(new Item.Properties().setId(FOOD_POUCH_KEY).stacksTo(1)));

        BLOCK_ENTITY_TYPE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
                Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "frying_pan"),
                new BlockEntityType<>(FryingPanBlockEntity::new, Set.of(BLOCK)));

        FOOD_POUCH_MENU_TYPE = Registry.register(BuiltInRegistries.MENU,
                Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "food_pouch"),
                new MenuType<>(FoodPouchMenu::new, FeatureFlagSet.of()));

        PayloadTypeRegistry.serverboundPlay().register(OpenFoodPouchPayload.TYPE, OpenFoodPouchPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(OpenFoodPouchPayload.TYPE, (payload, context) ->
                context.server().execute(() -> FoodPouchItem.openForPlayer(context.player())));

        FryingPanRecipes.registerDefaults();
        registerSpatulaAttackInteraction();

        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.FOOD_AND_DRINKS).register(entries -> {
            entries.accept(FOOD_POUCH);
            entries.accept(FRIED_EGG);
            entries.accept(BURNT_FOOD);
        });

        Simpleskills.LOGGER.info("Registered {}:frying_pan, spatula and Cooking food items", Simpleskills.MOD_ID);
    }

    /** Left-clicking the pan with the spatula is a flip action, not block mining. */
    private static void registerSpatulaAttackInteraction() {
        AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) -> {
            if (player.isSpectator() || level.getBlockState(pos).getBlock() != BLOCK
                    || !player.getItemInHand(hand).is(SPATULA)) {
                return net.minecraft.world.InteractionResult.PASS;
            }

            if (level.getBlockEntity(pos) instanceof FryingPanBlockEntity pan && pan.hasFood()) {
                if (level.isClientSide()) {
                    // A click fires this callback again on the next ticks while the button is held
                    // (continued "mining"). FAIL still stops block breaking but sends nothing to the server.
                    if (clientFlipLatched) return net.minecraft.world.InteractionResult.FAIL;
                    clientFlipLatched = true;
                }
                player.swing(hand, player.getItemInHand(hand).getAttackAnimation(), false);
                if (level.isClientSide()) {
                    notifySpatulaFlip(hand);
                } else {
                    pan.tryFlip(player);
                }
                // SUCCESS cancels normal block breaking while food is in the pan and sends the flip to the server.
                return net.minecraft.world.InteractionResult.SUCCESS;
            }
            // Allow breaking an empty frying pan normally even when holding the spatula.
            return net.minecraft.world.InteractionResult.PASS;
        });
    }

    private static Item registerFood(ResourceKey<Item> key, int nutrition, float saturation) {
        FoodProperties food = new FoodProperties(nutrition, saturation, false);
        return Registry.register(BuiltInRegistries.ITEM, key,
                new Item(new Item.Properties().setId(key).food(food)));
    }
}
