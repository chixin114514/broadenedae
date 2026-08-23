package io.github.ydmq.broadenedae.core.universalpattern.reborn;

import java.util.function.Supplier;

import net.minecraft.network.chat.Component;

public final class WildcardTexts {
    private WildcardTexts() {
    }

    public static String tr(String key) {
        return Component.translatable(key).getString();
    }

    public static Supplier<String> ts(String key) {
        return () -> Component.translatable(key).getString();
    }
}
