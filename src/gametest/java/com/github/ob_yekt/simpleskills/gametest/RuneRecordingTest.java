package com.github.ob_yekt.simpleskills.gametest;

import com.github.ob_yekt.simpleskills.Skills;
import com.github.ob_yekt.simpleskills.imbuement.EngravingQuality;
import com.github.ob_yekt.simpleskills.imbuement.ImbuementItems;
import com.github.ob_yekt.simpleskills.imbuement.RuneType;
import com.github.ob_yekt.simpleskills.imbuement.RunicActionPayload;
import com.github.ob_yekt.simpleskills.imbuement.RunicImbuement;
import com.github.ob_yekt.simpleskills.imbuement.RunicImbuementScreen;
import com.github.ob_yekt.simpleskills.imbuement.RunicTableBlockEntity;
import com.github.ob_yekt.simpleskills.imbuement.RunicTime;
import com.github.ob_yekt.simpleskills.imbuement.SwordRunes;
import com.github.ob_yekt.simpleskills.managers.AttributeManager;
import com.github.ob_yekt.simpleskills.managers.DatabaseManager;
import com.github.ob_yekt.simpleskills.managers.XPManager;
import com.mojang.blaze3d.platform.InputConstants;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

/**
 * Not a real test: plays Runic Imbuement with Smithing in a real client and saves one frame per tick, which
 * the recording workflow turns into a video. The rune visuals run on {@link RunicTime}, advanced by exactly
 * 50 ms per frame, so the video plays at real speed whatever the machine's speed.
 *
 * <p>It also checks the Smithing rules on the way and prints what it found ({@code [rune-video]} lines):
 * XP per engraving and quality, the shattered slot, and cooldowns at Smithing 1 and 99.
 */
public class RuneRecordingTest implements FabricClientGameTest {
    private static final int WIDTH = 1280;
    private static final int HEIGHT = 720;
    private int frame;
    private long clock = 1_000_000L;

    @Override
    public void runTest(ClientGameTestContext context) {
        context.getInput().resizeWindow(WIDTH, HEIGHT);
        context.runOnClient(mc -> mc.options.renderDistance().set(6));
        try (TestSingleplayerContext sp = context.worldBuilder()
                .adjustSettings(c -> c.setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE)).create()) {
            sp.getServer().runCommand("time set 6000");
            sp.getServer().runCommand("weather clear");
            sp.getConnection().waitForChunksRender();
            RunicTime.override = clock;

            sp.getServer().runOnServer(server -> {
                ServerPlayer player = sp.getConnection().getServerPlayer();
                // The netherite sword asks for Slaying 35 before its runes can be used: give the player 99.
                setLevel(player, Skills.SLAYING, 99);
                setLevel(player, Skills.SMITHING, 1);
                ItemStack sword = rare(new ItemStack(Items.NETHERITE_SWORD));
                SwordRunes.engrave(sword, 0, RuneType.INFERNO_SLASH, EngravingQuality.PERFECT);
                SwordRunes.engrave(sword, 1, RuneType.ICE_LANCE, EngravingQuality.STABLE);
                SwordRunes.engrave(sword, 2, RuneType.STORM_DASH, EngravingQuality.UNSTABLE);
                SwordRunes.engrave(sword, 3, RuneType.RADIANT_JUDGMENT, EngravingQuality.PERFECT);
                SwordRunes.engrave(sword, 4, RuneType.ENTANGLE, EngravingQuality.STABLE);
                player.getInventory().setItem(0, sword);
                ItemStack second = rare(new ItemStack(Items.DIAMOND_SWORD));
                // An old engraving, written before qualities existed: it must read as Stable.
                SwordRunes.engrave(second, 0, RuneType.INFERNO_SLASH);
                SwordRunes.engrave(second, 1, RuneType.ICE_LANCE);
                player.getInventory().setItem(1, second);
                player.getInventory().setItem(2, new ItemStack(ImbuementItems.rune(RuneType.STORM_DASH), 3));
                player.getInventory().setItem(3, new ItemStack(ImbuementItems.rune(RuneType.SINGULARITY), 2));
                player.getInventory().setItem(4, new ItemStack(Items.LAPIS_LAZULI, 64));
                player.getInventory().setItem(5, new ItemStack(ImbuementItems.rune(RuneType.FLAMEBURST), 1));
                player.giveExperienceLevels(100);
                RunicImbuement.sendState(player, null, true);
                System.out.println("[rune-video] old engraving reads as " + SwordRunes.quality(second, 0));
            });
            sp.getConnection().waitForClientboundPackets();
            context.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(0));
            context.getInput().pressKey(InputConstants.getKey("key.keyboard.f1")); // hide the HUD for clean frames

