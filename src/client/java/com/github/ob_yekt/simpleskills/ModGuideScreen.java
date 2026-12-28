package com.github.ob_yekt.simpleskills;

import com.github.ob_yekt.simpleskills.ui.AbyssLoreProgressRequestPayload;
import com.github.ob_yekt.simpleskills.ui.SkillOverviewRequestPayload;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Interactive Rune Legacy Crafting & Mod Guide opened from the K menu navigation bar.
 * Styled after the Vhal'Kareth Chronicle open leather tome: every spread shows the
 * crafting recipe on the left page (ordered from simplest to most complex) and what
 * the crafted item does + how to obtain its materials on the right page.
 */
public final class ModGuideScreen extends Screen {
    private static final int WIDTH = 628;
    private static final int HEIGHT = 336;

    // Tome palette (matching AbyssLoreScreen, with an emerald silk bookmark for the Guide)
    private static final int GOLD = 0xFFE9CF7A;
    private static final int GOLD_BRIGHT = 0xFFFFE89E;
    private static final int GOLD_DARK = 0xFF7B5D27;
    private static final int LEATHER_OUTER = 0xFF140E0A;
    private static final int LEATHER_MAIN = 0xFF281C13;
    private static final int LEATHER_INNER = 0xFF1E150E;
    private static final int PAPER = 0xFFE6D3AD;
    private static final int PAPER_UNDER = 0xFFD6BF92;
    private static final int PAPER_EDGE = 0xFF8F7247;
    private static final int CARD_FILL = 0xFFDCC69B;
    private static final int SLOT_FILL = 0xFFCDB485;
    private static final int SLOT_HOVER = 0xFFDFC99B;
    private static final int SLOT_BORDER = 0xFF8E7147;
    private static final int INK = 0xFF3E301F;
    private static final int TITLE_INK = 0xFF543818;
    private static final int MUTED_INK = 0xFF756043;
    private static final int RIBBON = 0xFF1F6E52;
    private static final int RIBBON_HIGHLIGHT = 0xFF2E9570;
    private static final int RIBBON_SHADE = 0xFF124634;

    private static final int KEY_A = 65;
    private static final int KEY_D = 68;
    private static final int KEY_RIGHT = 262;
    private static final int KEY_LEFT = 263;
    private static final int KEY_PAGE_UP = 266;
    private static final int KEY_PAGE_DOWN = 267;

    private static final String[] ROMAN = {
            "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X",
            "XI", "XII", "XIII", "XIV", "XV", "XVI", "XVII", "XVIII", "XIX", "XX"
    };

    private enum Station {
        CRAFTING("crafting", "minecraft:crafting_table"),
        SMITHING("smithing", "minecraft:smithing_table"),
        GRINDER("grinder", "simpleskills:ore_grinder");

        final String key;
        final String iconId;

        Station(String key, String iconId) {
            this.key = key;
            this.iconId = iconId;
        }
    }

    private enum Chapter {
        COOKING("I", "cooking", 0, 0xFF7D4B1E),
        FORGE("II", "forge", 3, 0xFF4D5E70),
        MAGIC("III", "magic", 7, 0xFF5E397A),
        ABYSS("IV", "abyss", 10, 0xFF7E2228),
        CRIMSON("V", "crimson", 14, 0xFF911B2B),
        CELESTIAL("VI", "celestial", 16, 0xFF8A6818);

        final String roman;
        final String key;
        final int startPage;
        final int badgeColor;

        Chapter(String roman, String key, int startPage, int badgeColor) {
            this.roman = roman;
            this.key = key;
            this.startPage = startPage;
            this.badgeColor = badgeColor;
        }
    }

    private record RecipeVariant(String outputId, Station station, String[] slots) {}

    private record GuidePage(String id, Chapter chapter, List<RecipeVariant> variants) {
        RecipeVariant variant(int index) {
            return variants.get(Mth.clamp(index, 0, variants.size() - 1));
        }
    }

    private record HoverSlot(int x, int y, int size, ItemStack stack) {}

    private static final List<GuidePage> PAGES = buildPages();
    private static int savedPage;
    private static int savedVariant;

    private int currentPage;
    private int currentVariant;
    private int left;
    private int top;
    private boolean previousCornerHovered;
    private boolean nextCornerHovered;
    private float previousFoldProgress;
    private float nextFoldProgress;
    private int turnDirection;
    private float turnProgress;
    private final List<HoverSlot> activeSlots = new ArrayList<>();

    public ModGuideScreen() {
        super(Component.empty());
        this.currentPage = Mth.clamp(savedPage, 0, PAGES.size() - 1);
        this.currentVariant = Mth.clamp(savedVariant, 0, PAGES.get(this.currentPage).variants().size() - 1);
    }

    public static void open() {
        Minecraft.getInstance().gui.setScreen(new ModGuideScreen());
    }

    // =====================================================================================
    // Guide page definitions (ordered from simplest early-game to Celestial endgame)
    // =====================================================================================

