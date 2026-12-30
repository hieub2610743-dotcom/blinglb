package com.smp.forge;

import com.smp.forge.config.ForgeConfigManager;
import com.smp.forge.config.ForgeStatsManager;
import com.smp.forge.network.ForgePackets;
import com.smp.forge.server.ForgeCommand;
import com.smp.forge.server.ForgeProjectileHandler;
import com.smp.forge.server.ForgeSessionManager;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.network.ServerPlayerEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SmpForgeMod implements ModInitializer {
    public static final String MOD_ID = "smp_forge_hardcore";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        ForgeConfigManager.load();
        ForgeStatsManager.load();
        ForgePackets.registerServerReceivers();
        ForgeProjectileHandler.register();
        ForgeCommand.register();

        ServerTickEvents.END_SERVER_TICK.register(ForgeSessionManager::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
            ForgeSessionManager.onDisconnect(handler.player));
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayerEntity sp) {
                ForgeSessionManager.onDeath(sp);
            }
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> ForgeStatsManager.save());

        LOGGER.info("SMP Forge Hardcore v1.2.0 loaded ({} recipe rules, max legendary {}%).",
            ForgeConfigManager.get().recipes.size(),
            ForgeConfigManager.get().legendaryMaxChance * 100f);
    }
}
