package com.smp.forge.client;

import com.smp.forge.network.ForgePackets;
import com.smp.forge.server.ForgeQualityHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import java.util.UUID;

public class ForgeMinigameScreen extends Screen {
    // Phases: 0=1A Bellows, 1=1B Pour, 2=2 Hammer, 3=3A Quench, 4=3B Assemble, 5=Waiting Result, 6=Result
    private static final int PH_BELLOWS = 0;
    private static final int PH_POUR = 1;
    private static final int PH_HAMMER = 2;
    private static final int PH_QUENCH = 3;
    private static final int PH_ASSEMBLE = 4;
    private static final int PH_WAITING = 5;
    private static final int PH_RESULT = 6;

    // High-contrast dark obsidian palette
    private static final int COL_PANEL_BG = 0xFF0E131B;
    private static final int COL_CARD_BG = 0xFF161E2B;
    private static final int COL_CARD_BORDER = 0xFF2D3C54;
    private static final int COL_TEXT_HI = 0xFFF8FAFC;
    private static final int COL_TEXT_DIM = 0xFF94A3B8;
    private static final int COL_GREEN = 0xFF2EE67D;
    private static final int COL_CYAN = 0xFF38BDF8;
    private static final int COL_GOLD = 0xFFFFD700;
    private static final int COL_ORANGE = 0xFFFF9F1C;
    private static final int COL_RED = 0xFFFF3B5C;
    private static final int COL_PURPLE = 0xFFC084FC;

    public static class SpotClient {
        public int index, face, lifetimeMs;
        public float nx, ny, radius;
        public boolean resolved = false;
        public long appearMs = 0L;
    }

    public static class OpenData {
        public UUID sessionId;
        public String displayName, mode, shape;
        public int tier, phaseFloor, minTotalScore, defectPhaseFloor, defectTotalFloor;
        public int maxReheats, assemblePinCount, tierColor;
        public boolean isTest, destroyAllOnFail, requireFlipFace;
        public ItemStack resultStack;

        public float bellowsTargetMin, bellowsTargetMax, bellowsHoldSeconds, bellowsCoolPerSec;
        public float moldGrooveWidth, pourSpeed, pourWobble;
        public float heatCoolPerSec, reheatPenalty, misclickPenalty;
        public float quenchSpeed, quenchZoneWidth;
        public float[] quenchZoneStarts;
        public float assembleTol, assembleSpeed;
        public long seed;
        public List<SpotClient> spots = new ArrayList<>();

        public static OpenData read(PacketByteBuf buf) {
            OpenData d = new OpenData();
            d.sessionId = buf.readUuid();
            d.displayName = buf.readString();
            d.mode = buf.readString();
            d.shape = buf.readString();
            d.tier = buf.readInt();
            d.isTest = buf.readBoolean();
            d.destroyAllOnFail = buf.readBoolean();
            d.resultStack = buf.readItemStack();

            // Tier scoring thresholds
            d.phaseFloor = buf.readInt();
            d.minTotalScore = buf.readInt();
            d.defectPhaseFloor = buf.readInt();
            d.defectTotalFloor = buf.readInt();

            // Phase 1A: Bellows
            d.bellowsTargetMin = buf.readFloat();
            d.bellowsTargetMax = buf.readFloat();
            d.bellowsHoldSeconds = buf.readFloat();
            d.bellowsCoolPerSec = buf.readFloat();

            // Phase 1B: Pour
            d.moldGrooveWidth = buf.readFloat();
            d.pourSpeed = buf.readFloat();
            d.pourWobble = buf.readFloat();

            // Phase 2: Hammer
            d.heatCoolPerSec = buf.readFloat();
            d.requireFlipFace = buf.readBoolean();
            d.maxReheats = buf.readInt();
            d.reheatPenalty = buf.readFloat();
            d.misclickPenalty = buf.readFloat();

            // Phase 3A: Quench multi-dip
            d.quenchSpeed = buf.readFloat();
            d.quenchZoneWidth = buf.readFloat();
            int qCount = buf.readInt();
            d.quenchZoneStarts = new float[Math.max(1, qCount)];
            for (int i = 0; i < qCount; i++) {
                d.quenchZoneStarts[i] = buf.readFloat();
            }

            // Phase 3B: Assemble multi-pin
            d.assemblePinCount = Math.max(1, buf.readInt());
            d.assembleTol = buf.readFloat();
            d.assembleSpeed = buf.readFloat();

            d.tierColor = buf.readInt();
            d.seed = buf.readLong();

            // Spots
            int n = buf.readInt();
            for (int i = 0; i < n; i++) {
                SpotClient s = new SpotClient();
                s.index = buf.readInt();
                s.face = buf.readInt();
                s.nx = buf.readFloat();
                s.ny = buf.readFloat();
                s.radius = buf.readFloat();
                s.lifetimeMs = buf.readInt();
                d.spots.add(s);
            }
            return d;
        }
    }

    private static class Spark {
        float x, y, vx, vy, life, maxLife;
        int color;
        Spark(float x, float y, float vx, float vy, float life, int color) {
            this.x = x; this.y = y; this.vx = vx; this.vy = vy;
            this.life = life; this.maxLife = life; this.color = color;
        }
    }

    private static class FloatingText {
        float x, y, vy, life, maxLife;
        String text;
        int color;
        FloatingText(float x, float y, String text, int color, float life) {
            this.x = x; this.y = y; this.vy = -34f; this.text = text; this.color = color;
            this.life = life; this.maxLife = life;
        }
    }

    private final OpenData data;
    private final Random rng = new Random();
    private final List<Spark> sparks = new ArrayList<>();
    private final List<FloatingText> floats = new ArrayList<>();
    private final ForgeScreenBling bling = new ForgeScreenBling();

    private int phase = PH_BELLOWS;
    private long lastFrameMs = System.currentTimeMillis();
    private long phaseStartMs = System.currentTimeMillis();
    private float shakeAmt = 0f;
    private long escConfirmUntil = 0L;
    private boolean spaceDown = false;
    private boolean mouseDown = false;
    private boolean leftKeyDown = false;
    private boolean rightKeyDown = false;

    // Layout metrics (recomputed each frame safely for any GUI scale)
    private int px, py, pw, ph;
    private int workX, workY, workW, workH;

    // Phase 1A: Bellows
    private float bellowsHeat = 48f;
    private float bellowsHoldAccum = 0f;
    private float bellowsQualitySum = 0f;
    private float bellowsQualityTime = 0f;
    private float bellowsScore = 0f;
    private boolean bellowsFinished = false;
    private float bellowsAnim = 0f;

    // Phase 1B: Pour mold
    private float pourFill = 0f;
    private float pourTimeIn = 0f;
    private float pourTimeTotal = 0f;
    private float pourTimeClock = 0f;
    private float ladleX = 0.5f;
    private float grooveX = 0.5f;
    private float pourStabilityScore = 0f;
    private float pourFillScore = 0f;
    private float pourScore = 0f;
    private boolean pourFinished = false;
    private float pourCooldown = 0f;

    // Phase 2: Hammering
    private float hammerHeat = 100f;
    private int currentFace = 0;
    private int reheatsUsed = 0;
    private int activeSpotCursor = 0;
    private float hammerDisplayScore = 100f;
    private long hammerEndDelayMs = 0L;
    private float hammerFlash = 0f;

    // Phase 3A: Quench multi-dip
    private int quenchIdx = 0;
    private float quenchCursor = 0f;
    private float quenchDir = 1f;
    private float quenchPauseTimer = 0f;
    private final float[] quenchScores;

