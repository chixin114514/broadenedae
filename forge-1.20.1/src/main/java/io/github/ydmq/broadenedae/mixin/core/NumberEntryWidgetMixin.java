package io.github.ydmq.broadenedae.mixin.core;

import java.text.DecimalFormat;
import java.util.OptionalLong;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import appeng.client.gui.NumberEntryType;
import appeng.client.gui.widgets.ConfirmableTextField;
import appeng.client.gui.widgets.NumberEntryWidget;
import io.github.ydmq.broadenedae.core.crafting.LongCraftAmountValueSupport;
import io.github.ydmq.broadenedae.core.crafting.LongCraftNumberEntryBridge;

@Mixin(value = NumberEntryWidget.class, remap = false)
abstract class NumberEntryWidgetMixin implements LongCraftNumberEntryBridge {
    @Shadow
    private ConfirmableTextField textField;

    @Shadow
    private DecimalFormat decimalFormat;

    @Shadow
    private NumberEntryType type;

    @Shadow
    private long minValue;

    @Shadow
    private long maxValue;

    @Override
    public void broadenedae$setTextFieldMaxLength(int maxLength) {
        this.textField.setMaxLength(maxLength);
    }

    @Inject(method = "getLongValue", at = @At("HEAD"), cancellable = true)
    private void broadenedae$parseLongValueExactly(CallbackInfoReturnable<OptionalLong> cir) {
        OptionalLong parsed = LongCraftAmountValueSupport.parseExternalAmount(
                this.textField.getValue(),
                this.decimalFormat,
                this.type.amountPerUnit(),
                this.minValue,
                this.maxValue);
        cir.setReturnValue(parsed);
    }
}
