package com.github.ob_yekt.simpleskills.summoning;

import com.github.ob_yekt.simpleskills.Simpleskills;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

/** Data-driven creature classification (data/simpleskills/tags/entity_type/summoning/*.json). */
public final class SummoningTags {
    /** Full bosses: big power bonus, extraction penalty, guaranteed minimum aura chance. */
    public static final TagKey<EntityType<?>> BOSSES = tag("summoning/bosses");
    /** Mini-bosses and elite creatures. */
    public static final TagKey<EntityType<?>> ELITES = tag("summoning/elites");
    /** Creatures that never drop a Shadow Aura (decorative or technical mobs). */
    public static final TagKey<EntityType<?>> EXCLUDED = tag("summoning/excluded");
    /** Shadows of these creatures hover instead of walking. */
    public static final TagKey<EntityType<?>> FLYING = tag("summoning/flying");
    /** Water creatures outside the vanilla water categories (guardians...): their shadows swim. */
    public static final TagKey<EntityType<?>> AQUATIC = tag("summoning/aquatic");
    /** Shadows of these creatures can fire Shadow Bolts once the milestone is unlocked. */
    public static final TagKey<EntityType<?>> RANGED = tag("summoning/ranged");

    private SummoningTags() {}

    private static TagKey<EntityType<?>> tag(String path) {
        return TagKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(Simpleskills.MOD_ID, path));
    }

    /** How a shadow moves, decided by the creature it was extracted from. */
    public enum Movement {
        /** Walks on the ground and floats on water. */
        WALK,
        /** Hovers and flies. */
        FLY,
        /** Swims in water; on land it flops and dries out (fish, squids, dolphins, guardians). */
        SWIM,
        /** Swims in water and walks on land, drying out slowly (axolotls). */
        AMPHIBIOUS;

        public boolean aquatic() {
            return this == SWIM || this == AMPHIBIOUS;
        }

        public static Movement byOrdinal(int ordinal) {
            Movement[] values = values();
            return ordinal >= 0 && ordinal < values.length ? values[ordinal] : WALK;
        }
    }

    public static Movement movement(EntityType<?> type) {
        if (type.builtInRegistryHolder().is(FLYING)) return Movement.FLY;
        MobCategory category = type.getCategory();
        if (category == MobCategory.AXOLOTLS) return Movement.AMPHIBIOUS;
        if (type.builtInRegistryHolder().is(AQUATIC) || category == MobCategory.WATER_CREATURE
                || category == MobCategory.WATER_AMBIENT || category == MobCategory.UNDERGROUND_WATER_CREATURE) {
            return Movement.SWIM;
        }
        return Movement.WALK;
    }

    public static boolean ranged(EntityType<?> type) {
        return type.builtInRegistryHolder().is(RANGED);
    }
}