    // Phase 3B: Assemble multi-pin
    private int assembleIdx = 0;
    private float assemblePhase = 0f;
    private float assembleOffset = 0f;
    private float assemblePauseTimer = 0f;
    private final float[] assembleScores;

    // Server result payload
    private String resQuality = "FAIL";
    private float resP1, resP1a, resP1b, resP2, resP3, resP3a, resP3b, resTotal;
    private float resLegPct, resFinePct, resStdPct;
    private String resReason = "";
    private boolean resBurnedAll = false;
    private List<ItemStack> resBurnedItems = new ArrayList<>();

    // Clickable hit-boxes stored during render
    private int btnFlipX, btnFlipY, btnFlipW, btnFlipH;
    private int btnReheatX, btnReheatY, btnReheatW, btnReheatH;
    private int btnCloseX, btnCloseY, btnCloseW, btnCloseH;
    private int btnPumpX, btnPumpY, btnPumpW, btnPumpH;

    public ForgeMinigameScreen(OpenData data) {
        super(Text.literal("Lò Rèn Siêu Hardcore"));
        this.data = data;
        this.quenchScores = new float[data.quenchZoneStarts.length];
        Arrays.fill(this.quenchScores, -1f);
        this.assembleScores = new float[data.assemblePinCount];
        Arrays.fill(this.assembleScores, -1f);
    }

    @Override
    protected void init() {
        this.lastFrameMs = System.currentTimeMillis();
        this.phaseStartMs = this.lastFrameMs;
        this.computeLayout();
    }

    private void computeLayout() {
        this.pw = Math.min(460, Math.max(320, this.width - 28));
        this.ph = Math.min(286, Math.max(228, this.height - 22));
        this.px = (this.width - this.pw) / 2;
        this.py = (this.height - this.ph) / 2;
        this.workX = this.px + 14;
        this.workY = this.py + 58;
        this.workW = this.pw - 28;
        this.workH = this.ph - 88;
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false; // handled manually for double-ESC abort safety
    }

    @Override
    public void removed() {
        this.bling.clear();
        super.removed();
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        this.computeLayout();
        long now = System.currentTimeMillis();
        float dt = Math.min(0.05f, Math.max(0.001f, (now - lastFrameMs) / 1000f));
        lastFrameMs = now;

        this.updateLogic(dt, now, mouseX);
        this.updateParticles(dt);

        // Fullscreen dark scrim
        ctx.fill(0, 0, this.width, this.height, 0xCC06090F);

        int sx = 0, sy = 0;
        if (shakeAmt > 0.1f) {
            sx = Math.round((rng.nextFloat() * 2f - 1f) * shakeAmt);
            sy = Math.round((rng.nextFloat() * 2f - 1f) * shakeAmt);
            shakeAmt = Math.max(0f, shakeAmt - dt * 26f);
        }

        ctx.getMatrices().push();
        ctx.getMatrices().translate(sx, sy, 0);

        // Main panel frame
        ForgeRendererHelper.fillBox(ctx, px, py, pw, ph, COL_PANEL_BG, data.tierColor);
        ForgeRendererHelper.fillBox(ctx, px + 1, py + 1, pw - 2, 34, 0xFF131B26, COL_CARD_BORDER);

        // Header: item icon + name + tier badge
        ctx.drawItem(data.resultStack, px + 8, py + 9);
        String tag = data.isTest ? " [TEST]" : "";
        ctx.drawTextWithShadow(textRenderer,
            data.displayName + tag, px + 30, py + 8, COL_TEXT_HI);
        String sub = String.format("Bậc %d · Đạt ≥%dđ (Mỗi khâu ≥%dđ) · HT tối đa 1%%",
            data.tier, data.minTotalScore, data.phaseFloor);
        ctx.drawTextWithShadow(textRenderer, sub, px + 30, py + 20, data.tierColor);

        // Phase tabs strip
        this.drawPhaseTabs(ctx);

        // Phase content
        switch (phase) {
            case PH_BELLOWS -> renderBellows(ctx, dt);
            case PH_POUR -> renderPour(ctx, mouseX, mouseY);
            case PH_HAMMER -> renderHammer(ctx, now, mouseX, mouseY);
            case PH_QUENCH -> renderQuench(ctx);
            case PH_ASSEMBLE -> renderAssemble(ctx);
            case PH_WAITING -> renderWaiting(ctx);
            case PH_RESULT -> renderResult(ctx);
        }

        // Particles & floating combat feedback
        for (Spark sp : sparks) {
            float a = Math.max(0f, Math.min(1f, sp.life / sp.maxLife));
            int c = ForgeRendererHelper.withAlpha(sp.color, (int) (a * 255));
            ctx.fill((int) sp.x - 1, (int) sp.y - 1, (int) sp.x + 2, (int) sp.y + 2, c);
        }
        for (FloatingText ft : floats) {
            float a = Math.max(0f, Math.min(1f, ft.life / ft.maxLife));
            int c = ForgeRendererHelper.withAlpha(ft.color, (int) (a * 255));
            ctx.drawCenteredTextWithShadow(textRenderer, ft.text, (int) ft.x, (int) ft.y, c);
        }

        // Footer hint / ESC abort notice
        int footY = py + ph - 17;
        if (phase != PH_RESULT && now < escConfirmUntil) {
            ctx.drawCenteredTextWithShadow(textRenderer,
                "⚠ Bấm ESC lần nữa để BỎ NGANG (CHÁY SẠCH NGUYÊN LIỆU!)",
                px + pw / 2, footY, COL_RED);
        } else if (phase != PH_RESULT) {
            ctx.drawCenteredTextWithShadow(textRenderer, getFooterHint(), px + pw / 2, footY, COL_TEXT_DIM);
        }

        ctx.getMatrices().pop();
    }

    private void drawPhaseTabs(DrawContext ctx) {
        String[] labels = {"1A Bễ", "1B Rót", "2 Đập", "3A Tôi", "3B Chốt"};
        int tabY = py + 38;
        int gap = 4;
        int totalW = pw - 28;
        int tabW = (totalW - gap * (labels.length - 1)) / labels.length;
        for (int i = 0; i < labels.length; i++) {
            int tx = px + 14 + i * (tabW + gap);
            int bg, border, fg;
            if (phase == PH_RESULT || phase == PH_WAITING || i < phase) {
                bg = 0xFF143126;
                border = COL_GREEN;
                fg = COL_GREEN;
            } else if (i == phase) {
                bg = 0xFF233044;
                border = COL_GOLD;
                fg = COL_GOLD;
            } else {
                bg = 0xFF121822;
                border = COL_CARD_BORDER;
                fg = COL_TEXT_DIM;
            }
            ForgeRendererHelper.fillBox(ctx, tx, tabY, tabW, 15, bg, border);
            ctx.drawCenteredTextWithShadow(textRenderer, labels[i], tx + tabW / 2, tabY + 4, fg);
        }
    }

    private String getFooterHint() {
        return switch (phase) {
            case PH_BELLOWS -> "Giữ [SPACE] hoặc Chuột trái để bơm lửa · Thả để hạ nhiệt · [ESC]×2 bỏ";
            case PH_POUR -> "Giữ [SPACE / Chuột trái] để rót · Di chuột hoặc [A/D] giữ dòng chảy · [ESC]×2 bỏ";
            case PH_HAMMER -> "Click trúng vòng sáng · [F] Lật mặt · [R] Nung lại · [ESC]×2 bỏ";
            case PH_QUENCH -> "Nhấn [SPACE / Chuột trái] đúng vùng xanh để tôi nước · Tránh vùng đỏ!";
            case PH_ASSEMBLE -> "Nhấn [SPACE / Chuột trái] đúng tâm vàng để tán đinh chốt cán!";
            default -> "Đang tính điểm & gieo xúc xắc phẩm chất từ máy chủ...";
        };
    }

