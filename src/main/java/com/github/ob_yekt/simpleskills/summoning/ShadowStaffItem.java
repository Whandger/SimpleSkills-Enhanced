package com.github.ob_yekt.simpleskills.summoning;

import com.github.ob_yekt.simpleskills.Simpleskills;
import java.util.List;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.TooltipDisplay;

/**
 * Cajado das Sombras: comanda a sombra invocada. A rodinha troca a gema da ponta (a cor fica salva no item, em
 * CUSTOM_MODEL_DATA, e o modelo do item escolhe a gema por ela); o clique esquerdo invoca / dispensa a sombra e
 * o clique direito usa o comando da gema (ShadowCommands). Os controles ficam no cliente (ShadowStaffClient).
 */
public final class ShadowStaffItem extends Item {
    public static Item SHADOW_STAFF;

    public static final int RED = 0, BLUE = 1, WHITE = 2;
    public static final String[] GEM_IDS = {"red", "blue", "white"};
    /** Cor de cada gema nas partículas e no texto. */
    public static final int[] GEM_COLORS = {0xFF3A4A, 0x4A8CFF, 0xF2F6FF};
    private static final ChatFormatting[] GEM_FORMATS = {ChatFormatting.RED, ChatFormatting.BLUE, ChatFormatting.WHITE};

    private static final String STARTER_TAG = "simpleskills_starter_shadow_staff";
    /** Jogadores com até 1 minuto de jogo contam como novos (mesma regra do Grimório inicial). */
    private static final int STARTER_MAX_PLAY_TICKS = 20 * 60;

    public ShadowStaffItem(Properties properties) {
        super(properties.stacksTo(1).rarity(Rarity.EPIC).fireResistant());
    }

    public static void register() {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM,
                Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "shadow_staff"));
        SHADOW_STAFF = Registry.register(BuiltInRegistries.ITEM, key, new ShadowStaffItem(new Item.Properties()
                .setId(key)
                .component(DataComponents.CUSTOM_MODEL_DATA, modelData(RED))
                // A gema é estado interno do modelo: não mostra a linha genérica de "custom model data".
                .component(DataComponents.TOOLTIP_DISPLAY,
                        TooltipDisplay.DEFAULT.withHidden(DataComponents.CUSTOM_MODEL_DATA, true))));

        CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.COMBAT).register(entries -> entries.accept(SHADOW_STAFF));

        // Todo jogador novo começa o mundo com um Cajado (a receita serve para repor um perdido).
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer player = handler.getPlayer();
            if (player != null) server.execute(() -> giveStarterStaff(player));
        });
    }

    private static void giveStarterStaff(ServerPlayer player) {
        if (player.entityTags().contains(STARTER_TAG)) return;
        player.addTag(STARTER_TAG);
        int playTicks = player.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME));
        if (playTicks > STARTER_MAX_PLAY_TICKS) return;
        ItemStack staff = new ItemStack(SHADOW_STAFF);
        if (!player.getInventory().add(staff)) player.drop(staff, false, net.minecraft.util.Prediction.SERVER_ONLY);
    }

    public static boolean isStaff(ItemStack stack) {
        return SHADOW_STAFF != null && stack != null && stack.is(SHADOW_STAFF);
    }

    public static CustomModelData modelData(int gem) {
        return new CustomModelData(List.of(), List.of(), List.of(GEM_IDS[Math.floorMod(gem, GEM_IDS.length)]), List.of());
    }

    public static int gem(ItemStack stack) {
        CustomModelData data = stack.get(DataComponents.CUSTOM_MODEL_DATA);
        String id = data == null || data.strings().isEmpty() ? "" : data.strings().getFirst();
        for (int i = 0; i < GEM_IDS.length; i++) if (GEM_IDS[i].equals(id)) return i;
        return RED;
    }

    public static void setGem(ItemStack stack, int gem) {
        if (isStaff(stack)) stack.set(DataComponents.CUSTOM_MODEL_DATA, modelData(gem));
    }

    public static Component gemName(int gem) {
        int index = Math.floorMod(gem, GEM_IDS.length);
        return Component.translatable("item.simpleskills.shadow_staff.gem." + GEM_IDS[index])
                .withStyle(GEM_FORMATS[index]);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay tooltipDisplay,
                                Consumer<Component> tooltipAdder, TooltipFlag flag) {
        int current = gem(stack);
        tooltipAdder.accept(Component.translatable("item.simpleskills.shadow_staff.desc")
                .withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC));
        tooltipAdder.accept(Component.translatable("item.simpleskills.shadow_staff.current", gemName(current))
                .withStyle(ChatFormatting.GRAY));
        tooltipAdder.accept(Component.empty());
        tooltipAdder.accept(Component.translatable("item.simpleskills.shadow_staff.scroll").withStyle(ChatFormatting.GRAY));
        tooltipAdder.accept(Component.translatable("item.simpleskills.shadow_staff.left_click").withStyle(ChatFormatting.GRAY));
        for (int gem = 0; gem < GEM_IDS.length; gem++) {
            Component line = Component.translatable("item.simpleskills.shadow_staff.gem_action." + GEM_IDS[gem],
                    gemName(gem));
            tooltipAdder.accept(Component.literal(gem == current ? "▶ " : "  ")
                    .withStyle(gem == current ? GEM_FORMATS[gem] : ChatFormatting.DARK_GRAY)
                    .append(line.copy().withStyle(gem == current ? ChatFormatting.WHITE : ChatFormatting.GRAY)));
        }
    }
}
