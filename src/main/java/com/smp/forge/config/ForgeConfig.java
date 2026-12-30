package com.smp.forge.config;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ForgeConfig {
    public int configVersion = 3;
    public boolean enabled = true;
    public boolean requireBlacksmithTag = true;
    public String blacksmithTag = "smp_blacksmith";
    public boolean affectCreative = false;
    public boolean interceptCraftingTable = true;
    public boolean interceptPlayerGrid2x2 = true;
    public boolean interceptAnvil = true;
    public boolean interceptGrindstone = true;
    public boolean interceptSmithingTable = true;

    public boolean destroyAllEscrowOnFail = true;
    public boolean allowDefectOutcome = true;
    public boolean allowDefectOnTier4 = true;
    public boolean giveAshOnFail = true;
    public String ashItemId = "minecraft:gunpowder";
    public int ashCount = 1;
    public boolean broadcastTier4Burn = true;
    public boolean broadcastLegendary = true;

    // Probabilistic quality curve (Legendary max capped at 1% by default!)
    public int legendaryMinScore = 86;
    public float legendaryMinChance = 0.0005f;
    public float legendaryMaxChance = 0.01f;
    public float legendaryCurvePower = 1.35f;

    public int fineMinScore = 74;
    public float fineMinChance = 0.20f;
    public float fineMaxChance = 0.82f;

    public int reheatMaxUses = 4;
    public float reheatScorePenalty = 4.0f;
    public float misclickPenalty = 8.0f;
    public int pingGraceMs = 320;
    public int sessionTimeoutSeconds = 300;

    public Map<String, TierSettings> tiers = new HashMap<>();
    public List<RecipeRule> recipes = new ArrayList<>();

    public float getLegendaryChance(float totalScore) {
        if (totalScore < legendaryMinScore) return 0f;
        float denom = Math.max(1f, 100f - legendaryMinScore);
        float t = Math.max(0f, Math.min(1f, (totalScore - legendaryMinScore) / denom));
        float lo = Math.max(0f, Math.min(1f, legendaryMinChance));
        float hi = Math.max(lo, Math.min(1f, legendaryMaxChance));
        float pow = Math.max(0.25f, legendaryCurvePower);
        return (float) (lo + (hi - lo) * Math.pow(t, pow));
    }

    public float getFineConditionalChance(float totalScore) {
        if (totalScore < fineMinScore) return 0f;
        float denom = Math.max(1f, 100f - fineMinScore);
        float t = Math.max(0f, Math.min(1f, (totalScore - fineMinScore) / denom));
        float lo = Math.max(0f, Math.min(1f, fineMinChance));
        float hi = Math.max(lo, Math.min(1f, fineMaxChance));
        return lo + (hi - lo) * t;
    }

    /** Returns {legendaryProb, fineProb, standardProb} in 0..1 */
    public float[] getQualityProbabilities(float totalScore) {
        float pLeg = getLegendaryChance(totalScore);
        float pFine = (1f - pLeg) * getFineConditionalChance(totalScore);
        float pStd = Math.max(0f, 1f - pLeg - pFine);
        return new float[]{pLeg, pFine, pStd};
    }

    public TierSettings getTier(int tier) {
        int clamped = Math.max(1, Math.min(4, tier));
        TierSettings ts = tiers.get(String.valueOf(clamped));
        if (ts == null) {
            ts = new TierSettings();
            if (clamped == 4) {
                ts.label = "Bậc 4 · Netherite (Ác Mộng!)";
                ts.phaseFloor = 72;
                ts.minTotalScore = 86;
                ts.defectPhaseFloor = 46;
                ts.defectTotalFloor = 60;
                ts.bellowsTargetMin = 74.0f;
                ts.bellowsTargetMax = 81.0f;
                ts.bellowsHoldSeconds = 7.5f;
                ts.bellowsCoolPerSec = 33.0f;
                ts.moldGrooveWidth = 0.095f;
                ts.pourSpeed = 0.064f;
                ts.pourWobble = 0.29f;
                ts.spotCount = 24;
                ts.spotRadius = 0.050f;
                ts.spotLifetimeMs = 1150;
                ts.heatCoolPerSecond = 9.0f;
                ts.requireFlipFace = true;
                ts.quenchCycles = 6;
                ts.quenchSpeed = 1.66f;
                ts.quenchZoneWidth = 0.095f;
                ts.assemblePins = 5;
                ts.assembleTolerance = 0.048f;
                ts.assembleSpeed = 1.46f;
                ts.colorHex = "#FF3B5C";
                ts.destroyBaseOnFail = true;
            }
        }
        return ts;
    }
}
