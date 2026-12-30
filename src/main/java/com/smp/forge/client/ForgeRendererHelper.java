package com.smp.forge.client;

import net.minecraft.client.gui.DrawContext;

public class ForgeRendererHelper {
    public static int heatColor(float heat01) {
        heat01 = Math.max(0f, Math.min(1f, heat01));
        int r, g, b;
        if (heat01 > 0.78f) {
            float t = (heat01 - 0.78f) / 0.22f;
            r = 255;
            g = (int) (205 + t * 48);
            b = (int) (72 + t * 150);
        } else if (heat01 > 0.48f) {
            float t = (heat01 - 0.48f) / 0.30f;
            r = 255;
            g = (int) (96 + t * 109);
            b = (int) (24 + t * 48);
        } else if (heat01 > 0.20f) {
            float t = (heat01 - 0.20f) / 0.28f;
            r = (int) (118 + t * 137);
            g = (int) (36 + t * 60);
            b = 26;
        } else {
            float t = heat01 / 0.20f;
            r = (int) (74 + t * 44);
            g = (int) (74 - t * 38);
            b = (int) (84 - t * 58);
        }
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    public static void drawWorkpiece(DrawContext ctx, String shape, int x, int y, int w, int h, int fillCol, boolean backFace) {
        int outline = backFace ? 0xFF38BDF8 : 0xFF201414;
        int rim = backFace ? 0xFF0EA5E9 : 0xFF8B6B4A;
        int wood = 0xFF6B4828;
        int woodDark = 0xFF4B3019;
        switch (shape) {
            case "sword" -> {
                fillBox(ctx, x + w / 2 - 15, y + 14, 30, h - 58, fillCol, outline);
                fillBox(ctx, x + w / 2 - 4, y + 20, 8, h - 72, brighten(fillCol, 28), outline);
                fillBox(ctx, x + w / 2 - 42, y + h - 46, 84, 12, rim, outline);
                fillBox(ctx, x + w / 2 - 8, y + h - 34, 16, 24, wood, outline);
            }
            case "pickaxe" -> {
                fillBox(ctx, x + 22, y + 24, w - 44, 24, fillCol, outline);
                fillBox(ctx, x + 12, y + 36, 28, 22, fillCol, outline);
                fillBox(ctx, x + w - 40, y + 36, 28, 22, fillCol, outline);
                fillBox(ctx, x + w / 2 - 8, y + 46, 16, h - 58, wood, outline);
                ctx.fill(x + w / 2 - 4, y + 50, x + w / 2 + 2, y + h - 16, woodDark);
            }
            case "axe" -> {
                fillBox(ctx, x + w / 2 - 6, y + 20, 56, 62, fillCol, outline);
                fillBox(ctx, x + w / 2 + 34, y + 26, 18, 50, brighten(fillCol, 24), outline);
                fillBox(ctx, x + w / 2 - 16, y + 16, 18, h - 28, wood, outline);
            }
            case "chestplate", "helmet", "leggings", "boots" -> {
                fillBox(ctx, x + 40, y + 20, w - 80, h - 40, fillCol, outline);
                fillBox(ctx, x + 22, y + 20, 22, 46, fillCol, outline);
                fillBox(ctx, x + w - 44, y + 20, 22, 46, fillCol, outline);
                if (backFace) {
                    ctx.drawBorder(x + 48, y + 28, w - 96, h - 56, 0xFF38BDF8);
                }
            }
            case "template" -> {
                fillBox(ctx, x + 42, y + 16, w - 84, h - 32, fillCol, outline);
                ctx.drawBorder(x + 54, y + 28, w - 108, h - 56, 0xFFFDE047);
            }
            case "anvil" -> {
                fillBox(ctx, x + 24, y + 26, w - 48, 34, fillCol, outline);
                fillBox(ctx, x + w / 2 - 22, y + 60, 44, 30, fillCol, outline);
                fillBox(ctx, x + 36, y + 90, w - 72, 26, fillCol, outline);
            }
            default -> {
                fillBox(ctx, x + 28, y + h / 2 - 34, w - 56, 68, fillCol, outline);
                ctx.fill(x + 36, y + h / 2 - 26, x + w - 36, y + h / 2 - 16, brighten(fillCol, 28));
            }
        }
    }

    public static void fillBox(DrawContext ctx, int x, int y, int w, int h, int fill, int border) {
        if (w <= 0 || h <= 0) return;
        ctx.fill(x, y, x + w, y + h, fill);
        ctx.drawBorder(x, y, w, h, border);
    }

    public static void drawRing(DrawContext ctx, int cx, int cy, int r, int color, int thickness) {
        int segs = Math.max(24, r * 2);
        int half = thickness / 2;
        int end = (thickness + 1) / 2;
        for (int i = 0; i < segs; i++) {
            double a = (Math.PI * 2.0 * i) / segs;
            int px = cx + (int) Math.round(Math.cos(a) * r);
            int py = cy + (int) Math.round(Math.sin(a) * r);
            ctx.fill(px - half, py - half, px + end, py + end, color);
        }
    }

    public static void drawDisc(DrawContext ctx, int cx, int cy, int r, int color) {
        for (int dy = -r; dy <= r; dy++) {
            int dx = (int) Math.sqrt(Math.max(0, r * r - dy * dy));
            ctx.fill(cx - dx, cy + dy, cx + dx + 1, cy + dy + 1, color);
        }
    }

    public static void drawProgressBar(DrawContext ctx, int x, int y, int w, int h, float frac, int bg, int fill, int border) {
        fillBox(ctx, x, y, w, h, bg, border);
        int fw = (int) Math.round((w - 2) * Math.max(0f, Math.min(1f, frac)));
        if (fw > 0) ctx.fill(x + 1, y + 1, x + 1 + fw, y + h - 1, fill);
    }

    public static int brighten(int argb, int delta) {
        int a = (argb >>> 24) & 0xFF;
        int r = Math.max(0, Math.min(255, ((argb >>> 16) & 0xFF) + delta));
        int g = Math.max(0, Math.min(255, ((argb >>> 8) & 0xFF) + delta));
        int b = Math.max(0, Math.min(255, (argb & 0xFF) + delta));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static int withAlpha(int rgb, int alpha) {
        return (Math.max(0, Math.min(255, alpha)) << 24) | (rgb & 0xFFFFFF);
    }
}
