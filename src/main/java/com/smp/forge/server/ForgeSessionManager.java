package com.smp.forge.server;

import com.smp.forge.SmpForgeMod;
import com.smp.forge.config.ForgeConfig;
import com.smp.forge.config.ForgeConfigManager;
import com.smp.forge.config.ForgeStatsManager;
import com.smp.forge.config.TierSettings;
import com.smp.forge.network.ForgePackets;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.particle.DustParticleEffect;
import net.minecraft.particle.ParticleTypes;
import org.joml.Vector3f;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

public class ForgeSessionManager {
    private static final Map<UUID, ForgeSession> ACTIVE = new HashMap<>();
    private static final Set<UUID> CLOSING_GUARD = new HashSet<>();
    private static final SecureRandom SECURE_RNG = new SecureRandom();

    public static boolean hasActiveSession(UUID uuid) {
        return ACTIVE.containsKey(uuid);
    }

    public static boolean isBypassing(UUID uuid) {
        return CLOSING_GUARD.contains(uuid);
    }

    public static void setBypassing(UUID uuid, boolean val) {
        if (val) CLOSING_GUARD.add(uuid);
        else CLOSING_GUARD.remove(uuid);
    }

    public static void startSession(ServerPlayerEntity player, String displayName, String mode, String shape,
                                    int tier, boolean isTest, boolean destroyAllOnFail,
                                    ItemStack resultStack, List<ItemStack> escrowInputs, int grindstoneXp) {
        ForgeConfig cfg = ForgeConfigManager.get();
        int clampedTier = Math.max(1, Math.min(4, tier));
        TierSettings ts = cfg.getTier(clampedTier);

        long seed = new Random().nextLong();
        Random rng = new Random(seed);
        List<HotSpot> spots = new ArrayList<>();
        int count = Math.max(4, ts.spotCount);

        // Alternate front/back faces cleanly so flipping [F] creates intense rhythm across all tiers!
        int curFace = 0;
        for (int i = 0; i < count; i++) {
            if (ts.requireFlipFace && i > 0) {
                int flipInterval = (clampedTier >= 3) ? 2 : 3;
                if (i % flipInterval == 0) curFace = (curFace == 0) ? 1 : 0;
            }
            float nx = 0.20f + rng.nextFloat() * 0.60f;
            float ny = 0.20f + rng.nextFloat() * 0.60f;
            spots.add(new HotSpot(i, curFace, nx, ny, ts.spotRadius, ts.spotLifetimeMs));
        }

        int qCycles = Math.max(1, ts.quenchCycles);
        float[] quenchStarts = new float[qCycles];
        float maxStart = Math.max(0.10f, 0.80f - ts.quenchZoneWidth);
        for (int i = 0; i < qCycles; i++) {
            float candidate = 0.10f + rng.nextFloat() * Math.max(0.02f, maxStart - 0.10f);
            if (i > 0 && Math.abs(candidate - quenchStarts[i - 1]) < 0.16f) {
                candidate = (quenchStarts[i - 1] < 0.42f) ? Math.min(maxStart, quenchStarts[i - 1] + 0.26f) : Math.max(0.10f, quenchStarts[i - 1] - 0.26f);
            }
            quenchStarts[i] = candidate;
        }

        ForgeSession session = new ForgeSession(
            player.getUuid(), displayName, mode, shape, clampedTier, isTest, destroyAllOnFail,
            ts, resultStack.copy(), escrowInputs, grindstoneXp, seed, spots, quenchStarts,
            Math.max(1, ts.assemblePins), cfg.reheatMaxUses, cfg.reheatScorePenalty, cfg.misclickPenalty
        );

        ACTIVE.put(player.getUuid(), session);
        ForgePackets.sendOpenForge(player, session);
    }

