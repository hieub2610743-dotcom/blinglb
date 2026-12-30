package com.smp.forge.server;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.projectile.ArrowEntity;
import net.minecraft.entity.projectile.PersistentProjectileEntity;
import net.minecraft.entity.projectile.SpectralArrowEntity;
import net.minecraft.item.BowItem;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.ItemStack;

public class ForgeProjectileHandler {
    private static final String CHECKED_TAG = "smp_forge_proj_checked";

    public static void register() {
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if (!(entity instanceof ArrowEntity || entity instanceof SpectralArrowEntity)) return;
            PersistentProjectileEntity proj = (PersistentProjectileEntity) entity;
            if (proj.age > 2 || proj.getCommandTags().contains(CHECKED_TAG)) return;
            proj.addCommandTag(CHECKED_TAG);

            if (!(proj.getOwner() instanceof LivingEntity shooter)) return;

            ItemStack main = shooter.getMainHandStack();
            ItemStack off = shooter.getOffHandStack();
            boolean fromCrossbow = proj.isShotFromCrossbow();
            ItemStack weapon = ItemStack.EMPTY;

            if (fromCrossbow) {
                if (main.getItem() instanceof CrossbowItem) weapon = main;
                else if (off.getItem() instanceof CrossbowItem) weapon = off;
            } else {
                if (main.getItem() instanceof BowItem) weapon = main;
                else if (off.getItem() instanceof BowItem) weapon = off;
            }

            if (weapon.isEmpty()) return;

            // Vanilla CrossbowItem doesn't apply Enchantments.POWER automatically -> apply vanilla Bow Power formula here!
            if (fromCrossbow) {
                int powerLvl = EnchantmentHelper.getLevel(Enchantments.POWER, weapon);
                if (powerLvl > 0) {
                    proj.setDamage(proj.getDamage() + powerLvl * 0.5 + 0.5);
                }
            }

            // Defective Bow or Crossbow: halve arrow damage!
            if (ForgeQualityHelper.isDefective(weapon)) {
                proj.setDamage(proj.getDamage() * 0.5);
            }
        });
    }
}