    private void updateLogic(float dt, long now, int mouseX) {
        if (hammerFlash > 0f) hammerFlash = Math.max(0f, hammerFlash - dt * 4f);
        if (phase == PH_BELLOWS && !bellowsFinished) {
            boolean pumping = spaceDown || mouseDown;
            if (pumping) {
                bellowsHeat += data.bellowsCoolPerSec * 1.12f * dt;
                bellowsAnim = Math.min(1f, bellowsAnim + dt * 7f);
            } else {
                bellowsHeat -= data.bellowsCoolPerSec * dt;
                bellowsAnim = Math.max(0f, bellowsAnim - dt * 6f);
            }
            bellowsHeat = Math.max(0f, Math.min(100f, bellowsHeat));

            float lo = data.bellowsTargetMin;
            float hi = data.bellowsTargetMax;
            float mid = (lo + hi) * 0.5f;
            float half = Math.max(1f, (hi - lo) * 0.5f);
            if (bellowsHeat >= lo && bellowsHeat <= hi) {
                bellowsHoldAccum += dt;
                float off = Math.abs(bellowsHeat - mid) / half;
                bellowsQualitySum += (100f - off * 14f) * dt;
                bellowsQualityTime += dt;
                if (rng.nextFloat() < 0.35f) {
                    spawnSparks(workX + workW / 2f + (rng.nextFloat() - 0.5f) * 80f,
                        workY + 72f, 1, COL_GOLD);
                }
            } else {
                float dist = bellowsHeat < lo ? (lo - bellowsHeat) : (bellowsHeat - hi);
                float instScore = Math.max(0f, 70f - dist * 3.0f);
                bellowsQualitySum += instScore * dt * 0.30f;
                bellowsQualityTime += dt * 0.30f;
            }
            if (bellowsHoldAccum >= data.bellowsHoldSeconds) {
                bellowsFinished = true;
                bellowsScore = bellowsQualityTime > 0.01f ? Math.max(0f, Math.min(100f, bellowsQualitySum / bellowsQualityTime)) : 80f;
                long elapsed = Math.max(1L, now - phaseStartMs);
                sendAction(ForgePackets.ACT_BELLOWS_FINISH, 0, bellowsScore, 0f, elapsed);
                playSound(SoundEvents.BLOCK_FIRE_AMBIENT, 1.3f, 0.7f);
                phase = PH_POUR;
                phaseStartMs = now;
                ladleX = 0.5f;
                grooveX = 0.5f;
                pourTimeClock = 0f;
            }
        } else if (phase == PH_POUR && !pourFinished) {
            if (pourCooldown > 0f) pourCooldown -= dt;
            pourTimeClock += dt;
            float wobbleAmp = Math.min(0.32f, data.pourWobble * 0.90f);
            grooveX = 0.5f + (float) Math.sin(pourTimeClock * (1.25f + data.tier * 0.25f)) * wobbleAmp
                + (float) Math.sin(pourTimeClock * 2.7f) * (wobbleAmp * 0.22f);
            grooveX = Math.max(0.18f, Math.min(0.82f, grooveX));

            // Control ladle via A/D/Arrow keys OR mouse cursor horizontal tracking
            int laneX = workX + 26;
            int laneW = workW - 52;
            if (leftKeyDown || rightKeyDown) {
                float dir = (rightKeyDown ? 1f : 0f) - (leftKeyDown ? 1f : 0f);
                ladleX = Math.max(0.05f, Math.min(0.95f, ladleX + dir * dt * 0.90f));
            } else if (mouseX >= laneX && mouseX <= laneX + laneW) {
                float target = (mouseX - laneX) / (float) laneW;
                ladleX += (target - ladleX) * Math.min(1f, dt * 16f);
            }

            boolean pouring = spaceDown || mouseDown;
            if (pouring) {
                pourFill += data.pourSpeed * dt;
                pourTimeTotal += dt;
                float halfGroove = data.moldGrooveWidth * 0.5f;
                boolean inside = Math.abs(ladleX - grooveX) <= halfGroove;
                if (inside) {
                    pourTimeIn += dt;
                    if (rng.nextFloat() < 0.55f) {
                        spawnSparks(laneX + ladleX * laneW, workY + 92, 1, COL_ORANGE);
                    }
                } else if (rng.nextFloat() < 0.45f) {
                    spawnSparks(laneX + ladleX * laneW, workY + 92, 1, COL_RED);
                }
            }
            if (pourFill >= 1.0f) {
                finishPour(now);
            }
        } else if (phase == PH_HAMMER) {
            hammerHeat = Math.max(0f, hammerHeat - data.heatCoolPerSec * dt);
            if (hammerEndDelayMs > 0L) {
                if (now >= hammerEndDelayMs) {
                    phase = PH_QUENCH;
                    phaseStartMs = now;
                    quenchIdx = 0;
                    quenchCursor = 0f;
                    quenchDir = 1f;
                    quenchPauseTimer = 0f;
                }
                return;
            }
            SpotClient active = getCurrentActiveSpot();
            if (active != null) {
                if (active.appearMs == 0L) active.appearMs = now;
                long age = now - active.appearMs;
                if (age >= active.lifetimeMs) {
                    active.resolved = true;
                    sendAction(ForgePackets.ACT_HAMMER_MISS, active.index, 0f, 0f, age);
                    float cx = workX + active.nx * workW;
                    float cy = workY + active.ny * workH;
                    floats.add(new FloatingText(cx, cy - 8, "QUÁ HẠN!", COL_RED, 0.85f));
                    playSound(SoundEvents.BLOCK_GLASS_BREAK, 0.7f, 0.4f);
                    shakeAmt = 4f;
                    advanceSpotOrFinish(now);
                }
            }
        } else if (phase == PH_QUENCH) {
            if (quenchPauseTimer > 0f) {
                quenchPauseTimer -= dt;
                if (quenchPauseTimer <= 0f) {
                    quenchIdx++;
                    if (quenchIdx >= data.quenchZoneStarts.length) {
                        phase = PH_ASSEMBLE;
                        phaseStartMs = now;
                        assembleIdx = 0;
                        assemblePhase = 0f;
                        assemblePauseTimer = 0f;
                    } else {
                        quenchCursor = 0f;
                        quenchDir = 1f;
                    }
                }
                return;
            }
            quenchCursor += quenchDir * data.quenchSpeed * dt;
            if (quenchCursor >= 1f) { quenchCursor = 1f; quenchDir = -1f; }
            else if (quenchCursor <= 0f) { quenchCursor = 0f; quenchDir = 1f; }
        } else if (phase == PH_ASSEMBLE) {
            if (assemblePauseTimer > 0f) {
                assemblePauseTimer -= dt;
                if (assemblePauseTimer <= 0f) {
                    assembleIdx++;
                    if (assembleIdx >= data.assemblePinCount) {
                        phase = PH_WAITING;
                        phaseStartMs = now;
                    } else {
                        assemblePhase = rng.nextFloat() * (float) Math.PI;
                    }
                }
                return;
            }
            assemblePhase += data.assembleSpeed * 2.55f * dt;
            assembleOffset = (float) Math.sin(assemblePhase) * 0.42f;
        }
    }

