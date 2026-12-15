package com.example.bamboofarm;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * ระบบปลูกแบบเดิม (เวอร์ชัน _1): เดินตามช่องทีละช่องแบบงูเลื้อย เล็งด้วยการหันที่ค่อยๆ เร่ง/ผ่อน
 * เดินเข้าใกล้ช่องจนห่างราว 1 บล็อกแล้วกดคลิกขวาเมื่อเคอร์เซอร์ของเกมชี้ตรงช่องที่จะปลูก
 * (ถ้าเคอร์เซอร์ไม่ตรงนานเกินไปจะสั่งวางตรงๆ เป็นทางสำรอง)
 * เพิ่มตัวแปร progress / areaA / areaB ให้หลอด % ในแผง UI อ่านไปแสดง
 */
public final class BambooPlanter {
    private BambooPlanter() {}

    public static boolean active;

    /** ความคืบหน้า 0..1 ให้ BambooProgress ใช้วาดหลอด % */
    public static float progress;
    public static BlockPos areaA;
    public static BlockPos areaB;

    // การหันมุมมอง
    private static final float YAW_GAIN = 0.28f;
    private static final float YAW_MAX = 12.0f;
    private static final float YAW_ACCEL = 2.5f;
    private static final float PITCH_GAIN = 0.22f;
    private static final float PITCH_MAX = 6.0f;
    private static final float PITCH_ACCEL = 1.2f;

    private static final double WALK_STOP_DIST = 0.9;   // ใกล้ช่องกว่านี้แล้วหยุดเดิน
    private static final double PLACE_MAX_DIST = 1.15;  // ไกลกว่านี้ไม่คลิกปลูก
    private static final int MISS_TICKS_FALLBACK = 6;   // เคอร์เซอร์ไม่ตรงกี่ tick ถึงสั่งวางตรงๆ
    private static final int STUCK_TICKS = 40;
    private static final int TARGET_TIMEOUT = 240;      // ช่องเดียวใช้เวลาเกินนี้ให้ข้าม (แล้วกลับมาปลูกใหม่ทีหลัง)
    private static final int MAX_PASSES = 2;            // วนตรวจช่องตกค้างได้กี่รอบ

    // เดินชนของ: STUCK_TICKS (40 tick = 2 วินาที) แล้วก้าวหลบข้าง จากนั้นเดินหน้าต่อ
    private static final int DODGE_SIDE_TICKS = 7;      // ก้าวหลบข้างกี่ tick (~1.5 บล็อก)
    private static final int DODGE_FORWARD_TICKS = 16;  // แล้วเดินหน้าต่ออีกกี่ tick
    private static final int MAX_DODGES = 3;            // หลบกี่ครั้งต่อช่องก่อนยอมข้ามไปก่อน

    // วิธีเลือกช่อง: false = เดินปลูกตามลำดับแถวเหมือนเดิม (ค่าตั้งต้น), true = เลือกช่องที่ใกล้ตัวที่สุดก่อน
    private static final boolean NEAREST_FIRST = false;
    private static final int RETRY_AFTER_CELLS = 4;    // (โหมดตามแถว) เดินเลยช่องที่พลาดไปกี่ช่องก่อนย้อนกลับมาปลูกใหม่

    // ช่องที่ปลูกพลาดจะพักไว้ก่อนแล้วกลับมาลองใหม่
    private static final int MAX_RETRIES = 3;          // ลองกี่ครั้งต่อช่อง
    private static final int BLOCK_TICKS = 200;        // พักช่องที่ปลูกพลาดไว้กี่ tick (200 = 10 วินาที) ก่อนกลับมา
    private static final double NEAR_RADIUS = 10.0;    // หาช่องใกล้ตัวในรัศมีนี้ก่อน

