package com.github.ob_yekt.simpleskills.managers;

import com.github.ob_yekt.simpleskills.Simpleskills;
import com.github.ob_yekt.simpleskills.Skills;
import com.github.ob_yekt.simpleskills.requirements.SkillRequirement;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.Holder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Equipment added by other mods (tools, swords, bows, crossbows, tridents, armor and shields), found by itself
 * when the server starts and after every datapack reload. Each piece gets a suggested level from its strength,
 * compared with the Minecraft and SimpleSkills tiers of the same kind (a pickaxe with the vanilla pickaxes, a
 * chestplate with the vanilla chestplates) and the levels those tiers have in the O menu, so a ruby pickaxe
 * between iron and diamond lands between their levels. Operators can change any of them in the O menu
 * (Level &gt; Other mods); a changed level is kept in config.json under {@code modded_equipment.custom_levels}.
 *
 * <p>Items of Minecraft and SimpleSkills are not listed: they keep the tier rules in {@link ConfigManager}.
 * Swords are the only melee weapons with a Slaying requirement, as in the rest of the mod (axes are
 * Woodcutting tools; spears, maces and other melee weapons get none).
 */
public final class ModdedEquipment {
    public enum Group { TOOLS, WEAPONS, ARMOR, SHIELDS }

    public enum Kind {
        PICKAXE(Skills.MINING, Group.TOOLS, "pickaxe", null),
        AXE(Skills.WOODCUTTING, Group.TOOLS, "axe", null),
        SHOVEL(Skills.EXCAVATING, Group.TOOLS, "shovel", null),
        HOE(Skills.FARMING, Group.TOOLS, "hoe", null),
        SWORD(Skills.SLAYING, Group.WEAPONS, "sword", null),
        BOW(Skills.RANGED, Group.WEAPONS, "bow", null),
        CROSSBOW(Skills.RANGED, Group.WEAPONS, "crossbow", null),
        TRIDENT(Skills.RANGED, Group.WEAPONS, "trident", null),
        HELMET(Skills.DEFENSE, Group.ARMOR, "helmet", EquipmentSlot.HEAD),
        CHESTPLATE(Skills.DEFENSE, Group.ARMOR, "chestplate", EquipmentSlot.CHEST),
        LEGGINGS(Skills.DEFENSE, Group.ARMOR, "leggings", EquipmentSlot.LEGS),
        BOOTS(Skills.DEFENSE, Group.ARMOR, "boots", EquipmentSlot.FEET),
        SHIELD(Skills.DEFENSE, Group.SHIELDS, "shield", null);

        public final Skills skill;
        public final Group group;
        public final String key;
        final EquipmentSlot armorSlot;

        Kind(Skills skill, Group group, String key, EquipmentSlot armorSlot) {
            this.skill = skill;
            this.group = group;
            this.key = key;
            this.armorSlot = armorSlot;
        }

        public static Kind byOrdinal(int ordinal) {
            Kind[] all = values();
            return ordinal >= 0 && ordinal < all.length ? all[ordinal] : null;
        }
    }

    /**
     * One listed item: its suggested level (from its strength, or from a per-item entry in the old
     * *_requirements.json files), the level in force (the operator's own level when {@code custom}) and the
     * Prestige an old requirements file asks for.
     */
    public record Entry(String id, Kind kind, int suggested, int level, boolean custom, int prestige) {
        SkillRequirement requirement() {
            return new SkillRequirement(kind.skill, level, null, prestige);
        }
    }

    /** An item found by the scan and its strength, kept so the suggestions can follow the tier levels. */
    private record Detected(String id, Kind kind, double power) {}

    /** A vanilla or SimpleSkills tier piece: its strength and where its level is set in the O menu. */
    private record Reference(double power, String category, String key) {}

    private static final String CONFIG_SECTION = "modded_equipment";
    private static final String CUSTOM_LEVELS = "custom_levels";
    private static final int MAX_LEVEL = 99;
    /** Ranged weapons and lone references: levels per doubling of durability (one unit of strength). */
    private static final double LEVELS_PER_POWER_SINGLE_REFERENCE = 5.0;