    private void finishPour(long now) {
        if (pourFinished) return;
        pourFinished = true;
        pourStabilityScore = pourTimeTotal > 0.05f ? Math.max(0f, Math.min(100f, (pourTimeIn / pourTimeTotal) * 100f)) : 0f;
        float distFill = Math.abs(Math.min(1.12f, pourFill) - 0.98f);
        pourFillScore = Math.max(0f, Math.min(100f, 100f - distFill * 210f));
        pourScore = 0.35f * pourStabilityScore + 0.65f * pourFillScore;
        long elapsed = Math.max(1L, now - phaseStartMs);
        sendAction(ForgePackets.ACT_POUR_FINISH, 0, pourStabilityScore, pourFillScore, elapsed);
        playSound(SoundEvents.BLOCK_LAVA_POP, 1.0f, 0.8f);
        phase = PH_HAMMER;
        phaseStartMs = now;
        hammerHeat = 100f;
        activeSpotCursor = 0;
        if (!data.spots.isEmpty()) data.spots.get(0).appearMs = now;
    }

    private SpotClient getCurrentActiveSpot() {
        while (activeSpotCursor < data.spots.size() && data.spots.get(activeSpotCursor).resolved) {
            activeSpotCursor++;
        }
        return activeSpotCursor < data.spots.size() ? data.spots.get(activeSpotCursor) : null;
    }

    private void advanceSpotOrFinish(long now) {
        SpotClient next = getCurrentActiveSpot();
        if (next != null) {
            if (next.appearMs == 0L) next.appearMs = now;
        } else if (hammerEndDelayMs == 0L) {
            hammerEndDelayMs = now + 380L;
        }
    }

    private void renderBellows(DrawContext ctx, float dt) {
        ForgeRendererHelper.fillBox(ctx, workX, workY, workW, workH, COL_CARD_BG, COL_CARD_BORDER);

        float pctHold = Math.min(1f, bellowsHoldAccum / Math.max(0.1f, data.bellowsHoldSeconds));
        boolean inZone = bellowsHeat >= data.bellowsTargetMin && bellowsHeat <= data.bellowsTargetMax;

        // Title line
        ctx.drawCenteredTextWithShadow(textRenderer,
            inZone ? "🔥 GIỮ ĐÚNG VÙNG NHIỆT! ĐANG TÍCH ĐIỂM..." : "BƠM BỄ ĐƯA KIM VÀO VÙNG XANH LÁ",
            workX + workW / 2, workY + 10, inZone ? COL_GREEN : COL_ORANGE);

        // Furnace glow visual
        int fcx = workX + workW / 2;
        int fcy = workY + 56;
        int glowCol = ForgeRendererHelper.heatColor(bellowsHeat / 100f);
        ForgeRendererHelper.fillBox(ctx, fcx - 64, fcy - 24, 128, 48, 0xFF1A1210, glowCol);
        ForgeRendererHelper.drawDisc(ctx, fcx, fcy + 2, 14 + (int) (bellowsAnim * 7f), glowCol);
        ForgeRendererHelper.drawDisc(ctx, fcx, fcy + 2, 8 + (int) (bellowsAnim * 4f), 0xFFFFF3C4);
        ctx.drawCenteredTextWithShadow(textRenderer,
            String.format("%.0f°", bellowsHeat), fcx, fcy - 4, 0xFF1A1210);

        // Thermometer bar with target zone
        int barX = workX + 26;
        int barY = workY + 94;
        int barW = workW - 52;
        int barH = 24;
        ForgeRendererHelper.fillBox(ctx, barX, barY, barW, barH, 0xFF0A0F16, COL_CARD_BORDER);

        int zx = barX + Math.round((data.bellowsTargetMin / 100f) * barW);
        int zw = Math.max(8, Math.round(((data.bellowsTargetMax - data.bellowsTargetMin) / 100f) * barW));
        ctx.fill(zx, barY + 1, zx + zw, barY + barH - 1, inZone ? 0xAA2EE67D : 0x662EE67D);
        ctx.drawBorder(zx, barY, zw, barH, COL_GREEN);

        int needleX = barX + Math.round((bellowsHeat / 100f) * (barW - 4));
        ctx.fill(needleX, barY - 3, needleX + 4, barY + barH + 3, COL_TEXT_HI);

        ctx.drawTextWithShadow(textRenderer,
            String.format("Vùng chuẩn: %.0f–%.0f", data.bellowsTargetMin, data.bellowsTargetMax),
            barX, barY + 29, COL_GREEN);
        ctx.drawTextWithShadow(textRenderer,
            String.format("Giữ: %.1f / %.1fs", bellowsHoldAccum, data.bellowsHoldSeconds),
            barX + barW - 86, barY + 29, COL_GOLD);

        // Hold progress bar
        ForgeRendererHelper.drawProgressBar(ctx, barX, barY + 44, barW, 11, pctHold,
            0xFF0A0F16, inZone ? COL_GREEN : COL_CYAN, COL_CARD_BORDER);

        // Interactive pump button
        btnPumpW = 148;
        btnPumpH = 20;
        btnPumpX = workX + workW / 2 - btnPumpW / 2;
        btnPumpY = workY + workH - 28;
        boolean pumping = spaceDown || mouseDown;
        ForgeRendererHelper.fillBox(ctx, btnPumpX, btnPumpY, btnPumpW, btnPumpH,
            pumping ? 0xFF7C2D12 : 0xFF273447, pumping ? COL_ORANGE : COL_GOLD);
        ctx.drawCenteredTextWithShadow(textRenderer,
            pumping ? "🔥 ĐANG BƠM..." : "BƠM BỄ [SPACE / CLICK]",
            btnPumpX + btnPumpW / 2, btnPumpY + 6, COL_TEXT_HI);
    }

    private void renderPour(DrawContext ctx, int mouseX, int mouseY) {
        ForgeRendererHelper.fillBox(ctx, workX, workY, workW, workH, COL_CARD_BG, COL_CARD_BORDER);

        int laneX = workX + 26;
        int laneW = workW - 52;
        int laneY = workY + 46;
        int laneH = 28;

        boolean inside = Math.abs(ladleX - grooveX) <= data.moldGrooveWidth * 0.5f;
        float stab = pourTimeTotal > 0.05f ? (pourTimeIn / pourTimeTotal) * 100f : 100f;

        ctx.drawCenteredTextWithShadow(textRenderer,
            inside ? "✓ ĐANG RÓT TRÚNG RÃNH KHUÔN!" : "⚠ LỆCH RÃNH! DI CHUỘT / [A-D] THEO VÙNG VÀNG",
            workX + workW / 2, workY + 12, inside ? COL_GREEN : COL_RED);

        // Moving groove track
        ForgeRendererHelper.fillBox(ctx, laneX, laneY, laneW, laneH, 0xFF0A0F16, COL_CARD_BORDER);
        int gW = Math.max(18, Math.round(data.moldGrooveWidth * laneW));
        int gX = laneX + Math.round(grooveX * laneW) - gW / 2;
        gX = Math.max(laneX + 1, Math.min(laneX + laneW - gW - 1, gX));
        ctx.fill(gX, laneY + 2, gX + gW, laneY + laneH - 2, inside ? 0x992EE67D : 0x77FFD700);
        ctx.drawBorder(gX, laneY + 1, gW, laneH - 2, inside ? COL_GREEN : COL_GOLD);

        // Ladle & molten stream
        int lPx = laneX + Math.round(ladleX * laneW);
        ForgeRendererHelper.fillBox(ctx, lPx - 10, laneY - 14, 20, 11, 0xFF64748B, COL_TEXT_HI);
        if (spaceDown || mouseDown) {
            ctx.fill(lPx - 3, laneY - 3, lPx + 3, laneY + laneH + 26, inside ? COL_ORANGE : COL_RED);
            ctx.fill(lPx - 1, laneY - 3, lPx + 1, laneY + laneH + 26, 0xFFFFF3C4);
        } else {
            ctx.fill(lPx - 1, laneY, lPx + 1, laneY + laneH, 0x88F8FAFC);
        }

        // Fill meter + stability readout
        int moldX = workX + 26;
        int moldW = workW - 52;
        int moldY = workY + 106;
        ForgeRendererHelper.drawProgressBar(ctx, moldX, moldY, moldW, 20,
            Math.min(1f, pourFill), 0xFF0A0F16, inside ? COL_ORANGE : COL_RED, COL_GOLD);
        // Target marker at 98%
        int tX = moldX + Math.round(moldW * 0.96f);
        ctx.fill(tX, moldY - 2, tX + 2, moldY + 22, COL_GREEN);

        ctx.drawTextWithShadow(textRenderer,
            String.format("Đầy khuôn: %.0f%%", Math.min(100f, pourFill * 100f)),
            moldX, moldY + 26, COL_GOLD);
        ctx.drawTextWithShadow(textRenderer,
            String.format("Chuẩn rãnh: %.0f%%", stab),
            moldX + moldW - 92, moldY + 26, stab >= data.phaseFloor ? COL_GREEN : COL_RED);

        ctx.drawCenteredTextWithShadow(textRenderer,
            "Nhấn [ENTER] khi ≥ 95% hoặc rót đầy 100% để chuyển sang Đập Phôi",
            workX + workW / 2, workY + workH - 18, COL_TEXT_DIM);
    }

