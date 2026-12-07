package com.github.ob_yekt.simpleskills.settings;

import com.github.ob_yekt.simpleskills.Simpleskills;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Cliente -> servidor: preferências do jogador na tecla O (abas Oração, Pesca e Encantamento). */
public record MinigameSettingsPayload(boolean fishingMinigame, boolean enchantingMinigame,
                                      boolean prayerAimbot, boolean prayerFriendlyFire) implements CustomPacketPayload {
    public static final Type<MinigameSettingsPayload> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, "minigame_settings"));
    public static final StreamCodec<RegistryFriendlyByteBuf, MinigameSettingsPayload> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.BOOL, MinigameSettingsPayload::fishingMinigame,
                    ByteBufCodecs.BOOL, MinigameSettingsPayload::enchantingMinigame,
                    ByteBufCodecs.BOOL, MinigameSettingsPayload::prayerAimbot,
                    ByteBufCodecs.BOOL, MinigameSettingsPayload::prayerFriendlyFire,
                    MinigameSettingsPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
