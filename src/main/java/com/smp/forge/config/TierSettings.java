package com.smp.forge.config;

public class TierSettings {
    public String label = "Bậc 1";
    public int phaseFloor = 58;
    public int minTotalScore = 74;
    public int defectPhaseFloor = 34;
    public int defectTotalFloor = 48;

    // Phase 1A: Bellows heat maintenance
    public float bellowsTargetMin = 68.0f;
    public float bellowsTargetMax = 84.0f;
    public float bellowsHoldSeconds = 4.0f;
    public float bellowsCoolPerSec = 18.0f;

    // Phase 1B: Pouring mold
    public float moldGrooveWidth = 0.18f;
    public float pourSpeed = 0.115f;
    public float pourWobble = 0.17f;

    // Phase 2: Hammering hot spots (both faces)
    public int spotCount = 10;
    public float spotRadius = 0.078f;
    public int spotLifetimeMs = 1950;
    public float heatCoolPerSecond = 4.5f;
    public boolean requireFlipFace = true;

    // Phase 3A: Multi-dip quenching
    public int quenchCycles = 3;
    public float quenchSpeed = 0.92f;
    public float quenchZoneWidth = 0.18f;

    // Phase 3B: Multi-pin riveting / assembly
    public int assemblePins = 2;
    public float assembleTolerance = 0.10f;
    public float assembleSpeed = 0.58f;

    public String colorHex = "#2EE67D";
    public boolean destroyBaseOnFail = true;

    public int getColorInt() {
        try {
            String hex = colorHex.startsWith("#") ? colorHex.substring(1) : colorHex;
            return 0xFF000000 | Integer.parseInt(hex, 16);
        } catch (Exception e) {
            return 0xFF2EE67D;
        }
    }
}
