package com.example.bamboofarm;

import com.mojang.brigadier.CommandDispatcher;

import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;

/**
 * คำสั่งฝั่ง client (ไม่ส่งไปเซิร์ฟเวอร์)
 * /set a        จำตำแหน่งที่ยืนอยู่เป็นมุม A
 * /set b        จำตำแหน่งที่ยืนอยู่เป็นมุม B
 * /plant start  เริ่มเดินปลูกไผ่ไล่ทั้งพื้นที่ A-B
 * /plant stop   หยุด
 */
public final class BambooCommands {
    private BambooCommands() {}

    public static void register(CommandDispatcher<FabricClientCommandSource> dispatcher) {
        dispatcher.register(ClientCommands.literal("set")
                .then(ClientCommands.literal("a").executes(c -> corner(c.getSource(), true)))
                .then(ClientCommands.literal("b").executes(c -> corner(c.getSource(), false))));

        dispatcher.register(ClientCommands.literal("plant")
                .then(ClientCommands.literal("start").executes(c -> toggle(c.getSource(), true)))
                .then(ClientCommands.literal("stop").executes(c -> toggle(c.getSource(), false))));
    }

    private static int corner(FabricClientCommandSource src, boolean isA) {
        LocalPlayer p = src.getPlayer();
        BlockPos pos = BlockPos.containing(p.getX(), p.getY(), p.getZ());
        SurveyWand.setCorner(p, isA, pos);
        return 1;
    }

    private static int toggle(FabricClientCommandSource src, boolean on) {
        SurveyWand.setActive(src.getPlayer(), on);
        return 1;
    }
}
