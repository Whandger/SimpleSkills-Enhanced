package com.github.ob_yekt.simpleskills.gametest;

import com.github.ob_yekt.simpleskills.imbuement.ImbuementItems;
import com.github.ob_yekt.simpleskills.imbuement.RuneType;
import com.github.ob_yekt.simpleskills.imbuement.RunicActionPayload;
import com.github.ob_yekt.simpleskills.imbuement.RunicImbuement;
import com.github.ob_yekt.simpleskills.imbuement.RunicImbuementScreen;
import com.github.ob_yekt.simpleskills.imbuement.RunicTime;
import com.github.ob_yekt.simpleskills.imbuement.SwordRunes;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;

/**
 * Not a real test: plays the Runic Imbuement in a real client and saves one frame per tick, which the
 * recording workflow turns into a video. The rune visuals run on {@link RunicTime}, advanced by exactly
 * 50 ms per frame, so the video plays at real speed whatever the machine's speed.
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
            // The netherite sword asks for Slaying 35 before its runes can be used.
            sp.getServer().runCommand("simpleskills setlevel Player0 slaying 99");
            sp.getServer().runCommand("simpleskills setlevel Player0 SLAYING 99");
            sp.getConnection().waitForChunksRender();
            RunicTime.override = clock;

            // The sword with five runes in the main hand, a second sword and a rune for the table.
            sp.getServer().runOnServer(server -> {
                ServerPlayer player = sp.getConnection().getServerPlayer();
                ItemStack sword = rare(new ItemStack(Items.NETHERITE_SWORD));
                SwordRunes.engrave(sword, 0, RuneType.INFERNO_SLASH);
                SwordRunes.engrave(sword, 1, RuneType.ICE_LANCE);
                SwordRunes.engrave(sword, 2, RuneType.STORM_DASH);
                SwordRunes.engrave(sword, 3, RuneType.RADIANT_JUDGMENT);
                SwordRunes.engrave(sword, 4, RuneType.ENTANGLE);
                player.getInventory().setItem(0, sword);
                ItemStack second = rare(new ItemStack(Items.DIAMOND_SWORD));
                SwordRunes.engrave(second, 0, RuneType.INFERNO_SLASH);
                SwordRunes.engrave(second, 1, RuneType.ICE_LANCE);
                player.getInventory().setItem(1, second);
                player.getInventory().setItem(2, new ItemStack(ImbuementItems.rune(RuneType.STORM_DASH), 3));
                player.getInventory().setItem(3, new ItemStack(Items.LAPIS_LAZULI, 64));
                RunicImbuement.sendState(player, null);
            });
            sp.getConnection().waitForClientboundPackets();
            context.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(0));
            context.getInput().pressKey(InputConstants.getKey("key.keyboard.f1")); // hide the HUD for clean frames

            // 0. Showcase like the reference GIF: the same sword, large, floating in front of a night sky.
            String data = sp.getServer().computeOnServer(server ->
                    sp.getConnection().getServerPlayer().getMainHandItem().get(DataComponents.CUSTOM_DATA).copyTag().toString());
            sp.getServer().runCommand("time set 18000");
            BlockPos eye = context.computeOnClient(mc -> BlockPos.containing(mc.player.getEyePosition()));
            sp.getServer().runCommand(("summon minecraft:item_display %d.5 %d.0 %d.5 {billboard:\"center\",brightness:{sky:15,block:15},"
                    + "item:{id:\"minecraft:netherite_sword\",count:1,components:{\"minecraft:custom_data\":%s}},"
                    + "transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],scale:[2.2f,2.2f,2.2f]}}")
                    .formatted(eye.getX(), eye.getY() + 3, eye.getZ() + 2, data));
            context.getInput().lookAt(0.0F, -56.0F);
            frames(context, "showcase", 80);
            for (int i = 0; i < 5; i++) {
                context.getInput().pressKey(options -> options.keyUse);
                frames(context, "showcase_activate", 26);
                context.runOnClient(mc -> ClientPlayNetworking.send(new RunicActionPayload(RunicActionPayload.CYCLE, 0, 0, 0)));
                frames(context, "showcase_activate", 2);
            }
            frames(context, "showcase", 20);
            sp.getServer().runCommand("kill @e[type=minecraft:item_display]");
            sp.getServer().runCommand("time set 6000");

            // 1. First person: all five runes lit, with their element's life around them.
            context.getInput().lookAt(90.0F, 25.0F);
            frames(context, "hand", 50);

            // 2. Third person, front: the whole sword.
            context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
            frames(context, "third", 40);
            context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));

            // 3. Activation of each rune in turn (right click), cycling with the rune key.
            context.getInput().lookAt(90.0F, -10.0F);
            for (int i = 0; i < 2; i++) {
                context.getInput().pressKey(options -> options.keyUse);
                frames(context, "activate", 28);
                context.runOnClient(mc -> ClientPlayNetworking.send(new RunicActionPayload(RunicActionPayload.CYCLE, 0, 0, 0)));
                frames(context, "activate", 4);
            }

            // 4. The Rune Table: open it, pick the second sword, the lightning rune and the third place.
            BlockPos table = context.computeOnClient(mc -> BlockPos.containing(mc.player.position()).east(2));
            sp.getServer().runCommand("setblock %d %d %d simpleskills:runic_table".formatted(table.getX(), table.getY(), table.getZ()));
            context.waitFor(mc -> !mc.level.getBlockState(table).isAir());
            context.getInput().lookAt(table);
            frames(context, "table_world", 10);
            context.getInput().pressKey(InputConstants.getKey("key.keyboard.f1")); // HUD back for the screens
            context.getInput().pressKey(options -> options.keyUse);
            context.waitForScreen(RunicImbuementScreen.class);
            frames(context, "table", 15);
            context.runOnClient(mc -> {
                Screen screen = mc.gui.screen();
                set(screen, "swordSlot", 1);
                set(screen, "runeInvSlot", 2);
                set(screen, "position", 2);
            });
            frames(context, "table", 30);

            // 5. The minigame: trace the rune along its path with the mouse held down.
            context.runOnClient(mc -> call(mc.gui.screen(), "startTracing"));
            frames(context, "trace", 15);
            trace(context);
            frames(context, "trace_done", 40);
            frames(context, "table_after", 30);
        }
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

    @SuppressWarnings("unchecked")
    private void trace(ClientGameTestContext context) {
        double[] info = context.computeOnClient(mc -> {
            Screen screen = mc.gui.screen();
            double left = ((Number) get(screen, "left")).doubleValue();
            double top = ((Number) get(screen, "top")).doubleValue();
            double scale = mc.getWindow().getScreenWidth() / (double) mc.getWindow().getGuiScaledWidth();
            return new double[]{left, top, scale};
        });
        List<double[]> strokes = context.computeOnClient(mc -> (List<double[]>) get(mc.gui.screen(), "strokes"));
        double cx = info[0] + 340 / 2.0;
        double cy = info[1] + 206 / 2.0;
        double scale = info[2];
        for (double[] stroke : strokes) {
            context.getInput().setCursorPos((cx + stroke[0]) * scale, (cy + stroke[1]) * scale);
            frames(context, "trace", 3);
            context.getInput().holdMouse(0);
            for (int i = 2; i < stroke.length; i += 2) {
                context.getInput().setCursorPos((cx + stroke[i]) * scale, (cy + stroke[i + 1]) * scale);
                if ((i / 2) % 2 == 0) frames(context, "trace", 1);
            }
            frames(context, "trace", 2);
            context.getInput().releaseMouse(0);
        }
    }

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
