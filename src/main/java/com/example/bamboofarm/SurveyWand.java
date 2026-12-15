package com.example.bamboofarm;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

/**
 * เก็บมุม A/B ของผู้เล่น (ฝั่ง client มีผู้เล่นคนเดียว จึงเก็บเป็นตัวแปร static)
 * stick: คลิกขวา = เลือกมุม A/B, Shift+คลิกขวา = เริ่ม/หยุดเดินปลูก
 */
public final class SurveyWand {
    public static BlockPos a;
    public static BlockPos b;
    public static ResourceKey<Level> dimension;

    private SurveyWand() {}

    public static void msg(LocalPlayer p, String text) {
        p.sendSystemMessage(Component.literal(text));
    }

    public static void setCorner(LocalPlayer p, boolean isA, BlockPos pos) {
        ResourceKey<Level> dim = p.level().dimension();
        if (dimension != null && !dimension.equals(dim)) {
            a = null;
            b = null;
        }
        dimension = dim;
        if (BambooPlanter.active) BambooPlanter.stop(p, false);

        if (isA) a = pos; else b = pos;

        String msg = "ตั้งมุม " + (isA ? "A" : "B") + ": " + pos.getX() + ", " + pos.getY() + ", " + pos.getZ();
        if (a != null && b != null) {
            msg += " | พื้นที่ " + BambooPlanter.areaOf(a, b) + " ช่อง (พิมพ์ /plant start เพื่อเริ่มเดินปลูก)";
        }
        msg(p, msg);
    }

    public static void setActive(LocalPlayer p, boolean on) {
        if (!on) {
            boolean was = BambooPlanter.active;
            BambooPlanter.stop(p, false);
            msg(p, was ? "หยุดเดินปลูกแล้ว" : "ยังไม่ได้เริ่มเดินปลูก");
            return;
        }
        if (a == null || b == null) {
            msg(p, "ยังตั้งมุมไม่ครบ ใช้ /set a และ /set b ก่อน");
            return;
        }
        if (!p.level().dimension().equals(dimension)) {
            msg(p, "พื้นที่นี้อยู่คนละมิติกับที่คุณยืนอยู่");
            return;
        }
        BambooPlanter.start(p);
    }

    /** stick: ทางเลือกเสริม (ทำงานเฉพาะฝั่ง client) */
    public static InteractionResult onUseBlock(Player player, Level level,
                                               InteractionHand hand, BlockHitResult hit) {
        if (!(player instanceof LocalPlayer lp)) return InteractionResult.PASS;
        if (hand != InteractionHand.MAIN_HAND || player.getItemInHand(hand).getItem() != Items.STICK) {
            return InteractionResult.PASS;
        }

        if (lp.isShiftKeyDown()) {
            setActive(lp, !BambooPlanter.active);
            return InteractionResult.SUCCESS;
        }

        boolean isA = (a == null || b != null);
        if (isA) b = null;
        setCorner(lp, isA, hit.getBlockPos());
        return InteractionResult.SUCCESS;
    }
}
