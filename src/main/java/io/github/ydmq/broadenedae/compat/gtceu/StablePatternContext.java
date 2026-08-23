package io.github.ydmq.broadenedae.compat.gtceu;

import net.minecraft.resources.ResourceLocation;

public record StablePatternContext(ResourceLocation targetRecipeId, String inputFingerprint,
        String outputFingerprint, int chanceTier) {
    private static final String SEPARATOR = "|";

    public String serialize() {
        return this.targetRecipeId + SEPARATOR + this.inputFingerprint + SEPARATOR + this.outputFingerprint + SEPARATOR
                + this.chanceTier;
    }

    public static StablePatternContext deserialize(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }

        String[] parts = raw.split("\\|", 4);
        if (parts.length < 3) {
            return null;
        }

        var recipeId = ResourceLocation.tryParse(parts[0]);
        if (recipeId == null || parts[1].isBlank() || parts[2].isBlank()) {
            return null;
        }

        int chanceTier = -1;
        if (parts.length >= 4 && !parts[3].isBlank()) {
            try {
                chanceTier = Integer.parseInt(parts[3]);
            } catch (NumberFormatException ignored) {
                chanceTier = -1;
            }
        }

        return new StablePatternContext(recipeId, parts[1], parts[2], chanceTier);
    }
}