    private void renderHammer(DrawContext ctx, long now, int mouseX, int mouseY) {
        int bgCol = hammerFlash > 0f ? 0xFF2B1218 : COL_CARD_BG;
        ForgeRendererHelper.fillBox(ctx, workX, workY, workW, workH, bgCol,
            currentFace == 0 ? COL_CARD_BORDER : COL_CYAN);

        int heatCol = ForgeRendererHelper.heatColor(hammerHeat / 100f);
        ForgeRendererHelper.drawWorkpiece(ctx, data.shape, workX + 46, workY + 10, workW - 92, workH - 22, heatCol, currentFace == 1);

        // Top HUD inside anvil box: Face badge + Heat bar + Score
        String faceTxt = currentFace == 0 ? "MẶT TRƯỚC" : "MẶT SAU";
        ForgeRendererHelper.fillBox(ctx, workX + 8, workY + 7, 74, 16,
            currentFace == 0 ? 0xFF1F2937 : 0xFF0C4A6E, currentFace == 0 ? COL_ORANGE : COL_CYAN);
        ctx.drawCenteredTextWithShadow(textRenderer, faceTxt, workX + 45, workY + 11, COL_TEXT_HI);

        ForgeRendererHelper.drawProgressBar(ctx, workX + 90, workY + 9, 106, 12,
            hammerHeat / 100f, 0xFF0A0F16, heatCol, COL_CARD_BORDER);
        ctx.drawTextWithShadow(textRenderer,
            String.format("Nhiệt %.0f%%", hammerHeat), workX + 94, workY + 11, 0xFF0F172A);

        int resolved = 0;
        for (SpotClient sc : data.spots) if (sc.resolved) resolved++;
        ctx.drawTextWithShadow(textRenderer,
            String.format("Điểm: %.0f · %d/%d", hammerDisplayScore, resolved, data.spots.size()),
            workX + workW - 102, workY + 11, hammerDisplayScore >= data.phaseFloor ? COL_GREEN : COL_RED);

        // Flip [F] button & Reheat [R] button
        btnFlipW = 86; btnFlipH = 18;
        btnFlipX = workX + 8; btnFlipY = workY + workH - 25;
        SpotClient active = getCurrentActiveSpot();
        boolean needFlip = active != null && data.requireFlipFace && active.face != currentFace;
        ForgeRendererHelper.fillBox(ctx, btnFlipX, btnFlipY, btnFlipW, btnFlipH,
            needFlip ? 0xFF0284C7 : 0xFF1E293B, needFlip ? COL_GOLD : COL_CYAN);
        ctx.drawCenteredTextWithShadow(textRenderer,
            needFlip ? "LẬT MẶT [F]!" : "Lật mặt [F]", btnFlipX + btnFlipW / 2, btnFlipY + 5,
            needFlip ? COL_GOLD : COL_TEXT_HI);

        btnReheatW = 104; btnReheatH = 18;
        btnReheatX = workX + workW - btnReheatW - 8; btnReheatY = workY + workH - 25;
        boolean canReheat = reheatsUsed < data.maxReheats;
        ForgeRendererHelper.fillBox(ctx, btnReheatX, btnReheatY, btnReheatW, btnReheatH,
            canReheat ? (hammerHeat < 30f ? 0xFF7C2D12 : 0xFF1E293B) : 0xFF111827,
            canReheat ? COL_ORANGE : COL_CARD_BORDER);
        ctx.drawCenteredTextWithShadow(textRenderer,
            String.format("Nung [R] (%d/%d)", data.maxReheats - reheatsUsed, data.maxReheats),
            btnReheatX + btnReheatW / 2, btnReheatY + 5, canReheat ? COL_TEXT_HI : COL_TEXT_DIM);

        // Render active hot spot
        if (active != null) {
            if (active.appearMs == 0L) active.appearMs = now;
            int sx = workX + Math.round(active.nx * workW);
            int sy = workY + Math.round(active.ny * workH);
            int rPx = Math.max(10, Math.round(active.radius * Math.min(workW, workH) * 1.15f));
            float remain = 1f - Math.max(0f, Math.min(1f, (now - active.appearMs) / (float) active.lifetimeMs));

            if (needFlip) {
                // Big warning: flip face first!
                ForgeRendererHelper.drawRing(ctx, sx, sy, rPx + 6, COL_CYAN, 2);
                ctx.drawCenteredTextWithShadow(textRenderer,
                    "⟳ BẤM [F] LẬT SANG " + (active.face == 0 ? "MẶT TRƯỚC" : "MẶT SAU") + "!",
                    workX + workW / 2, workY + workH / 2 - 4, COL_GOLD);
                ctx.drawCenteredTextWithShadow(textRenderer,
                    String.format("Còn %.1fs", Math.max(0f, (active.lifetimeMs - (now - active.appearMs)) / 1000f)),
                    workX + workW / 2, workY + workH / 2 + 10, COL_CYAN);
            } else {
                // Shrinking timing ring + bullseye core
                int shrinkR = rPx + Math.round(remain * rPx * 0.95f);
                ForgeRendererHelper.drawDisc(ctx, sx, sy, Math.max(4, (int) (rPx * 0.42f)), COL_GOLD);
                ForgeRendererHelper.drawRing(ctx, sx, sy, rPx, remain < 0.35f ? COL_RED : COL_GREEN, 2);
                ForgeRendererHelper.drawRing(ctx, sx, sy, shrinkR, 0xFFF8FAFC, 2);
            }
        } else {
            ctx.drawCenteredTextWithShadow(textRenderer, "✓ HOÀN TẤT ĐẬP PHÔI!",
                workX + workW / 2, workY + workH / 2 - 4, COL_GREEN);
        }
    }

