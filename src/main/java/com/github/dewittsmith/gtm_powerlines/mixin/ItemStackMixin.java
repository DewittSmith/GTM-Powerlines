package com.github.dewittsmith.gtm_powerlines.mixin;

import net.minecraft.world.item.ItemStack;

import com.github.dewittsmith.gtm_powerlines.wire.WireAttachment;
import com.github.dewittsmith.gtm_powerlines.wire.WireStats;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemStack.class)
public abstract class ItemStackMixin {

    @Inject(method = "hasFoil", at = @At("RETURN"), cancellable = true)
    private void gtmPowerlines$showWireSelection(CallbackInfoReturnable<Boolean> cir) {
        var stack = (ItemStack) (Object) this;
        if (WireAttachment.get(stack) != null && WireStats.of(stack.getItem()).isPresent()) {
            cir.setReturnValue(true);
        }
    }
}
