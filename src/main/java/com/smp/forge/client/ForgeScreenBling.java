package com.smp.forge.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

public final class ForgeScreenBling {
    private static final Random RNG = new Random();
    private final List<ScreenSpark> sparks = new ArrayList<>();

    private String activeQuality = "";
    private long lastFrameMs = 0L;
    private float lastDt = 0.016f;
    private long delayedChime2Ms = -1L;
    private long delayedChime3Ms = -1L;
    private long nextAmbientSparkMs = 0L;

    private float flashAlpha = 0f;
    private int flashColor = 0xFFD700;
    private int haloX = 0;
    private int haloY = 0;
    private float haloProgress = -1f;

    public void trigger(int centerX, int centerY, String qualityCode) {
        clear();
        if (!"LEGENDARY".equals(qualityCode) && !"FINE".equals(qualityCode)) {
            return;
        }

        boolean isLeg = "LEGENDARY".equals(qualityCode);
        long now = System.currentTimeMillis();
        this.activeQuality = qualityCode;
        this.haloX = centerX;
        this.haloY = centerY;
        this.haloProgress = 0f;
        this.flashColor = isLeg ? 0xFFD700 : 0xD8B4FE;
        this.flashAlpha = isLeg ? 0.24f : 0.13f;
        this.nextAmbientSparkMs = now + 180L;

        if (isLeg) {
            playGui(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 0.90f);
            playGui(SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 1.22f, 1.0f);
            playGui(SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, 1.20f, 0.78f);
            this.delayedChime2Ms = now + 170L;
            this.delayedChime3Ms = now + 330L;
        } else {
            playGui(SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 1.24f, 0.95f);
            playGui(SoundEvents.BLOCK_AMETHYST_BLOCK_RESONATE, 1.36f, 0.55f);
            this.delayedChime2Ms = now + 160L;
        }

        int total = isLeg ? 48 : 28;
        for (int i = 0; i < total; i++) {
            double angle = RNG.nextDouble() * Math.PI * 2.0;
            double speed = (isLeg ? 58 : 42) + RNG.nextDouble() * (isLeg ? 150 : 95);
            boolean golden = isLeg && RNG.nextFloat() < 0.62f;
            int color = golden
                    ? (RNG.nextBoolean() ? 0xFFD700 : 0xFFF4B8)
                    : (RNG.nextBoolean() ? 0xD8B4FE : 0x99F6FF);
            sparks.add(new ScreenSpark(
                    centerX, centerY,
                    (float) (Math.cos(angle) * speed),
                    (float) (Math.sin(angle) * speed) - 24f,
                    0.55f + RNG.nextFloat() * 0.65f,
                    golden ? 3 : 2,
                    color,
                    true
            ));
        }
    }

    /** Gọi ngay sau khi vẽ nền card kết quả để chữ luôn sắc nét */
    public void renderAura(DrawContext ctx, int x, int y, int w, int h) {
        long now = System.currentTimeMillis();
        lastDt = (lastFrameMs == 0L) ? 0.016f : Math.min(0.05f, (now - lastFrameMs) / 1000f);
        lastFrameMs = now;

        boolean isLeg = "LEGENDARY".equals(activeQuality);
        boolean isFine = "FINE".equals(activeQuality);
        if (!isLeg && !isFine) return;

        // Phát hợp âm ngọc nối tiếp
        if (delayedChime2Ms > 0L && now >= delayedChime2Ms) {
            delayedChime2Ms = -1L;
            playGui(SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, isLeg ? 1.56f : 1.62f, isLeg ? 0.88f : 0.55f);
        }
        if (delayedChime3Ms > 0L && now >= delayedChime3Ms) {
            delayedChime3Ms = -1L;
            playGui(SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 1.88f, 0.65f);
        }

        double t = now / 1000.0;
        double pulse = 0.5 + 0.5 * Math.sin(t * (isLeg ? 3.8 : 2.6));

        if (isLeg) {
            ctx.fillGradient(
                    x + 1, y + 1, x + w - 1, y + h - 1,
                    ForgeRendererHelper.withAlpha(0xFFD700, (int) (14 + pulse * 18)),
                    ForgeRendererHelper.withAlpha(0xFF9F1C, (int) (24 + pulse * 26))
            );
            ctx.drawBorder(x + 1, y + 1, w - 2, h - 2,
                    ForgeRendererHelper.withAlpha(0xFFD700, (int) (130 + pulse * 115)));
        } else {
            ctx.drawBorder(x + 1, y + 1, w - 2, h - 2,
                    ForgeRendererHelper.withAlpha(0xD8B4FE, (int) (80 + pulse * 85)));
        }

        // Vệt sáng quét chéo trên bảng kết quả
        double period = isLeg ? 2.5 : 3.2;
        double cycle = (t % period) / period;
        if (cycle < 0.42) {
            int sheenW = 28;
            int sweepX = x + (int) ((cycle / 0.42) * (w + h / 2 + sheenW)) - sheenW;
            int sheenCol = ForgeRendererHelper.withAlpha(isLeg ? 0xFFF7BE : 0xEEFAFF, isLeg ? 24 : 14);
            for (int dy = 2; dy < h - 2; dy += 2) {
                int rawX = sweepX - dy / 3;
                int sx1 = Math.max(x + 2, rawX);
                int sx2 = Math.min(x + w - 2, rawX + sheenW);
                if (sx2 > sx1) {
                    ctx.fill(sx1, y + dy, sx2, Math.min(y + h - 2, y + dy + 2), sheenCol);
                }
            }
        }
    }