    private void renderQuench(DrawContext ctx) {
        ForgeRendererHelper.fillBox(ctx, workX, workY, workW, workH, COL_CARD_BG, COL_CYAN);

        int idx = Math.min(quenchIdx, data.quenchZoneStarts.length - 1);
        float zStart = data.quenchZoneStarts[idx];
        float zWidth = data.quenchZoneWidth;

        ctx.drawCenteredTextWithShadow(textRenderer,
            String.format("TÔI NƯỚC LẦN %d / %d — NHẤN [SPACE / CLICK] ĐÚNG VÙNG XANH",
                idx + 1, data.quenchZoneStarts.length),
            workX + workW / 2, workY + 14, COL_CYAN);

        // Steam basin bar
        int barX = workX + 24;
        int barW = workW - 48;
        int barY = workY + 62;
        int barH = 34;
        ForgeRendererHelper.fillBox(ctx, barX, barY, barW, barH, 0xFF0A0F16, COL_CARD_BORDER);

        // Thermal shock danger band (> 0.88)
        int shockX = barX + Math.round(0.88f * barW);
        ctx.fill(shockX, barY + 1, barX + barW - 1, barY + barH - 1, 0x99FF3B5C);
        ctx.drawCenteredTextWithShadow(textRenderer, "SỐC!", shockX + (barX + barW - shockX) / 2, barY + 13, COL_TEXT_HI);

        // Target quench band
        int gx = barX + Math.round(zStart * barW);
        int gw = Math.max(12, Math.round(zWidth * barW));
        ctx.fill(gx, barY + 1, gx + gw, barY + barH - 1, 0xAA2EE67D);
        ctx.drawBorder(gx, barY, gw, barH, COL_GOLD);

        // Moving pointer
        int cx = barX + Math.round(quenchCursor * (barW - 5));
        ctx.fill(cx, barY - 5, cx + 5, barY + barH + 5, COL_TEXT_HI);

        // Results pills for each dip
        int pY = workY + 122;
        int pW = Math.min(54, (workW - 40) / data.quenchZoneStarts.length - 4);
        int startX = workX + workW / 2 - ((pW + 4) * data.quenchZoneStarts.length) / 2;
        for (int i = 0; i < data.quenchZoneStarts.length; i++) {
            float sc = quenchScores[i];
            int bx = startX + i * (pW + 4);
            int col = sc < 0f ? (i == idx ? COL_GOLD : COL_CARD_BORDER) : (sc >= data.phaseFloor ? COL_GREEN : COL_RED);
            ForgeRendererHelper.fillBox(ctx, bx, pY, pW, 20, 0xFF0E1520, col);
            ctx.drawCenteredTextWithShadow(textRenderer,
                sc < 0f ? ("#" + (i + 1)) : String.format("%.0f", sc),
                bx + pW / 2, pY + 6, sc < 0f ? COL_TEXT_DIM : col);
        }
    }

    private void renderAssemble(DrawContext ctx) {
        ForgeRendererHelper.fillBox(ctx, workX, workY, workW, workH, COL_CARD_BG, COL_GOLD);

        int idx = Math.min(assembleIdx, data.assemblePinCount - 1);
        ctx.drawCenteredTextWithShadow(textRenderer,
            String.format("TÁN ĐINH CHỐT %d / %d — NHẤN [SPACE / CLICK] KHI TRÙNG TÂM VÀNG",
                idx + 1, data.assemblePinCount),
            workX + workW / 2, workY + 14, COL_GOLD);

        int barX = workX + 28;
        int barW = workW - 56;
        int barY = workY + 64;
        int barH = 30;
        int midX = barX + barW / 2;

        ForgeRendererHelper.fillBox(ctx, barX, barY, barW, barH, 0xFF0A0F16, COL_CARD_BORDER);

        int tolPx = Math.max(8, Math.round(data.assembleTol * barW));
        int goldPx = Math.max(3, Math.round(data.assembleTol * 0.40f * barW));
        ctx.fill(midX - tolPx, barY + 1, midX + tolPx, barY + barH - 1, 0x882EE67D);
        ctx.fill(midX - goldPx, barY + 1, midX + goldPx, barY + barH - 1, 0xCCFFD700);
        ctx.fill(midX - 1, barY - 4, midX + 1, barY + barH + 4, COL_TEXT_HI);

        // Moving rivet pin
        int pinX = midX + Math.round(assembleOffset * barW);
        ForgeRendererHelper.drawDisc(ctx, pinX, barY + barH / 2, 7, COL_ORANGE);
        ForgeRendererHelper.drawRing(ctx, pinX, barY + barH / 2, 8, COL_TEXT_HI, 1);

        // Results pills for each pin
        int pY = workY + 122;
        int pW = Math.min(54, (workW - 40) / data.assemblePinCount - 4);
        int startX = workX + workW / 2 - ((pW + 4) * data.assemblePinCount) / 2;
        for (int i = 0; i < data.assemblePinCount; i++) {
            float sc = assembleScores[i];
            int bx = startX + i * (pW + 4);
            int col = sc < 0f ? (i == idx ? COL_GOLD : COL_CARD_BORDER) : (sc >= data.phaseFloor ? COL_GREEN : COL_RED);
            ForgeRendererHelper.fillBox(ctx, bx, pY, pW, 20, 0xFF0E1520, col);
            ctx.drawCenteredTextWithShadow(textRenderer,
                sc < 0f ? ("#" + (i + 1)) : String.format("%.0f", sc),
                bx + pW / 2, pY + 6, sc < 0f ? COL_TEXT_DIM : col);
        }
    }

    private void renderWaiting(DrawContext ctx) {
        ForgeRendererHelper.fillBox(ctx, workX, workY, workW, workH, COL_CARD_BG, COL_GOLD);
        ctx.drawCenteredTextWithShadow(textRenderer, "Đang xác nhận & quay tỉ lệ phẩm chất từ máy chủ...",
            workX + workW / 2, workY + workH / 2 - 4, COL_GOLD);
    }

    private void renderResult(DrawContext ctx) {
        int accent;
        String header;
        switch (resQuality) {
            case "LEGENDARY" -> { accent = COL_GOLD; header = "★ HUYỀN THOẠI ★"; }
            case "FINE" -> { accent = COL_CYAN; header = "✦ TINH XẢO ✦"; }
            case "STANDARD" -> { accent = COL_GREEN; header = "✓ ĐẠT CHUẨN"; }
            case "DEFECT" -> { accent = COL_ORANGE; header = "⚠ PHẾ PHẨM (50% CHỈ SỐ)"; }
            default -> { accent = COL_RED; header = "🔥 THẤT BẠI · CHÁY SẠCH!"; }
        }

        ForgeRendererHelper.fillBox(ctx, workX, workY, workW, workH + 14, COL_CARD_BG, accent);
        this.bling.renderAura(ctx, workX, workY, workW, workH + 14);
        ctx.drawCenteredTextWithShadow(textRenderer, header, workX + workW / 2, workY + 10, accent);
        ctx.drawCenteredTextWithShadow(textRenderer, resReason, workX + workW / 2, workY + 23, COL_TEXT_HI);

        // Score breakdown boxes
        int bx = workX + 16;
        int bw = (workW - 44) / 3;
        int by = workY + 40;
        drawScoreCard(ctx, bx, by, bw, "1. Nung & Rót", resP1, String.format("1A:%.0f · 1B:%.0f", resP1a, resP1b));
        drawScoreCard(ctx, bx + bw + 6, by, bw, "2. Đập Phôi", resP2, "Trọng số 50%");
        drawScoreCard(ctx, bx + (bw + 6) * 2, by, bw, "3. Tôi & Chốt", resP3, String.format("3A:%.0f · 3B:%.0f", resP3a, resP3b));

        // Total score banner
        ctx.drawCenteredTextWithShadow(textRenderer,
            String.format("TỔNG ĐIỂM: %.1f / 100  (Yêu cầu ≥ %d)", resTotal, data.minTotalScore),
            workX + workW / 2, by + 44, accent);

        int infoY = by + 60;
        if ("LEGENDARY".equals(resQuality) || "FINE".equals(resQuality) || "STANDARD".equals(resQuality)) {
            ctx.drawCenteredTextWithShadow(textRenderer,
                String.format("Tỉ lệ tại %.1fđ: ★ HT %.2f%%  |  TX %.1f%%  |  ĐC %.1f%%",
                    resTotal, resLegPct, resFinePct, resStdPct),
                workX + workW / 2, infoY, COL_CYAN);
            if ("LEGENDARY".equals(resQuality)) {
                ForgeQualityHelper.EnchantGrant grant = ForgeQualityHelper.getLegendaryEnchantForItem(data.resultStack);
                String eTxt = grant != null ? ("Phù phép Huyền thoại: " + grant.labelVi()) : "Vật phẩm đạt phẩm chất Huyền thoại!";
                ctx.drawCenteredTextWithShadow(textRenderer, eTxt, workX + workW / 2, infoY + 14, COL_PURPLE);
            }
        } else if ("DEFECT".equals(resQuality)) {
            ctx.drawCenteredTextWithShadow(textRenderer,
                "⚠ Độ bền & công dụng còn 50% — có thể rèn/sửa lại trên Đe để phục hồi.",
                workX + workW / 2, infoY + 6, COL_ORANGE);
        } else if (resBurnedAll && !resBurnedItems.isEmpty()) {
            ctx.drawTextWithShadow(textRenderer, "Đã cháy sạch:", workX + 16, infoY + 4, COL_RED);
            int ix = workX + 94;
            for (int i = 0; i < Math.min(resBurnedItems.size(), 10); i++) {
                ctx.drawItem(resBurnedItems.get(i), ix + i * 20, infoY - 2);
            }
        }

        // Close button
        btnCloseW = 148;
        btnCloseH = 22;
        btnCloseX = workX + workW / 2 - btnCloseW / 2;
        btnCloseY = workY + workH - 18;
        ForgeRendererHelper.fillBox(ctx, btnCloseX, btnCloseY, btnCloseW, btnCloseH, 0xFF1F2937, accent);
        ctx.drawCenteredTextWithShadow(textRenderer, "Đóng [ENTER / ESC]", btnCloseX + btnCloseW / 2, btnCloseY + 7, COL_TEXT_HI);
        this.bling.renderSparks(ctx, workX, workY, workW, workH + 14);
    }