    private static final TagKey<Item> C_BOWS = commonTag("tools/bow");
    private static final TagKey<Item> C_CROSSBOWS = commonTag("tools/crossbow");
    private static final TagKey<Item> C_TRIDENTS = commonTag("tools/trident");
    private static final TagKey<Item> C_SHIELDS = commonTag("tools/shield");

    private static volatile List<Detected> detected = List.of();
    private static volatile Map<Kind, List<Reference>> references = Map.of();
    private static volatile Map<String, Entry> entries = Map.of();
    private static volatile Map<String, SkillRequirement> requirements = Map.of();
    private static volatile boolean enabled = true;

    private ModdedEquipment() {}

    // ------------------------------------------------------------------ lookups (server and client)

    /** The Mining, Woodcutting, Excavating or Farming requirement of a modded tool, or null. */
    public static SkillRequirement toolRequirement(String id) {
        return requirement(id, Group.TOOLS);
    }

    /** The Slaying requirement of a modded sword or the Ranged one of a modded bow, crossbow or trident. */
    public static SkillRequirement weaponRequirement(String id) {
        return requirement(id, Group.WEAPONS);
    }

    /** The Defense requirement of a modded helmet, chestplate, leggings or boots, or null. */
    public static SkillRequirement armorRequirement(String id) {
        return requirement(id, Group.ARMOR);
    }

    /** The Defense requirement of a modded shield, or null. */
    public static SkillRequirement shieldRequirement(String id) {
        return requirement(id, Group.SHIELDS);
    }

    private static SkillRequirement requirement(String id, Group group) {
        if (id == null || !enabled) return null;
        Entry entry = entries.get(id);
        if (entry == null || entry.kind().group != group) return null;
        return requirements.get(id);
    }

    public static boolean isEnabled() {
        return enabled;
    }

    /** Every listed item, sorted by mod, kind, level and id. */
    public static List<Entry> entries() {
        return new ArrayList<>(entries.values());
    }

    // ------------------------------------------------------------------ scan (server)

    /** Finds the equipment of other mods and works out its suggested levels. Call on the server thread. */
    public static void scan() {
        Map<Kind, List<Reference>> refs = new EnumMap<>(Kind.class);
        Map<Kind, Double> fallbackDurability = new EnumMap<>(Kind.class);
        for (Kind kind : Kind.values()) {
            List<String[]> pieces = referencePieces(kind);
            List<Reference> list = new ArrayList<>();
            double maxDurability = 0.0;
            for (String[] piece : pieces) {
                ItemStack stack = stackOf(piece[0]);
                if (stack != null) maxDurability = Math.max(maxDurability, durabilityPower(stack, 0.0));
            }
            fallbackDurability.put(kind, maxDurability);
            for (String[] piece : pieces) {
                ItemStack stack = stackOf(piece[0]);
                if (stack == null) continue;
                list.add(new Reference(power(kind, stack, maxDurability), piece[1], piece[2]));
            }
            refs.put(kind, List.copyOf(list));
        }

        List<Detected> found = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            Identifier id = BuiltInRegistries.ITEM.getKey(item);
            if (id == null) continue;
            String namespace = id.getNamespace();
            if (namespace.equals(Identifier.DEFAULT_NAMESPACE) || namespace.equals(Simpleskills.MOD_ID)) continue;
            try {
                ItemStack stack = item.getDefaultInstance();
                if (stack.isEmpty() || stack.isStackable()) continue;
                Kind kind = classify(item, stack, id.getPath());
                if (kind == null) continue;
                found.add(new Detected(id.toString(), kind, power(kind, stack, fallbackDurability.getOrDefault(kind, 0.0))));
            } catch (RuntimeException exception) {
                // A broken item of another mod must not stop the rest of the scan.
                Simpleskills.LOGGER.debug("Skipped {} while looking for modded equipment: {}", id, exception.getMessage());
            }
        }

