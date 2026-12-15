package com.example.bamboofarm;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class BambooFarmClient implements ClientModInitializer {
    public static final String MOD_ID = "bamboofarm";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitializeClient() {
        // คำสั่ง /set a, /set b, /plant start, /plant stop (ฝั่ง client)
        ClientCommandRegistrationCallback.EVENT.register(
                (dispatcher, registryAccess) -> BambooCommands.register(dispatcher));

        // stick (ทางเลือกเสริม)
        UseBlockCallback.EVENT.register(SurveyWand::onUseBlock);

        // ทุก tick ฝั่ง client: เดินปลูกไผ่
        ClientTickEvents.START_CLIENT_TICK.register(BambooPlanter::tick);

        // แผง UI (กด M), ไฮไลต์สีฟ้าช่องที่ต้องปลูก, หลอดความคืบหน้า %
        BambooUi.init();
        BambooHighlight.init();
        BambooProgress.init();

        LOGGER.info("Bamboo Farm (client) loaded!");
    }
}