    private void drawScoreCard(DrawContext ctx, int x, int y, int w, String title, float val, String sub) {
        int col = val >= data.phaseFloor ? COL_GREEN : (val >= data.defectPhaseFloor ? COL_ORANGE : COL_RED);
        ForgeRendererHelper.fillBox(ctx, x, y, w, 36, 0xFF0A0F16, col);
        ctx.drawCenteredTextWithShadow(textRenderer, title, x + w / 2, y + 4, COL_TEXT_DIM);
        ctx.drawCenteredTextWithShadow(textRenderer, String.format("%.1f", val), x + w / 2, y + 14, col);
        ctx.drawCenteredTextWithShadow(textRenderer, sub, x + w / 2, y + 25, 0xFF64748B);
    }

    private void updateParticles(float dt) {
        Iterator<Spark> it = sparks.iterator();
        while (it.hasNext()) {
            Spark s = it.next();
            s.x += s.vx * dt;
            s.y += s.vy * dt;
            s.vy += 120f * dt;
            s.life -= dt;
            if (s.life <= 0f) it.remove();
        }
        Iterator<FloatingText> fit = floats.iterator();
        while (fit.hasNext()) {
            FloatingText ft = fit.next();
            ft.y += ft.vy * dt;
            ft.life -= dt;
            if (ft.life <= 0f) fit.remove();
        }
    }