            // 0. The engraved sword, large and lit, in front of a black wall: every rune has its own glyph now.
            String data = sp.getServer().computeOnServer(server ->
                    sp.getConnection().getServerPlayer().getMainHandItem().get(DataComponents.CUSTOM_DATA).copyTag().toString());
            BlockPos ground = context.computeOnClient(mc -> mc.player.blockPosition());
            int bx = ground.getX(), by = ground.getY() + 40, bz = ground.getZ();
            sp.getServer().runCommand("fill %d %d %d %d %d %d minecraft:barrier".formatted(bx - 1, by - 1, bz - 1, bx + 1, by - 1, bz + 1));
            sp.getServer().runCommand("fill %d %d %d %d %d %d minecraft:black_concrete".formatted(bx - 12, by - 8, bz + 7, bx + 12, by + 10, bz + 7));
            sp.getServer().runCommand("tp Player0 %d.5 %d %d.5 0 0".formatted(bx, by, bz));
            sp.getConnection().waitForChunksRender();
            sp.getServer().runCommand(("summon minecraft:item_display %d.5 %d.6 %d.5 {billboard:\"center\",brightness:{sky:15,block:15},"
                    + "item:{id:\"minecraft:netherite_sword\",count:1,components:{\"minecraft:custom_data\":%s}},"
                    + "transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],scale:[2.6f,2.6f,2.6f]}}")
                    .formatted(bx, by + 1, bz + 3, data));
            context.getInput().lookAt(0.0F, 0.0F);
            context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
            frames(context, "showcase", 70);
            sp.getServer().runCommand("kill @e[type=minecraft:item_display]");
            sp.getServer().runCommand("tp Player0 %d.5 %d %d.5 90 25".formatted(ground.getX(), ground.getY(), ground.getZ()));
            sp.getServer().runCommand("gamemode survival @a");
            sp.getConnection().waitForChunksRender();
            context.getInput().pressKey(InputConstants.getKey("key.keyboard.f1")); // HUD back
            context.getInput().lookAt(90.0F, 25.0F);

            // 1. Tooltips at Smithing 1: a rune item, then the engraved sword with real cooldowns.
            context.runOnClient(mc -> mc.gui.setScreen(new InventoryScreen(mc.player)));
            frames(context, "inventory", 8);
            hover(context, 5);
            frames(context, "tooltip_rune", 45);
            hover(context, 3);
            frames(context, "tooltip_rune_masterwork", 40);
            hover(context, 0);
            frames(context, "tooltip_sword_smithing1", 55);
            context.runOnClient(mc -> mc.gui.setScreen(null));
            printCooldowns(sp, "Smithing 1");