        references = Collections.unmodifiableMap(refs);
        detected = List.copyOf(found);
        recompute();
        Map<Group, Integer> counts = new EnumMap<>(Group.class);
        for (Detected d : found) counts.merge(d.kind().group, 1, Integer::sum);
        Simpleskills.LOGGER.info("Found {} pieces of equipment from other mods (tools {}, weapons {}, armor {}, shields {}).",
                found.size(), counts.getOrDefault(Group.TOOLS, 0), counts.getOrDefault(Group.WEAPONS, 0),
                counts.getOrDefault(Group.ARMOR, 0), counts.getOrDefault(Group.SHIELDS, 0));
    }

    /**
     * Works the suggestions out again from the current tier levels and applies the operator's own levels.
     * Called after the scan and whenever the tier levels or this list change.
     */
    public static void recompute() {
        JsonObject section = section();
        enabled = !section.has("enabled") || !section.get("enabled").isJsonPrimitive()
                || section.get("enabled").getAsBoolean();
        JsonObject custom = section.has(CUSTOM_LEVELS) && section.get(CUSTOM_LEVELS).isJsonObject()
                ? section.getAsJsonObject(CUSTOM_LEVELS) : new JsonObject();

        Map<Kind, List<double[]>> curves = new EnumMap<>(Kind.class);
        for (Map.Entry<Kind, List<Reference>> e : references.entrySet()) curves.put(e.getKey(), curve(e.getValue()));

        List<Entry> list = new ArrayList<>();
        for (Detected d : detected) {
            SkillRequirement fromFile = ConfigManager.getFileRequirement(d.id(), d.kind().skill);
            int suggested = fromFile != null ? clamp(fromFile.getLevel())
                    : suggest(d.power(), curves.getOrDefault(d.kind(), List.of()));
            int prestige = fromFile != null ? Math.max(0, fromFile.getRequiredPrestige()) : 0;
            Integer own = customLevel(custom, d.id());
            list.add(new Entry(d.id(), d.kind(), suggested, own != null ? own : suggested, own != null, prestige));
        }
        install(list);
    }

    /** Takes the list the server sent (clients connected to another server). */
    public static void acceptFromServer(List<Entry> list, boolean serverEnabled) {
        enabled = serverEnabled;
        install(list);
    }

    public static void clear() {
        detected = List.of();
        references = Map.of();
        install(List.of());
        enabled = true;
    }

    private static void install(List<Entry> list) {
        List<Entry> sorted = new ArrayList<>(list);
        sorted.sort(Comparator.comparing((Entry e) -> namespace(e.id()))
                .thenComparing(Entry::kind)
                .thenComparingInt(Entry::suggested)
                .thenComparing(Entry::id));
        Map<String, Entry> byId = new LinkedHashMap<>();
        Map<String, SkillRequirement> reqs = new LinkedHashMap<>();
        for (Entry e : sorted) {
            byId.put(e.id(), e);
            reqs.put(e.id(), e.requirement());
        }
        entries = Collections.unmodifiableMap(byId);
        requirements = Collections.unmodifiableMap(reqs);
    }

    // ------------------------------------------------------------------ operator changes (server)

    /** Sets the operator's own level for a listed item. Returns false for an unknown item. */
    public static boolean setCustomLevel(String id, int level) {
        if (id == null || !entries.containsKey(id)) return false;
        customSection().addProperty(id, clamp(level));
        recompute();
        return true;
    }

    /** Drops the operator's own level, so the item follows its suggested level again. */
    public static boolean resetLevel(String id) {
        if (id == null || !entries.containsKey(id)) return false;
        customSection().remove(id);
        recompute();
        return true;
    }

    /** Turns the requirements of every listed item on or off. The levels stay as they are. */
    public static void setEnabled(boolean on) {
        section().addProperty("enabled", on);
        recompute();
    }

    private static JsonObject section() {
        JsonObject config = ConfigManager.getFeatureConfig();
        if (config == null) return new JsonObject();
        if (!config.has(CONFIG_SECTION) || !config.get(CONFIG_SECTION).isJsonObject()) {
            JsonObject fresh = new JsonObject();
            fresh.addProperty("enabled", true);
            fresh.add(CUSTOM_LEVELS, new JsonObject());
            config.add(CONFIG_SECTION, fresh);
        }
        return config.getAsJsonObject(CONFIG_SECTION);
    }

    private static JsonObject customSection() {
        JsonObject section = section();
        if (!section.has(CUSTOM_LEVELS) || !section.get(CUSTOM_LEVELS).isJsonObject()) {
            section.add(CUSTOM_LEVELS, new JsonObject());
        }
        return section.getAsJsonObject(CUSTOM_LEVELS);
    }

    private static Integer customLevel(JsonObject custom, String id) {
        try {
            JsonElement value = custom.get(id);
            if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) return null;
            return clamp(value.getAsInt());
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    // ------------------------------------------------------------------ classification and strength

    private static Kind classify(Item item, ItemStack stack, String path) {
        Kind armor = armorKind(stack);
        if (armor != null) return armor;
        if (stack.is(ItemTags.SWORDS) || path.endsWith("_sword") || path.endsWith("_blade") || path.contains("katana")) {
            return Kind.SWORD;
        }
        if (item instanceof BowItem || stack.is(C_BOWS)) return Kind.BOW;
        if (item instanceof CrossbowItem || stack.is(C_CROSSBOWS)) return Kind.CROSSBOW;
        if (item instanceof TridentItem || stack.is(C_TRIDENTS)) return Kind.TRIDENT;
        if (stack.is(ItemTags.PICKAXES)) return Kind.PICKAXE;
        if (stack.is(ItemTags.AXES)) return Kind.AXE;
        if (stack.is(ItemTags.SHOVELS)) return Kind.SHOVEL;
        if (stack.is(ItemTags.HOES)) return Kind.HOE;
        if (stack.has(DataComponents.BLOCKS_ATTACKS) || stack.is(C_SHIELDS)) return Kind.SHIELD;
        // Mods that skip the vanilla tool tags still follow the usual names.
        if (path.endsWith("_pickaxe")) return Kind.PICKAXE;
        if (path.endsWith("_axe")) return Kind.AXE;
        if (path.endsWith("_shovel")) return Kind.SHOVEL;
        if (path.endsWith("_hoe")) return Kind.HOE;
        return null;
    }

    /** Armor is a piece worn on the head, chest, legs or feet that gives armor or toughness. */
    private static Kind armorKind(ItemStack stack) {
        EquipmentSlot slot = null;
        if (stack.is(ItemTags.HEAD_ARMOR)) slot = EquipmentSlot.HEAD;
        else if (stack.is(ItemTags.CHEST_ARMOR)) slot = EquipmentSlot.CHEST;
        else if (stack.is(ItemTags.LEG_ARMOR)) slot = EquipmentSlot.LEGS;
        else if (stack.is(ItemTags.FOOT_ARMOR)) slot = EquipmentSlot.FEET;
        else {
            Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
            if (equippable != null && equippable.slot().getType() == EquipmentSlot.Type.HUMANOID_ARMOR) {
                slot = equippable.slot();
            }
        }
        if (slot == null) return null;
        if (attribute(stack, Attributes.ARMOR, slot) <= 0.0 && attribute(stack, Attributes.ARMOR_TOUGHNESS, slot) <= 0.0) {
            return null; // elytra, hats and other wearables without protection
        }
        return switch (slot) {
            case HEAD -> Kind.HELMET;
            case CHEST -> Kind.CHESTPLATE;
            case LEGS -> Kind.LEGGINGS;
            case FEET -> Kind.BOOTS;
            default -> null;
        };
    }

    /**
     * One number for how strong a piece is, comparable within its kind. It ranks the vanilla tiers in their
     * usual order (gold included, thanks to its speed): durability counts as its log2 (each doubling is one
     * point), tools add their attack damage and a quarter of their mining speed, swords their damage per
     * second, armor its armor, toughness and knockback resistance plus half the durability term.
     */
    private static double power(Kind kind, ItemStack stack, double fallbackDurability) {
        double durability = durabilityPower(stack, fallbackDurability);
        return switch (kind.group) {
            case TOOLS -> durability + attribute(stack, Attributes.ATTACK_DAMAGE, EquipmentSlot.MAINHAND)
                    + 0.25 * miningSpeed(stack, kind);
            case WEAPONS -> {
                if (kind != Kind.SWORD) yield durability; // the arrow or the throw carries the damage
                double damage = 1.0 + attribute(stack, Attributes.ATTACK_DAMAGE, EquipmentSlot.MAINHAND);
                double attacksPerSecond = Math.max(0.25, 4.0 + attribute(stack, Attributes.ATTACK_SPEED, EquipmentSlot.MAINHAND));
                yield durability + damage * attacksPerSecond / 1.6;
            }
            case ARMOR -> attribute(stack, Attributes.ARMOR, kind.armorSlot)
                    + attribute(stack, Attributes.ARMOR_TOUGHNESS, kind.armorSlot)
                    + 10.0 * attribute(stack, Attributes.KNOCKBACK_RESISTANCE, kind.armorSlot)
                    + 0.5 * durability;
            case SHIELDS -> durability;
        };
    }

    /** log2 of the durability; pieces that never break count as the toughest reference of their kind. */
    private static double durabilityPower(ItemStack stack, double fallback) {
        if (!stack.isDamageableItem() || stack.has(DataComponents.UNBREAKABLE)) return fallback;
        int max = stack.getMaxDamage();
        return max > 0 ? Math.log(max) / Math.log(2.0) : fallback;
    }

    private static double attribute(ItemStack stack, Holder<Attribute> attribute, EquipmentSlot slot) {
        if (slot == null) return 0.0;
        ItemAttributeModifiers modifiers = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        double value = modifiers.compute(attribute, 0.0, slot);
        return Double.isFinite(value) ? value : 0.0;
    }

    private static double miningSpeed(ItemStack stack, Kind kind) {
        Tool tool = stack.get(DataComponents.TOOL);
        if (tool == null) return 1.0;
        BlockState probe = switch (kind) {
            case AXE -> Blocks.OAK_LOG.defaultBlockState();
            case SHOVEL -> Blocks.DIRT.defaultBlockState();
            case HOE -> Blocks.HAY_BLOCK.defaultBlockState();
            default -> Blocks.STONE.defaultBlockState();
        };
        float speed = tool.getMiningSpeed(probe);
        return Float.isFinite(speed) ? speed : 1.0;
    }

    /** The tier pieces a kind is compared with: {item id, O menu category, tier key}. */
    private static List<String[]> referencePieces(Kind kind) {
        List<String[]> list = new ArrayList<>();
        switch (kind) {
            case PICKAXE, AXE, SHOVEL, HOE, SWORD -> {
                String category = kind == Kind.SWORD ? "weapons" : "tools";
                String[][] tiers = {{"wooden", "wood"}, {"golden", "gold"}, {"stone", "stone"}, {"copper", "copper"},
                        {"iron", "iron"}, {"diamond", "diamond"}, {"netherite", "netherite"}};
                for (String[] tier : tiers) list.add(new String[]{"minecraft:" + tier[0] + "_" + kind.key, category, tier[1]});
                list.add(new String[]{Simpleskills.MOD_ID + ":crimson_crystal_" + kind.key, category, "crimson_crystal"});
            }
            case HELMET, CHESTPLATE, LEGGINGS, BOOTS -> {
                String[][] tiers = {{"leather", "leather"}, {"golden", "gold"}, {"copper", "copper"},
                        {"chainmail", "chainmail"}, {"iron", "iron"}, {"diamond", "diamond"}, {"netherite", "netherite"}};
                for (String[] tier : tiers) list.add(new String[]{"minecraft:" + tier[0] + "_" + kind.key, "armor", tier[1]});
                if (kind == Kind.HELMET) list.add(new String[]{"minecraft:turtle_helmet", "armor", "turtle"});
                list.add(new String[]{Simpleskills.MOD_ID + ":crimson_crystal_" + kind.key, "armor", "crimson_crystal"});
            }
            case BOW -> list.add(new String[]{"minecraft:bow", "special_weapons", "bow"});
            case CROSSBOW -> list.add(new String[]{"minecraft:crossbow", "special_weapons", "crossbow"});
            case TRIDENT -> list.add(new String[]{"minecraft:trident", "special_weapons", "trident"});
            case SHIELD -> {
                list.add(new String[]{"minecraft:shield", "shields", "vanilla"});
                list.add(new String[]{Simpleskills.MOD_ID + ":glowstone_shield", "shields", "glowstone"});
                list.add(new String[]{Simpleskills.MOD_ID + ":diamond_glowstone_shield", "shields", "diamond_glowstone"});
                list.add(new String[]{Simpleskills.MOD_ID + ":netherite_glowstone_shield", "shields", "netherite_glowstone"});
            }
        }
        return list;
    }

    private static ItemStack stackOf(String id) {
        Identifier identifier = Identifier.tryParse(id);
        if (identifier == null || !BuiltInRegistries.ITEM.containsKey(identifier)) return null;
        ItemStack stack = BuiltInRegistries.ITEM.getValue(identifier).getDefaultInstance();
        return stack.isEmpty() ? null : stack;
    }

    // ------------------------------------------------------------------ strength to level

    /**
     * The reference curve of a kind: (strength, configured level) per tier, sorted by strength. Tiers whose
     * levels go down while their strength goes up (gold armor at level 0 after copper at 5) are pooled into
     * their average, so the curve only rises.
     */
    private static List<double[]> curve(List<Reference> refs) {
        List<double[]> points = new ArrayList<>();
        for (Reference ref : refs) {
            int level = ConfigManager.getTierLevel(ref.category(), ref.key());
            if (level >= 0 && Double.isFinite(ref.power())) points.add(new double[]{ref.power(), level, 1.0});
        }
        points.sort(Comparator.comparingDouble(p -> p[0]));
        List<double[]> pooled = new ArrayList<>();
        for (double[] p : points) {
            double[] current = p.clone();
            while (!pooled.isEmpty()) {
                double[] last = pooled.get(pooled.size() - 1);
                boolean samePower = Math.abs(last[0] - current[0]) < 1.0E-6;
                if (last[1] <= current[1] && !samePower) break;
                pooled.remove(pooled.size() - 1);
                double weight = last[2] + current[2];
                current = new double[]{(last[0] * last[2] + current[0] * current[2]) / weight,
                        (last[1] * last[2] + current[1] * current[2]) / weight, weight};
            }
            pooled.add(current);
        }
        return pooled;
    }

    /**
     * The level for a strength: in between two tiers it is interpolated, below the weakest tier it is that
     * tier's level, above the strongest it keeps the curve's average slope (capped at 99). With a single
     * tier, each unit of strength away from it is worth five levels.
     */
    private static int suggest(double power, List<double[]> curve) {
        if (curve.isEmpty() || !Double.isFinite(power)) return 0;
        double[] first = curve.get(0);
        if (curve.size() == 1) return clamp(Math.round(first[1] + LEVELS_PER_POWER_SINGLE_REFERENCE * (power - first[0])));
        double[] last = curve.get(curve.size() - 1);
        if (power <= first[0]) return clamp(Math.round(first[1]));
        if (power >= last[0]) {
            double slope = (last[1] - first[1]) / Math.max(1.0E-6, last[0] - first[0]);
            return clamp(Math.round(last[1] + slope * (power - last[0])));
        }
        for (int i = 1; i < curve.size(); i++) {
            double[] a = curve.get(i - 1);
            double[] b = curve.get(i);
            if (power <= b[0]) {
                double t = (power - a[0]) / Math.max(1.0E-6, b[0] - a[0]);
                return clamp(Math.round(a[1] + t * (b[1] - a[1])));
            }
        }
        return clamp(Math.round(last[1]));
    }

    private static int clamp(long level) {
        return (int) Math.max(0, Math.min(MAX_LEVEL, level));
    }

    private static String namespace(String id) {
        int colon = id.indexOf(':');
        return colon > 0 ? id.substring(0, colon).toLowerCase(Locale.ROOT) : id;
    }

    private static TagKey<Item> commonTag(String path) {
        return TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("c", path));
    }
}