    public static void handleAction(ServerPlayerEntity player, UUID sessionId, int action, int intArg,
                                    float f1, float f2, long elapsedMs) {
        ForgeSession s = ACTIVE.get(player.getUuid());
        if (s == null || s.finished || !s.sessionId.equals(sessionId)) return;

        switch (action) {
            case ForgePackets.ACT_BELLOWS_FINISH -> {
                long minHoldMs = (long) (s.settings.bellowsHoldSeconds * 650f);
                if (elapsedMs < minHoldMs) {
                    s.bellowsScore = Math.min(20f, clamp0100(f1));
                } else {
                    s.bellowsScore = clamp0100(f1);
                }
                s.pourPhaseStartMs = System.currentTimeMillis();
                player.getWorld().playSound(null, player.getBlockPos(),
                    SoundEvents.BLOCK_FIRE_AMBIENT, SoundCategory.PLAYERS, 0.9f, 1.25f);
            }
            case ForgePackets.ACT_POUR_FINISH -> {
                long minPourMs = (long) ((0.55f / Math.max(0.03f, s.settings.pourSpeed)) * 1000f);
                if (elapsedMs < minPourMs) {
                    s.pourScore = Math.min(25f, clamp0100(f2));
                } else {
                    float combined = 0.35f * clamp0100(f1) + 0.65f * clamp0100(f2);
                    s.pourScore = clamp0100(combined);
                }
                s.hammerPhaseStartMs = System.currentTimeMillis();
            }
            case ForgePackets.ACT_HAMMER_FLIP -> s.currentFace = (s.currentFace == 0) ? 1 : 0;
            case ForgePackets.ACT_HAMMER_REHEAT -> {
                if (s.reheatsUsed < s.maxReheats) {
                    s.reheatsUsed++;
                    s.lastClientHeat = 100f;
                    player.getWorld().playSound(null, player.getBlockPos(),
                        SoundEvents.BLOCK_FURNACE_FIRE_CRACKLE, SoundCategory.PLAYERS, 1.0f, 1.0f);
                }
            }
            case ForgePackets.ACT_HAMMER_BAD_CLICK -> {
                s.misclicks++;
                String msg = String.format("ĐẬP HỤT! (-%.0fđ)", s.misclickPenalty);
                ForgePackets.sendFeedback(player, sessionId, -1, msg, 0xFFFF3B5C, s.lastClientHeat, s.computeHammerScore());
                player.getWorld().playSound(null, player.getBlockPos(),
                    SoundEvents.BLOCK_ANVIL_LAND, SoundCategory.PLAYERS, 0.55f, 0.55f);
            }
            case ForgePackets.ACT_HAMMER_STRIKE -> {
                if (intArg < 0 || intArg >= s.spots.size()) return;
                HotSpot h = s.spots.get(intArg);
                if (h.hit || h.expired) return;
                if (s.settings.requireFlipFace && h.face != s.currentFace) {
                    s.misclicks++;
                    String msg = String.format("SAI MẶT [F]! (-%.0fđ)", s.misclickPenalty);
                    ForgePackets.sendFeedback(player, sessionId, -1, msg, 0xFFFF3B5C, s.lastClientHeat, s.computeHammerScore());
                    return;
                }
                float dx = f1 - h.nx;
                float dy = f2 - h.ny;
                float dist = (float) Math.hypot(dx, dy);
                float maxR = h.radius * 1.40f;
                h.hit = true;

                float spotScore;
                String lbl;
                int col;
                if (dist <= h.radius * 0.42f) {
                    spotScore = 100f;
                    lbl = "HOÀN HẢO!";
                    col = 0xFFFFD700;
                } else if (dist <= h.radius * 0.88f) {
                    spotScore = 82f;
                    lbl = "CHUẨN!";
                    col = 0xFF2EE67D;
                } else if (dist <= maxR) {
                    spotScore = 50f;
                    lbl = "LỆCH TÂM";
                    col = 0xFFFF9F1C;
                } else {
                    spotScore = 15f;
                    lbl = "TRƯỢT!";
                    col = 0xFFFF3B5C;
                }
                h.score = spotScore;
                ForgePackets.sendFeedback(player, sessionId, intArg, lbl, col, s.lastClientHeat, s.computeHammerScore());
                if (s.allSpotsResolved()) {
                    s.hammerScore = s.computeHammerScore();
                }
            }
            case ForgePackets.ACT_HAMMER_MISS -> {
                if (intArg < 0 || intArg >= s.spots.size()) return;
                HotSpot h = s.spots.get(intArg);
                if (h.hit || h.expired) return;
                h.expired = true;
                h.score = 8f;
                ForgePackets.sendFeedback(player, sessionId, intArg, "QUÁ HẠN!", 0xFFFF3B5C, s.lastClientHeat, s.computeHammerScore());
                if (s.allSpotsResolved()) {
                    s.hammerScore = s.computeHammerScore();
                }
            }
            case ForgePackets.ACT_QUENCH_STOP -> {
                int idx = intArg;
                if (idx < 0 || idx >= s.quenchZoneStarts.length || s.quenchScores[idx] >= 0f) return;
                float pos = Math.max(0f, Math.min(1f, f1));
                float start = s.quenchZoneStarts[idx];
                float end = start + s.settings.quenchZoneWidth;
                float center = (start + end) * 0.5f;
                float sc;
                if (pos >= start && pos <= end) {
                    float off = Math.abs(pos - center) / Math.max(0.01f, s.settings.quenchZoneWidth * 0.5f);
                    sc = 100f - off * 20f;
                } else if (pos > 0.88f) {
                    sc = 10f; // thermal shock crack!
                } else {
                    float dist = Math.min(Math.abs(pos - start), Math.abs(pos - end));
                    sc = Math.max(14f, 70f - dist * 210f);
                }
                s.quenchScores[idx] = clamp0100(sc);
                player.getWorld().playSound(null, player.getBlockPos(),
                    SoundEvents.BLOCK_LAVA_EXTINGUISH, SoundCategory.PLAYERS, 0.8f, 1.0f + idx * 0.08f);
            }
            case ForgePackets.ACT_ASSEMBLE_LOCK -> {
                int idx = intArg;
                if (idx < 0 || idx >= s.assemblePinScores.length || s.assemblePinScores[idx] >= 0f) return;
                float off = Math.abs(f1);
                float tol = s.settings.assembleTolerance;
                float sc;
                if (off <= tol * 0.40f) sc = 100f;
                else if (off <= tol) sc = 84f - (off / tol) * 16f;
                else sc = Math.max(10f, 62f - (off - tol) * 260f);
                s.assemblePinScores[idx] = clamp0100(sc);
                player.getWorld().playSound(null, player.getBlockPos(),
                    SoundEvents.BLOCK_ANVIL_PLACE, SoundCategory.PLAYERS, 0.7f, 1.2f + idx * 0.06f);

                if (s.allPinsResolved()) {
                    finalizeSession(player, s, false, null);
                }
            }
            case ForgePackets.ACT_ABORT -> finalizeSession(player, s, true, "Bỏ ngang mẻ rèn — nguyên liệu bị thiêu rụi!");
        }
    }