            // 2. The Rune Table with the diamond sword.
            BlockPos table = context.computeOnClient(mc -> BlockPos.containing(mc.player.position()).east(2));
            sp.getServer().runCommand("setblock %d %d %d simpleskills:runic_table".formatted(table.getX(), table.getY(), table.getZ()));
            context.waitFor(mc -> !mc.level.getBlockState(table).isAir());
            context.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(1));
            context.getInput().lookAt(table);
            frames(context, "table_world", 12);
            context.getInput().pressKey(options -> options.keyUse);
            context.waitFor(mc -> mc.level.getBlockEntity(table) instanceof RunicTableBlockEntity t && t.hasSword());
            frames(context, "table_placed", 16);
            context.getInput().pressKey(options -> options.keyUse);
            context.waitForScreen(RunicImbuementScreen.class);
            frames(context, "table", 12);

            // 3. A Simple rune at Smithing 1, traced cleanly: Perfect, 300 x 125% = 375 XP.
            int xp0 = smithingXp(sp);
            engrave(context, 2, 2, 0.0, "simple");
            System.out.println("[rune-video] Storm Dash (common) at Smithing 1: +" + (smithingXp(sp) - xp0)
                    + " XP, quality " + quality(sp, table, 2));

            // 4. A Masterwork rune at Smithing 1, traced with a shaky hand: a tight window, Unstable.
            int xp1 = smithingXp(sp);
            engrave(context, 3, 3, 9.5, "masterwork_smithing1");
            System.out.println("[rune-video] Singularity (mythic) at Smithing 1, shaky: +" + (smithingXp(sp) - xp1)
                    + " XP, quality " + quality(sp, table, 3));

            // 5. Smithing 99. Shatter the shaky rune (confirmation first): the place is freed, nothing comes back.
            sp.getServer().runOnServer(server -> {
                ServerPlayer player = sp.getConnection().getServerPlayer();
                setLevel(player, Skills.SMITHING, 99);
                RunicImbuement.sendState(player, null, true);
            });
            sp.getConnection().waitForClientboundPackets();
            context.runOnClient(mc -> set(mc.gui.screen(), "position", 3));
            frames(context, "shatter_select", 25);
            context.runOnClient(mc -> setBoolean(mc.gui.screen(), "confirmingShatter", true));
            frames(context, "shatter_confirm", 35);
            int runesBefore = runeCount(sp, RuneType.SINGULARITY);
            int xp2 = smithingXp(sp);
            context.runOnClient(mc -> {
                setBoolean(mc.gui.screen(), "confirmingShatter", false);
                ClientPlayNetworking.send(new RunicActionPayload(RunicActionPayload.SHATTER, 0, 3, 0));
            });
            context.waitFor(mc -> mc.level.getBlockEntity(table) instanceof RunicTableBlockEntity t
                    && SwordRunes.slots(t.sword()).get(3) == null);
            frames(context, "shattered", 40);
            System.out.println("[rune-video] shatter: slot 3 empty, Singularity runes in inventory "
                    + runesBefore + " -> " + runeCount(sp, RuneType.SINGULARITY) + ", XP +" + (smithingXp(sp) - xp2));

            // 6. The same Masterwork rune and the same shaky hand at Smithing 99: a wider window, a better grade.
            int xp3 = smithingXp(sp);
            engrave(context, 3, 3, 9.5, "masterwork_smithing99");
            System.out.println("[rune-video] Singularity at Smithing 99, same shaky hand: +" + (smithingXp(sp) - xp3)
                    + " XP, quality " + quality(sp, table, 3));
            frames(context, "table_after", 30);

            // 7. Take the sword back (Shift + right click) and read its tooltip at Smithing 99.
            context.runOnClient(mc -> mc.gui.screen().onClose());
            frames(context, "table_engraved", 20);
            context.getInput().holdKey(options -> options.keyShift);
            frames(context, "take_back", 6);
            context.getInput().pressKey(options -> options.keyUse);
            context.waitFor(mc -> mc.level.getBlockEntity(table) instanceof RunicTableBlockEntity t && !t.hasSword());
            frames(context, "take_back", 8);
            context.getInput().releaseKey(options -> options.keyShift);
            context.runOnClient(mc -> mc.gui.setScreen(new InventoryScreen(mc.player)));
            frames(context, "inventory", 6);
            hover(context, 1);
            frames(context, "tooltip_sword_smithing99", 70);
            hover(context, 0);
            frames(context, "tooltip_netherite_smithing99", 55);
            context.runOnClient(mc -> mc.gui.setScreen(null));
            printCooldowns(sp, "Smithing 99");
            // 8. Both swords held in first person, standing still, to check the engraved letters up close.
            context.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(0));
            frames(context, "hand_netherite", 70);
            context.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(1));
            frames(context, "hand_diamond", 50);
        }
    }

    // ------------------------------------------------------------------ steps

    /** Picks a rune and a place, traces the rune (with a wobble of {@code wobble} pixels) and waits for the result. */
    private void engrave(ClientGameTestContext context, int runeSlot, int position, double wobble, String name) {
        context.runOnClient(mc -> {
            set(mc.gui.screen(), "runeInvSlot", runeSlot);
            set(mc.gui.screen(), "position", position);
        });
        frames(context, "pick_" + name, 22);
        context.runOnClient(mc -> call(mc.gui.screen(), "startTracing"));
        frames(context, "trace_" + name, 18);
        trace(context, wobble, name);
        frames(context, "trace_done_" + name, 40);
        context.waitForScreen(RunicImbuementScreen.class);
        frames(context, "result_" + name, 50);
    }

    private void hover(ClientGameTestContext context, int hotbarSlot) {
        double[] at = context.computeOnClient(mc -> {
            AbstractContainerScreen<?> screen = (AbstractContainerScreen<?>) mc.gui.screen();
            int left = ((Number) get(screen, "leftPos")).intValue();
            int top = ((Number) get(screen, "topPos")).intValue();
            Slot slot = screen.getMenu().slots.get(36 + hotbarSlot);
            double scale = mc.getWindow().getScreenWidth() / (double) mc.getWindow().getGuiScaledWidth();
            return new double[]{(left + slot.x + 8) * scale, (top + slot.y + 8) * scale};
        });
        context.getInput().setCursorPos(at[0], at[1]);
    }

    private static void setLevel(ServerPlayer player, Skills skill, int level) {
        String uuid = player.getStringUUID();
        DatabaseManager.getInstance().ensurePlayerInitialized(uuid);
        DatabaseManager.getInstance().savePlayerSkill(uuid, skill.getId(), XPManager.getExperienceForLevel(level), level);
        AttributeManager.refreshAllAttributes(player);
        System.out.println("[rune-video] " + skill.getId() + " level now " + XPManager.getSkillLevel(uuid, skill));
    }

    private static int smithingXp(TestSingleplayerContext sp) {
        return sp.getServer().computeOnServer(server -> {
            var data = DatabaseManager.getInstance().getAllSkills(sp.getConnection().getServerPlayer().getStringUUID())
                    .get(Skills.SMITHING.getId());
            return data == null ? 0 : data.xp();
        });
    }

    private static String quality(TestSingleplayerContext sp, BlockPos table, int slot) {
        return sp.getServer().computeOnServer(server -> {
            if (!(sp.getConnection().getServerPlayer().level().getBlockEntity(table) instanceof RunicTableBlockEntity t)) return "?";
            return SwordRunes.slots(t.sword()).get(slot) + " " + SwordRunes.quality(t.sword(), slot);
        });
    }

    private static int runeCount(TestSingleplayerContext sp, RuneType type) {
        return sp.getServer().computeOnServer(server -> {
            ServerPlayer player = sp.getConnection().getServerPlayer();
            int total = 0;
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                if (ImbuementItems.runeOf(player.getInventory().getItem(i)) == type) total += player.getInventory().getItem(i).getCount();
            }
            return total;
        });
    }

    private static void printCooldowns(TestSingleplayerContext sp, String label) {
        String line = sp.getServer().computeOnServer(server -> {
            ServerPlayer player = sp.getConnection().getServerPlayer();
            int smithing = RunicImbuement.smithingLevel(player);
            ItemStack sword = player.getInventory().getItem(0);
            StringBuilder out = new StringBuilder();
            for (int i = 0; i < SwordRunes.MAX_SLOTS; i++) {
                RuneType type = SwordRunes.slots(sword).get(i);
                if (type == null) continue;
                out.append(type.id()).append('/').append(SwordRunes.quality(sword, i)).append('=')
                        .append(String.format(java.util.Locale.ROOT, "%.2f",
                                com.github.ob_yekt.simpleskills.imbuement.RunicTuning.current().cooldownSeconds(sword, i, smithing)))
                        .append("s ");
            }
            return out.toString();
        });
        System.out.println("[rune-video] cooldowns at " + label + ": " + line);
    }

    private static ItemStack rare(ItemStack stack) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putString("simpleskills_crafting_rarity", "transcendent"));
        return stack;
    }

    private void frames(ClientGameTestContext context, String name, int count) {
        for (int i = 0; i < count; i++) {
            context.waitTick();
            clock += 50L;
            RunicTime.override = clock;
            context.takeScreenshot(TestScreenshotOptions.of(String.format("f%05d_%s", frame++, name))
                    .disableCounterPrefix());
        }
    }

    /**
     * Moves the cursor along the rune's strokes with the mouse held, off the line by up to {@code wobble}
     * pixels (less at sharp corners, like a real hand slowing down). After a falter it grabs the glowing
     * point again and carries on, as a player would.
     */
    @SuppressWarnings("unchecked")
    private void trace(ClientGameTestContext context, double wobble, String name) {
        double[] info = context.computeOnClient(mc -> {
            Screen screen = mc.gui.screen();
            double left = ((Number) get(screen, "left")).doubleValue();
            double top = ((Number) get(screen, "top")).doubleValue();
            double fit = ((Number) get(screen, "fit")).doubleValue();
            double scale = mc.getWindow().getScreenWidth() / (double) mc.getWindow().getGuiScaledWidth();
            return new double[]{left, top, scale, fit, screen.width, screen.height};
        });
        List<double[]> strokes = context.computeOnClient(mc -> (List<double[]>) get(mc.gui.screen(), "strokes"));
        double cx = info[0] + 340 / 2.0;
        double cy = info[1] + 206 / 2.0;
        double scale = info[2], fit = info[3], w = info[4], h = info[5];
        double phase = 0.0;
        for (int s = 0; s < strokes.size(); s++) {
            double[] stroke = strokes.get(s);
            int n = stroke.length / 2;
            double[] corner = cornerEase(stroke);
            int from = 0;
            for (int attempt = 0; attempt < 8; attempt++) {
                if (screenState(context, "failedAt") > 0 || screenState(context, "strokeIndex") > s) break;
                moveTo(context, cx + stroke[from * 2], cy + stroke[from * 2 + 1], scale, fit, w, h);
                frames(context, "trace_" + name, 3);
                context.getInput().holdMouse(0);
                for (int i = from + 1; i < n; i++) {
                    int a = Math.max(0, i - 2), b = Math.min(n - 1, i + 2);
                    double tx = stroke[b * 2] - stroke[a * 2], ty = stroke[b * 2 + 1] - stroke[a * 2 + 1];
                    double tl = Math.max(0.001, Math.hypot(tx, ty));
                    phase += 0.55;
                    double ease = Math.min(1.0, Math.min(i - from, n - 1 - i) / 4.0) * corner[i];
                    double off = wobble * ease * Math.sin(phase);
                    moveTo(context, cx + stroke[i * 2] - ty / tl * off, cy + stroke[i * 2 + 1] + tx / tl * off, scale, fit, w, h);
                    if (i % 2 == 0) frames(context, "trace_" + name, 1);
                }
                frames(context, "trace_" + name, 2);
                context.getInput().releaseMouse(0);
                if (screenState(context, "strokeIndex") > s || screenState(context, "failedAt") > 0) break;
                // The magic faltered: pick it up again where the traced part ends.
                from = (int) Math.min(n - 1, Math.round(context.computeOnClient(mc ->
                        ((Number) get(mc.gui.screen(), "progress")).doubleValue()) / 2.0));
                frames(context, "trace_" + name, 6);
            }
            if (screenState(context, "failedAt") > 0) return;
        }
    }

    /** 1 on straight parts of a stroke, down to 0.15 near sharp corners. */
    private static double[] cornerEase(double[] stroke) {
        int n = stroke.length / 2;
        double[] turn = new double[n];
        for (int i = 0; i < n; i++) {
            int a = Math.max(0, i - 3), b = Math.min(n - 1, i + 3);
            double x0 = stroke[i * 2] - stroke[a * 2], y0 = stroke[i * 2 + 1] - stroke[a * 2 + 1];
            double x1 = stroke[b * 2] - stroke[i * 2], y1 = stroke[b * 2 + 1] - stroke[i * 2 + 1];
            double l0 = Math.hypot(x0, y0), l1 = Math.hypot(x1, y1);
            turn[i] = l0 < 0.01 || l1 < 0.01 ? 1.0 : (x0 * x1 + y0 * y1) / (l0 * l1);
        }
        double[] ease = new double[n];
        for (int i = 0; i < n; i++) {
            double worst = 1.0;
            for (int k = Math.max(0, i - 5); k <= Math.min(n - 1, i + 5); k++) worst = Math.min(worst, turn[k]);
            ease[i] = Math.max(0.15, Math.pow((worst + 1.0) / 2.0, 2.0));
        }
        return ease;
    }

    private void moveTo(ClientGameTestContext context, double x, double y, double scale, double fit, double w, double h) {
        double sx = w / 2.0 + (x - w / 2.0) * fit;
        double sy = h / 2.0 + (y - h / 2.0) * fit;
        context.getInput().setCursorPos(sx * scale, sy * scale);
    }

    private static long screenState(ClientGameTestContext context, String name) {
        return context.computeOnClient(mc -> {
            if (!(mc.gui.screen() instanceof com.github.ob_yekt.simpleskills.imbuement.RunicImbuementScreen)
                    && mc.gui.screen() != null) {
                try {
                    return ((Number) get(mc.gui.screen(), name)).longValue();
                } catch (RuntimeException e) {
                    return 0L;
                }
            }
            // Back at the table: the tracing is over (finished or failed).
            return "strokeIndex".equals(name) ? Long.MAX_VALUE : 0L;
        });
    }

    // ------------------------------------------------------------------ reflection

    private static Field field(Object target, String name) throws NoSuchFieldException {
        Class<?> type = target.getClass();
        while (type != null) {
            try {
                Field f = type.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException e) {
                type = type.getSuperclass();
            }
        }
        throw new NoSuchFieldException(name);
    }

    private static Object get(Object target, String name) {
        try {
            return field(target, name).get(target);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    private static void set(Object target, String name, int value) {
        try {
            field(target, name).setInt(target, value);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    private static void setBoolean(Object target, String name, boolean value) {
        try {
            field(target, name).setBoolean(target, value);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    private static void call(Object target, String name) {
        try {
            Method m = target.getClass().getDeclaredMethod(name);
            m.setAccessible(true);
            m.invoke(target);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }
}