    private static List<GuidePage> buildPages() {
        List<GuidePage> list = new ArrayList<>();

        // Chapter I — Cooking & Camp
        list.add(single("spatula", Chapter.COOKING, "simpleskills:spatula", shaped(
                " I ", " I ", " S ",
                Map.of('I', "minecraft:iron_ingot", 'S', "minecraft:stick"))));
        list.add(single("frying_pan", Chapter.COOKING, "simpleskills:frying_pan", shaped(
                "III", "I I", " S ",
                Map.of('I', "minecraft:iron_ingot", 'S', "minecraft:stick"))));
        list.add(single("food_pouch", Chapter.COOKING, "simpleskills:food_pouch", shaped(
                "SGS", "LCL", "LLL",
                Map.of('S', "minecraft:string", 'G', "minecraft:gold_nugget",
                        'L', "minecraft:leather", 'C', "minecraft:chest"))));

        // Chapter II — Forge & Shields
        list.add(single("ore_grinder", Chapter.FORGE, "simpleskills:ore_grinder", shaped(
                "III", "GFG", "III",
                Map.of('I', "minecraft:iron_ingot", 'G', "minecraft:grindstone", 'F', "minecraft:furnace"))));
        list.add(single("glowstone_shield", Chapter.FORGE, "simpleskills:glowstone_shield", shaped(
                "IDI", "IGI", "IDI",
                Map.of('I', "minecraft:iron_ingot", 'D', "minecraft:glowstone_dust", 'G', "minecraft:glowstone"))));
        list.add(single("diamond_glowstone_shield", Chapter.FORGE, "simpleskills:diamond_glowstone_shield", shaped(
                "MDM", "MGM", "MDM",
                Map.of('M', "minecraft:diamond", 'D', "minecraft:glowstone_dust", 'G', "minecraft:glowstone"))));
        list.add(new GuidePage("netherite_glowstone_shield", Chapter.FORGE, List.of(
                new RecipeVariant("simpleskills:netherite_glowstone_shield", Station.SMITHING, new String[]{
                        "minecraft:netherite_upgrade_smithing_template",
                        "simpleskills:diamond_glowstone_shield",
                        "minecraft:netherite_ingot"
                }))));

        // Chapter III — Magic, Summoning & Runes
        list.add(single("shadow_staff", Chapter.MAGIC, "simpleskills:shadow_staff", shaped(
                "DAD", " S ", " S ",
                Map.of('D', "minecraft:black_dye", 'A', "minecraft:amethyst_shard", 'S', "minecraft:stick"))));
        list.add(single("spell_grimoire", Chapter.MAGIC, "simpleskills:spell_grimoire", shaped(
                "GEG", "LBL", "GLG",
                Map.of('G', "minecraft:gold_ingot", 'E', "minecraft:ender_eye",
                        'L', "minecraft:lapis_lazuli", 'B', "minecraft:book"))));
        list.add(single("runic_table", Chapter.MAGIC, "simpleskills:runic_table", shaped(
                " R ", "GLG", "BBB",
                Map.of('R', "simpleskills:rune", 'G', "minecraft:gold_ingot",
                        'L', "minecraft:lapis_block", 'B', "minecraft:polished_blackstone"))));

        // Chapter IV — The Abyss
        list.add(single("abyssal_chest", Chapter.ABYSS, "simpleskills:abyssal_chest", shaped(
                "TTT", "T T", "TTT",
                Map.of('T', "simpleskills:abyssal_charred_timber"))));
        list.add(single("abyssal_furnace", Chapter.ABYSS, "simpleskills:abyssal_furnace", shaped(
                "SSS", "S S", "SSS",
                Map.of('S', "simpleskills:abyssal_stone"))));
        list.add(new GuidePage("abyssal_wood_stick", Chapter.ABYSS, List.of(
                new RecipeVariant("simpleskills:abyssal_wood_stick", Station.GRINDER, new String[]{
                        "simpleskills:abyssal_charred_timber"
                }))));
        list.add(single("abyssal_bow", Chapter.ABYSS, "simpleskills:abyssal_bow", shaped(
                " WS", "W S", " WS",
                Map.of('W', "simpleskills:abyssal_wood_stick", 'S', "simpleskills:crystalline_silk"))));

        // Chapter V — Crimson Crystal Arsenal (interactive set tabs)
        Map<Character, String> crystalToolKey = Map.of(
                'C', "simpleskills:red_crystal_shard",
                'S', "simpleskills:abyssal_wood_stick");
        list.add(new GuidePage("crimson_crystal_tools", Chapter.CRIMSON, List.of(
                new RecipeVariant("simpleskills:crimson_crystal_sword", Station.CRAFTING,
                        shaped(" C ", " C ", " S ", crystalToolKey)),
                new RecipeVariant("simpleskills:crimson_crystal_pickaxe", Station.CRAFTING,
                        shaped("CCC", " S ", " S ", crystalToolKey)),
                new RecipeVariant("simpleskills:crimson_crystal_axe", Station.CRAFTING,
                        shaped("CC ", "CS ", " S ", crystalToolKey)),
                new RecipeVariant("simpleskills:crimson_crystal_shovel", Station.CRAFTING,
                        shaped(" C ", " S ", " S ", crystalToolKey)),
                new RecipeVariant("simpleskills:crimson_crystal_hoe", Station.CRAFTING,
                        shaped("CC ", " S ", " S ", crystalToolKey))
        )));

        Map<Character, String> crystalArmorKey = Map.of('C', "simpleskills:red_crystal_shard");
        list.add(new GuidePage("crimson_crystal_armor", Chapter.CRIMSON, List.of(
                new RecipeVariant("simpleskills:crimson_crystal_helmet", Station.CRAFTING,
                        shaped("CCC", "C C", "   ", crystalArmorKey)),
                new RecipeVariant("simpleskills:crimson_crystal_chestplate", Station.CRAFTING,
                        shaped("C C", "CCC", "CCC", crystalArmorKey)),
                new RecipeVariant("simpleskills:crimson_crystal_leggings", Station.CRAFTING,
                        shaped("CCC", "C C", "C C", crystalArmorKey)),
                new RecipeVariant("simpleskills:crimson_crystal_boots", Station.CRAFTING,
                        shaped("   ", "C C", "C C", crystalArmorKey))
        )));

        // Chapter VI — Celestial Endgame
        list.add(single("celestial_catalyst", Chapter.CELESTIAL, "simpleskills:celestial_catalyst", shaped(
                " H ", "FQT", " I ",
                Map.of('H', "simpleskills:holy_orb", 'F', "simpleskills:fire_orb",
                        'Q', "aetherial_sanctuary:celestial_quartz_block",
                        'T', "simpleskills:thunder_orb", 'I', "simpleskills:ice_orb"))));
        list.add(single("celestial_altar", Chapter.CELESTIAL, "simpleskills:celestial_altar", shaped(
                "ORO", "GNG", "ORO",
                Map.of('O', "minecraft:obsidian", 'R', "simpleskills:rune",
                        'G', "minecraft:gold_ingot", 'N', "minecraft:nether_star"))));
        list.add(single("seraphic_blade", Chapter.CELESTIAL, "simpleskills:seraphic_blade", shaped(
                " F ", "GQG", " S ",
                Map.of('F', "simpleskills:seraphic_feather", 'G', "minecraft:gold_ingot",
                        'Q', "aetherial_sanctuary:celestial_quartz_block", 'S', "minecraft:blaze_rod"))));
        list.add(single("seraphic_elytra", Chapter.CELESTIAL, "simpleskills:seraphic_elytra", shaped(
                "FGF", "FEF", "F F",
                Map.of('F', "simpleskills:seraphic_feather", 'G', "minecraft:gold_block", 'E', "minecraft:elytra"))));

        return List.copyOf(list);
    }

    private static GuidePage single(String id, Chapter chapter, String outputId, String[] grid) {
        return new GuidePage(id, chapter, List.of(new RecipeVariant(outputId, Station.CRAFTING, grid)));
    }

