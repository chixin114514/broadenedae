package io.github.ydmq.broadenedae.mixin.core;

import java.util.Map;
import java.util.function.Consumer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import appeng.menu.AEBaseMenu;

@Mixin(value = AEBaseMenu.class, remap = false)
public interface AEBaseMenuAccessor {
    @Accessor("clientActions")
    Map<String, ?> broadenedae$getClientActions();

    @Invoker("registerClientAction")
    <T> void broadenedae$invokeRegisterClientAction(String name, Class<T> parameterType, Consumer<T> handler);

    @Invoker("registerClientAction")
    void broadenedae$invokeRegisterClientAction(String name, Runnable handler);

    @Invoker("sendClientAction")
    <T> void broadenedae$invokeSendClientAction(String name, T parameter);

    @Invoker("sendClientAction")
    void broadenedae$invokeSendClientAction(String name);

    @Invoker("isClientSide")
    boolean broadenedae$invokeIsClientSide();
}
