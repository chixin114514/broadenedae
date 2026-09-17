package io.github.ydmq.broadenedae.compat.gtl;

import java.util.List;
import java.util.Objects;

public record WildcardContextBinding(
        String bindingKey,
        String displayLabel,
        List<WildcardRecipeContext> contexts) {
    public WildcardContextBinding {
        Objects.requireNonNull(bindingKey, "bindingKey");
        Objects.requireNonNull(displayLabel, "displayLabel");
        Objects.requireNonNull(contexts, "contexts");
        contexts = List.copyOf(contexts);
    }
}
