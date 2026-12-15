package com.example.bamboofarm;

import java.util.ArrayList;
import java.util.List;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * ไฮไลต์สีฟ้าบนพื้นช่องที่ "ต้องปลูก" ในพื้นที่ที่มาร์คไว้
 * ช่องไหนปลูกไผ่แล้วจะหายไฮไลต์เอง (เช็กสถานะบล็อกจริงทุกๆ ไม่กี่ tick)
 */
public final class BambooHighlight {
    private BambooHighlight() {}

    private static final int COLOR = 0x602F80FF;   // ARGB: ฟ้าโปร่งแสง
    private static final int RADIUS = 48;          // แสดงเฉพาะรอบตัวผู้เล่น (กันกระตุกเวลาพื้นที่ใหญ่)
    private static final int REFRESH_TICKS = 5;

    private static List<AABB> boxes = List.of();
    private static int timer;

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(BambooHighlight::tick);
        LevelExtractionEvents.END_EXTRACTION.register(context -> draw());
    }

    private static void draw() {
        if (boxes.isEmpty()) return;
        GizmoStyle style = GizmoStyle.fill(COLOR);
        for (AABB box : boxes) {
            Gizmos.cuboid(box, style);
        }
    }

    private static void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        ClientLevel level = mc.level;
        BlockPos a = SurveyWand.a, b = SurveyWand.b;
        if (p == null || level == null || a == null || b == null
                || !level.dimension().equals(SurveyWand.dimension)) {
            boxes = List.of();
            return;
        }
        if (--timer > 0) return;
        timer = REFRESH_TICKS;

        int minX = Math.max(Math.min(a.getX(), b.getX()), p.getBlockX() - RADIUS);
        int maxX = Math.min(Math.max(a.getX(), b.getX()), p.getBlockX() + RADIUS);
        int minZ = Math.max(Math.min(a.getZ(), b.getZ()), p.getBlockZ() - RADIUS);
        int maxZ = Math.min(Math.max(a.getZ(), b.getZ()), p.getBlockZ() + RADIUS);
        int refY = (a.getY() + b.getY()) / 2;

        List<AABB> out = new ArrayList<>();
        for (int z = minZ; z <= maxZ; z++) {
            int runStart = 0;
            int runY = 0;
            boolean inRun = false;
            for (int x = minX; x <= maxX + 1; x++) {
                int y = (x <= maxX) ? plantY(level, x, z, refY) : Integer.MIN_VALUE;
                boolean has = y != Integer.MIN_VALUE;

                if (inRun && (!has || y != runY)) {
                    out.add(slab(runStart, runY, z, x));   // จบแถวติดกัน -> รวมเป็นกล่องเดียว
                    inRun = false;
                }
                if (has && !inRun) {
                    inRun = true;
                    runStart = x;
                    runY = y;
                }
            }
        }
        boxes = out;
    }

    /** แผ่นบางๆ วางบนผิวพื้นของช่อง x0..x1 (รวมหลายช่องติดกัน) */
    private static AABB slab(int x0, int y, int z, int x1) {
        return new AABB(x0, y + 0.01, z, x1, y + 0.04, z + 1);
    }

    /** y ของช่องที่ปลูกได้และยังไม่ได้ปลูก; ไม่ใช่ = Integer.MIN_VALUE */
    private static int plantY(ClientLevel level, int x, int z, int refY) {
        int[] offsets = {0, 1, -1, 2, -2};
        for (int dy : offsets) {
            BlockPos pos = new BlockPos(x, refY + dy, z);
            BlockState st = level.getBlockState(pos);
            if (st.is(Blocks.BAMBOO) || st.is(Blocks.BAMBOO_SAPLING)) return Integer.MIN_VALUE; // ปลูกแล้ว
            if (st.canBeReplaced()
                    && level.getBlockState(pos.below()).is(BlockTags.SUPPORTS_BAMBOO)) {
                return pos.getY();
            }
        }
        return Integer.MIN_VALUE;
    }
}