    public static void tick(MinecraftServer server) {
        if (ACTIVE.isEmpty()) return;
        long now = System.currentTimeMillis();
        long timeoutMs = ForgeConfigManager.get().sessionTimeoutSeconds * 1000L;
        for (ForgeSession s : new ArrayList<>(ACTIVE.values())) {
            if (now - s.startedAtMs > timeoutMs) {
                ServerPlayerEntity p = server.getPlayerManager().getPlayer(s.playerId);
                if (p != null) finalizeSession(p, s, true, "Hết thời gian rèn — phôi cháy thành tro!");
                else {
                    ACTIVE.remove(s.playerId);
                    ForgeStatsManager.recordFail(s.playerId, "", s.tier, true);
                }
            }
        }
    }

    public static void onDisconnect(ServerPlayerEntity player) {
        ForgeSession s = ACTIVE.remove(player.getUuid());
        if (s != null && !s.isTest) {
            ForgeStatsManager.recordFail(player.getUuid(), player.getName().getString(), s.tier, true);
            SmpForgeMod.LOGGER.info("{} disconnected mid-forge (tier {}) -> escrow burned.", player.getName().getString(), s.tier);
        }
    }

    public static void onDeath(ServerPlayerEntity player) {
        ForgeSession s = ACTIVE.remove(player.getUuid());
        if (s != null && !s.isTest) {
            ForgeStatsManager.recordFail(player.getUuid(), player.getName().getString(), s.tier, true);
            player.sendMessage(Text.literal("🔥 Bạn tử nạn giữa lúc rèn — toàn bộ phôi đã cháy sạch!").formatted(Formatting.RED), false);
        }
    }

