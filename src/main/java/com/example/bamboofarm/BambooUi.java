package com.example.bamboofarm;

import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;

/**
 * แผงข้อมูลแบบ HUD (วาดทับหน้าจอเกม ไม่ใช่หน้าต่าง จึงไม่เบลอและเดิน/ทำอย่างอื่นได้ตามปกติ)
 *   M = แสดง/ซ่อนแผง
 *   Z = มาร์ค 1,  X = มาร์ค 2,  C = เปิด/ปิดวิ่งปลูก   (เปลี่ยนปุ่มได้ที่ Controls)
 */
public final class BambooUi {
    private BambooUi() {}

    private static KeyMapping openKey;
    private static KeyMapping markAKey;
    private static KeyMapping markBKey;
    private static KeyMapping toggleKey;

    private static boolean visible = false;

    private static KeyMapping register(String name, int key, KeyMapping.Category category) {
        return KeyMappingHelper.registerKeyMapping(
                new KeyMapping(name, InputConstants.Type.KEYBOARD, key, category));
    }

    public static void init() {
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath(BambooFarmClient.MOD_ID, "main"));

        openKey = register("key.bamboofarm.open_ui", InputConstants.KEY_M, category);
        markAKey = register("key.bamboofarm.mark_a", InputConstants.KEY_Z, category);
        markBKey = register("key.bamboofarm.mark_b", InputConstants.KEY_X, category);
        toggleKey = register("key.bamboofarm.toggle", InputConstants.KEY_C, category);

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openKey.consumeClick()) visible = !visible;
            while (markAKey.consumeClick()) markA();
            while (markBKey.consumeClick()) markB();
            while (toggleKey.consumeClick()) toggle();
        });

        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath(BambooFarmClient.MOD_ID, "panel"),
                BambooUi::render);
    }

    private static void render(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        if (!visible) return;

        Font font = Minecraft.getInstance().font;
        final int x = 6, y = 6, w = 150, pad = 5;
        final int line = font.lineHeight + 3;
        final int barH = 14;
        final int h = pad + line + line * 2 + 4 + barH + pad;

        // พื้นโปร่งแสง + กรอบบางๆ (ไม่มีพื้นหลังเบลอ)
        g.fill(x, y, x + w, y + h, 0x80000000);
        g.outline(x, y, w, h, 0xA0FFFFFF);

        int ty = y + pad;
        g.text(font, "Bamboo Farm  [" + keyName(openKey) + "]", x + pad, ty, 0xFFFFFFFF, true);
        ty += line;
        g.text(font, "[" + keyName(markAKey) + "] มาร์ค 1: " + fmt(SurveyWand.a), x + pad, ty, 0xFFDDDDDD, true);
        ty += line;
        g.text(font, "[" + keyName(markBKey) + "] มาร์ค 2: " + fmt(SurveyWand.b), x + pad, ty, 0xFFDDDDDD, true);
        ty += line + 4;

        // แถบสถานะ เปิด = เขียว, ปิด = แดง
        boolean on = BambooPlanter.active;
        g.fill(x + pad, ty, x + w - pad, ty + barH, on ? 0xFF2E9E2E : 0xFFC02828);
        g.outline(x + pad, ty, w - pad * 2, barH, 0xFF000000);
        String label = "[" + keyName(toggleKey) + "] " + (on ? "เปิด" : "ปิด");
        g.text(font, label,
                x + (w - font.width(label)) / 2,
                ty + (barH - font.lineHeight) / 2 + 1,
                0xFFFFFFFF, true);
    }

    private static String keyName(KeyMapping key) {
        return key.getTranslatedKeyMessage().getString();
    }

    private static String fmt(BlockPos p) {
        return p == null ? "-" : p.getX() + " " + p.getY() + " " + p.getZ();
    }

    private static LocalPlayer player() {
        return Minecraft.getInstance().player;
    }

    private static BlockPos here(LocalPlayer p) {
        return BlockPos.containing(p.getX(), p.getY(), p.getZ());
    }

    public static void markA() {
        LocalPlayer p = player();
        if (p != null) SurveyWand.setCorner(p, true, here(p));
    }

    public static void markB() {
        LocalPlayer p = player();
        if (p != null) SurveyWand.setCorner(p, false, here(p));
    }

    public static void toggle() {
        LocalPlayer p = player();
        if (p != null) SurveyWand.setActive(p, !BambooPlanter.active);
    }
}
