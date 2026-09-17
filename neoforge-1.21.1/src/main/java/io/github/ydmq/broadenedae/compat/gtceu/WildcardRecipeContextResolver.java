package io.github.ydmq.broadenedae.compat.gtceu;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.feature.IRecipeLogicMachine;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiController;
import com.gregtechceu.gtceu.api.machine.multiblock.part.MultiblockPartMachine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.FluidStack;

import io.github.ydmq.broadenedae.core.nbt.ItemStackData;

/**
 * Resolves the GTCEu machine/recipe-type contexts bound to a pattern provider by inspecting the
 * machines directly adjacent to it.
 *
 * <p>GTCEu 7.0.2 no longer exposes a per-machine chance tier ({@code
 * IRecipeCapabilityHolder#getChanceTier()} was removed), so the resolved contexts and their
 * cache signatures carry no chance-tier component. The tier used by the stable-chance subsystem is
 * this mod's own persisted metadata, not a machine property.
 */
public final class WildcardRecipeContextResolver {
    private WildcardRecipeContextResolver() {
    }

    public static ProviderContextResolution resolveForPatternProvider(Level level, BlockPos origin,
            Set<Direction> activeSides) {
        var resolved = new LinkedHashMap<String, WildcardRecipeContext>();
        for (var side : new TreeSet<>(activeSides)) {
            var machine = MetaMachine.getMachine(level, origin.relative(side));
            if (machine == null) {
                continue;
            }

            broadenedae$appendMachineContexts(resolved, machine);
        }

        if (resolved.isEmpty()) {
            return new ProviderContextResolution(false, List.of(), broadenedae$sideSignature(activeSides));
        }

        var recipeTypes = resolved.values().stream()
                .map(context -> context.recipeType().registryName.toString())
                .collect(java.util.stream.Collectors.toCollection(TreeSet::new));
        boolean shouldFilter = recipeTypes.size() == 1;
        return new ProviderContextResolution(shouldFilter, List.copyOf(resolved.values()),
                broadenedae$sideSignature(activeSides));
    }

    private static void broadenedae$appendMachineContexts(LinkedHashMap<String, WildcardRecipeContext> resolved,
            MetaMachine machine) {
        var recipeMachine = broadenedae$unwrapRecipeMachine(machine);
        if (recipeMachine != null) {
            broadenedae$addContext(resolved, recipeMachine, List.of(), List.of());
        }

        if (machine instanceof MultiblockPartMachine multiblockPart) {
            for (var controller : multiblockPart.getControllers()) {
                broadenedae$appendControllerContext(resolved, controller, List.of(), List.of());
            }
        }
    }

    private static void broadenedae$appendControllerContext(LinkedHashMap<String, WildcardRecipeContext> resolved,
            Object controller, List<ItemStack> extraItems, List<FluidStack> extraFluids) {
        var context = broadenedae$resolveControllerContext(controller, extraItems, extraFluids);
        if (context == null) {
            return;
        }
        resolved.putIfAbsent(context.signature(), context);
    }

    static WildcardRecipeContext resolveContext(IRecipeLogicMachine recipeMachine, List<ItemStack> extraItems,
            List<FluidStack> extraFluids) {
        var recipeType = recipeMachine.getRecipeType();
        if (recipeType == null) {
            return null;
        }
        String recipeTypeName = recipeType.registryName.toString();
        String itemSignature = itemSignature(extraItems);
        String fluidSignature = fluidSignature(extraFluids);
        String machineSignature;
        String machineBindingKey;
        String displayLabel;
        if (recipeMachine instanceof MetaMachine metaMachine) {
            machineSignature = machineContextSignature(metaMachine.getClass().getName(), String.valueOf(metaMachine.getPos()));
            machineBindingKey = machineBindingKey(metaMachine);
            displayLabel = contextDisplayLabel(metaMachine, recipeTypeName);
        } else {
            machineSignature = machineIdentitySignature(recipeMachine.getClass().getName(), System.identityHashCode(recipeMachine));
            machineBindingKey = machineBindingKey(recipeMachine.getClass().getName());
            displayLabel = recipeMachine.getClass().getSimpleName() + " @<runtime> | " + recipeType.registryName.getPath();
        }
        return new WildcardRecipeContext(recipeMachine, recipeType, extraItems, extraFluids,
                buildBindingKey(recipeTypeName, machineBindingKey, itemSignature, fluidSignature),
                displayLabel,
                buildContextSignature(recipeTypeName, machineSignature, itemSignature, fluidSignature));
    }

    static String buildContextSignature(String recipeTypeName, String machineSignature,
            String itemSignature, String fluidSignature) {
        return recipeTypeName
                + "|machine=" + machineSignature
                + "|items=" + itemSignature
                + "|fluids=" + fluidSignature;
    }

