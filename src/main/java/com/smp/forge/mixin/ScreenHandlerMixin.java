package com.smp.forge.mixin;

import com.smp.forge.server.ForgeInterceptHandler;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.collection.DefaultedList;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ScreenHandler.class)
public abstract class ScreenHandlerMixin {
    @Shadow @Final public DefaultedList<Slot> slots;
    @Shadow public abstract ItemStack getCursorStack();

    @Inject(method = "onSlotClick", at = @At("HEAD"), cancellable = true)
    private void smpForge$interceptResultClick(int slotIndex, int button, SlotActionType actionType, PlayerEntity player, CallbackInfo ci) {
        if (player.getWorld().isClient() || !(player instanceof ServerPlayerEntity sp)) return;
        if (slotIndex < 0 || slotIndex >= this.slots.size()) return;
        if (actionType != SlotActionType.PICKUP && actionType != SlotActionType.QUICK_MOVE
            && actionType != SlotActionType.SWAP && actionType != SlotActionType.THROW) {
            return;
        }
        if (ForgeInterceptHandler.tryIntercept((ScreenHandler) (Object) this, slotIndex, actionType, this.getCursorStack(), sp)) {
            ci.cancel();
        }
    }
}
