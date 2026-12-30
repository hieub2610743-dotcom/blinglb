package com.smp.forge.server;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.smp.forge.config.ForgeConfig;
import com.smp.forge.config.ForgeConfigManager;
import com.smp.forge.config.ForgeStatsManager;
import com.smp.forge.config.RecipeRule;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

import java.util.Collections;
import java.util.Map;

public class ForgeCommand {
    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, env) -> dispatcher.register(
            CommandManager.literal("smpforge")
                .then(CommandManager.literal("test")
                    .then(CommandManager.argument("tier", IntegerArgumentType.integer(1, 4))
                        .executes(ctx -> {
                            ServerPlayerEntity sp = ctx.getSource().getPlayerOrThrow();
                            int tier = IntegerArgumentType.getInteger(ctx, "tier");
                            ItemStack dummy = switch (tier) {
                                case 4 -> new ItemStack(Registries.ITEM.get(new Identifier("minecraft:netherite_pickaxe")));
                                case 3 -> new ItemStack(Registries.ITEM.get(new Identifier("minecraft:diamond_sword")));
                                case 2 -> new ItemStack(Registries.ITEM.get(new Identifier("minecraft:iron_axe")));
                                default -> new ItemStack(Registries.ITEM.get(new Identifier("minecraft:shield")));
                            };
                            String shape = switch (tier) {
                                case 4 -> "pickaxe";
                                case 3 -> "sword";
                                case 2 -> "axe";
                                default -> "ingot";
                            };
                            ForgeSessionManager.startSession(sp, "Thử nghiệm Bậc " + tier, "TEST", shape, tier, true, tier == 4, dummy, Collections.emptyList(), 0);
                            return 1;
                        })))
                .then(CommandManager.literal("testitem")
                    .then(CommandManager.argument("recipe_id", StringArgumentType.word())
                        .executes(ctx -> {
                            ServerPlayerEntity sp = ctx.getSource().getPlayerOrThrow();
                            String rid = StringArgumentType.getString(ctx, "recipe_id");
                            RecipeRule rule = ForgeConfigManager.findByRecipeId(rid);
                            if (rule == null) {
                                ctx.getSource().sendError(Text.literal("Không tìm thấy công thức: " + rid));
                                return 0;
                            }
                            if (rule.tier <= 0) {
                                ctx.getSource().sendFeedback(() -> Text.literal("Công thức '" + rule.displayName + "' đang được MIỄN minigame!").formatted(Formatting.GREEN), false);
                                return 1;
                            }
                            Item item = Registries.ITEM.get(new Identifier(rule.itemId));
                            if (item == Items.AIR) {
                                ctx.getSource().sendError(Text.literal("Vật phẩm '" + rule.itemId + "' chưa có trên server (thiếu mod tương ứng)!"));
                                return 0;
                            }
                            ForgeSessionManager.startSession(sp, rule.displayName, rule.mode, rule.shape, rule.tier, true, rule.destroyBaseOnFail, new ItemStack(item, Math.max(1, rule.count)), Collections.emptyList(), 0);
                            return 1;
                        })))
                .then(CommandManager.literal("list")
                    .executes(ctx -> {
                        Map<Integer, Integer> c = ForgeConfigManager.countByTier();
                        ctx.getSource().sendFeedback(() -> Text.literal(
                            String.format("[SMP Forge] Đã nạp %d công thức: Miễn=%d | B1=%d | B2=%d | B3=%d | B4=%d",
                                ForgeConfigManager.get().recipes.size(),
                                c.get(0), c.get(1), c.get(2), c.get(3), c.get(4))).formatted(Formatting.GOLD), false);
                        return 1;
                    }))
                .then(CommandManager.literal("odds")
                    .executes(ctx -> {
                        ForgeConfig cfg = ForgeConfigManager.get();
                        StringBuilder sb = new StringBuilder("[Tỉ lệ phẩm chất · HT tối đa ")
                            .append(String.format("%.2f%%", cfg.legendaryMaxChance * 100f)).append("]\n");
                        for (int score : new int[]{74, 80, 86, 90, 95, 100}) {
                            float[] p = cfg.getQualityProbabilities(score);
                            sb.append(String.format(" • %dđ: ★ HT %.2f%% | TX %.1f%% | ĐC %.1f%%\n",
                                score, p[0] * 100f, p[1] * 100f, p[2] * 100f));
                        }
                        sb.append("Phù phép HT cấp X: Khiên->Chậm hỏng X | Cúp/Rìu/Xẻng/Cuốc/Kéo->Hiệu suất X | Kiếm->Sắc bén X | Cung/Nỏ->Sức mạnh X | Giáp->Bảo vệ X | Đinh ba->Đâm xuyên X");
                        String out = sb.toString();
                        ctx.getSource().sendFeedback(() -> Text.literal(out).formatted(Formatting.AQUA), false);
                        return 1;
                    }))
                .then(CommandManager.literal("stats")
                    .executes(ctx -> {
                        ServerPlayerEntity sp = ctx.getSource().getPlayerOrThrow();
                        ForgeStatsManager.PlayerForgeStats st = ForgeStatsManager.get(sp.getUuid(), sp.getName().getString());
                        ctx.getSource().sendFeedback(() -> Text.literal(
                            String.format("[Thống kê %s] Đạt: %d (★ HT: %d | TX: %d) | Phế phẩm: %d | Cháy: %d (B4: %d)",
                                sp.getName().getString(), st.successes, st.legendaries, st.fines,
                                st.defects, st.failures, st.tier4Burned)).formatted(Formatting.YELLOW), false);
                        return 1;
                    }))
                .then(CommandManager.literal("reload")
                    .requires(src -> src.hasPermissionLevel(2))
                    .executes(ctx -> {
                        ForgeConfigManager.load();
                        ctx.getSource().sendFeedback(() -> Text.literal(
                            String.format("[SMP Forge] Đã nạp lại config v%d (%d công thức, HT max %.2f%%)!",
                                ForgeConfigManager.get().configVersion,
                                ForgeConfigManager.get().recipes.size(),
                                ForgeConfigManager.get().legendaryMaxChance * 100f)).formatted(Formatting.GREEN), true);
                        return 1;
                    }))
        ));
    }
}
