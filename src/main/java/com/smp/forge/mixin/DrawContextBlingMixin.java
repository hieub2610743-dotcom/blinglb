package com.smp.forge.mixin;

import com.smp.forge.client.ForgeItemOverlayRenderer;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DrawContext.class)
public abstract class DrawContextBlingMixin {
    @Inject(
            method = "drawItemInSlot(Lnet/minecraft/client/font/TextRenderer;Lnet/minecraft/item/ItemStack;IILjava/lang/String;)V",
            at = @At("HEAD")
    )
    private void smpForge$renderBlingOverlay(
            TextRenderer textRenderer,
            ItemStack stack,
            int x,
            int y,
            String countOverride,
            CallbackInfo ci
    ) {
        ForgeItemOverlayRenderer.renderSlotOverlay((DrawContext) (Object) this, stack, x, y);
    }
}
