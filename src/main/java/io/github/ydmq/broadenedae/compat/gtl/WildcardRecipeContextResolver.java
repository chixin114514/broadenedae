package io.github.ydmq.broadenedae.compat.gtl;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;

import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.feature.IRecipeLogicMachine;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiController;
import com.gregtechceu.gtceu.api.machine.multiblock.part.MultiblockPartMachine;
import com.lowdragmc.lowdraglib.side.fluid.FluidStack;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.chunk.LevelChunk;

public final class WildcardRecipeContextResolver {
    private static final int DEFAULT_UI_DISCOVERY_RADIUS_CHUNKS = 4;

    private WildcardRecipeContextResolver() {
    }

    public static List<WildcardRecipeContext> resolveForPatternBuffer(List<?> controllers, List<ItemStack> extraItems,
            List<FluidStack> extraFluids) {
        return resolveDistinctContexts(controllers,
                controller -> broadenedae$resolveControllerContext(controller, extraItems, extraFluids),
                WildcardRecipeContext::signature);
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

    public static List<WildcardContextBinding> resolveNearbyBindings(Level level, BlockPos origin) {
        return resolveNearbyBindings(level, origin, DEFAULT_UI_DISCOVERY_RADIUS_CHUNKS);
    }

    public static List<WildcardContextBinding> resolveNearbyBindings(Level level, BlockPos origin, int radiusChunks) {
        if (level == null || origin == null) {
            return List.of();
        }

        var resolved = new LinkedHashMap<String, WildcardRecipeContext>();
        ChunkPos center = new ChunkPos(origin);
        for (int chunkX = center.x - radiusChunks; chunkX <= center.x + radiusChunks; chunkX++) {
            for (int chunkZ = center.z - radiusChunks; chunkZ <= center.z + radiusChunks; chunkZ++) {
                if (!level.hasChunk(chunkX, chunkZ)) {
                    continue;
                }
                LevelChunk chunk = level.getChunk(chunkX, chunkZ);
                if (chunk == null) {
                    continue;
                }
                for (var blockEntity : chunk.getBlockEntities().values()) {
                    var machine = MetaMachine.getMachine(level, blockEntity.getBlockPos());
                    if (machine == null) {
                        continue;
                    }
                    broadenedae$appendMachineContexts(resolved, machine);
                }
            }
        }

        var bindings = new LinkedHashMap<String, WildcardContextBinding>();
        for (var context : resolved.values()) {
            bindings.computeIfAbsent(context.bindingKey(),
                    ignored -> new WildcardContextBinding(context.bindingKey(), context.displayLabel(),
                            List.of(context)));
        }
        return List.copyOf(bindings.values());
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

    static <T, K> List<T> resolveDistinctContexts(List<?> sources, Function<Object, T> resolver, Function<T, K> keyExtractor) {
        var resolved = new LinkedHashMap<K, T>();
        for (var source : sources) {
            var context = resolver.apply(source);
            if (context == null) {
                continue;
            }
            resolved.putIfAbsent(keyExtractor.apply(context), context);
        }
        return List.copyOf(resolved.values());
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
                buildBindingKey(recipeTypeName, recipeMachine.getChanceTier(), machineBindingKey, itemSignature,
                        fluidSignature),
                displayLabel,
                buildContextSignature(recipeTypeName, recipeMachine.getChanceTier(), machineSignature, itemSignature,
                        fluidSignature));
    }

    static String buildContextSignature(String recipeTypeName, int chanceTier, String machineSignature,
            String itemSignature, String fluidSignature) {
        return recipeTypeName
                + "|chance=" + chanceTier
                + "|machine=" + machineSignature
                + "|items=" + itemSignature
                + "|fluids=" + fluidSignature;
    }

    static String buildBindingKey(String recipeTypeName, int chanceTier, String machineBindingKey,
            String itemSignature, String fluidSignature) {
        return recipeTypeName
                + "|chance=" + chanceTier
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
                .map(stack -> stack.getItem().toString() + "x" + stack.getCount() + (stack.hasTag() ? stack.getTag() : ""))
                .sorted()
                .toList();
        return String.join(";", parts);
    }

    private static String broadenedae$fluidSignature(List<FluidStack> stacks) {
        var parts = stacks.stream()
                .filter(stack -> stack != null && !stack.isEmpty())
                .map(stack -> stack.getFluid() + "@" + stack.getAmount() + (stack.hasTag() ? stack.getTag() : ""))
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