    private static String[] shaped(String r0, String r1, String r2, Map<Character, String> keys) {
        String[] slots = new String[9];
        String[] rows = {r0, r1, r2};
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 3; c++) {
                char ch = c < rows[r].length() ? rows[r].charAt(c) : ' ';
                slots[r * 3 + c] = ch == ' ' ? "" : keys.getOrDefault(ch, "");
            }
        }
        return slots;
    }

    private static ItemStack resolveItem(String itemId) {
        if (itemId == null || itemId.isEmpty()) return ItemStack.EMPTY;
        Identifier id = Identifier.tryParse(itemId);
        if (id == null) return ItemStack.EMPTY;
        Item item = BuiltInRegistries.ITEM.getValue(id);
        return item == null || item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
    }

    // =====================================================================================
    // Lifecycle & rendering
    // =====================================================================================

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
    }

    @Override
    public void tick() {
        super.tick();
        previousFoldProgress = approach(previousFoldProgress, previousCornerHovered ? 1.0f : 0.0f, 0.30f);
        nextFoldProgress = approach(nextFoldProgress, nextCornerHovered ? 1.0f : 0.0f, 0.30f);

        if (turnDirection != 0) {
            turnProgress += 0.24f;
            if (turnProgress >= 1.0f) {
                turnProgress = 0.0f;
                turnDirection = 0;
            }
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        left = (width - WIDTH) / 2;
        top = (height - HEIGHT) / 2;
        activeSlots.clear();

        GuidePage page = PAGES.get(currentPage);

        // Header banner floating above the open tome
        g.centeredText(font, guideText("title"), left + WIDTH / 2, top + 3, GOLD);
        g.centeredText(font, guideText("subtitle"), left + WIDTH / 2, top + 14, 0xFFB7A88D);

        String chapterLabel = page.chapter().roman + " \u00B7 " + guideString("chapter." + page.chapter().key);
        g.text(font, Component.literal(chapterLabel), left + 16, top + 27, GOLD, false);

        String pageCounter = SkillOverviewText.format("gui.simpleskills.guide.page_counter",
                currentPage + 1, PAGES.size());
        g.text(font, Component.literal(pageCounter), left + WIDTH - 16 - font.width(pageCounter),
                top + 27, 0xFFB7A88D, false);

        drawChapterTabs(g, mouseX, mouseY, page.chapter());
        drawLeatherCover(g);
        drawOpenBook(g, mouseX, mouseY, page);
        drawNavigationTabs(g, mouseX, mouseY);

        // Hover tooltip for any recipe ingredient or output slot
        for (HoverSlot slot : activeSlots) {
            if (!slot.stack().isEmpty() && inside(mouseX, mouseY, slot.x(), slot.y(), slot.size(), slot.size())) {
                g.setTooltipForNextFrame(font, List.of(slot.stack().getHoverName()),
                        Optional.empty(), mouseX, mouseY);
                break;
            }
        }
    }

    private void drawChapterTabs(GuiGraphicsExtractor g, int mouseX, int mouseY, Chapter activeChapter) {
        Chapter[] chapters = Chapter.values();
        int tabW = 20;
        int tabH = 12;
        int gap = 2;
        int totalW = chapters.length * tabW + (chapters.length - 1) * gap;
        int startX = left + (WIDTH - totalW) / 2;
        int y = top + 25;

        Chapter hoveredChapter = null;
        for (int i = 0; i < chapters.length; i++) {
            Chapter ch = chapters[i];
            int x = startX + i * (tabW + gap);
            boolean selected = ch == activeChapter;
            boolean hovered = inside(mouseX, mouseY, x, y, tabW, tabH);
            if (hovered) hoveredChapter = ch;

            g.fill(x, y, x + tabW, y + tabH, selected ? GOLD : GOLD_DARK);
            g.fill(x + 1, y + 1, x + tabW - 1, y + tabH - 1,
                    selected ? 0xFF49371F : hovered ? 0xFF3C2E20 : LEATHER_OUTER);
            g.centeredText(font, Component.literal(ch.roman), x + tabW / 2, y + 2, selected ? GOLD_BRIGHT : GOLD);
        }
        if (hoveredChapter != null) {
            String tip = hoveredChapter.roman + " \u00B7 " + guideString("chapter." + hoveredChapter.key);
            g.setTooltipForNextFrame(font, List.of(Component.literal(tip)), Optional.empty(), mouseX, mouseY);
        }
    }

    /** Renders the bound leather tome boards, spine caps, emerald silk ribbon, and brass corner clasps. */
    private void drawLeatherCover(GuiGraphicsExtractor g) {
        int coverLeft = left + 4;
        int coverRight = left + WIDTH - 4;
        int coverTop = top + 42;
        int coverBottom = top + HEIGHT - 12;
        int midX = left + WIDTH / 2;

        g.fill(coverLeft + 4, coverTop + 5, coverRight + 6, coverBottom + 7, 0x88050403);
        g.fill(coverLeft + 2, coverTop + 3, coverRight + 4, coverBottom + 5, 0xAA080604);

        g.fill(midX - 24, coverTop - 4, midX + 24, coverBottom + 4, LEATHER_OUTER);
        g.fill(midX - 22, coverTop - 3, midX + 22, coverBottom + 3, LEATHER_MAIN);
        g.fill(midX - 18, coverTop - 2, midX + 18, coverBottom + 2, 0xFF352519);
        g.fill(midX - 20, coverTop - 3, midX + 20, coverTop - 2, GOLD_DARK);
        g.fill(midX - 20, coverBottom + 2, midX + 20, coverBottom + 3, GOLD_DARK);

        g.fill(coverLeft, coverTop, coverRight, coverBottom, LEATHER_OUTER);
        g.fill(coverLeft + 2, coverTop + 2, coverRight - 2, coverBottom - 2, LEATHER_MAIN);
        g.fill(coverLeft + 5, coverTop + 5, coverRight - 5, coverBottom - 5, LEATHER_INNER);
        drawRectOutline(g, coverLeft + 4, coverTop + 4, coverRight - 4, coverBottom - 4, GOLD_DARK);

        drawCornerClasp(g, coverLeft + 1, coverTop + 1, true, true);
        drawCornerClasp(g, coverRight - 1, coverTop + 1, false, true);
        drawCornerClasp(g, coverLeft + 1, coverBottom - 1, true, false);
        drawCornerClasp(g, coverRight - 1, coverBottom - 1, false, false);

        // Emerald silk bookmark ribbon hanging below the central spine
        int ribbonX = midX - 5;
        int ribbonTop = coverBottom + 1;
        int ribbonBottom = coverBottom + 14;
        g.fill(ribbonX - 1, ribbonTop, ribbonX + 9, ribbonBottom, 0xAA090605);
        g.fill(ribbonX, ribbonTop, ribbonX + 8, ribbonBottom - 2, RIBBON);
        g.fill(ribbonX + 1, ribbonTop, ribbonX + 3, ribbonBottom - 3, RIBBON_HIGHLIGHT);
        g.fill(ribbonX + 6, ribbonTop, ribbonX + 8, ribbonBottom - 2, RIBBON_SHADE);
        g.fill(ribbonX, ribbonBottom - 2, ribbonX + 3, ribbonBottom, RIBBON);
        g.fill(ribbonX + 5, ribbonBottom - 2, ribbonX + 8, ribbonBottom, RIBBON_SHADE);
    }

    private void drawCornerClasp(GuiGraphicsExtractor g, int cornerX, int cornerY, boolean leftSide, boolean topSide) {
        int dirX = leftSide ? 1 : -1;
        int dirY = topSide ? 1 : -1;
        int x1 = Math.min(cornerX, cornerX + dirX * 14);
        int x2 = Math.max(cornerX, cornerX + dirX * 14);
        int y1 = Math.min(cornerY, cornerY + dirY * 14);
        int y2 = Math.max(cornerY, cornerY + dirY * 14);

        g.fill(x1, topSide ? cornerY : cornerY - 3, x2, topSide ? cornerY + 3 : cornerY, GOLD_DARK);
        g.fill(leftSide ? cornerX : cornerX - 3, y1, leftSide ? cornerX + 3 : cornerX, y2, GOLD_DARK);
        g.fill(x1 + 1, topSide ? cornerY + 1 : cornerY - 2, x2 - 1, topSide ? cornerY + 2 : cornerY - 1, GOLD);
        g.fill(leftSide ? cornerX + 1 : cornerX - 2, y1 + 1, leftSide ? cornerX + 2 : cornerX - 1, y2 - 1, GOLD);

        int rx = cornerX + dirX * 4;
        int ry = cornerY + dirY * 4;
        g.fill(Math.min(rx, rx + dirX * 2), Math.min(ry, ry + dirY * 2),
                Math.max(rx, rx + dirX * 2), Math.max(ry, ry + dirY * 2), GOLD_BRIGHT);
    }

    private void drawOpenBook(GuiGraphicsExtractor g, int mouseX, int mouseY, GuidePage page) {
        int bookTop = top + 51;
        int bookBottom = top + HEIGHT - 23;
        int pageLeft = left + 18;
        int pageRight = left + WIDTH - 18;
        int pageMid = left + WIDTH / 2;

        int leftStack = 2 + Math.min(4, currentPage);
        int rightStack = 2 + Math.min(4, Math.max(0, PAGES.size() - 1 - currentPage));

        for (int i = leftStack; i >= 1; i--) {
            int offset = i * 2;
            int sheetColor = (i % 2 == 0) ? 0xFFCDB588 : 0xFFB89E70;
            g.fill(pageLeft - offset, bookTop + i, pageMid, bookBottom + i, 0xFF6B5332);
            g.fill(pageLeft - offset + 1, bookTop + i, pageMid, bookBottom + i - 1, sheetColor);
        }
        for (int i = rightStack; i >= 1; i--) {
            int offset = i * 2;
            int sheetColor = (i % 2 == 0) ? 0xFFCDB588 : 0xFFB89E70;
            g.fill(pageMid, bookTop + i, pageRight + offset, bookBottom + i, 0xFF6B5332);
            g.fill(pageMid, bookTop + i, pageRight + offset - 1, bookBottom + i - 1, sheetColor);
        }

        // Open parchment spread
        g.fill(pageLeft - 1, bookTop - 1, pageRight + 1, bookBottom + 1, PAPER_EDGE);
        g.fill(pageLeft, bookTop, pageMid, bookBottom, PAPER);
        g.fill(pageMid, bookTop, pageRight, bookBottom, PAPER);

        g.fill(pageLeft + 14, bookTop + 4, pageMid - 28, bookBottom - 4, 0x22FFF8E7);
        g.fill(pageMid + 28, bookTop + 4, pageRight - 14, bookBottom - 4, 0x22FFF8E7);
        drawRectOutline(g, pageLeft + 8, bookTop + 7, pageMid - 10, bookBottom - 9, 0x389B7E52);
        drawRectOutline(g, pageMid + 10, bookTop + 7, pageRight - 8, bookBottom - 9, 0x389B7E52);

        drawGutterShading(g, pageMid, bookTop, bookBottom);

        RecipeVariant variant = page.variant(currentVariant);
        drawCraftingPage(g, mouseX, mouseY, pageLeft + 16, bookTop, pageMid - pageLeft - 30, bookBottom, page, variant);
        drawInfoPage(g, pageMid + 16, bookTop, pageRight - pageMid - 32, bookBottom, page, variant);

        if (turnDirection != 0) {
            drawPageTurnSweep(g, pageLeft, pageMid, pageRight, bookTop, bookBottom);
        }
        drawPageCorners(g, mouseX, mouseY, pageLeft, pageRight, bookTop, bookBottom);
    }

    // =====================================================================================
    // Left page: Crafting diagram + interactive set tabs + localized ingredients list
    // =====================================================================================

    private void drawCraftingPage(GuiGraphicsExtractor g, int mouseX, int mouseY,
                                  int x, int bookTop, int maxW, int bookBottom,
                                  GuidePage page, RecipeVariant variant) {
        // Top strip: Roman numeral & crafting station
        g.text(font, Component.literal(ROMAN[currentPage]), x, bookTop + 10, MUTED_INK, false);
        String stationName = guideString("station." + variant.station().key);
        g.text(font, Component.literal(stationName), x + maxW - font.width(stationName),
                bookTop + 10, MUTED_INK, false);

        // Page title & divider
        String pageTitle = guideString("page." + page.id() + ".title");
        g.text(font, Component.literal(font.plainSubstrByWidth(pageTitle, maxW)), x, bookTop + 23, TITLE_INK, false);
        g.fill(x, bookTop + 34, x + maxW, bookTop + 35, 0xFFB89966);
        g.fill(x, bookTop + 35, x + maxW / 2, bookTop + 36, 0x44FFF6E0);

        // Recipe diagram card
        int cardY = bookTop + 42;
        int cardH = 104;
        g.fill(x, cardY, x + maxW, cardY + cardH, CARD_FILL);
        drawRectOutline(g, x, cardY, x + maxW, cardY + cardH, 0xAA9E8255);

        ItemStack output = resolveItem(variant.outputId());
        ItemStack stationIcon = resolveItem(variant.station().iconId);

        switch (variant.station()) {
            case CRAFTING -> drawShapedDiagram(g, mouseX, mouseY, x, cardY, maxW, cardH, variant.slots(), output, stationIcon);
            case SMITHING -> drawSmithingDiagram(g, mouseX, mouseY, x, cardY, maxW, cardH, variant.slots(), output, stationIcon);
            case GRINDER -> drawGrinderDiagram(g, mouseX, mouseY, x, cardY, maxW, cardH, variant.slots(), output, stationIcon);
        }

        int nextY = cardY + cardH + 7;

        // Interactive variant selector for multi-piece sets (Crimson Crystal Tools / Armor)
        if (page.variants().size() > 1) {
            int btnSize = 22;
            int gap = 4;
            int rowW = page.variants().size() * btnSize + (page.variants().size() - 1) * gap;
            int startX = x + (maxW - rowW) / 2;
            for (int i = 0; i < page.variants().size(); i++) {
                int bx = startX + i * (btnSize + gap);
                boolean selected = i == currentVariant;
                boolean hovered = inside(mouseX, mouseY, bx, nextY, btnSize, btnSize);
                g.fill(bx, nextY, bx + btnSize, nextY + btnSize, selected ? TITLE_INK : SLOT_BORDER);
                g.fill(bx + 1, nextY + 1, bx + btnSize - 1, nextY + btnSize - 1,
                        selected ? 0xFFF3E2BE : hovered ? SLOT_HOVER : SLOT_FILL);
                ItemStack icon = resolveItem(page.variants().get(i).outputId());
                g.item(icon, bx + 3, nextY + 3);
                activeSlots.add(new HoverSlot(bx, nextY, btnSize, icon));
            }
            nextY += btnSize + 7;
        }

        // Aggregated ingredient list (exact counts + localized names)
        String materialsHeader = guideString("materials");
        g.text(font, Component.literal(materialsHeader), x, nextY, MUTED_INK, false);
        nextY += 11;

        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String slotId : variant.slots()) {
            if (slotId != null && !slotId.isEmpty()) counts.merge(slotId, 1, Integer::sum);
        }

        List<Map.Entry<String, Integer>> items = new ArrayList<>(counts.entrySet());
        boolean twoColumns = items.size() >= 4;
        int colW = twoColumns ? (maxW - 6) / 2 : maxW;
        int rowStep = 13;
        int maxBottom = bookBottom - 34;

        for (int i = 0; i < items.size(); i++) {
            int col = twoColumns ? (i % 2) : 0;
            int row = twoColumns ? (i / 2) : i;
            int iy = nextY + row * rowStep;
            if (iy + 10 > maxBottom) break;
            int ix = x + col * (colW + 6);

            ItemStack stack = resolveItem(items.get(i).getKey());
            int qty = items.get(i).getValue();

            g.pose().pushMatrix();
            g.pose().translate(ix, iy - 1);
            g.pose().scale(0.6875f, 0.6875f);
            g.item(stack, 0, 0);
            g.pose().popMatrix();

            String label = qty + "\u00D7 " + stack.getHoverName().getString();
            String fitted = font.plainSubstrByWidth(label, colW - 14);
            g.text(font, Component.literal(fitted), ix + 14, iy + 1, INK, false);
        }
    }

    private void drawShapedDiagram(GuiGraphicsExtractor g, int mouseX, int mouseY,
                                   int cardX, int cardY, int cardW, int cardH,
                                   String[] slots, ItemStack output, ItemStack stationIcon) {
        int slot = 26;
        int gap = 2;
        int gridSize = slot * 3 + gap * 2; // 82
        int arrowSpan = 44;
        int outSize = 40;
        int totalW = gridSize + arrowSpan + outSize; // 166
        int gridX = cardX + (cardW - totalW) / 2;
        int gridY = cardY + (cardH - gridSize) / 2;

        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 3; c++) {
                int sx = gridX + c * (slot + gap);
                int sy = gridY + r * (slot + gap);
                ItemStack stack = resolveItem(slots[r * 3 + c]);
                drawItemSlot(g, mouseX, mouseY, sx, sy, slot, stack, false);
            }
        }

        int arrowStartX = gridX + gridSize + 8;
        int arrowCenterY = cardY + cardH / 2;
        drawStationBadgeAboveArrow(g, stationIcon, arrowStartX + 6, arrowCenterY - 24);
        drawInkArrow(g, arrowStartX, arrowCenterY, 26);

        int outX = gridX + gridSize + arrowSpan;
        int outY = cardY + (cardH - outSize) / 2;
        drawOutputSlot(g, mouseX, mouseY, outX, outY, outSize, output);
    }

    private void drawSmithingDiagram(GuiGraphicsExtractor g, int mouseX, int mouseY,
                                     int cardX, int cardY, int cardW, int cardH,
                                     String[] slots, ItemStack output, ItemStack stationIcon) {
        int slot = 26;
        int plusW = 10;
        int arrowSpan = 30;
        int outSize = 40;
        int totalW = slot * 3 + plusW * 2 + arrowSpan + outSize; // 168
        int startX = cardX + (cardW - totalW) / 2;
        int slotY = cardY + (cardH - slot) / 2 + 8;

        drawStationBadgeAboveArrow(g, stationIcon, cardX + (cardW - 16) / 2, cardY + 12);

        int sx0 = startX;
        int sx1 = sx0 + slot + plusW;
        int sx2 = sx1 + slot + plusW;
        drawItemSlot(g, mouseX, mouseY, sx0, slotY, slot, resolveItem(slots[0]), false);
        g.centeredText(font, Component.literal("+"), sx0 + slot + plusW / 2, slotY + 9, TITLE_INK);
        drawItemSlot(g, mouseX, mouseY, sx1, slotY, slot, resolveItem(slots[1]), false);
        g.centeredText(font, Component.literal("+"), sx1 + slot + plusW / 2, slotY + 9, TITLE_INK);
        drawItemSlot(g, mouseX, mouseY, sx2, slotY, slot, resolveItem(slots[2]), false);

        drawInkArrow(g, sx2 + slot + 4, slotY + slot / 2, 20);
        drawOutputSlot(g, mouseX, mouseY, sx2 + slot + arrowSpan, slotY - (outSize - slot) / 2, outSize, output);
    }

    private void drawGrinderDiagram(GuiGraphicsExtractor g, int mouseX, int mouseY,
                                    int cardX, int cardY, int cardW, int cardH,
                                    String[] slots, ItemStack output, ItemStack stationIcon) {
        int inSize = 32;
        int arrowSpan = 56;
        int outSize = 40;
        int totalW = inSize + arrowSpan + outSize; // 128
        int startX = cardX + (cardW - totalW) / 2;
        int midY = cardY + cardH / 2;

        drawItemSlot(g, mouseX, mouseY, startX, midY - inSize / 2, inSize, resolveItem(slots[0]), false);
        drawStationBadgeAboveArrow(g, stationIcon, startX + inSize + (arrowSpan - 16) / 2, midY - 26);
        drawInkArrow(g, startX + inSize + 10, midY, 34);
        drawOutputSlot(g, mouseX, mouseY, startX + inSize + arrowSpan, midY - outSize / 2, outSize, output);
    }

    private void drawStationBadgeAboveArrow(GuiGraphicsExtractor g, ItemStack stationIcon, int x, int y) {
        if (!stationIcon.isEmpty()) g.item(stationIcon, x, y);
    }

    private void drawItemSlot(GuiGraphicsExtractor g, int mouseX, int mouseY,
                              int x, int y, int size, ItemStack stack, boolean highlight) {
        boolean hovered = !stack.isEmpty() && inside(mouseX, mouseY, x, y, size, size);
        g.fill(x, y, x + size, y + size, hovered || highlight ? TITLE_INK : SLOT_BORDER);
        g.fill(x + 1, y + 1, x + size - 1, y + size - 1, hovered ? SLOT_HOVER : SLOT_FILL);
        g.fill(x + 1, y + 1, x + size - 1, y + 2, 0x3652391C);
        g.fill(x + 1, y + 1, x + 2, y + size - 1, 0x3652391C);
        if (!stack.isEmpty()) {
            int offset = (size - 16) / 2;
            g.item(stack, x + offset, y + offset);
            activeSlots.add(new HoverSlot(x, y, size, stack));
        }
    }

    private void drawOutputSlot(GuiGraphicsExtractor g, int mouseX, int mouseY,
                                int x, int y, int size, ItemStack output) {
        boolean hovered = !output.isEmpty() && inside(mouseX, mouseY, x, y, size, size);
        g.fill(x - 1, y - 1, x + size + 1, y + size + 1, GOLD_DARK);
        g.fill(x, y, x + size, y + size, hovered ? GOLD_BRIGHT : GOLD);
        g.fill(x + 2, y + 2, x + size - 2, y + size - 2, hovered ? 0xFFF2DFB5 : 0xFFE8D1A3);
        if (!output.isEmpty()) {
            g.pose().pushMatrix();
            g.pose().translate(x + (size - 32) / 2.0f, y + (size - 32) / 2.0f);
            g.pose().scale(2.0f, 2.0f);
            g.item(output, 0, 0);
            g.pose().popMatrix();
            activeSlots.add(new HoverSlot(x, y, size, output));
        }
    }

    private static void drawInkArrow(GuiGraphicsExtractor g, int x, int centerY, int length) {
        int shaftEnd = x + length - 6;
        g.fill(x, centerY - 1, shaftEnd, centerY + 1, TITLE_INK);
        for (int i = 0; i < 6; i++) {
            int half = 5 - i;
            g.fill(shaftEnd + i, centerY - half, shaftEnd + i + 1, centerY + half + 1, TITLE_INK);
        }
    }

    // =====================================================================================
    // Right page: Showcase medallion + What It Does + Materials/Progression tip
    // =====================================================================================

    private void drawInfoPage(GuiGraphicsExtractor g, int x, int bookTop, int maxW, int bookBottom,
                              GuidePage page, RecipeVariant variant) {
        // Top strip: Chapter badge & spread index
        String tierTag = guideString("chapter." + page.chapter().key);
        g.text(font, Component.literal(tierTag), x, bookTop + 10, page.chapter().badgeColor, false);
        String spreadLabel = (currentPage + 1) + " / " + PAGES.size();
        g.text(font, Component.literal(spreadLabel), x + maxW - font.width(spreadLabel),
                bookTop + 10, MUTED_INK, false);

        // Header: "What It Does"
        g.text(font, guideText("purpose_header"), x, bookTop + 23, TITLE_INK, false);
        g.fill(x, bookTop + 34, x + maxW, bookTop + 35, 0xFFB89966);
        g.fill(x, bookTop + 35, x + maxW / 2, bookTop + 36, 0x44FFF6E0);

        // Showcase medallion with 1.5x icon + item name + short role line
        int medalY = bookTop + 42;
        int medalSize = 30;
        g.fill(x, medalY, x + medalSize, medalY + medalSize, GOLD_DARK);
        g.fill(x + 1, medalY + 1, x + medalSize - 1, medalY + medalSize - 1, 0xFFE9D4A7);
        ItemStack output = resolveItem(variant.outputId());
        if (!output.isEmpty()) {
            g.pose().pushMatrix();
            g.pose().translate(x + 3.0f, medalY + 3.0f);
            g.pose().scale(1.5f, 1.5f);
            g.item(output, 0, 0);
            g.pose().popMatrix();
            activeSlots.add(new HoverSlot(x, medalY, medalSize, output));
        }

        int textX = x + medalSize + 8;
        int textMaxW = maxW - medalSize - 8;
        String itemName = output.isEmpty() ? guideString("page." + page.id() + ".title")
                : output.getHoverName().getString();
        g.text(font, Component.literal(font.plainSubstrByWidth(itemName, textMaxW)),
                textX, medalY + 4, TITLE_INK, false);
        String role = guideString("page." + page.id() + ".role");
        g.text(font, Component.literal(font.plainSubstrByWidth(role, textMaxW)),
                textX, medalY + 16, MUTED_INK, false);

        // Measure bottom tip callout first (kept safely above the 36px curled bottom-right corner)
        String tip = guideString("page." + page.id() + ".tip");
        boolean hasTip = !tip.isEmpty() && !tip.equals("gui.simpleskills.guide.page." + page.id() + ".tip");
        List<String> tipLines = hasTip ? wrapLines("\u25C6 " + tip, maxW - 12) : List.of();
        int tipMaxY = bookBottom - 36;
        int tipBoxH = hasTip ? Math.min(46, tipLines.size() * 10 + 8) : 0;
        int tipBoxY = tipMaxY - tipBoxH;
        int bodyMaxY = hasTip ? tipBoxY - 6 : bookBottom - 38;

        // Purpose body text
        String body = guideString("page." + page.id() + ".body");
        drawWrappedText(g, body, x, bookTop + 82, maxW, INK, 3, 10, bodyMaxY);

        // Bottom tip callout
        if (hasTip && tipBoxH > 0) {
            g.fill(x, tipBoxY, x + maxW, tipBoxY + tipBoxH, 0xCCDAC296);
            drawRectOutline(g, x, tipBoxY, x + maxW, tipBoxY + tipBoxH, 0x999C7F54);
            g.fill(x, tipBoxY, x + 2, tipBoxY + tipBoxH, page.chapter().badgeColor);
            int ly = tipBoxY + 4;
            for (String line : tipLines) {
                if (ly + 9 > tipBoxY + tipBoxH) break;
                g.text(font, Component.literal(line), x + 6, ly, TITLE_INK, false);
                ly += 10;
            }
        }
    }

    private int drawWrappedText(GuiGraphicsExtractor g, String text, int x, int y,
                                int maxWidth, int color, int paragraphGap, int lineHeight, int maxY) {
        String[] paragraphs = text.split("\\n", -1);
        for (String paragraph : paragraphs) {
            String remaining = paragraph.strip();
            if (remaining.isEmpty()) {
                y += paragraphGap;
                continue;
            }
            for (String line : wrapLines(remaining, maxWidth)) {
                if (y + lineHeight > maxY) return y;
                g.text(font, Component.literal(line), x, y, color, false);
                y += lineHeight;
            }
            y += paragraphGap;
        }
        return y;
    }

    private List<String> wrapLines(String text, int maxWidth) {
        List<String> lines = new ArrayList<>();
        String remaining = text.strip();
        while (!remaining.isEmpty()) {
            String line = font.plainSubstrByWidth(remaining, maxWidth);
            if (line.isEmpty()) line = remaining.substring(0, 1);
            if (line.length() < remaining.length()) {
                int space = line.lastIndexOf(' ');
                if (space > 0) line = line.substring(0, space);
            }
            lines.add(line);
            remaining = remaining.substring(line.length()).stripLeading();
        }
        return lines;
    }

    // =====================================================================================
    // Book shading, animated page sweep, and peeled corners (same craft as AbyssLoreScreen)
    // =====================================================================================

    private void drawGutterShading(GuiGraphicsExtractor g, int pageMid, int bookTop, int bookBottom) {
        g.fill(pageMid - 22, bookTop, pageMid + 22, bookBottom, 0x0C5A4122);
        g.fill(pageMid - 15, bookTop, pageMid + 15, bookBottom, 0x165A4122);
        g.fill(pageMid - 10, bookTop, pageMid + 10, bookBottom, 0x24523A1D);
        g.fill(pageMid - 6, bookTop, pageMid + 6, bookBottom, 0x3A473016);
        g.fill(pageMid - 3, bookTop, pageMid + 3, bookBottom, 0x663B2610);
        g.fill(pageMid - 1, bookTop, pageMid + 1, bookBottom, 0xFF5D4527);
        for (int stitchY = bookTop + 24; stitchY < bookBottom - 20; stitchY += 38) {
            g.fill(pageMid - 2, stitchY, pageMid + 2, stitchY + 6, 0xFF3E2C16);
            g.fill(pageMid - 1, stitchY + 1, pageMid + 1, stitchY + 5, 0xFF8E7147);
        }
    }

    private void drawPageTurnSweep(GuiGraphicsExtractor g, int pageLeft, int pageMid, int pageRight,
                                   int bookTop, int bookBottom) {
        float t = turnProgress;
        float eased = t * t * (3.0f - 2.0f * t);
        float sweepPhase = turnDirection > 0 ? eased : (1.0f - eased);

        int movingX = Math.round(Mth.lerp(sweepPhase, pageRight, pageLeft));
        int sheetMinX = Math.min(pageMid, movingX);
        int sheetMaxX = Math.max(pageMid, movingX);
        int sheetWidth = Math.max(3, sheetMaxX - sheetMinX);

        float arch = (float) Math.sin(sweepPhase * Math.PI);
        int liftY = Math.round(arch * 7.0f);

        if (movingX >= pageMid) {
            int shadowRight = Math.min(pageRight, movingX + Math.round(14 * arch) + 4);
            g.fill(pageMid, bookTop, shadowRight, bookBottom, 0x382A1C0D);
        } else {
            int shadowLeft = Math.max(pageLeft, movingX - Math.round(14 * arch) - 4);
            g.fill(shadowLeft, bookTop, pageMid, bookBottom, 0x382A1C0D);
        }

        int sheetTop = bookTop - liftY;
        int sheetBottom = bookBottom - liftY / 2;
        g.fill(sheetMinX, sheetTop, sheetMaxX, sheetBottom, 0xFFEAD9B6);

        int crestX = sheetMinX + Math.round(sheetWidth * 0.65f);
        int crestSpan = Math.max(2, sheetWidth / 4);
        g.fill(Math.max(sheetMinX, crestX - crestSpan), sheetTop,
                Math.min(sheetMaxX, crestX + crestSpan), sheetBottom, 0xFFF7EBD2);

        g.fill(movingX - 1, sheetTop, movingX + 1, sheetBottom, PAPER_EDGE);
        g.fill(sheetMinX, sheetTop, sheetMaxX, sheetTop + 1, PAPER_EDGE);
        g.fill(sheetMinX, sheetBottom - 1, sheetMaxX, sheetBottom, PAPER_EDGE);
    }

    private void drawPageCorners(GuiGraphicsExtractor g, int mouseX, int mouseY,
                                 int pageLeft, int pageRight, int bookTop, int bookBottom) {
        int hitSize = 44;
        boolean canGoBack = currentPage > 0;
        boolean canGoForward = currentPage + 1 < PAGES.size();

        previousCornerHovered = canGoBack
                && inside(mouseX, mouseY, pageLeft - 4, bookBottom - hitSize, hitSize + 4, hitSize + 4);
        nextCornerHovered = canGoForward
                && inside(mouseX, mouseY, pageRight - hitSize, bookBottom - hitSize, hitSize + 4, hitSize + 4);

        int previousSize = canGoBack ? 13 + Math.round(23.0f * previousFoldProgress) : 0;
        int nextSize = canGoForward ? 13 + Math.round(23.0f * nextFoldProgress) : 0;

        if (previousSize > 0) {
            drawPeeledPageCorner(g, pageLeft, bookBottom, previousSize, false, previousCornerHovered, true);
        }
        if (nextSize > 0) {
            drawPeeledPageCorner(g, pageRight, bookBottom, nextSize, true, nextCornerHovered, true);
        }
    }

    private void drawPeeledPageCorner(GuiGraphicsExtractor g, int edgeX, int bottom, int size,
                                      boolean rightCorner, boolean hovered, boolean hasMorePagesBeneath) {
        float dirX = rightCorner ? -1.0f : 1.0f;
        float w = size * 1.15f;
        float h = size;

        float ax = edgeX + dirX * w;
        float ay = bottom;
        float bx = edgeX;
        float by = bottom - h;

        float vx = bx - ax;
        float vy = by - ay;
        float len = (float) Math.hypot(vx, vy);
        float nx = -vy / len;
        float ny = vx / len;
        float toCornerDot = (edgeX - ax) * nx + (bottom - ay) * ny;
        if (toCornerDot > 0.0f) {
            nx = -nx;
            ny = -ny;
            toCornerDot = -toCornerDot;
        }
        float distToCrease = Math.abs(toCornerDot);

        float lift = distToCrease * (hovered ? 1.78f : 1.66f);
        float tipX = edgeX + nx * lift;
        float tipY = bottom + ny * lift - h * (hovered ? 0.14f : 0.08f);

        int intH = Math.max(1, Math.round(h));
        int underBase = hasMorePagesBeneath ? PAPER_UNDER : LEATHER_INNER;
        for (int row = 0; row <= intH; row++) {
            int y = bottom - intH + row;
            float t = (float) row / intH;
            float bulge = -dirX * (h * 0.13f * (float) Math.sin(Math.PI * t));
            int creaseX = Math.round(edgeX + dirX * (w * t) + bulge);

            int minX = rightCorner ? creaseX : edgeX;
            int maxX = rightCorner ? edgeX : creaseX;
            if (maxX <= minX) continue;

            g.fill(minX, y, maxX, y + 1, underBase);
            if (hasMorePagesBeneath) {
                if (rightCorner) g.fill(edgeX - 1, y, edgeX, y + 1, PAPER_EDGE);
                else g.fill(edgeX, y, edgeX + 1, y + 1, PAPER_EDGE);
                if (y >= bottom - 1) g.fill(minX, y, maxX, y + 1, PAPER_EDGE);
            }

            int span = maxX - minX;
            int shadow1 = Math.min(span, hovered ? 6 : 4);
            int shadow2 = Math.min(span, hovered ? 12 : 7);
            if (rightCorner) {
                g.fill(minX, y, minX + shadow2, y + 1, 0x342B1D0E);
                g.fill(minX, y, minX + shadow1, y + 1, 0x6226180B);
            } else {
                g.fill(maxX - shadow2, y, maxX, y + 1, 0x342B1D0E);
                g.fill(maxX - shadow1, y, maxX, y + 1, 0x6226180B);
            }
        }

        float shOffX = -dirX * (hovered ? 4.0f : 2.5f);
        float shOffY = hovered ? 3.5f : 2.0f;
        fillTriangle(g, ax + shOffX * 0.4f, ay, bx, by + shOffY * 0.4f, tipX + shOffX, tipY + shOffY, 0x2626170A);
        fillTriangle(g, ax + shOffX * 0.25f, ay, bx, by + shOffY * 0.25f, tipX + shOffX * 0.55f, tipY + shOffY * 0.55f, 0x3E26170A);

        int minY = Math.max(top + 51, (int) Math.floor(Math.min(by, tipY)));
        int maxY = bottom;
        int outerLipColor = hovered ? 0xFF8E7147 : 0xFF9C7F54;
        int ridgeHighlight = hovered ? 0xFFFCF3DF : 0xFFF5E6C8;
        int ridgeSecondary = hovered ? 0xFFF5E6C7 : 0xFFECDBB8;
        int flapMidColor = hovered ? 0xFFEAD7B2 : 0xFFE2CEA6;
        int flapTipColor = hovered ? 0xFFDFC89C : 0xFFD7BF93;
        int freeEdgeColor = hovered ? 0xFF7D613B : 0xFF8D7048;

        for (int y = minY; y <= maxY; y++) {
            float py = y + 0.5f;
            float x1 = Float.POSITIVE_INFINITY;
            float x2 = Float.NEGATIVE_INFINITY;
            float[] xs = {
                    intersectEdgeX(ax, ay, bx, by, py),
                    intersectEdgeX(bx, by, tipX, tipY, py),
                    intersectEdgeX(tipX, tipY, ax, ay, py)
            };
            for (float ix : xs) {
                if (!Float.isNaN(ix)) {
                    if (ix < x1) x1 = ix;
                    if (ix > x2) x2 = ix;
                }
            }
            if (x1 > x2) continue;

            float tCrease = Mth.clamp((py - by) / Math.max(1.0f, ay - by), 0.0f, 1.0f);
            float bulge = -dirX * (h * 0.13f * (float) Math.sin(Math.PI * tCrease));
            if (rightCorner) x2 += bulge;
            else x1 += bulge;

            int startX = Math.round(x1);
            int endX = Math.round(x2);
            if (endX <= startX) continue;

            for (int x = startX; x < endX; x++) {
                float px = x + 0.5f;
                float creaseLineX = ax + (py - ay) * (bx - ax) / Math.max(1.0f, by - ay) + bulge;
                float u = Math.abs((px - creaseLineX) * nx);
                int color;
                if (x == startX || x == endX - 1 || y == maxY) {
                    boolean onCreaseSide = rightCorner ? (x >= endX - 2) : (x <= startX + 1);
                    color = onCreaseSide ? outerLipColor : freeEdgeColor;
                } else if (u < 2.2f) color = outerLipColor;
                else if (u < 6.0f) color = ridgeHighlight;
                else if (u < 10.5f) color = ridgeSecondary;
                else if (u < 18.0f) color = flapMidColor;
                else color = flapTipColor;
                g.fill(x, y, x + 1, y + 1, color);
            }
        }
    }

    private static float intersectEdgeX(float x1, float y1, float x2, float y2, float y) {
        if ((y < y1 && y < y2) || (y > y1 && y > y2) || Math.abs(y2 - y1) < 0.001f) return Float.NaN;
        return x1 + (y - y1) * (x2 - x1) / (y2 - y1);
    }

    private static void fillTriangle(GuiGraphicsExtractor g, float x1, float y1,
                                     float x2, float y2, float x3, float y3, int color) {
        int minY = (int) Math.floor(Math.min(y1, Math.min(y2, y3)));
        int maxY = (int) Math.ceil(Math.max(y1, Math.max(y2, y3)));
        for (int y = minY; y <= maxY; y++) {
            float py = y + 0.5f;
            float lx = Float.POSITIVE_INFINITY;
            float rx = Float.NEGATIVE_INFINITY;
            float[] xs = {
                    intersectEdgeX(x1, y1, x2, y2, py),
                    intersectEdgeX(x2, y2, x3, y3, py),
                    intersectEdgeX(x3, y3, x1, y1, py)
            };
            for (float ix : xs) {
                if (!Float.isNaN(ix)) {
                    if (ix < lx) lx = ix;
                    if (ix > rx) rx = ix;
                }
            }
            int sx = Math.round(lx);
            int ex = Math.round(rx);
            if (ex > sx) g.fill(sx, y, ex, y + 1, color);
        }
    }

    private static void drawRectOutline(GuiGraphicsExtractor g, int x1, int y1, int x2, int y2, int color) {
        g.fill(x1, y1, x2, y1 + 1, color);
        g.fill(x1, y2 - 1, x2, y2, color);
        g.fill(x1, y1, x1 + 1, y2, color);
        g.fill(x2 - 1, y1, x2, y2, color);
    }

    private static float approach(float current, float target, float amount) {
        return current + (target - current) * amount;
    }

    // =====================================================================================
    // Shared right-hand navigation column
    // =====================================================================================

    private void drawNavigationTabs(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        int x = navigationX();
        int skillsY = top + 64;
        int loreY = top + 104;
        int ranksY = top + SkillOverviewScreen.RANK_TITLES_Y;
        int settingsY = top + SkillOverviewScreen.SETTINGS_Y;
        int guideY = top + SkillOverviewScreen.GUIDE_Y;

        drawNavigationButton(g, x, skillsY, new ItemStack(Items.IRON_PICKAXE),
                inside(mouseX, mouseY, x, skillsY, 28, 32), false);
        drawNavigationButton(g, x, loreY, new ItemStack(Items.BOOK),
                inside(mouseX, mouseY, x, loreY, 28, 32), false);
        SkillOverviewScreen.drawIconButton(g, SkillOverviewScreen.RANK_TITLES_MEDAL, x, ranksY,
                inside(mouseX, mouseY, x, ranksY, 28, 32), GOLD_DARK, LEATHER_OUTER, 0xFF3C2E20);
        SkillOverviewScreen.drawSettingsButton(g, x, settingsY,
                inside(mouseX, mouseY, x, settingsY, 28, 32), GOLD_DARK, LEATHER_OUTER, 0xFF3C2E20);
        drawNavigationButton(g, x, guideY, new ItemStack(Items.KNOWLEDGE_BOOK),
                inside(mouseX, mouseY, x, guideY, 28, 32), true);

        if (inside(mouseX, mouseY, x, skillsY, 28, 32)) {
            drawNavTooltip(g, SkillOverviewText.get("gui.simpleskills.lore.nav_skills"), x, skillsY + 6);
        } else if (inside(mouseX, mouseY, x, loreY, 28, 32)) {
            drawNavTooltip(g, SkillOverviewText.get("gui.simpleskills.lore.nav_book"), x, loreY + 6);
        } else if (inside(mouseX, mouseY, x, ranksY, 28, 32)) {
            drawNavTooltip(g, SkillOverviewText.get("gui.simpleskills.lore.nav_rank_titles"), x, ranksY + 6);
        } else if (inside(mouseX, mouseY, x, settingsY, 28, 32)) {
            drawNavTooltip(g, SkillOverviewText.get("gui.simpleskills.lore.nav_settings"), x, settingsY + 6);
        } else if (inside(mouseX, mouseY, x, guideY, 28, 32)) {
            drawNavTooltip(g, SkillOverviewText.get("gui.simpleskills.lore.nav_guide"), x, guideY + 6);
        }
    }

    private void drawNavigationButton(GuiGraphicsExtractor g, int x, int y, ItemStack icon,
                                      boolean hovered, boolean selected) {
        g.fill(x - 1, y - 1, x + 29, y + 33, selected ? GOLD : GOLD_DARK);
        g.fill(x, y, x + 28, y + 32, selected ? 0xFF49371F : hovered ? 0xFF3C2E20 : LEATHER_OUTER);
        g.item(icon, x + 6, y + 8);
    }

    private void drawNavTooltip(GuiGraphicsExtractor g, String text, int navX, int y) {
        int tooltipWidth = font.width(text) + 10;
        int x = navX - 8 - tooltipWidth;
        g.fill(x, y, x + tooltipWidth, y + 18, 0xF20B0907);
        g.fill(x, y, x + tooltipWidth, y + 1, GOLD_DARK);
        g.text(font, Component.literal(text), x + 5, y + 5, GOLD, false);
    }

    private int navigationX() {
        return Math.min(left + WIDTH + 6, width - 34);
    }

    private static boolean inside(double mx, double my, int x, int y, int width, int height) {
        return mx >= x && mx < x + width && my >= y && my < y + height;
    }

    private static String guideString(String suffix) {
        return SkillOverviewText.get("gui.simpleskills.guide." + suffix);
    }

    private static Component guideText(String suffix) {
        return Component.literal(guideString(suffix));
    }

    // =====================================================================================
    // Input handling
    // =====================================================================================

    private void goToPage(int target, boolean playSound) {
        int clamped = Mth.clamp(target, 0, PAGES.size() - 1);
        if (clamped == currentPage) return;
        turnDirection = clamped > currentPage ? 1 : -1;
        turnProgress = 0.0f;
        currentPage = clamped;
        currentVariant = 0;
        savedPage = currentPage;
        savedVariant = 0;
        if (playSound) {
            Minecraft.getInstance().getSoundManager().play(
                    SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1.0F, 0.85F));
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (key == KEY_RIGHT || key == KEY_D || key == KEY_PAGE_DOWN) {
            goToPage(currentPage + 1, true);
            return true;
        }
        if (key == KEY_LEFT || key == KEY_A || key == KEY_PAGE_UP) {
            goToPage(currentPage - 1, true);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY < 0.0) {
            goToPage(currentPage + 1, true);
            return true;
        }
        if (scrollY > 0.0) {
            goToPage(currentPage - 1, true);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x();
        double my = event.y();

        // Shared navigation column
        int navX = navigationX();
        int skillsY = top + 64;
        int loreY = top + 104;
        if (inside(mx, my, navX, skillsY, 28, 32)) {
            if (ClientPlayNetworking.canSend(SkillOverviewRequestPayload.TYPE)) {
                ClientPlayNetworking.send(new SkillOverviewRequestPayload(SkillOverviewRequestPayload.OPEN));
            }
            return true;
        }
        if (inside(mx, my, navX, loreY, 28, 32)) {
            if (ClientPlayNetworking.canSend(AbyssLoreProgressRequestPayload.TYPE)) {
                ClientPlayNetworking.send(new AbyssLoreProgressRequestPayload(AbyssLoreProgressRequestPayload.REFRESH));
            }
            return true;
        }
        if (inside(mx, my, navX, top + SkillOverviewScreen.RANK_TITLES_Y, 28, 32)) {
            SkillOverviewScreen.openRankTitles(this);
            return true;
        }
        if (inside(mx, my, navX, top + SkillOverviewScreen.SETTINGS_Y, 28, 32)) {
            minecraft.gui.setScreen(new ClientSettingsScreen(this));
            return true;
        }
        if (inside(mx, my, navX, top + SkillOverviewScreen.GUIDE_Y, 28, 32)) return true;

        // Top chapter jump pills
        Chapter[] chapters = Chapter.values();
        int tabW = 20;
        int tabH = 12;
        int tabGap = 2;
        int totalTabW = chapters.length * tabW + (chapters.length - 1) * tabGap;
        int tabStartX = left + (WIDTH - totalTabW) / 2;
        int tabY = top + 25;
        for (int i = 0; i < chapters.length; i++) {
            int tx = tabStartX + i * (tabW + tabGap);
            if (inside(mx, my, tx, tabY, tabW, tabH)) {
                goToPage(chapters[i].startPage, true);
                return true;
            }
        }

        // Variant selector buttons (Crimson Crystal Tools / Armor sets)
        GuidePage page = PAGES.get(currentPage);
        if (page.variants().size() > 1) {
            int pageLeft = left + 18;
            int pageMid = left + WIDTH / 2;
            int x = pageLeft + 16;
            int maxW = pageMid - pageLeft - 30;
            int btnSize = 22;
            int gap = 4;
            int rowW = page.variants().size() * btnSize + (page.variants().size() - 1) * gap;
            int startX = x + (maxW - rowW) / 2;
            int btnY = top + 51 + 42 + 104 + 7;
            for (int i = 0; i < page.variants().size(); i++) {
                int bx = startX + i * (btnSize + gap);
                if (inside(mx, my, bx, btnY, btnSize, btnSize)) {
                    if (currentVariant != i) {
                        currentVariant = i;
                        savedVariant = i;
                        Minecraft.getInstance().getSoundManager().play(
                                SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    }
                    return true;
                }
            }
        }

        // Peeled bottom corners turn pages
        int pageLeft = left + 18;
        int pageRight = left + WIDTH - 18;
        int bookBottom = top + HEIGHT - 23;
        int cornerHitSize = 44;
        if (inside(mx, my, pageLeft - 4, bookBottom - cornerHitSize, cornerHitSize + 4, cornerHitSize + 4)) {
            goToPage(currentPage - 1, true);
            return true;
        }
        if (inside(mx, my, pageRight - cornerHitSize, bookBottom - cornerHitSize, cornerHitSize + 4, cornerHitSize + 4)) {
            goToPage(currentPage + 1, true);
            return true;
        }

        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
