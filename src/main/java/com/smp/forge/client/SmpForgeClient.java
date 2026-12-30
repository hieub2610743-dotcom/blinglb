package com.smp.forge.client;

import com.smp.forge.network.ForgePackets;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class SmpForgeClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(ForgeBlingEffects::tick);

        ClientPlayNetworking.registerGlobalReceiver(ForgePackets.OPEN_FORGE_S2C, (client, handler, buf, sender) -> {
            ForgeMinigameScreen.OpenData data = ForgeMinigameScreen.OpenData.read(buf);
            client.execute(() -> client.setScreen(new ForgeMinigameScreen(data)));
        });

        ClientPlayNetworking.registerGlobalReceiver(ForgePackets.FORGE_FEEDBACK_S2C, (client, handler, buf, sender) -> {
            UUID sid = buf.readUuid();
            int spotIdx = buf.readInt();
            String label = buf.readString();
            int color = buf.readInt();
            float heat = buf.readFloat();
            float phaseScore = buf.readFloat();
            client.execute(() -> {
                if (client.currentScreen instanceof ForgeMinigameScreen screen) {
                    screen.onServerFeedback(sid, spotIdx, label, color, heat, phaseScore);
                }
            });
        });

        ClientPlayNetworking.registerGlobalReceiver(ForgePackets.FORGE_RESULT_S2C, (client, handler, buf, sender) -> {
            UUID sid = buf.readUuid();
            String qualityCode = buf.readString();
            float p1 = buf.readFloat();
            float p1a = buf.readFloat();
            float p1b = buf.readFloat();
            float p2 = buf.readFloat();
            float p3 = buf.readFloat();
            float p3a = buf.readFloat();
            float p3b = buf.readFloat();
            float total = buf.readFloat();
            float legPct = buf.readFloat();
            float finePct = buf.readFloat();
            float stdPct = buf.readFloat();
            String reason = buf.readString();
            boolean burnedAll = buf.readBoolean();
            int n = buf.readInt();
            List<ItemStack> burned = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                burned.add(buf.readItemStack());
            }
            client.execute(() -> {
                if (client.currentScreen instanceof ForgeMinigameScreen screen) {
                    screen.onServerResult(sid, qualityCode, p1, p1a, p1b, p2, p3, p3a, p3b,
                        total, legPct, finePct, stdPct, reason, burnedAll, burned);
                }
            });
        });
    }
}
