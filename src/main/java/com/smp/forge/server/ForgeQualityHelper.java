package com.smp.forge.server;

import com.google.common.collect.Multimap;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttribute;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.item.ArmorItem;
import net.minecraft.item.BowItem;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.MiningToolItem;
import net.minecraft.item.ShearsItem;
import net.minecraft.item.ShieldItem;
import net.minecraft.item.SwordItem;
import net.minecraft.item.TridentItem;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.HashMap;
import java.util.Map;

public class ForgeQualityHelper {
    public static final String NBT_FORGED = "smp_forged";
    public static final String NBT_SMITH = "smp_forge_smith";
    public static final String NBT_SCORE = "smp_forge_score";
    public static final String NBT_QUALITY = "smp_forge_quality";
    public static final String NBT_DEFECTIVE = "smp_defective";
    public static final String NBT_DEFECT_ATTRS = "smp_defect_attrs";
    public static final String NBT_DEFECT_RENAMED = "smp_defect_renamed";
    public static final String NBT_DEFECT_OLD_NAME = "smp_defect_old_name";

    public static boolean isDefective(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasNbt()) return false;
        NbtCompound nbt = stack.getNbt();
        return nbt != null && nbt.getBoolean(NBT_DEFECTIVE);
    }

    public static String getQuality(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasNbt()) return "";
        NbtCompound nbt = stack.getNbt();
        if (nbt == null || !nbt.getBoolean(NBT_FORGED)) return "";
        if (nbt.getBoolean(NBT_DEFECTIVE)) return "DEFECT";
        return nbt.getString(NBT_QUALITY);
    }

    public static boolean isFine(ItemStack stack) {
        return "FINE".equals(getQuality(stack));
    }

    public static boolean isLegendary(ItemStack stack) {
        return "LEGENDARY".equals(getQuality(stack));
    }

    public record EnchantGrant(Enchantment enchantment, int level, String labelVi) {}

    public static EnchantGrant getLegendaryEnchantForItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        Item item = stack.getItem();
        if (item instanceof ShieldItem) {
            return new EnchantGrant(Enchantments.UNBREAKING, 10, "Chậm hỏng X");
        }
        if (item instanceof MiningToolItem || item instanceof ShearsItem) {
            return new EnchantGrant(Enchantments.EFFICIENCY, 10, "Hiệu suất X");
        }
        if (item instanceof SwordItem) {
            return new EnchantGrant(Enchantments.SHARPNESS, 10, "Sắc bén X");
        }
        if (item instanceof BowItem || item instanceof CrossbowItem) {
            return new EnchantGrant(Enchantments.POWER, 10, "Sức mạnh X");
        }
        if (item instanceof TridentItem) {
            return new EnchantGrant(Enchantments.IMPALING, 10, "Đâm xuyên X");
        }
        if (item instanceof ArmorItem) {
            return new EnchantGrant(Enchantments.PROTECTION, 10, "Bảo vệ X");
        }
        if (stack.isDamageable()) {
            return new EnchantGrant(Enchantments.UNBREAKING, 10, "Chậm hỏng X");
        }
        return null;
    }

    public static void clearDefect(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasNbt()) return;
        NbtCompound nbt = stack.getNbt();
        if (nbt == null) return;

        if (nbt.getBoolean(NBT_DEFECT_ATTRS)) {
            nbt.remove("AttributeModifiers");
            nbt.remove(NBT_DEFECT_ATTRS);
        }
        if (nbt.getBoolean(NBT_DEFECT_RENAMED)) {
            if (nbt.contains(NBT_DEFECT_OLD_NAME, 8)) {
                String oldJson = nbt.getString(NBT_DEFECT_OLD_NAME);
                Text restored = Text.Serializer.fromJson(oldJson);
                if (restored != null) stack.setCustomName(restored);
                else stack.removeCustomName();
                nbt.remove(NBT_DEFECT_OLD_NAME);
            } else {
                stack.removeCustomName();
            }
            nbt.remove(NBT_DEFECT_RENAMED);
        }
        nbt.remove(NBT_DEFECTIVE);
        stripForgeLoreLines(stack);
    }

    public static void applyQuality(ItemStack stack, String smithName, float score, String qualityCode) {
        if (stack == null || stack.isEmpty()) return;

        // Always reset any prior defect state cleanly so stats never compound downward!
        clearDefect(stack);

        if ("DEFECT".equals(qualityCode)) {
            applyDefect(stack, smithName, score);
            return;
        }

        NbtCompound nbt = stack.getOrCreateNbt();
        nbt.putBoolean(NBT_FORGED, true);
        nbt.putString(NBT_SMITH, smithName);
        nbt.putFloat(NBT_SCORE, score);
        nbt.putString(NBT_QUALITY, qualityCode);

        String tierTxt;
        Formatting color;
        switch (qualityCode) {
            case "LEGENDARY" -> {
                tierTxt = "★ Huyền thoại";
                color = Formatting.GOLD;
            }
            case "FINE" -> {
                tierTxt = "Tinh xảo";
                color = Formatting.AQUA;
            }
            default -> {
                tierTxt = "Đạt chuẩn";
                color = Formatting.GREEN;
            }
        }

        String enchantNote = null;
        if ("LEGENDARY".equals(qualityCode)) {
            if (!stack.hasCustomName()) {
                MutableText renamed = Text.literal("★ ").formatted(Formatting.GOLD)
                    .append(stack.getName().copy().formatted(Formatting.YELLOW))
                    .styled(st -> st.withItalic(false));
                stack.setCustomName(renamed);
            }
            EnchantGrant grant = getLegendaryEnchantForItem(stack);
            if (grant != null) {
                Map<Enchantment, Integer> ench = new HashMap<>(EnchantmentHelper.get(stack));
                int cur = ench.getOrDefault(grant.enchantment(), 0);
                if (cur < grant.level()) {
                    ench.put(grant.enchantment(), grant.level());
                    EnchantmentHelper.set(ench, stack);
                }
                enchantNote = grant.labelVi();
            }
        }

        NbtCompound display = stack.getOrCreateSubNbt("display");
        NbtList lore = display.contains("Lore", 9) ? display.getList("Lore", 8) : new NbtList();
        lore.add(NbtString.of(Text.Serializer.toJson(
            Text.literal(String.format("Phẩm chất: %s (%.1f/100)", tierTxt, score))
                .styled(st -> st.withItalic(false).withColor(color)))));
        if (enchantNote != null) {
            lore.add(NbtString.of(Text.Serializer.toJson(
                Text.literal("Phù phép Huyền thoại: " + enchantNote)
                    .styled(st -> st.withItalic(false).withColor(Formatting.LIGHT_PURPLE)))));
        }
        lore.add(NbtString.of(Text.Serializer.toJson(
            Text.literal("Rèn bởi: " + smithName)
                .styled(st -> st.withItalic(false).withColor(Formatting.DARK_GRAY)))));
        display.put("Lore", lore);
    }

    private static void applyDefect(ItemStack stack, String smithName, float score) {
        // Non-damageable multi-count batch: halve output count (minimum 1)
        if (!stack.isDamageable() && stack.getCount() >= 2) {
            stack.setCount(Math.max(1, stack.getCount() / 2));
        }

        NbtCompound nbt = stack.getOrCreateNbt();
        nbt.putBoolean(NBT_FORGED, true);
        nbt.putBoolean(NBT_DEFECTIVE, true);
        nbt.putString(NBT_SMITH, smithName);
        nbt.putFloat(NBT_SCORE, score);
        nbt.putString(NBT_QUALITY, "DEFECT");

        // Record original custom name if present so re-forging restores cleanly
        if (stack.hasCustomName()) {
            nbt.putString(NBT_DEFECT_OLD_NAME, Text.Serializer.toJson(stack.getName()));
        }
        nbt.putBoolean(NBT_DEFECT_RENAMED, true);
        MutableText defectName = Text.literal("[Phế phẩm] ").formatted(Formatting.GOLD)
            .append(stack.getName().copy().formatted(Formatting.RED))
            .styled(st -> st.withItalic(false));
        stack.setCustomName(defectName);

        // Halve positive attribute modifiers (read from base Item so halving never compounds!)
        // Leave negative GENERIC_ATTACK_SPEED untouched so weapons don't accidentally swing faster.
        boolean wroteAttrs = false;
        nbt.remove("AttributeModifiers");
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            Multimap<EntityAttribute, EntityAttributeModifier> mods = stack.getItem().getAttributeModifiers(slot);
            if (mods == null || mods.isEmpty()) continue;
            for (Map.Entry<EntityAttribute, EntityAttributeModifier> entry : mods.entries()) {
                EntityAttribute attr = entry.getKey();
                EntityAttributeModifier mod = entry.getValue();
                double origVal = mod.getValue();
                double newVal = origVal;
                if (attr == EntityAttributes.GENERIC_ATTACK_SPEED && origVal < 0.0) {
                    newVal = origVal;
                } else if (attr == EntityAttributes.GENERIC_ATTACK_DAMAGE
                    && mod.getOperation() == EntityAttributeModifier.Operation.ADDITION
                    && origVal > 0.0) {
                    // Player base fist damage is 1.0 -> halve TOTAL displayed attack damage accurately!
                    newVal = Math.max(0.0, (1.0 + origVal) * 0.5 - 1.0);
                } else if (origVal > 0.0) {
                    newVal = origVal * 0.5;
                }
                stack.addAttributeModifier(attr,
                    new EntityAttributeModifier(mod.getId(), mod.getName(), newVal, mod.getOperation()),
                    slot);
                wroteAttrs = true;
            }
        }
        if (wroteAttrs) {
            nbt.putBoolean(NBT_DEFECT_ATTRS, true);
        }

        // Clamp existing durability damage if needed
        if (stack.isDamageable()) {
            int maxDmg = stack.getMaxDamage(); // already halved by ItemStackMixin!
            if (maxDmg > 1 && stack.getDamage() >= maxDmg) {
                stack.setDamage(maxDmg - 1);
            }
        }

        NbtCompound display = stack.getOrCreateSubNbt("display");
        NbtList lore = display.contains("Lore", 9) ? display.getList("Lore", 8) : new NbtList();
        lore.add(NbtString.of(Text.Serializer.toJson(
            Text.literal(String.format("Phẩm chất: Phế phẩm (%.1f/100)", score))
                .styled(st -> st.withItalic(false).withColor(Formatting.GOLD)))));
        lore.add(NbtString.of(Text.Serializer.toJson(
            Text.literal("⚠ Độ bền & công dụng chỉ còn 50% bình thường!")
                .styled(st -> st.withItalic(false).withColor(Formatting.RED)))));
        lore.add(NbtString.of(Text.Serializer.toJson(
            Text.literal("Có thể sửa/rèn lại đạt chuẩn trên Đe để phục hồi.")
                .styled(st -> st.withItalic(false).withColor(Formatting.GRAY)))));
        lore.add(NbtString.of(Text.Serializer.toJson(
            Text.literal("Rèn bởi: " + smithName)
                .styled(st -> st.withItalic(false).withColor(Formatting.DARK_GRAY)))));
        display.put("Lore", lore);
    }

    private static void stripForgeLoreLines(ItemStack stack) {
        NbtCompound display = stack.getSubNbt("display");
        if (display == null || !display.contains("Lore", 9)) return;
        NbtList oldLore = display.getList("Lore", 8);
        NbtList kept = new NbtList();
        for (int i = 0; i < oldLore.size(); i++) {
            String raw = oldLore.getString(i);
            if (raw.contains("Phẩm chất:") || raw.contains("Rèn bởi:")
                || raw.contains("Phù phép Huyền thoại:")
                || raw.contains("chỉ còn 50%")
                || raw.contains("Có thể sửa/rèn lại đạt chuẩn")) {
                continue;
            }
            kept.add(NbtString.of(raw));
        }
        if (kept.isEmpty()) display.remove("Lore");
        else display.put("Lore", kept);
    }
}
