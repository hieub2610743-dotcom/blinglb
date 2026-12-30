package com.smp.forge.server;

import com.smp.forge.config.ForgeConfig;
import com.smp.forge.config.ForgeConfigManager;
import com.smp.forge.config.RecipeRule;
import com.smp.forge.mixin.AnvilScreenHandlerAccessor;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.inventory.CraftingResultInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.Recipe;
import net.minecraft.screen.AnvilScreenHandler;
import net.minecraft.screen.CraftingScreenHandler;
import net.minecraft.screen.GrindstoneScreenHandler;
import net.minecraft.screen.PlayerScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.SmithingScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public class ForgeInterceptHandler {
    public static boolean tryIntercept(ScreenHandler handler, int slotIndex, SlotActionType actionType,
                                       ItemStack cursorStack, ServerPlayerEntity player) {
        ForgeConfig cfg = ForgeConfigManager.get();
        if (!cfg.enabled) return false;
        if (ForgeSessionManager.isBypassing(player.getUuid())) return false;
        if (ForgeSessionManager.hasActiveSession(player.getUuid())) return true;
        if (!cfg.affectCreative && player.getAbilities().creativeMode) return false;
        if (cfg.requireBlacksmithTag && !player.getCommandTags().contains(cfg.blacksmithTag)) return false;

        boolean isCraftTable = handler instanceof CraftingScreenHandler && slotIndex == 0 && cfg.interceptCraftingTable;
        boolean isPlayerGrid = handler instanceof PlayerScreenHandler && slotIndex == 0 && cfg.interceptPlayerGrid2x2;
        boolean isAnvil = handler instanceof AnvilScreenHandler && slotIndex == 2 && cfg.interceptAnvil;
        boolean isGrind = handler instanceof GrindstoneScreenHandler && slotIndex == 2 && cfg.interceptGrindstone;
        boolean isSmith = handler instanceof SmithingScreenHandler && slotIndex == 3 && cfg.interceptSmithingTable;

        if (!isCraftTable && !isPlayerGrid && !isAnvil && !isGrind && !isSmith) return false;

        Slot outSlot = handler.slots.get(slotIndex);
        if (!outSlot.hasStack() || !outSlot.canTakeItems(player)) return false;
        ItemStack result = outSlot.getStack().copy();

        if (actionType == SlotActionType.PICKUP && !cursorStack.isEmpty()) {
            if (!ItemStack.canCombine(cursorStack, result) || cursorStack.getCount() + result.getCount() > cursorStack.getMaxCount()) {
                return false;
            }
        }

        Identifier recipeId = null;
        if (outSlot.inventory instanceof CraftingResultInventory cri) {
            Recipe<?> last = cri.getLastRecipe();
            if (last != null) recipeId = last.getId();
        }

        int tier;
        String mode;
        String displayName = result.getName().getString();
        String shape = ForgeConfigManager.inferShapeFromItem(result);
        boolean destroyAll = cfg.destroyAllEscrowOnFail;
        int grindstoneXp = 0;
        List<ItemStack> escrow = new ArrayList<>();
        List<ItemStack> remainders = new ArrayList<>();

        if (isCraftTable || isPlayerGrid) {
            RecipeRule rule = ForgeConfigManager.findByRecipeOrItem(recipeId, result);
            if (rule == null || rule.tier <= 0) return false;
            tier = rule.tier;
            mode = "CRAFT";
            if (!rule.displayName.isBlank()) displayName = rule.displayName;
            if (!rule.shape.isBlank()) shape = rule.shape;
            destroyAll = rule.destroyBaseOnFail || cfg.destroyAllEscrowOnFail;
            int endIdx = isCraftTable ? 9 : 4;
            for (int i = 1; i <= endIdx; i++) {
                ItemStack st = handler.slots.get(i).getStack();
                if (!st.isEmpty()) {
                    escrow.add(st.copyWithCount(1));
                    if (st.getItem().hasRecipeRemainder()) {
                        remainders.add(new ItemStack(st.getItem().getRecipeRemainder()));
                    }
                    st.decrement(1);
                }
            }
        } else if (isSmith) {
            RecipeRule rule = ForgeConfigManager.findByRecipeOrItem(recipeId, result);
            tier = (rule != null && rule.tier > 0) ? rule.tier : Math.max(3, ForgeConfigManager.detectEquipmentTier(result));
            mode = "SMITHING";
            if (rule != null && !rule.displayName.isBlank()) displayName = rule.displayName;
            if (rule != null && !rule.shape.isBlank()) shape = rule.shape;
            destroyAll = true;
            for (int i = 0; i <= 2; i++) {
                ItemStack st = handler.slots.get(i).getStack();
                if (!st.isEmpty()) {
                    escrow.add(st.copyWithCount(1));
                    st.decrement(1);
                }
            }
        } else if (isAnvil) {
            AnvilScreenHandler anvil = (AnvilScreenHandler) handler;
            ItemStack in0 = handler.slots.get(0).getStack();
            ItemStack in1 = handler.slots.get(1).getStack();
            tier = Math.max(ForgeConfigManager.detectEquipmentTier(in0),
                Math.max(ForgeConfigManager.detectEquipmentTier(in1), ForgeConfigManager.detectEquipmentTier(result)));
            mode = "ANVIL";
            int xpCost = anvil.getLevelCost();
            if (!player.getAbilities().creativeMode && xpCost > 0) player.addExperienceLevels(-xpCost);
            if (!in0.isEmpty()) {
                escrow.add(in0.copyWithCount(1));
                in0.decrement(1);
            }
            int usage = ((AnvilScreenHandlerAccessor) anvil).smpForge$getRepairItemUsage();
            if (!in1.isEmpty()) {
                int take = usage > 0 ? Math.min(usage, in1.getCount()) : 1;
                escrow.add(in1.copyWithCount(take));
                in1.decrement(take);
            }
        } else {
            ItemStack in0 = handler.slots.get(0).getStack();
            ItemStack in1 = handler.slots.get(1).getStack();
            tier = Math.max(ForgeConfigManager.detectEquipmentTier(in0), ForgeConfigManager.detectEquipmentTier(in1));
            mode = "GRINDSTONE";
            grindstoneXp = estimateGrindstoneXp(in0, in1, player);
            if (!in0.isEmpty()) { escrow.add(in0.copyWithCount(1)); in0.decrement(1); }
            if (!in1.isEmpty()) { escrow.add(in1.copyWithCount(1)); in1.decrement(1); }
        }

        outSlot.setStackNoCallbacks(ItemStack.EMPTY);
        for (ItemStack rem : remainders) {
            if (!player.getInventory().insertStack(rem)) player.dropItem(rem, false);
        }

        ForgeSessionManager.setBypassing(player.getUuid(), true);
        try {
            player.closeHandledScreen();
            player.playerScreenHandler.syncState();
        } finally {
            ForgeSessionManager.setBypassing(player.getUuid(), false);
        }

        ForgeSessionManager.startSession(player, displayName, mode, shape, tier, false, destroyAll, result, escrow, grindstoneXp);
        return true;
    }

    private static int estimateGrindstoneXp(ItemStack a, ItemStack b, ServerPlayerEntity player) {
        int total = 0;
        for (ItemStack s : new ItemStack[]{a, b}) {
            if (s.isEmpty()) continue;
            for (Map.Entry<Enchantment, Integer> e : EnchantmentHelper.get(s).entrySet()) {
                if (!e.getKey().isCursed()) total += e.getKey().getMinPower(e.getValue());
            }
        }
        if (total <= 0) return 0;
        int min = (int) Math.ceil(total / 2.0);
        return min + player.getRandom().nextInt(min);
    }
}
