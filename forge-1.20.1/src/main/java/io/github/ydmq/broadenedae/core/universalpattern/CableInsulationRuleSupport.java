package io.github.ydmq.broadenedae.core.universalpattern;

import java.util.Map;
import java.util.Set;

final class CableInsulationRuleSupport {
    private static final Map<String, CableRule> RULES = Map.of(
            "wireGtSingle", new CableRule("cableGtSingle", 144),
            "wireGtDouble", new CableRule("cableGtDouble", 288),
            "wireGtQuadruple", new CableRule("cableGtQuadruple", 576),
            "wireGtOctal", new CableRule("cableGtOctal", 1152),
            "wireGtHex", new CableRule("cableGtHex", 2304));
    private static final Set<String> CABLE_OUTPUT_PREFIXES = Set.of(
            "cableGtSingle",
            "cableGtDouble",
            "cableGtQuadruple",
            "cableGtOctal",
            "cableGtHex");
    private static final Set<String> INSULATION_FLUIDS = Set.of(
            "rubber",
            "silicone_rubber",
            "styrene_butadiene_rubber");

    private CableInsulationRuleSupport() {
    }

    static Boolean matches(String inputPrefixName, String outputPrefixName, int inputCount, int outputCount,
            boolean materialHasIngotProperty, boolean outputGeneratesItem, String fluidMaterialName, long fluidAmount) {
        var rule = RULES.get(inputPrefixName);
        if (rule == null) {
            return CABLE_OUTPUT_PREFIXES.contains(outputPrefixName) ? Boolean.FALSE : null;
        }
        if (!rule.outputPrefixName().equals(outputPrefixName)) {
            return false;
        }
        if (!materialHasIngotProperty || !outputGeneratesItem) {
            return false;
        }
        if (inputCount != outputCount) {
            return false;
        }
        if (fluidMaterialName == null || !INSULATION_FLUIDS.contains(fluidMaterialName)) {
            return false;
        }
        return fluidAmount == rule.requiredFluidAmount();
    }

    private record CableRule(String outputPrefixName, long requiredFluidAmount) {
    }
}
