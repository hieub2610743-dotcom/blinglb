package com.smp.forge.server;

import com.smp.forge.config.TierSettings;
import net.minecraft.item.ItemStack;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

public class ForgeSession {
    public final UUID sessionId;
    public final UUID playerId;
    public final String displayName;
    public final String mode;
    public final String shape;
    public final int tier;
    public final boolean isTest;
    public final boolean destroyAllOnFail;
    public final TierSettings settings;
    public final ItemStack resultStack;
    public final List<ItemStack> escrowInputs;
    public final int grindstoneXp;
    public final long seed;
    public final long startedAtMs;
    public final List<HotSpot> spots;
    public final float[] quenchZoneStarts;
    public final float[] quenchScores;
    public final float[] assemblePinScores;
    public final int maxReheats;
    public final float reheatPenalty;
    public final float misclickPenalty;

    public int currentFace = 0;
    public int reheatsUsed = 0;
    public int misclicks = 0;
    public float bellowsScore = -1f;
    public float pourScore = -1f;
    public float hammerScore = -1f;
    public float lastClientHeat = 100f;
    public long pourPhaseStartMs = 0L;
    public long hammerPhaseStartMs = 0L;
    public boolean finished = false;

    public ForgeSession(UUID playerId, String displayName, String mode, String shape, int tier,
                        boolean isTest, boolean destroyAllOnFail, TierSettings settings,
                        ItemStack resultStack, List<ItemStack> escrowInputs, int grindstoneXp,
                        long seed, List<HotSpot> spots, float[] quenchZoneStarts,
                        int assemblePins, int maxReheats, float reheatPenalty, float misclickPenalty) {
        this.sessionId = UUID.randomUUID();
        this.playerId = playerId;
        this.displayName = displayName;
        this.mode = mode;
        this.shape = shape;
        this.tier = tier;
        this.isTest = isTest;
        this.destroyAllOnFail = destroyAllOnFail;
        this.settings = settings;
        this.resultStack = resultStack;
        this.escrowInputs = escrowInputs;
        this.grindstoneXp = grindstoneXp;
        this.seed = seed;
        this.startedAtMs = System.currentTimeMillis();
        this.spots = spots;
        this.quenchZoneStarts = quenchZoneStarts;
        this.quenchScores = new float[quenchZoneStarts.length];
        Arrays.fill(this.quenchScores, -1f);
        this.assemblePinScores = new float[Math.max(1, assemblePins)];
        Arrays.fill(this.assemblePinScores, -1f);
        this.maxReheats = maxReheats;
        this.reheatPenalty = reheatPenalty;
        this.misclickPenalty = misclickPenalty;
    }

    public float computeHammerScore() {
        if (spots.isEmpty()) return 100f;
        float sum = 0f;
        for (HotSpot h : spots) sum += h.score;
        float raw = sum / spots.size();
        return Math.max(0f, Math.min(100f, raw - misclicks * misclickPenalty));
    }

    public float computeQuenchScore() {
        if (quenchScores.length == 0) return 0f;
        float sum = 0f;
        for (float v : quenchScores) sum += Math.max(0f, v);
        return Math.max(0f, Math.min(100f, sum / quenchScores.length));
    }

    public float computeAssembleScore() {
        if (assemblePinScores.length == 0) return 0f;
        float sum = 0f;
        for (float v : assemblePinScores) sum += Math.max(0f, v);
        return Math.max(0f, Math.min(100f, sum / assemblePinScores.length));
    }

    public boolean allSpotsResolved() {
        for (HotSpot h : spots) {
            if (!h.hit && !h.expired) return false;
        }
        return true;
    }

    public boolean allPinsResolved() {
        for (float v : assemblePinScores) {
            if (v < 0f) return false;
        }
        return true;
    }
}
