package com.example.autobamboo;

import com.mojang.brigadier.CommandDispatcher;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v2.ClientTickEvents;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.List;

public class AutoBambooMod implements ClientModInitializer {
    private static boolean isRunning = false;
    private static ChunkPos targetChunk = null;
    private static int targetY = 0;
    private static final List<BlockPos> targets = new ArrayList<>();
    private static int currentIndex = 0;
    private static int plantCooldown = 0;

    @Override
    public void onInitializeClient() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            registerCommands(dispatcher);
        });

        ClientTickEvents.END_CLIENT_TICK.register(this::onClientTick);
    }

    private void registerCommands(CommandDispatcher<FabricClientCommandSource> dispatcher) {
        dispatcher.register(ClientCommandManager.literal("set")
            .executes(context -> {
                setChunkLayer(context.getSource().getClient());
                return 1;
            })
        );

        dispatcher.register(ClientCommandManager.literal("start")
            .executes(context -> {
                toggleStart(context.getSource().getClient());
                return 1;
            })
        );
    }

    private void setChunkLayer(MinecraftClient client) {
        if (client.player == null || client.world == null) return;

        isRunning = false;
        releaseMovementKeys(client);

        BlockPos playerPos = client.player.getBlockPos();
        targetChunk = new ChunkPos(playerPos);
        targetY = playerPos.getY();
        targets.clear();
        currentIndex = 0;
        plantCooldown = 0;

        int startX = targetChunk.getStartX();
        int startZ = targetChunk.getStartZ();

        // เดินแบบซิกแซก (Serpentine) เพื่อลดโอกาสเดินชนไผ่ที่ปลูกไปแล้ว
        for (int dx = 0; dx < 16; dx++) {
            int x = startX + dx;
            for (int i = 0; i < 16; i++) {
                int dz = (dx % 2 == 0) ? i : (15 - i);
                int z = startZ + dz;

                BlockPos groundPos = new BlockPos(x, targetY - 1, z);
                BlockPos plantPos = new BlockPos(x, targetY, z);

                if (canPlantBambooAt(client, groundPos, plantPos)) {
                    targets.add(plantPos);
                }
            }
        }

        client.player.sendMessage(
            Text.literal("§a[AutoBamboo MP] เซ็ต Chunk (" + targetChunk.x + ", " + targetChunk.z + ") ชั้น Y=" + targetY + " | เป้าหมาย " + targets.size() + " จุด"),
            false
        );
    }

    private void toggleStart(MinecraftClient client) {
        if (client.player == null) return;

        if (targetChunk == null || targets.isEmpty()) {
            client.player.sendMessage(Text.literal("§c[AutoBamboo MP] กรุณายืนที่ชั้นปลูกแล้วพิมพ์ /set ก่อน"), false);
            return;
        }

        isRunning = !isRunning;
        if (!isRunning) {
            releaseMovementKeys(client);
            client.player.sendMessage(Text.literal("§e[AutoBamboo MP] หยุดทำงาน"), false);
        } else {
            plantCooldown = 0;
            client.player.sendMessage(Text.literal("§a[AutoBamboo MP] เริ่มปลูกไผ่ใน Chunk"), false);
        }
    }

    private void onClientTick(MinecraftClient client) {
        if (!isRunning || client.player == null || client.world == null || client.interactionManager == null || client.getNetworkHandler() == null) {
            return;
        }

        // หากผู้เล่นกดปุ่มควบคุมเอง ให้หยุด Mod เพื่อไม่ให้เดินตีกัน
        if (isManualInputPressed(client)) {
            isRunning = false;
            releaseMovementKeys(client);
            client.player.sendMessage(Text.literal("§e[AutoBamboo MP] ตรวจพบการบังคับด้วยตนเอง จึงหยุดชั่วคราว"), false);
            return;
        }

        if (plantCooldown > 0) {
            plantCooldown--;
        }

        // ข้ามจุดที่ถูกปลูกไปแล้วหรือวางไผ่ไม่ได้
        while (currentIndex < targets.size()) {
            BlockPos checkPos = targets.get(currentIndex);
            if (canPlantBambooAt(client, checkPos.down(), checkPos)) {
                break;
            }
            currentIndex++;
        }

        if (currentIndex >= targets.size()) {
            isRunning = false;
            releaseMovementKeys(client);
            client.player.sendMessage(Text.literal("§a[AutoBamboo MP] ปลูกครบทั้ง Chunk แล้ว!"), false);
            return;
        }

        int bambooSlot = findBambooInHotbar(client.player);
        if (bambooSlot == -1) {
            isRunning = false;
            releaseMovementKeys(client);
            client.player.sendMessage(Text.literal("§c[AutoBamboo MP] Bamboo ใน Hotbar หมด!"), false);
            return;
        }

        if (client.player.getInventory().selectedSlot != bambooSlot) {
            client.player.getInventory().selectedSlot = bambooSlot;
        }

        BlockPos goal = targets.get(currentIndex);
        Vec3d targetCenter = new Vec3d(goal.getX() + 0.5, goal.getY(), goal.getZ() + 0.5);
        double dx = targetCenter.x - client.player.getX();
        double dz = targetCenter.z - client.player.getZ();
        double horizontalDistSq = dx * dx + dz * dz;

        // หันหน้าแบบค่อยเป็นค่อยไปเข้าหาจุดเป้าหมาย
        smoothLookAt(client.player, new Vec3d(targetCenter.x, client.player.getEyeY(), targetCenter.z), 25.0F);

        // เดินเข้าใกล้จุดเป้าหมายในระยะที่เอื้อมถึง
        if (horizontalDistSq > 9.0) {
            client.options.forwardKey.setPressed(true);
            if (client.player.horizontalCollision && client.player.isOnGround()) {
                client.player.jump();
            }
        } else {
            client.options.forwardKey.setPressed(false);

            if (plantCooldown > 0) {
                return;
            }

            BlockPos ground = goal.down();
            Vec3d hitVec = new Vec3d(ground.getX() + 0.5, ground.getY() + 1.0, ground.getZ() + 0.5);
            smoothLookAt(client.player, hitVec, 35.0F);

            BlockHitResult hitResult = new BlockHitResult(hitVec, Direction.UP, ground, false);
            client.interactionManager.interactBlock(client.player, Hand.MAIN_HAND, hitResult);
            client.player.swingHand(Hand.MAIN_HAND);

            // หน่วงเวลา 4 ticks (0.2 วินาที) เพื่อให้สอดคล้องกับจังหวะ Multiplayer และลดความเสี่ยงจากการส่ง Packet ถี่เกินไป
            plantCooldown = 4;
        }
    }

    private boolean isManualInputPressed(MinecraftClient client) {
        return client.options.backKey.isPressed()
            || client.options.leftKey.isPressed()
            || client.options.rightKey.isPressed()
            || client.options.jumpKey.isPressed();
    }

    private boolean canPlantBambooAt(MinecraftClient client, BlockPos groundPos, BlockPos plantPos) {
        if (client.world == null) return false;
        BlockState plantState = client.world.getBlockState(plantPos);
        if (!plantState.isAir()) return false;

        BlockState groundState = client.world.getBlockState(groundPos);
        return groundState.isOf(Blocks.GRASS_BLOCK)
            || groundState.isOf(Blocks.DIRT)
            || groundState.isOf(Blocks.COARSE_DIRT)
            || groundState.isOf(Blocks.PODZOL)
            || groundState.isOf(Blocks.MYCELIUM)
            || groundState.isOf(Blocks.MOSS_BLOCK)
            || groundState.isOf(Blocks.MUD)
            || groundState.isOf(Blocks.SAND)
            || groundState.isOf(Blocks.RED_SAND)
            || groundState.isOf(Blocks.GRAVEL);
    }

    private int findBambooInHotbar(ClientPlayerEntity player) {
        for (int i = 0; i < 9; i++) {
            if (player.getInventory().getStack(i).isOf(Items.BAMBOO)) {
                return i;
            }
        }
        return -1;
    }

    private void smoothLookAt(ClientPlayerEntity player, Vec3d target, float maxStepDegrees) {
        Vec3d eyePos = player.getEyePos();
        double diffX = target.x - eyePos.x;
        double diffY = target.y - eyePos.y;
        double diffZ = target.z - eyePos.z;
        double diffXZ = Math.sqrt(diffX * diffX + diffZ * diffZ);

        float desiredYaw = (float) (MathHelper.atan2(diffZ, diffX) * (180.0 / Math.PI)) - 90.0F;
        float desiredPitch = (float) -(MathHelper.atan2(diffY, diffXZ) * (180.0 / Math.PI));
        desiredPitch = MathHelper.clamp(desiredPitch, -90.0F, 90.0F);

        float yawDiff = MathHelper.wrapDegrees(desiredYaw - player.getYaw());
        float pitchDiff = desiredPitch - player.getPitch();

        float stepYaw = MathHelper.clamp(yawDiff, -maxStepDegrees, maxStepDegrees);
        float stepPitch = MathHelper.clamp(pitchDiff, -maxStepDegrees, maxStepDegrees);

        player.setYaw(player.getYaw() + stepYaw);
        player.setPitch(MathHelper.clamp(player.getPitch() + stepPitch, -90.0F, 90.0F));
    }

    private void releaseMovementKeys(MinecraftClient client) {
        client.options.forwardKey.setPressed(false);
    }
}
