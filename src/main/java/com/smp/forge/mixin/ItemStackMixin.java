package com.smp.forge.mixin;

import net.minecraft.block.BlockState;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemStack.class)
public abstract class ItemStackMixin {
    @Shadow @Nullable public abstract NbtCompound getNbt();

    @Unique
    private boolean smpForge$isDefective() {
        NbtCompound nbt = this.getNbt();
        return nbt != null && nbt.getBoolean("smp_defective");
    }

    @Inject(method = "getMaxDamage", at = @At("RETURN"), cancellable = true)
    private void smpForge$halveMaxDurability(CallbackInfoReturnable<Integer> cir) {
        int orig = cir.getReturnValue();
        if (orig > 0 && smpForge$isDefective()) {
            cir.setReturnValue(Math.max(1, (int) Math.ceil(orig * 0.5)));
        }
    }

    @Inject(method = "getMiningSpeedMultiplier", at = @At("RETURN"), cancellable = true)
    private void smpForge$halveMiningSpeed(BlockState state, CallbackInfoReturnable<Float> cir) {
        float orig = cir.getReturnValue();
        if (orig > 1.0f && smpForge$isDefective()) {
            cir.setReturnValue(Math.max(1.0f, orig * 0.5f));
        }
    }
}