    static String buildBindingKey(String recipeTypeName, String machineBindingKey,
            String itemSignature, String fluidSignature) {
        return recipeTypeName
                + "|binding=" + machineBindingKey
                + "|items=" + itemSignature
                + "|fluids=" + fluidSignature;
    }

    static String machineContextSignature(String machineClassName, String position) {
        return machineClassName + "|pos=" + position;
    }

    static String machineIdentitySignature(String machineClassName, int identityHash) {
        return machineClassName + "|identity=" + identityHash;
    }

    static String machineBindingKey(MetaMachine machine) {
        if (machine == null) {
            return "machine:<null>";
        }
        var definition = machine.getDefinition();
        if (definition != null && definition.getId() != null) {
            return "definition:" + definition.getId();
        }
        return machineBindingKey(machine.getClass().getName());
    }

    static String machineBindingKey(String machineClassName) {
        return "class:" + machineClassName;
    }

    static String contextDisplayLabel(MetaMachine machine, String recipeTypeName) {
        String machineLabel = machine == null ? "Unknown Machine" : broadenedae$machineDisplayLabel(machine);
        String recipeLabel = recipeTypeName == null ? "unknown" : recipeTypeName.contains(":")
                ? recipeTypeName.substring(recipeTypeName.indexOf(':') + 1)
                : recipeTypeName;
        BlockPos pos = machine == null ? BlockPos.ZERO : machine.getPos();
        return machineLabel + " @ " + pos.getX() + "," + pos.getY() + "," + pos.getZ() + " | " + recipeLabel;
    }

    static String itemSignature(List<ItemStack> stacks) {
        return broadenedae$itemSignature(stacks);
    }

    static String fluidSignature(List<FluidStack> stacks) {
        return broadenedae$fluidSignature(stacks);
    }

    private static WildcardRecipeContext broadenedae$resolveControllerContext(Object controller, List<ItemStack> extraItems,
            List<FluidStack> extraFluids) {
        var recipeMachine = broadenedae$unwrapRecipeMachine(controller);
        if (recipeMachine == null) {
            return null;
        }
        return resolveContext(recipeMachine, extraItems, extraFluids);
    }

    private static IRecipeLogicMachine broadenedae$unwrapRecipeMachine(Object machine) {
        if (machine == null) {
            return null;
        }

        if (machine instanceof IMultiController multiController) {
            if (!multiController.isFormed()) {
                return null;
            }

            var self = multiController.self();
            if (self instanceof IRecipeLogicMachine recipeMachine) {
                return recipeMachine;
            }
        }

        if (machine instanceof IRecipeLogicMachine recipeMachine) {
            return recipeMachine;
        }

        return null;
    }

    private static void broadenedae$addContext(LinkedHashMap<String, WildcardRecipeContext> resolved,
            IRecipeLogicMachine recipeMachine, List<ItemStack> extraItems, List<FluidStack> extraFluids) {
        var context = resolveContext(recipeMachine, extraItems, extraFluids);
        if (context == null) {
            return;
        }
        resolved.putIfAbsent(context.signature(), context);
    }

    private static String broadenedae$sideSignature(Set<Direction> activeSides) {
        var names = activeSides.stream()
                .map(Direction::getName)
                .sorted()
                .toList();
        return String.join(",", names);
    }

    private static String broadenedae$itemSignature(List<ItemStack> stacks) {
        var parts = stacks.stream()
                .filter(stack -> stack != null && !stack.isEmpty())
                .map(stack -> {
                    var tag = ItemStackData.readOrNull(stack);
                    return stack.getItem() + "x" + stack.getCount() + (tag == null ? "" : tag);
                })
                .sorted()
                .toList();
        return String.join(";", parts);
    }

    private static String broadenedae$fluidSignature(List<FluidStack> stacks) {
        var parts = stacks.stream()
                .filter(stack -> stack != null && !stack.isEmpty())
                .map(stack -> stack.getFluid() + "@" + stack.getAmount()
                        + (stack.isComponentsPatchEmpty() ? "" : stack.getComponentsPatch()))
                .sorted()
                .toList();
        return String.join(";", parts);
    }

    private static String broadenedae$machineDisplayLabel(MetaMachine machine) {
        var definition = machine.getDefinition();
        if (definition == null) {
            return machine.getClass().getSimpleName();
        }
        if (definition.getId() != null) {
            return definition.getId().getPath();
        }
        String name = definition.getName();
        return name == null || name.isBlank() ? machine.getClass().getSimpleName() : name;
    }

    public record ProviderContextResolution(boolean shouldFilter, List<WildcardRecipeContext> contexts,
            String sideSignature) {
    }
}
