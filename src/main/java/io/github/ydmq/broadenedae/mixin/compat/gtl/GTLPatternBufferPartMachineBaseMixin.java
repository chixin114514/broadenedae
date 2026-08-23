package io.github.ydmq.broadenedae.mixin.compat.gtl;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.IGridNodeListener;
import appeng.api.stacks.KeyCounter;
import io.github.ydmq.broadenedae.BroadenedAeMod;

/**
 * Injects into MEPatternBufferPartMachineBase, the class where GTLCore 1.2.3.0 moved pushPattern,
 * update, and onMainNodeStateChanged. Mixin @Inject only searches the target class's own declared
 * methods (it does not walk the inheritance chain), so these injections cannot live in the subclass
 * mixin that targets MEPatternBufferPartMachine. Each injection forwards to a @Unique entry point on
 * the subclass mixin via reflection; the subclass mixin owns all state and business logic so no
 * reflection is needed for field/helper access there.
 */
@Pseudo
@Mixin(targets = "org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEPatternBufferPartMachineBase",
        priority = 500, remap = false)
public abstract class GTLPatternBufferPartMachineBaseMixin {

    @Inject(method = "pushPattern", at = @At("HEAD"), cancellable = true)
    private void broadenedae$forwardPushPattern(IPatternDetails details, KeyCounter[] inputHolder,
            CallbackInfoReturnable<Boolean> cir) {
        broadenedae$forwardToSubclass("broadenedae$onPushPattern",
                new Class<?>[] {IPatternDetails.class, KeyCounter[].class, CallbackInfoReturnable.class},
                details, inputHolder, cir);
    }

    @Inject(method = "update", at = @At("TAIL"))
    private void broadenedae$forwardUpdate(CallbackInfo ci) {
        broadenedae$forwardToSubclass("broadenedae$onUpdate",
                new Class<?>[] {CallbackInfo.class}, ci);
    }

    @Inject(method = "onMainNodeStateChanged", at = @At("TAIL"))
    private void broadenedae$forwardMainNodeStateChanged(IGridNodeListener.State state, CallbackInfo ci) {
        broadenedae$forwardToSubclass("broadenedae$onMainNodeStateChanged",
                new Class<?>[] {IGridNodeListener.State.class, CallbackInfo.class},
                state, ci);
    }

    @Unique
    private void broadenedae$forwardToSubclass(String methodName, Class<?>[] paramTypes, Object... args) {
        try {
            Method method = broadenedae$findMethod(this.getClass(), methodName, paramTypes);
            method.invoke(this, args);
        } catch (NoSuchMethodException exception) {
            // The subclass mixin (GTLPatternBufferPartMachineMixin) did not apply; nothing to forward to.
        } catch (IllegalAccessException | InvocationTargetException exception) {
            BroadenedAeMod.LOGGER.warn("Failed to forward base mixin call to {}.", methodName, exception);
        }
    }

    @Unique
    private static Method broadenedae$findMethod(Class<?> type, String methodName, Class<?>... parameterTypes)
            throws NoSuchMethodException {
        Class<?> current = type;
        while (current != null) {
            try {
                Method method = current.getDeclaredMethod(methodName, parameterTypes);
                method.setAccessible(true);
                return method;
            } catch (NoSuchMethodException ignored) {
                current = current.getSuperclass();
            }
        }
        throw new NoSuchMethodException(methodName);
    }
}
