package com.smp.forge.network;

import com.smp.forge.SmpForgeMod;
import com.smp.forge.server.ForgeSession;
import com.smp.forge.server.ForgeSessionManager;
import com.smp.forge.server.HotSpot;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

import java.util.List;
import java.util.UUID;

public class ForgePackets {
    public static final Identifier OPEN_FORGE_S2C = new Identifier(SmpForgeMod.MOD_ID, "open_forge_v2");
    public static final Identifier FORGE_FEEDBACK_S2C = new Identifier(SmpForgeMod.MOD_ID, "forge_feedback_v2");
    public static final Identifier FORGE_RESULT_S2C = new Identifier(SmpForgeMod.MOD_ID, "forge_result_v2");
    public static final Identifier FORGE_ACTION_C2S = new Identifier(SmpForgeMod.MOD_ID, "forge_action_v2");

    public static final int ACT_BELLOWS_FINISH = 0;
    public static final int ACT_POUR_FINISH = 1;
    public static final int ACT_HAMMER_FLIP = 2;
    public static final int ACT_HAMMER_REHEAT = 3;
    public static final int ACT_HAMMER_STRIKE = 4;
    public static final int ACT_HAMMER_MISS = 5;
    public static final int ACT_QUENCH_STOP = 6;
    public static final int ACT_ASSEMBLE_LOCK = 7;
    public static final int ACT_ABORT = 8;
    public static final int ACT_HAMMER_BAD_CLICK = 9;

    public static void registerServerReceivers() {
        ServerPlayNetworking.registerGlobalReceiver(FORGE_ACTION_C2S, (server, player, handler, buf, sender) -> {
            UUID sessionId = buf.readUuid();
            int action = buf.readInt();
            int intArg = buf.readInt();
            float f1 = buf.readFloat();
            float f2 = buf.readFloat();
            long elapsedMs = buf.readLong();
            server.execute(() -> ForgeSessionManager.handleAction(player, sessionId, action, intArg, f1, f2, elapsedMs));
        });
    }

    public static void sendOpenForge(ServerPlayerEntity player, ForgeSession s) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeUuid(s.sessionId);
        buf.writeString(s.displayName);
        buf.writeString(s.mode);
        buf.writeString(s.shape);
        buf.writeInt(s.tier);
        buf.writeBoolean(s.isTest);
        buf.writeBoolean(s.destroyAllOnFail);
        buf.writeItemStack(s.resultStack);

        // Tier scoring thresholds
        buf.writeInt(s.settings.phaseFloor);
        buf.writeInt(s.settings.minTotalScore);
        buf.writeInt(s.settings.defectPhaseFloor);
        buf.writeInt(s.settings.defectTotalFloor);

        // Phase 1A: Bellows
        buf.writeFloat(s.settings.bellowsTargetMin);
        buf.writeFloat(s.settings.bellowsTargetMax);
        buf.writeFloat(s.settings.bellowsHoldSeconds);
        buf.writeFloat(s.settings.bellowsCoolPerSec);

        // Phase 1B: Pour
        buf.writeFloat(s.settings.moldGrooveWidth);
        buf.writeFloat(s.settings.pourSpeed);
        buf.writeFloat(s.settings.pourWobble);

        // Phase 2: Hammer
        buf.writeFloat(s.settings.heatCoolPerSecond);
        buf.writeBoolean(s.settings.requireFlipFace);
        buf.writeInt(s.maxReheats);
        buf.writeFloat(s.reheatPenalty);
        buf.writeFloat(s.misclickPenalty);

        // Phase 3A: Quench multi-dip
        buf.writeFloat(s.settings.quenchSpeed);
        buf.writeFloat(s.settings.quenchZoneWidth);
        buf.writeInt(s.quenchZoneStarts.length);
        for (float qz : s.quenchZoneStarts) {
            buf.writeFloat(qz);
        }

        // Phase 3B: Assemble multi-pin
        buf.writeInt(s.assemblePinScores.length);
        buf.writeFloat(s.settings.assembleTolerance);
        buf.writeFloat(s.settings.assembleSpeed);

        buf.writeInt(s.settings.getColorInt());
        buf.writeLong(s.seed);

        // Spots
        buf.writeInt(s.spots.size());
        for (HotSpot h : s.spots) {
            buf.writeInt(h.index);
            buf.writeInt(h.face);
            buf.writeFloat(h.nx);
            buf.writeFloat(h.ny);
            buf.writeFloat(h.radius);
            buf.writeInt(h.lifetimeMs);
        }
        ServerPlayNetworking.send(player, OPEN_FORGE_S2C, buf);
    }

    public static void sendFeedback(ServerPlayerEntity player, UUID sessionId, int spotIndex, String label, int color, float heat, float phaseScore) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeUuid(sessionId);
        buf.writeInt(spotIndex);
        buf.writeString(label);
        buf.writeInt(color);
        buf.writeFloat(heat);
        buf.writeFloat(phaseScore);
        ServerPlayNetworking.send(player, FORGE_FEEDBACK_S2C, buf);
    }

    public static void sendResult(ServerPlayerEntity player, UUID sessionId, String qualityCode,
                                  float p1, float p1a, float p1b, float p2, float p3, float p3a, float p3b,
                                  float total, float legPct, float finePct, float stdPct,
                                  String reason, boolean burnedAll, List<ItemStack> burnedItems) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeUuid(sessionId);
        buf.writeString(qualityCode);
        buf.writeFloat(p1);
        buf.writeFloat(p1a);
        buf.writeFloat(p1b);
        buf.writeFloat(p2);
        buf.writeFloat(p3);
        buf.writeFloat(p3a);
        buf.writeFloat(p3b);
        buf.writeFloat(total);
        buf.writeFloat(legPct);
        buf.writeFloat(finePct);
        buf.writeFloat(stdPct);
        buf.writeString(reason);
        buf.writeBoolean(burnedAll);
        buf.writeInt(burnedItems.size());
        for (ItemStack st : burnedItems) buf.writeItemStack(st);
        ServerPlayNetworking.send(player, FORGE_RESULT_S2C, buf);
    }
}
