package com.github.ob_yekt.simpleskills.summoning;

import java.util.UUID;
import net.minecraft.world.entity.EntityType;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

/** State shared by the generic summon and native mob entities used as shadows. */
public interface ShadowSummonAccess {
    boolean simpleskills$isShadowSummon();
    String simpleskills$mobId();
    ShadowAppearance simpleskills$appearance();
    void simpleskills$setAppearance(ShadowAppearance appearance);
    int simpleskills$shadowLevel();
    UUID simpleskills$ownerUuid();
    String simpleskills$ownerName();
    @Nullable ServerPlayer simpleskills$ownerPlayer();
    SummoningTags.Movement simpleskills$movement();
    float simpleskills$moisture();
    void simpleskills$setMoisture(float moisture);
    boolean simpleskills$regeneration();
    boolean simpleskills$lifesteal();
    boolean simpleskills$shadowBolt();
    void simpleskills$configure(ServerPlayer owner, EntityType<?> mob, ShadowRecord record,
                                int summoningLevel, double originalSpeed);
}