    private void spawnSparks(float x, float y, int count, int color) {
        for (int i = 0; i < count; i++) {
            float vx = (rng.nextFloat() * 2f - 1f) * 95f;
            float vy = -rng.nextFloat() * 95f - 20f;
            sparks.add(new Spark(x, y, vx, vy, 0.28f + rng.nextFloat() * 0.28f, color));
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);
        mouseDown = true;
        long now = System.currentTimeMillis();

        if (phase == PH_BELLOWS) {
            bellowsHeat = Math.min(100f, bellowsHeat + 2.2f);
            playSound(SoundEvents.ENTITY_BLAZE_SHOOT, 1.8f, 0.2f);
            return true;
        }
        if (phase == PH_HAMMER) {
            if (inRect(mouseX, mouseY, btnFlipX, btnFlipY, btnFlipW, btnFlipH)) {
                doFlipFace();
                return true;
            }
            if (inRect(mouseX, mouseY, btnReheatX, btnReheatY, btnReheatW, btnReheatH)) {
                doReheat();
                return true;
            }
            if (hammerEndDelayMs == 0L && inRect(mouseX, mouseY, workX, workY, workW, workH)) {
                handleHammerClick(mouseX, mouseY, now);
                return true;
            }
            return true;
        }
        if (phase == PH_QUENCH) {
            doQuenchStop(now);
            return true;
        }
        if (phase == PH_ASSEMBLE) {
            doAssembleLock(now);
            return true;
        }
        if (phase == PH_RESULT) {
            if (inRect(mouseX, mouseY, btnCloseX, btnCloseY, btnCloseW, btnCloseH)) {
                this.close();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0) mouseDown = false;
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        long now = System.currentTimeMillis();
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if (phase == PH_RESULT) {
                this.close();
                return true;
            }
            if (now < escConfirmUntil) {
                sendAction(ForgePackets.ACT_ABORT, 0, 0f, 0f, now - phaseStartMs);
                this.close();
            } else {
                escConfirmUntil = now + 2600L;
            }
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_SPACE) {
            if (!spaceDown) {
                spaceDown = true;
                if (phase == PH_BELLOWS) {
                    bellowsHeat = Math.min(100f, bellowsHeat + 2.2f);
                    playSound(SoundEvents.ENTITY_BLAZE_SHOOT, 1.8f, 0.2f);
                } else if (phase == PH_QUENCH) {
                    doQuenchStop(now);
                } else if (phase == PH_ASSEMBLE) {
                    doAssembleLock(now);
                }
            }
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_A || keyCode == GLFW.GLFW_KEY_LEFT) { leftKeyDown = true; return true; }
        if (keyCode == GLFW.GLFW_KEY_D || keyCode == GLFW.GLFW_KEY_RIGHT) { rightKeyDown = true; return true; }
        if (keyCode == GLFW.GLFW_KEY_F && phase == PH_HAMMER) { doFlipFace(); return true; }
        if (keyCode == GLFW.GLFW_KEY_R && phase == PH_HAMMER) { doReheat(); return true; }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            if (phase == PH_POUR && pourFill >= 0.95f) {
                finishPour(now);
                return true;
            }
            if (phase == PH_RESULT) {
                this.close();
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_SPACE) spaceDown = false;
        if (keyCode == GLFW.GLFW_KEY_A || keyCode == GLFW.GLFW_KEY_LEFT) leftKeyDown = false;
        if (keyCode == GLFW.GLFW_KEY_D || keyCode == GLFW.GLFW_KEY_RIGHT) rightKeyDown = false;
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    private void handleHammerClick(double mx, double my, long now) {
        SpotClient active = getCurrentActiveSpot();
        if (active == null) return;
        float nx = (float) ((mx - workX) / Math.max(1.0, workW));
        float ny = (float) ((my - workY) / Math.max(1.0, workH));

        if (data.requireFlipFace && active.face != currentFace) {
            sendAction(ForgePackets.ACT_HAMMER_BAD_CLICK, -1, nx, ny, now - phaseStartMs);
            hammerFlash = 0.8f;
            shakeAmt = 4f;
            playSound(SoundEvents.BLOCK_ANVIL_LAND, 0.55f, 0.6f);
            return;
        }
        float dist = (float) Math.hypot(nx - active.nx, ny - active.ny);
        if (dist <= active.radius * 1.65f) {
            active.resolved = true;
            sendAction(ForgePackets.ACT_HAMMER_STRIKE, active.index, nx, ny, now - active.appearMs);
            spawnSparks((float) mx, (float) my, 12, COL_GOLD);
            playSound(SoundEvents.BLOCK_ANVIL_USE, 1.0f + rng.nextFloat() * 0.25f, 0.8f);
            shakeAmt = 3.2f;
            advanceSpotOrFinish(now);
        } else {
            sendAction(ForgePackets.ACT_HAMMER_BAD_CLICK, -1, nx, ny, now - phaseStartMs);
            hammerFlash = 0.8f;
            shakeAmt = 4.5f;
            spawnSparks((float) mx, (float) my, 6, COL_RED);
            playSound(SoundEvents.BLOCK_ANVIL_LAND, 0.55f, 0.6f);
        }
    }

    private void doFlipFace() {
        currentFace = (currentFace == 0) ? 1 : 0;
        sendAction(ForgePackets.ACT_HAMMER_FLIP, currentFace, 0f, 0f, System.currentTimeMillis() - phaseStartMs);
        playSound(SoundEvents.ITEM_ARMOR_EQUIP_IRON, 1.2f, 0.7f);
    }

    private void doReheat() {
        if (reheatsUsed >= data.maxReheats) return;
        reheatsUsed++;
        hammerHeat = 100f;
        sendAction(ForgePackets.ACT_HAMMER_REHEAT, reheatsUsed, 100f, 0f, System.currentTimeMillis() - phaseStartMs);
        floats.add(new FloatingText(workX + workW / 2f, workY + workH / 2f,
            String.format("NUNG LẠI (-%.0fđ)", data.reheatPenalty), COL_ORANGE, 0.9f));
        playSound(SoundEvents.BLOCK_FURNACE_FIRE_CRACKLE, 1.0f, 0.9f);
    }

    private void doQuenchStop(long now) {
        if (quenchPauseTimer > 0f || quenchIdx >= data.quenchZoneStarts.length) return;
        float pos = quenchCursor;
        float start = data.quenchZoneStarts[quenchIdx];
        float end = start + data.quenchZoneWidth;
        float center = (start + end) * 0.5f;
        float sc;
        String lbl;
        int col;
        if (pos >= start && pos <= end) {
            float off = Math.abs(pos - center) / Math.max(0.01f, data.quenchZoneWidth * 0.5f);
            sc = 100f - off * 20f;
            lbl = off < 0.35f ? "HOÀN HẢO!" : "CHUẨN!";
            col = off < 0.35f ? COL_GOLD : COL_GREEN;
            playSound(SoundEvents.BLOCK_LAVA_EXTINGUISH, 1.15f, 0.7f);
        } else if (pos > 0.88f) {
            sc = 10f;
            lbl = "SỐC NHIỆT!";
            col = COL_RED;
            shakeAmt = 6f;
            playSound(SoundEvents.BLOCK_GLASS_BREAK, 0.65f, 0.8f);
        } else {
            float dist = Math.min(Math.abs(pos - start), Math.abs(pos - end));
            sc = Math.max(14f, 70f - dist * 210f);
            lbl = "LỆCH!";
            col = COL_ORANGE;
            playSound(SoundEvents.BLOCK_LAVA_EXTINGUISH, 0.75f, 0.6f);
        }
        quenchScores[quenchIdx] = sc;
        sendAction(ForgePackets.ACT_QUENCH_STOP, quenchIdx, pos, 0f, now - phaseStartMs);
        floats.add(new FloatingText(workX + workW / 2f, workY + 54f, lbl + String.format(" (%.0f)", sc), col, 0.85f));
        quenchPauseTimer = 0.36f;
    }

    private void doAssembleLock(long now) {
        if (assemblePauseTimer > 0f || assembleIdx >= data.assemblePinCount) return;
        float off = Math.abs(assembleOffset);
        float tol = data.assembleTol;
        float sc;
        String lbl;
        int col;
        if (off <= tol * 0.40f) { sc = 100f; lbl = "HOÀN HẢO!"; col = COL_GOLD; }
        else if (off <= tol) { sc = 84f - (off / tol) * 16f; lbl = "KHỚP!"; col = COL_GREEN; }
        else { sc = Math.max(10f, 62f - (off - tol) * 260f); lbl = "LỆCH CHỐT!"; col = COL_RED; shakeAmt = 4f; }
        assembleScores[assembleIdx] = sc;
        sendAction(ForgePackets.ACT_ASSEMBLE_LOCK, assembleIdx, assembleOffset, 0f, now - phaseStartMs);
        floats.add(new FloatingText(workX + workW / 2f, workY + 56f, lbl + String.format(" (%.0f)", sc), col, 0.85f));
        playSound(SoundEvents.BLOCK_ANVIL_PLACE, 1.25f, 0.7f);
        assemblePauseTimer = 0.34f;
    }

    public void onServerFeedback(UUID sid, int spotIndex, String label, int color, float heat, float phaseScore) {
        if (!data.sessionId.equals(sid)) return;
        this.hammerDisplayScore = phaseScore;
        if (spotIndex >= 0 && spotIndex < data.spots.size()) {
            SpotClient sc = data.spots.get(spotIndex);
            floats.add(new FloatingText(workX + sc.nx * workW, workY + sc.ny * workH - 12f, label, color, 0.8f));
        } else {
            floats.add(new FloatingText(workX + workW / 2f, workY + 34f, label, color, 0.85f));
        }
    }

    public void onServerResult(UUID sid, String qualityCode,
                               float p1, float p1a, float p1b, float p2, float p3, float p3a, float p3b,
                               float total, float legPct, float finePct, float stdPct,
                               String reason, boolean burnedAll, List<ItemStack> burnedItems) {
        if (!data.sessionId.equals(sid)) return;
        this.resQuality = qualityCode;
        this.resP1 = p1; this.resP1a = p1a; this.resP1b = p1b;
        this.resP2 = p2;
        this.resP3 = p3; this.resP3a = p3a; this.resP3b = p3b;
        this.resTotal = total;
        this.resLegPct = legPct; this.resFinePct = finePct; this.resStdPct = stdPct;
        this.resReason = reason;
        this.resBurnedAll = burnedAll;
        this.resBurnedItems = burnedItems;
        this.phase = PH_RESULT;
        if ("LEGENDARY".equals(qualityCode)) {
            spawnSparks(workX + workW / 2f, workY + 40f, 36, COL_GOLD);
            this.bling.trigger(workX + workW / 2, workY + 46, "LEGENDARY");
        } else if ("FINE".equals(qualityCode)) {
            spawnSparks(workX + workW / 2f, workY + 40f, 22, COL_CYAN);
            this.bling.trigger(workX + workW / 2, workY + 46, "FINE");
        } else if ("FAIL".equals(qualityCode)) {
            shakeAmt = 7f;
            playSound(SoundEvents.BLOCK_ANVIL_DESTROY, 0.8f, 0.9f);
        }
    }

    private void sendAction(int action, int intArg, float f1, float f2, long elapsedMs) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeUuid(data.sessionId);
        buf.writeInt(action);
        buf.writeInt(intArg);
        buf.writeFloat(f1);
        buf.writeFloat(f2);
        buf.writeLong(elapsedMs);
        ClientPlayNetworking.send(ForgePackets.FORGE_ACTION_C2S, buf);
    }

    private void playSound(SoundEvent ev, float pitch, float vol) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null && mc.getSoundManager() != null) {
            mc.getSoundManager().play(PositionedSoundInstance.master(ev, pitch, vol));
        }
    }

    private static boolean inRect(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }
}