    private static final List<BlockPos> path = new ArrayList<>();
    private static int cursor;         // (โหมดตามแถว) ช่องถัดไปตามลำดับแถว
    private static int current = -1;   // (โหมดใกล้สุดก่อน) ช่องที่กำลังทำอยู่ (index ใน path)
    private static boolean lastRetry;
    private static final List<Integer> missed = new ArrayList<>();
    private static int pass;
    private static int stuck;
    private static int cursorTicks;
    private static int missTicks;
    private static float yawVel;
    private static float pitchVel;
    private static int lastWork;
    private static Vec3 lastPos;

    // หลบสิ่งกีดขวาง
    private static int dodgeTicks;
    private static int dodgeDir;       // +1 = ก้าวไปซ้าย, -1 = ไปขวา
    private static int dodgeCount;

    // ช่องที่ปลูกพลาด: นับครั้งที่ลอง และเวลาที่พักไว้ถึง (นับเป็น t)
    private static int[] tries;
    private static int[] blockedUntil;

    // เติมไผ่เมื่อไผ่ใน hotbar หมด: เปิดหน้าต่างกระเป๋า Shift+คลิกซ้ายดึงไผ่ลง hotbar จนเต็ม แล้วปิดหน้าต่าง
    private static final int RESTOCK_OPEN_WAIT = 8;    // รอหลังเปิดหน้าต่าง (tick)
    private static final int RESTOCK_CLICK_WAIT = 3;   // รอระหว่างคลิกแต่ละครั้ง (tick) + สุ่มเพิ่ม 0-2
    private static final int RESTOCK_MAX_CLICKS = 12;
    private static int restockPhase;       // 0 = ไม่ได้เติม, 1 = กำลังคลิกดึงไผ่, 2 = รอปิดหน้าต่าง
    private static int restockWait;
    private static int restockClicks;
    private static int restockFails;
    private static int restockCooldown;
    private static boolean noBambooNotified;

    // ใช้คำนวณความคืบหน้า
    private static boolean[] eligible;
    private static int eligibleCount;
    private static int t;

    public static int areaOf(BlockPos a, BlockPos b) {
        return (Math.abs(a.getX() - b.getX()) + 1) * (Math.abs(a.getZ() - b.getZ()) + 1);
    }

    public static void start(LocalPlayer p) {
        if (active) {
            // กำลังปลูกอยู่ (เช่น รอไผ่) แล้วสั่ง start อีก = ปลูกต่อ ไม่ต้องเริ่มใหม่
            noBambooNotified = false;
            restockFails = 0;
            restockPhase = 0;
            restockCooldown = 0;
            SurveyWand.msg(p, "ปลูกต่อ");
            return;
        }
        BlockPos a = SurveyWand.a, b = SurveyWand.b;
        int minX = Math.min(a.getX(), b.getX()), maxX = Math.max(a.getX(), b.getX());
        int minZ = Math.min(a.getZ(), b.getZ()), maxZ = Math.max(a.getZ(), b.getZ());

        boolean startMaxZ = p.getZ() > (minZ + maxZ + 1) / 2.0;
        boolean xPositive = !(p.getX() > (minX + maxX + 1) / 2.0);

        path.clear();
        for (int zi = 0; zi <= maxZ - minZ; zi++) {
            int z = startMaxZ ? maxZ - zi : minZ + zi;
            for (int xi = 0; xi <= maxX - minX; xi++) {
                int x = xPositive ? minX + xi : maxX - xi;
                path.add(new BlockPos(x, 0, z));
            }
            xPositive = !xPositive;
        }

        cursor = 0;
        current = -1;
        pass = 0;
        lastWork = -1;
        lastRetry = false;
        missed.clear();
        yawVel = 0.0f;
        pitchVel = 0.0f;
        dodgeTicks = 0;
        dodgeCount = 0;
        tries = new int[path.size()];
        blockedUntil = new int[path.size()];
        restockCooldown = 0;
        restockFails = 0;
        restockPhase = 0;
        noBambooNotified = false;
        resetMotion();

        // เตรียมคำนวณความคืบหน้า: นับเฉพาะช่องที่ปลูกได้ (หรือปลูกแล้ว)
        areaA = a;
        areaB = b;
        progress = 0.0f;
        t = 0;
        ClientLevel lvl = Minecraft.getInstance().level;
        int startY = p.blockPosition().getY();
        eligible = new boolean[path.size()];
        eligibleCount = 0;
        for (int i = 0; i < path.size(); i++) {
            BlockPos c = path.get(i);
            boolean ok = lvl == null || !lvl.hasChunkAt(c)
                    || isPlanted(lvl, c.getX(), c.getZ(), startY)
                    || findPlantPos(lvl, c.getX(), c.getZ(), startY) != null;
            eligible[i] = ok;
            if (ok) eligibleCount++;
        }

        active = true;
        SurveyWand.msg(p, "เริ่มวิ่งปลูก " + path.size() + " ช่อง (/plant stop เพื่อหยุด) ถือไผ่ไว้ใน hotbar");
    }