    /** Gọi cuối hàm renderResult để vẽ hào quang và sao lấp lánh trên cùng */
    public void renderSparks(DrawContext ctx, int x, int y, int w, int h) {
        boolean isLeg = "LEGENDARY".equals(activeQuality);
        boolean isFine = "FINE".equals(activeQuality);
        if (!isLeg && !isFine) return;

        long now = System.currentTimeMillis();
        if (now >= nextAmbientSparkMs) {
            nextAmbientSparkMs = now + (isLeg ? 120L : 210L);
            boolean golden = isLeg && RNG.nextFloat() < 0.58f;
            int color = golden
                    ? (RNG.nextBoolean() ? 0xFFD700 : 0xFFF4B8)
                    : (RNG.nextBoolean() ? 0xD8B4FE : 0x99F6FF);
            sparks.add(new ScreenSpark(
                    x + 12 + RNG.nextFloat() * Math.max(10, w - 24),
                    y + 10 + RNG.nextFloat() * Math.max(10, h - 20),
                    0f, -10f - RNG.nextFloat() * 14f,
                    0.55f + RNG.nextFloat() * 0.45f,
                    golden ? 3 : 2,
                    color,
                    false
            ));
        }

        if (haloProgress >= 0f) {
            haloProgress += lastDt * 1.45f;
            if (haloProgress >= 1f) {
                haloProgress = -1f;
            } else {
                int r = (int) (18 + haloProgress * 84);
                int alpha = (int) ((1f - haloProgress) * 120);
                int c = ForgeRendererHelper.withAlpha(flashColor, alpha);
                ctx.drawBorder(haloX - r, haloY - r, r * 2, r * 2, c);
            }
        }

        if (flashAlpha > 0.005f) {
            ctx.fill(0, 0, ctx.getScaledWindowWidth(), ctx.getScaledWindowHeight(),
                    ForgeRendererHelper.withAlpha(flashColor, (int) (flashAlpha * 255f)));
            flashAlpha = Math.max(0f, flashAlpha - lastDt * 1.15f);
        }

        Iterator<ScreenSpark> it = sparks.iterator();
        while (it.hasNext()) {
            ScreenSpark s = it.next();
            s.age += lastDt;
            if (s.age >= s.maxAge) {
                it.remove();
                continue;
            }
            if (s.hasGravity) {
                s.vy += 120f * lastDt;
                s.vx *= 0.97f;
            }
            s.x += s.vx * lastDt;
            s.y += s.vy * lastDt;

            float lifeLeft = 1f - (s.age / s.maxAge);
            int cx = (int) s.x;
            int cy = (int) s.y;
            int arm = Math.max(1, (int) Math.round(s.size * lifeLeft));
            int glow = ForgeRendererHelper.withAlpha(s.color, (int) (lifeLeft * 210));
            int core = ForgeRendererHelper.withAlpha(0xFFFFFF, (int) (lifeLeft * 255));

            ctx.fill(cx - arm, cy, cx + arm + 1, cy + 1, glow);
            ctx.fill(cx, cy - arm, cx + 1, cy + arm + 1, glow);
            ctx.fill(cx, cy, cx + 1, cy + 1, core);
        }
    }

    public void clear() {
        sparks.clear();
        activeQuality = "";
        flashAlpha = 0f;
        haloProgress = -1f;
        delayedChime2Ms = -1L;
        delayedChime3Ms = -1L;
        lastFrameMs = 0L;
    }

    private static void playGui(SoundEvent sound, float pitch, float volume) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc != null && mc.getSoundManager() != null) {
            mc.getSoundManager().play(PositionedSoundInstance.master(sound, pitch, volume));
        }
    }

    private static final class ScreenSpark {
        float x, y, vx, vy;
        float age = 0f;
        final float maxAge;
        final int size;
        final int color;
        final boolean hasGravity;

        ScreenSpark(float x, float y, float vx, float vy, float maxAge, int size, int color, boolean hasGravity) {
            this.x = x; this.y = y; this.vx = vx; this.vy = vy;
            this.maxAge = maxAge; this.size = size; this.color = color; this.hasGravity = hasGravity;
        }
    }
}