    private static void finalizeSession(ServerPlayerEntity player, ForgeSession s, boolean forcedAbort, String abortReason) {
        if (s.finished) return;
        s.finished = true;
        ACTIVE.remove(player.getUuid());

        ForgeConfig cfg = ForgeConfigManager.get();
        float p1a = Math.max(0f, s.bellowsScore);
        float p1b = Math.max(0f, s.pourScore);
        float p1 = 0.45f * p1a + 0.55f * p1b;
        float p2 = s.hammerScore >= 0 ? s.hammerScore : s.computeHammerScore();
        float p3a = s.computeQuenchScore();
        float p3b = s.computeAssembleScore();
        float p3 = 0.50f * p3a + 0.50f * p3b;
        float penalty = s.reheatsUsed * s.reheatPenalty;
        float total = clamp0100(0.25f * p1 + 0.50f * p2 + 0.25f * p3 - penalty);

        int floor = s.settings.phaseFloor;
        int minTotal = s.settings.minTotalScore;
        int defFloor = s.settings.defectPhaseFloor;
        int defTotal = s.settings.defectTotalFloor;

        boolean passed = !forcedAbort && p1 >= floor && p2 >= floor && p3 >= floor && total >= minTotal;
        boolean canDefect = !passed && !forcedAbort && cfg.allowDefectOutcome
            && (s.tier < 4 || cfg.allowDefectOnTier4)
            && p1 >= defFloor && p2 >= defFloor && p3 >= defFloor && total >= defTotal;

        float[] probs = passed ? cfg.getQualityProbabilities(total) : new float[]{0f, 0f, 0f};
        float legPct = probs[0] * 100f;
        float finePct = probs[1] * 100f;
        float stdPct = probs[2] * 100f;

        ServerWorld world = (ServerWorld) player.getWorld();

        if (passed) {
            double roll = SECURE_RNG.nextDouble();
            String qualityCode;
            String reason;
            if (roll < probs[0]) {
                qualityCode = "LEGENDARY";
                reason = String.format("TRÚNG HUYỀN THOẠI! (tỉ lệ %.2f%%)", legPct);
            } else if (roll < probs[0] + probs[1]) {
                qualityCode = "FINE";
                reason = String.format("Đạt phẩm chất Tinh xảo (%.1f%%)", finePct);
            } else {
                qualityCode = "STANDARD";
                reason = String.format("Hoàn thành Đạt chuẩn (%.1f%%)", stdPct);
            }

            if (!s.isTest) {
                ItemStack out = s.resultStack.copy();
                ForgeQualityHelper.applyQuality(out, player.getName().getString(), total, qualityCode);
                giveOrDrop(player, out);
                if (s.grindstoneXp > 0) player.addExperience(s.grindstoneXp);
                ForgeStatsManager.recordSuccess(player.getUuid(), player.getName().getString(), qualityCode);
                if ("LEGENDARY".equals(qualityCode) && cfg.broadcastLegendary && player.getServer() != null) {
                    player.getServer().getPlayerManager().broadcast(
                        Text.literal("★ [Lò Rèn SIÊU HIẾM] " + player.getName().getString() + " vừa rèn ra ")
                            .formatted(Formatting.GOLD)
                            .append(Text.literal(s.displayName).formatted(Formatting.YELLOW))
                            .append(Text.literal(String.format(" (HUYỀN THOẠI · %.1f/100 · tỉ lệ %.2f%%)!", total, legPct)).formatted(Formatting.GOLD)),
                        false
                    );
                }
            }
            boolean isLeg = "LEGENDARY".equals(qualityCode);
            boolean isFine = "FINE".equals(qualityCode);
            if (isLeg) {
                // Phát cho người đứng quanh (thợ rèn nghe bản hợp âm GUI trong trẻo từ ForgeScreenBling)
                world.playSound(player, player.getBlockPos(),
                    SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 1.0f, 1.05f);
                world.playSound(player, player.getBlockPos(),
                    SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 1.0f, 1.28f);
                world.playSound(player, player.getBlockPos(),
                    SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, SoundCategory.PLAYERS, 0.9f, 1.2f);
                world.spawnParticles(ParticleTypes.FIREWORK,
                    player.getX(), player.getY() + 1.2, player.getZ(), 32, 0.45, 0.45, 0.45, 0.08);
                world.spawnParticles(ParticleTypes.END_ROD,
                    player.getX(), player.getY() + 1.15, player.getZ(), 28, 0.55, 0.55, 0.55, 0.07);
                world.spawnParticles(ParticleTypes.GLOW,
                    player.getX(), player.getY() + 1.1, player.getZ(), 22, 0.55, 0.55, 0.55, 0.04);
                world.spawnParticles(ParticleTypes.WAX_ON,
                    player.getX(), player.getY() + 1.1, player.getZ(), 32, 0.65, 0.65, 0.65, 0.06);
                world.spawnParticles(new DustParticleEffect(new Vector3f(1.0f, 0.84f, 0.12f), 1.0f),
                    player.getX(), player.getY() + 1.15, player.getZ(), 36, 0.65, 0.6, 0.65, 0.04);
                world.spawnParticles(new DustParticleEffect(new Vector3f(0.88f, 0.78f, 1.0f), 0.85f),
                    player.getX(), player.getY() + 1.15, player.getZ(), 22, 0.55, 0.55, 0.55, 0.04);
            } else if (isFine) {
                world.playSound(player, player.getBlockPos(),
                    SoundEvents.BLOCK_ANVIL_USE, SoundCategory.PLAYERS, 0.65f, 1.15f);
                world.playSound(player, player.getBlockPos(),
                    SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 1.0f, 1.25f);
                world.playSound(player, player.getBlockPos(),
                    SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, SoundCategory.PLAYERS, 0.65f, 1.35f);
                world.spawnParticles(ParticleTypes.END_ROD,
                    player.getX(), player.getY() + 1.15, player.getZ(), 20, 0.5, 0.5, 0.5, 0.06);
                world.spawnParticles(ParticleTypes.GLOW,
                    player.getX(), player.getY() + 1.1, player.getZ(), 18, 0.5, 0.5, 0.5, 0.03);
                world.spawnParticles(new DustParticleEffect(new Vector3f(0.88f, 0.78f, 1.0f), 0.8f),
                    player.getX(), player.getY() + 1.15, player.getZ(), 24, 0.55, 0.5, 0.55, 0.04);
            } else {
                world.playSound(null, player.getBlockPos(),
                    SoundEvents.BLOCK_ANVIL_USE, SoundCategory.PLAYERS, 1.0f, 1.0f);
                world.spawnParticles(ParticleTypes.FLAME,
                    player.getX(), player.getY() + 1.2, player.getZ(), 12, 0.45, 0.45, 0.45, 0.08);
            }
            ForgePackets.sendResult(player, s.sessionId, qualityCode,
                p1, p1a, p1b, p2, p3, p3a, p3b, total, legPct, finePct, stdPct,
                reason, false, Collections.emptyList());
        } else if (canDefect) {
            String reason = String.format("Phôi lỗi — ra Phế phẩm 50%% độ bền & công dụng! (%.1f/%d)", total, minTotal);
            if (!s.isTest) {
                ItemStack out = s.resultStack.copy();
                ForgeQualityHelper.applyQuality(out, player.getName().getString(), total, "DEFECT");
                giveOrDrop(player, out);
                if (s.grindstoneXp > 0) player.addExperience(Math.max(0, s.grindstoneXp / 2));
                ForgeStatsManager.recordDefect(player.getUuid(), player.getName().getString());
            }
            world.playSound(null, player.getBlockPos(), SoundEvents.BLOCK_ANVIL_FALL, SoundCategory.PLAYERS, 0.85f, 0.72f);
            world.spawnParticles(ParticleTypes.SMOKE, player.getX(), player.getY() + 1.0, player.getZ(), 14, 0.35, 0.35, 0.35, 0.04);
            ForgePackets.sendResult(player, s.sessionId, "DEFECT",
                p1, p1a, p1b, p2, p3, p3a, p3b, total, 0f, 0f, 0f,
                reason, false, Collections.emptyList());
        } else {
            String reason = abortReason;
            if (reason == null) {
                if (p1 < defFloor) reason = String.format("Nung / đổ khuôn hỏng nặng (%.1f < %d)", p1, defFloor);
                else if (p2 < defFloor) reason = String.format("Đập phôi nát / trượt quá nhiều (%.1f < %d)", p2, defFloor);
                else if (p3 < defFloor) reason = String.format("Tôi nước nứt gãy / lắp sai (%.1f < %d)", p3, defFloor);
                else reason = String.format("Tổng điểm quá thấp — cháy sạch! (%.1f < %d)", total, defTotal);
            }
            boolean burnAll = s.destroyAllOnFail || cfg.destroyAllEscrowOnFail;
            if (!s.isTest) {
                ForgeStatsManager.recordFail(player.getUuid(), player.getName().getString(), s.tier, forcedAbort);
                if (cfg.giveAshOnFail) giveOrDrop(player, createAshItem(cfg));
                if (s.tier >= 4 && cfg.broadcastTier4Burn && player.getServer() != null) {
                    player.getServer().getPlayerManager().broadcast(
                        Text.literal(String.format("🔥 [Lò Rèn] %s vừa làm CHÁY SẠCH %s (%.1f/%d điểm)!",
                            player.getName().getString(), s.displayName, total, defTotal)).formatted(Formatting.RED),
                        false
                    );
                }
            }
            world.playSound(null, player.getBlockPos(), SoundEvents.BLOCK_ANVIL_DESTROY, SoundCategory.PLAYERS, 1.0f, 0.78f);
            world.spawnParticles(ParticleTypes.LARGE_SMOKE, player.getX(), player.getY() + 1.0, player.getZ(), 24, 0.45, 0.45, 0.45, 0.05);
            world.spawnParticles(ParticleTypes.LAVA, player.getX(), player.getY() + 1.0, player.getZ(), 12, 0.35, 0.35, 0.35, 0.05);
            ForgePackets.sendResult(player, s.sessionId, "FAIL",
                p1, p1a, p1b, p2, p3, p3a, p3b, total, 0f, 0f, 0f,
                reason, burnAll && !s.isTest, s.isTest ? Collections.emptyList() : s.escrowInputs);
        }
    }

    private static ItemStack createAshItem(ForgeConfig cfg) {
        Item ashItem = Registries.ITEM.get(new Identifier(cfg.ashItemId));
        ItemStack ash = new ItemStack(ashItem, Math.max(1, cfg.ashCount));
        ash.setCustomName(Text.literal("Tro Xỉ Lò Rèn").styled(st -> st.withItalic(false).withColor(Formatting.DARK_GRAY)));
        NbtCompound display = ash.getOrCreateSubNbt("display");
        NbtList lore = new NbtList();
        lore.add(NbtString.of(Text.Serializer.toJson(
            Text.literal("Phế phẩm cháy thành tro sau mẻ rèn thất bại.")
                .styled(st -> st.withItalic(false).withColor(Formatting.RED)))));
        display.put("Lore", lore);
        return ash;
    }

    private static void giveOrDrop(ServerPlayerEntity player, ItemStack stack) {
        if (!player.getInventory().insertStack(stack)) {
            player.dropItem(stack, false);
        }
    }

    private static float clamp0100(float v) {
        return Math.max(0f, Math.min(100f, v));
    }
}