    public static void stop(LocalPlayer p, boolean announce) {
        active = false;
        releaseKeys(Minecraft.getInstance());
        if (announce) {
            // ปลูกครบแล้ว: หลอดเต็ม 100% และล้างมาร์ค ไฮไลต์สีฟ้าจะได้ไม่กลับมาเมื่อขุดไผ่ไปเก็บ
            progress = 1.0f;
            SurveyWand.a = null;
            SurveyWand.b = null;
            if (p != null) SurveyWand.msg(p, "ปลูกครบแล้ว (ล้างมาร์คแล้ว)");
        }
    }

    private static void releaseKeys(Minecraft mc) {
        mc.options.keyUp.setDown(false);
        mc.options.keyLeft.setDown(false);
        mc.options.keyRight.setDown(false);
        mc.options.keySprint.setDown(false);
        mc.options.keyJump.setDown(false);
        mc.options.keyUse.setDown(false);
    }

    private static void resetMotion() {
        stuck = 0;
        lastPos = null;
    }

    public static void tick(Minecraft mc) {
        if (!active) return;

        LocalPlayer p = mc.player;
        ClientLevel level = mc.level;
        if (p == null || level == null || mc.gameMode == null
                || !level.dimension().equals(SurveyWand.dimension)) {
            active = false;
            releaseKeys(mc);
            return;
        }
        // กำลังเติมไผ่ (หน้าต่างกระเป๋าเปิดอยู่เพราะม็อดเปิดเอง)
        if (restockPhase != 0) {
            runRestock(mc, p);
            return;
        }

        // เปิดเมนูอยู่ (เมาส์ไม่ได้ถูกล็อกในเกม) -> พัก
        if (!mc.mouseHandler.isMouseGrabbed()) {
            releaseKeys(mc);
            yawVel = 0.0f;
            pitchVel = 0.0f;
            return;
        }
        if (!selectBamboo(p)) {
            // ไผ่ใน hotbar หมด: หยุดเดิน แล้วเปิดกระเป๋าดึงไผ่ลงมาเหมือนผู้เล่นทำเอง
            releaseKeys(mc);
            yawVel = 0.0f;
            pitchVel = 0.0f;
            if (restockCooldown > 0) {
                restockCooldown--;
                return;
            }
            if (restockFails < 3 && hasBambooInMain(p) && mc.gui.screen() == null) {
                beginRestock(mc, p);
                return;
            }
            if (!noBambooNotified) {
                noBambooNotified = true;
                SurveyWand.msg(p, "ไผ่หมด รออยู่ ใส่ไผ่เพิ่มแล้วจะปลูกต่อเอง (/plant stop เพื่อหยุด)");
            }
            return;
        }
        noBambooNotified = false;
        restockFails = 0;

        if (++t == 1 || t % 10 == 0) updateProgress(level, p.blockPosition().getY());
        int refY = p.blockPosition().getY();

        // เลือกช่องที่จะปลูก
        BlockPos target = null;
        int work = -1;
        boolean retry = false;
        if (NEAREST_FIRST) {
            // ทำช่องเดิมให้เสร็จก่อน ถ้าไม่มีให้เลือกช่องที่ "ใกล้ตัวที่สุด"
            if (current >= 0) {
                BlockPos c = path.get(current);
                if (!level.hasChunkAt(c)) {
                    releaseKeys(mc);
                    return;
                }
                target = findPlantPos(level, c.getX(), c.getZ(), refY);
                if (target == null) current = -1;   // ปลูกแล้ว (หรือปลูกไม่ได้แล้ว)
            }
            if (current < 0) {
                current = pickNearest(level, p, refY);
                if (current >= 0) {
                    BlockPos c = path.get(current);
                    target = findPlantPos(level, c.getX(), c.getZ(), refY);
                }
            }
            work = current;
        } else {
            // ตามลำดับแถวเหมือนเดิม: ช่องที่เคยพลาดและถึงเวลาย้อนกลับไปปลูกใหม่ก่อน ไม่งั้นช่องถัดไปตามเส้นทาง
            int r = pickRetry(level, refY);
            if (r >= 0) {
                BlockPos cell = path.get(r);
                target = findPlantPos(level, cell.getX(), cell.getZ(), refY);
                if (target != null) {
                    work = r;
                    retry = true;
                }
            }
            if (target == null) {
                while (cursor < path.size()) {
                    BlockPos cell = path.get(cursor);
                    if (!level.hasChunkAt(cell)) {
                        releaseKeys(mc);
                        return;
                    }
                    target = findPlantPos(level, cell.getX(), cell.getZ(), refY);
                    if (target != null) break;
                    cursor++;
                }
                work = cursor;
            }
        }
        if (target == null) {
            // ไม่เหลือช่องให้เลือกแล้ว: ตรวจซ้ำหาช่องตกค้างที่เคยลองจนครบครั้ง
            if (pass < MAX_PASSES && anyLeft(level, p)) {
                pass++;
                cursor = 0;
                current = -1;
                missed.clear();
                Arrays.fill(tries, 0);
                Arrays.fill(blockedUntil, 0);
                resetMotion();
                return;
            }
            stop(p, true);
            return;
        }

        if (work != lastWork || retry != lastRetry) {
            lastWork = work;
            lastRetry = retry;
            cursorTicks = 0;
            missTicks = 0;
            dodgeCount = 0;
            dodgeTicks = 0;
        }
        if (++cursorTicks > TARGET_TIMEOUT) {
            giveUp(work, retry);   // ปลูกไม่สำเร็จ: ข้ามไปก่อน แล้วกลับมาปลูกใหม่ทีหลัง
            releaseKeys(mc);
            return;
        }

        // เล็งไปที่ช่อง
        Vec3 aim = aimPoint(level, target);
        Vec3 eye = p.getEyePosition();
        double dx = aim.x - eye.x;
        double dy = aim.y - eye.y;
        double dz = aim.z - eye.z;
        double horiz = Math.sqrt(dx * dx + dz * dz);
        float yaw = horiz < 0.4 ? p.getYRot() : (float) (Mth.atan2(dz, dx) * 180.0 / Math.PI) - 90.0f;
        float pitch = (float) (-(Mth.atan2(dy, horiz) * 180.0 / Math.PI));
        turn(p, yaw, pitch);

        float yawErr = Math.abs(Mth.wrapDegrees(yaw - p.getYRot()));
        float pitchErr = Math.abs(pitch - p.getXRot());

        // เดินเข้าหาช่อง
        boolean walking = horiz > WALK_STOP_DIST;
        boolean forward = walking && yawErr < 50.0f;

        if (dodgeTicks > 0) {
            // กำลังหลบสิ่งกีดขวาง: ก้าวหลบข้างก่อน แล้วเดินหน้าต่อไปหาช่อง
            dodgeTicks--;
            boolean sidePhase = dodgeTicks >= DODGE_FORWARD_TICKS;
            mc.options.keyUp.setDown(!sidePhase && walking);
            mc.options.keyLeft.setDown(sidePhase && dodgeDir > 0);
            mc.options.keyRight.setDown(sidePhase && dodgeDir < 0);
            mc.options.keySprint.setDown(false);
            mc.options.keyJump.setDown(p.horizontalCollision && p.onGround());
            resetMotion();
        } else {
            mc.options.keyLeft.setDown(false);
            mc.options.keyRight.setDown(false);
            mc.options.keyUp.setDown(forward);
            mc.options.keySprint.setDown(forward && yawErr < 25.0f);
            mc.options.keyJump.setDown(forward && p.horizontalCollision && p.onGround());

            if (forward) {
                Vec3 pos = p.position();
                stuck = (lastPos != null && pos.distanceToSqr(lastPos) < 9.0E-4) ? stuck + 1 : 0;
                lastPos = pos;
                if (stuck > STUCK_TICKS) {
                    // ชนของเกิน 2 วินาที: หลบ (ข้ามช่องก็ต่อเมื่อหลบหลายครั้งแล้วยังไม่รอด)
                    stuck = 0;
                    lastPos = null;
                    if (++dodgeCount > MAX_DODGES) {
                        giveUp(work, retry);
                        releaseKeys(mc);
                        return;
                    }
                    startDodge(level, p);
                }
            } else {
                resetMotion();
            }
        }

        // ปลูกเมื่อเข้าใกล้ + หันตรง + เคอร์เซอร์ชี้ที่ช่องนั้นจริง
        boolean inPosition = horiz <= PLACE_MAX_DIST && yawErr < 10.0f && pitchErr < 10.0f;
        boolean canPlace = inPosition && hitMatches(mc, target);
        mc.options.keyUse.setDown(canPlace);
        if (canPlace) {
            missTicks = 0;
        } else if (inPosition && ++missTicks >= MISS_TICKS_FALLBACK) {
            // เคอร์เซอร์ไม่ตรงนานเกินไป: สั่งวางตรงๆ เป็นทางสำรอง
            Vec3 hit = new Vec3(target.getX() + 0.5, target.getY(), target.getZ() + 0.5);
            BlockHitResult result = new BlockHitResult(hit, Direction.UP, target.below(), false);
            mc.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, result);
            missTicks = 0;
        }
    }

    /**
     * เลือกช่องที่ยังต้องปลูกและ "ใกล้ตัวผู้เล่นที่สุด" (หาในรัศมีใกล้ตัวก่อน ไม่เจอค่อยหาทั้งพื้นที่)
     * ข้ามช่องที่ลองครบครั้งแล้ว และช่องที่เพิ่งปลูกพลาดซึ่งยังพักอยู่ (ถ้าเหลือแต่ช่องที่พักอยู่ก็ยอมเลือก)
     */
    private static int pickNearest(ClientLevel level, LocalPlayer p, int refY) {
        double px = p.getX(), pz = p.getZ();
        double[] radii = {NEAR_RADIUS * NEAR_RADIUS, Double.MAX_VALUE};
        for (int mode = 0; mode < 2; mode++) {          // mode 0 = เคารพเวลาพัก, mode 1 = ไม่สนเวลาพัก
            for (double radiusSq : radii) {
                int best = -1;
                double bestD = Double.MAX_VALUE;
                for (int i = 0; i < path.size(); i++) {
                    if (tries[i] >= MAX_RETRIES) continue;
                    if (mode == 0 && t < blockedUntil[i]) continue;
                    BlockPos c = path.get(i);
                    double dx = c.getX() + 0.5 - px, dz = c.getZ() + 0.5 - pz;
                    double d = dx * dx + dz * dz;
                    if (d >= radiusSq || d >= bestD) continue;
                    if (!level.hasChunkAt(c)) continue;
                    if (findPlantPos(level, c.getX(), c.getZ(), refY) == null) continue;
                    best = i;
                    bestD = d;
                }
                if (best >= 0) return best;
            }
        }
        return -1;
    }

    /** (โหมดตามแถว) ช่องที่เคยพลาดและถึงเวลาย้อนกลับไปปลูกใหม่ (เดินเลยมาแล้วอย่างน้อย N ช่อง หรือสุดเส้นทางแล้ว); ไม่มี = -1 */
    private static int pickRetry(ClientLevel level, int refY) {
        for (int i = 0; i < missed.size(); i++) {
            int m = missed.get(i);
            BlockPos c = path.get(m);
            if (!level.hasChunkAt(c) || findPlantPos(level, c.getX(), c.getZ(), refY) == null) {
                missed.remove(i);   // ปลูกแล้ว (หรือปลูกไม่ได้แล้ว) ไม่ต้องกลับไป
                i--;
                continue;
            }
            if (cursor >= path.size() || cursor - m >= RETRY_AFTER_CELLS) return m;
        }
        return -1;
    }

    /** ปลูกช่องนี้ไม่สำเร็จ: นับครั้ง ข้ามไปก่อน แล้วกลับมาลองใหม่ทีหลัง (ไม่เกิน MAX_RETRIES ครั้ง) */
    private static void giveUp(int idx, boolean retry) {
        tries[idx]++;
        if (NEAREST_FIRST) {
            blockedUntil[idx] = t + BLOCK_TICKS;
            current = -1;
        } else {
            if (retry) missed.remove(Integer.valueOf(idx));
            else cursor++;
            if (tries[idx] < MAX_RETRIES && !missed.contains(idx)) missed.add(idx);
        }
        dodgeTicks = 0;
        dodgeCount = 0;
        resetMotion();
    }

    /** เลือกด้านที่โล่งแล้วเริ่มก้าวหลบ (ถ้าโล่งทั้งสองด้านจะสลับซ้ายขวาทุกครั้ง) */
    private static void startDodge(ClientLevel level, LocalPlayer p) {
        double yaw = Math.toRadians(p.getYRot());
        double lxv = Math.cos(yaw), lzv = Math.sin(yaw);   // เวกเตอร์ซ้ายของผู้เล่น
        boolean leftFree = sideFree(level, p, lxv, lzv);
        boolean rightFree = sideFree(level, p, -lxv, -lzv);
        if (leftFree == rightFree) dodgeDir = (dodgeCount % 2 == 1) ? 1 : -1;
        else dodgeDir = leftFree ? 1 : -1;
        dodgeTicks = DODGE_SIDE_TICKS + DODGE_FORWARD_TICKS;
    }

    private static boolean sideFree(ClientLevel level, LocalPlayer p, double dx, double dz) {
        BlockPos feet = BlockPos.containing(p.getX() + dx * 0.9, p.getY(), p.getZ() + dz * 0.9);
        for (int up = 0; up <= 1; up++) {
            BlockPos q = feet.above(up);
            if (!level.getBlockState(q).getCollisionShape(level, q).isEmpty()) return false;
        }
        return true;
    }

    private static boolean hitMatches(Minecraft mc, BlockPos target) {
        HitResult hitResult = mc.hitResult;
        if (!(hitResult instanceof BlockHitResult bhr) || bhr.getType() != HitResult.Type.BLOCK) {
            return false;
        }
        BlockPos hp = bhr.getBlockPos();
        return (hp.equals(target.below()) && bhr.getDirection() == Direction.UP) || hp.equals(target);
    }

    private static boolean anyLeft(ClientLevel level, LocalPlayer p) {
        int refY = p.blockPosition().getY();
        for (BlockPos cell : path) {
            if (level.hasChunkAt(cell) && findPlantPos(level, cell.getX(), cell.getZ(), refY) != null) {
                return true;
            }
        }
        return false;
    }

    // ---------- ความคืบหน้า ----------

    private static boolean isPlanted(ClientLevel level, int x, int z, int refY) {
        for (int dy = -2; dy <= 2; dy++) {
            BlockState st = level.getBlockState(new BlockPos(x, refY + dy, z));
            if (st.is(Blocks.BAMBOO) || st.is(Blocks.BAMBOO_SAPLING)) return true;
        }
        return false;
    }

    private static void updateProgress(ClientLevel level, int refY) {
        if (eligible == null || eligibleCount == 0) {
            progress = 1.0f;
            return;
        }
        int done = 0;
        for (int i = 0; i < path.size(); i++) {
            if (!eligible[i]) continue;
            BlockPos c = path.get(i);
            if (level.hasChunkAt(c) && isPlanted(level, c.getX(), c.getZ(), refY)) done++;
        }
        progress = Math.min(1.0f, (float) done / (float) eligibleCount);
    }

    // ---------- การหัน / เล็ง ----------

    private static void turn(LocalPlayer p, float yaw, float pitch) {
        float dyaw = Mth.wrapDegrees(yaw - p.getYRot());
        float dpitch = pitch - p.getXRot();
        yawVel = approach(yawVel, Mth.clamp(dyaw * YAW_GAIN, -YAW_MAX, YAW_MAX), YAW_ACCEL);
        pitchVel = approach(pitchVel, Mth.clamp(dpitch * PITCH_GAIN, -PITCH_MAX, PITCH_MAX), PITCH_ACCEL);
        p.setYRot(p.getYRot() + yawVel);
        p.setXRot(Mth.clamp(p.getXRot() + pitchVel, -90.0f, 90.0f));
    }

    private static float approach(float current, float desired, float maxDelta) {
        return current + Mth.clamp(desired - current, -maxDelta, maxDelta);
    }

    /** จุดที่จะเล็ง: ผิวบนของพื้น (ถ้าช่องว่าง) หรือกลางพืชที่จะถูกแทนที่ */
    private static Vec3 aimPoint(ClientLevel level, BlockPos target) {
        BlockPos ground = target.below();
        if (level.getBlockState(target).isAir()) {
            return new Vec3(ground.getX() + 0.5, ground.getY() + 0.95, ground.getZ() + 0.5);
        }
        return new Vec3(target.getX() + 0.5, target.getY() + 0.3, target.getZ() + 0.5);
    }

    private static boolean hasBambooInMain(LocalPlayer p) {
        Inventory inv = p.getInventory();
        for (int i = 9; i < 36; i++) {
            if (inv.getItem(i).is(Items.BAMBOO)) return true;
        }
        return false;
    }

    /** เปิดหน้าต่างกระเป๋า (เหมือนกด E) แล้วเริ่มคลิกดึงไผ่ในอีก tick หลังจากนี้ */
    private static void beginRestock(Minecraft mc, LocalPlayer p) {
        mc.gui.setScreen(new InventoryScreen(p));
        restockPhase = 1;
        restockWait = RESTOCK_OPEN_WAIT;
        restockClicks = 0;
    }

    /** ทำทีละขั้น: Shift+คลิกซ้ายที่ช่องไผ่ในกระเป๋าทีละช่องจน hotbar เต็ม หรือไม่มีไผ่เหลือ แล้วปิดหน้าต่าง */
    private static void runRestock(Minecraft mc, LocalPlayer p) {
        if (restockWait > 0) {
            restockWait--;
            return;
        }
        if (restockPhase == 1) {
            if (!(mc.gui.screen() instanceof InventoryScreen)) {   // ผู้เล่นปิดหน้าต่างเอง
                restockPhase = 0;
                restockCooldown = 5;
                return;
            }
            int src = restockSource(p);
            if (src >= 0 && restockClicks < RESTOCK_MAX_CLICKS) {
                if (containerClick(mc, p, src, 0, "QUICK_MOVE")) {   // = Shift + คลิกซ้าย
                    restockClicks++;
                    restockWait = RESTOCK_CLICK_WAIT + p.getRandom().nextInt(3);
                } else {
                    restockFails = 3;   // คำสั่งคลิกใช้ไม่ได้ ไม่ต้องลองซ้ำ
                    restockPhase = 2;
                    restockWait = 2;
                }
                return;
            }
            restockPhase = 2;
            restockWait = 5;
            return;
        }
        // ปิดหน้าต่างกระเป๋า
        p.closeContainer();
        restockPhase = 0;
        restockCooldown = 3;
        if (!selectBamboo(p)) restockFails++;
        else restockFails = 0;
    }

    /** ช่องไผ่ในกระเป๋า (9-35) ที่ควรดึงลงต่อ; -1 ถ้า hotbar เต็มแล้วหรือไม่มีไผ่เหลือ */
    private static int restockSource(LocalPlayer p) {
        Inventory inv = p.getInventory();
        boolean room = false;
        for (int i = 0; i < 9; i++) {
            ItemStack st = inv.getItem(i);
            if (st.isEmpty() || (st.is(Items.BAMBOO) && st.getCount() < st.getMaxStackSize())) {
                room = true;
                break;
            }
        }
        if (!room) return -1;
        for (int i = 9; i < 36; i++) {
            if (inv.getItem(i).is(Items.BAMBOO)) return i;
        }
        return -1;
    }

    /**
     * คลิกช่องในคอนเทนเนอร์ที่เปิดอยู่ (mode = QUICK_MOVE คือ Shift+คลิก)
     * ใช้ reflection เพราะชื่อเมธอดคลิกเปลี่ยนไปตามเวอร์ชันของเกม
     */
    private static boolean containerClick(Minecraft mc, LocalPlayer p, int slot, int button, String mode) {
        try {
            Object gm = mc.gameMode;
            for (Method m : gm.getClass().getMethods()) {
                String n = m.getName();
                if (!n.equals("handleContainerInput") && !n.equals("handleInventoryMouseClick")) continue;
                Class<?>[] pt = m.getParameterTypes();
                if (pt.length != 5 || pt[0] != int.class || pt[1] != int.class || pt[2] != int.class
                        || !pt[3].isEnum() || !pt[4].isInstance(p)) continue;
                Object modeValue = null;
                for (Object c : pt[3].getEnumConstants()) {
                    if (((Enum<?>) c).name().equals(mode)) modeValue = c;
                }
                if (modeValue == null) continue;
                m.invoke(gm, p.containerMenu.containerId, slot, button, modeValue, p);
                return true;
            }
        } catch (Exception e) {
            BambooFarmClient.LOGGER.warn("Bamboo Farm: restock click failed", e);
        }
        return false;
    }

    private static boolean selectBamboo(LocalPlayer p) {
        Inventory inv = p.getInventory();
        if (inv.getItem(inv.getSelectedSlot()).is(Items.BAMBOO)) return true;
        for (int i = 0; i < 9; i++) {
            if (inv.getItem(i).is(Items.BAMBOO)) {
                inv.setSelectedSlot(i);
                return true;
            }
        }
        return false;
    }

    /** หาตำแหน่งที่ปลูกได้ในคอลัมน์ (x,z) ใกล้ความสูงของผู้เล่น คืน null ถ้าปลูกแล้ว/ปลูกไม่ได้ */
    private static BlockPos findPlantPos(ClientLevel level, int x, int z, int refY) {
        int[] offsets = {0, 1, -1, 2, -2};
        for (int dy : offsets) {
            BlockPos pos = new BlockPos(x, refY + dy, z);
            BlockState st = level.getBlockState(pos);
            if (st.is(Blocks.BAMBOO) || st.is(Blocks.BAMBOO_SAPLING)) return null; // ปลูกแล้ว
            if (st.canBeReplaced()
                    && level.getBlockState(pos.below()).is(BlockTags.SUPPORTS_BAMBOO)) {
                return pos;
            }
        }
        return null;
    }
}
