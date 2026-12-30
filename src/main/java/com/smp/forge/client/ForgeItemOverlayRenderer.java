package com.smp.forge.client;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;

public final class ForgeItemOverlayRenderer {
    // Màu pha lê ngọc (Tinh xảo & Huyền thoại)
    private static final int CRYSTAL_CORE = 0xFFFFFF;
    private static final int CRYSTAL_AMETHYST = 0xD8B4FE;
    private static final int CRYSTAL_AQUA = 0x99F6FF;

    // Màu ánh vàng kim (Huyền thoại)
    private static final int GOLD_CORE = 0xFFF7BE;
    private static final int GOLD_MID = 0xFFD700;
    private static final int GOLD_DEEP = 0xFF9F1C;

    private static final int[][] STAR_ANCHORS = {
            {3, 3}, {12, 4}, {8, 10}, {13, 12}, {4, 12}
    };

    private ForgeItemOverlayRenderer() {}

    public static void renderSlotOverlay(DrawContext context, ItemStack stack, int x, int y) {
        if (stack == null || stack.isEmpty()) return;
        ForgeBlingEffects.Tier tier = ForgeBlingEffects.getTier(stack);
        if (tier == ForgeBlingEffects.Tier.NONE) return;

        double time = System.currentTimeMillis() / 1000.0;
        double phase = ((x * 31L + y * 17L) & 0xFF) * 0.0245;
        double t = time + phase;
        boolean isLeg = (tier == ForgeBlingEffects.Tier.LEGENDARY);

        MatrixStack matrices = context.getMatrices();
        matrices.push();
        // Nổi trên item 3D (~z=150..158) nhưng dưới số lượng (z=200) và tooltip ngay cả khi đang kéo (232+165<400)
        matrices.translate(0.0f, 0.0f, 165.0f);

        if (isLeg) {
            renderGoldenAura(context, x, y, t);
        } else {
            renderDiagonalSheen(context, x, y, t, 3.2, 58, 0xEEFAFF);
        }

        renderTwinkles(context, x, y, t, isLeg);

        matrices.pop();
    }

    private static void renderGoldenAura(DrawContext context, int x, int y, double t) {
        double pulse = 0.5 + 0.5 * Math.sin(t * 3.4);

        // Nền ánh vàng ấm nhấp nháy dịu
        int topAlpha = (int) (18 + pulse * 24);
        int botAlpha = (int) (34 + pulse * 38);
        context.fillGradient(
                x, y, x + 16, y + 16,
                ForgeRendererHelper.withAlpha(GOLD_MID, topAlpha),
                ForgeRendererHelper.withAlpha(GOLD_DEEP, botAlpha)
        );

        // Viền vàng 1px quanh ô đồ
        int borderAlpha = (int) (105 + pulse * 115);
        context.drawBorder(x, y, 16, 16, ForgeRendererHelper.withAlpha(GOLD_MID, borderAlpha));

        // Vệt sáng vàng quét chéo mỗi ~2.4 giây
        renderDiagonalSheen(context, x, y, t, 2.4, 92, GOLD_CORE);
    }

    private static void renderDiagonalSheen(
            DrawContext context, int x, int y, double t, double period, int alpha, int rgb
    ) {
        double cycle = (t % period) / period;
        if (cycle >= 0.45) return;

        int offset = (int) ((cycle / 0.45) * 24.0) - 7;
        int sheenColor = ForgeRendererHelper.withAlpha(rgb, alpha);
        for (int dy = 0; dy < 16; dy++) {
            int rawX = x + offset + (dy / 3);
            int sx1 = Math.max(x, rawX);
            int sx2 = Math.min(x + 16, rawX + 2);
            if (sx2 > sx1) {
                context.fill(sx1, y + dy, sx2, y + dy + 1, sheenColor);
            }
        }
    }

    private static void renderTwinkles(DrawContext context, int x, int y, double t, boolean isLeg) {
        int count = isLeg ? 3 : 2;
        for (int i = 0; i < count; i++) {
            double local = (t * (0.9 + i * 0.24) + i * 1.37) % 1.8;
            if (local > 0.65) continue;

            double brightness = Math.sin((local / 0.65) * Math.PI);
            int idx = ((int) (t * 0.55) + i * 2) % STAR_ANCHORS.length;
            int cx = x + STAR_ANCHORS[idx][0];
            int cy = y + STAR_ANCHORS[idx][1];
            int arm = (brightness > 0.72) ? 2 : 1;

            int coreRgb, glowRgb;
            if (isLeg && i % 2 == 0) {
                coreRgb = GOLD_CORE;
                glowRgb = GOLD_MID;
            } else {
                coreRgb = CRYSTAL_CORE;
                glowRgb = (i % 2 == 0) ? CRYSTAL_AMETHYST : CRYSTAL_AQUA;
            }

            drawSparkleStar(
                    context, cx, cy, arm,
                    ForgeRendererHelper.withAlpha(coreRgb, (int) (brightness * 255)),
                    ForgeRendererHelper.withAlpha(glowRgb, (int) (brightness * (isLeg ? 195 : 175)))
            );
        }
    }

    private static void drawSparkleStar(
            DrawContext context, int cx, int cy, int arm, int coreColor, int glowColor
    ) {
        context.fill(cx - arm, cy, cx + arm + 1, cy + 1, glowColor);
        context.fill(cx, cy - arm, cx + 1, cy + arm + 1, glowColor);
        context.fill(cx, cy, cx + 1, cy + 1, coreColor);
    }
}
