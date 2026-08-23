package io.github.ydmq.broadenedae.mixin.compat.gtl;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.common.collect.BiMap;

import org.apache.commons.lang3.tuple.Pair;
import org.gtlcore.gtlcore.integration.ae2.AEUtils;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import appeng.api.crafting.IPatternDetails;
import appeng.blockentity.crafting.IMolecularAssemblerSupportedPattern;
import appeng.crafting.pattern.AECraftingPattern;
import appeng.crafting.pattern.AEProcessingPattern;
import io.github.ydmq.broadenedae.BroadenedAeMod;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalPatternSupport;
import io.github.ydmq.broadenedae.core.universalpattern.WildcardPatternCompileService;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 把万能样板(合成)在 GTLCore 分子操纵者端口（MEMolecularAssemblerIOPartMachine）里
 * 展开成全部真实合成配方：
 * <ul>
 * <li>源槽位的第一条配方经 {@code AEUtils.createProcessingFromCraftPattern} 转换后按
 * 原生流程 forcePut 进 {@code patternSlotMap}（getPatternDetailsAsProcessing HEAD 注入）。</li>
 * <li>其余配方占用空闲物理槽位注册（BiMap 双射约束），pushPattern 仅用槽位查
 * {@code toolsSlotMap}，不回读库存，空槽占用安全。</li>
 * <li>展开失败一律 warn 一次并降级为单配方/不可见，绝不让机器崩溃。</li>
 * </ul>
 */
@Pseudo
@Mixin(targets = "org.gtlcore.gtlcore.common.machine.multiblock.part.ae.MEMolecularAssemblerIOPartMachine",
        remap = false, priority = 500)
abstract class GTLMolecularAssemblerIOPartMachineMixin {
    @Unique
    private static final String AE_UTILS_CLASS = "org.gtlcore.gtlcore.integration.ae2.AEUtils";
    @Unique
    private static volatile Method broadenedae$hasContainerItemsMethod;
    @Unique
    private static volatile boolean broadenedae$conversionWarned;
    @Unique
    private final Map<Integer, List<Integer>> broadenedae$claimedVariantSlots = new HashMap<>();

    @Inject(method = "getPatternDetailsAsProcessing(Lnet/minecraft/world/item/ItemStack;I)Lappeng/api/crafting/IPatternDetails;",
            at = @At("HEAD"), cancellable = true, remap = false)
    private void broadenedae$convertCraftingWildcard(ItemStack stack, int slot,
            CallbackInfoReturnable<IPatternDetails> cir) {
        if (stack == null || stack.isEmpty() || !UniversalPatternSupport.isCraftingWildcardPattern(stack)) {
            return;
        }
        try {
            List<IPatternDetails> variants = broadenedae$compiledCraftingVariants(stack, slot);
            IPatternDetails converted = null;
            for (IPatternDetails variant : variants) {
                converted = broadenedae$convertCraftVariant(variant, slot);
                if (converted != null) {
                    break;
                }
            }
            cir.setReturnValue(converted);
        } catch (RuntimeException exception) {
            broadenedae$warnConversionOnce(exception);
            cir.setReturnValue(null);
        }
    }

    @Inject(method = "onPatternChange(I)V", at = @At("TAIL"), remap = false)
    private void broadenedae$reconcileAfterPatternChange(int slot, CallbackInfo ci) {
        broadenedae$reconcileVariantClaims();
    }

    @Inject(method = "init(Ljava/util/Set;)V", at = @At("TAIL"), remap = false)
    private void broadenedae$reconcileAfterInit(Set<?> positions, CallbackInfo ci) {
        broadenedae$reconcileVariantClaims();
    }

    @Inject(method = "clear()V", at = @At("TAIL"), remap = false)
    private void broadenedae$dropClaimsOnClear(CallbackInfo ci) {
        this.broadenedae$claimedVariantSlots.clear();
    }

    @Unique
    private void broadenedae$reconcileVariantClaims() {
        try {
            Level level = (Level) broadenedae$invokeNoArgs(this, "getLevel");
            if (level == null || level.isClientSide()) {
                return;
            }

            @SuppressWarnings("unchecked")
            BiMap<IPatternDetails, Integer> slotMap =
                    (BiMap<IPatternDetails, Integer>) broadenedae$getFieldValue(this, "patternSlotMap");
            Object transferList = broadenedae$getFieldValue(this, "mutableItemTransferList");
            if (slotMap == null || transferList == null) {
                return;
            }

            for (List<Integer> claims : this.broadenedae$claimedVariantSlots.values()) {
                for (Integer claimedSlot : claims) {
                    slotMap.inverse().remove(claimedSlot);
                    broadenedae$removeTools(claimedSlot);
                }
            }
            this.broadenedae$claimedVariantSlots.clear();

            int slotCount = (Integer) broadenedae$invokeNoArgs(transferList, "getSlots");
            var wildcardSlots = new ArrayList<Integer>();
            var freeSlots = new LinkedHashSet<Integer>();
            for (int slot = 0; slot < slotCount; slot++) {
                ItemStack stack = (ItemStack) broadenedae$invokeOneArgInt(transferList, "getStackInSlot", slot);
                if (stack == null || stack.isEmpty()) {
                    if (!slotMap.containsValue(slot)) {
                        freeSlots.add(slot);
                    }
                    continue;
                }
                if (UniversalPatternSupport.isCraftingWildcardPattern(stack)) {
                    wildcardSlots.add(slot);
                }
            }
            if (wildcardSlots.isEmpty()) {
                return;
            }

            boolean claimedAny = false;
            var freeSlotIterator = freeSlots.iterator();
            for (int sourceSlot : wildcardSlots) {
                ItemStack stack = (ItemStack) broadenedae$invokeOneArgInt(transferList, "getStackInSlot", sourceSlot);
                List<IPatternDetails> variants = broadenedae$compiledCraftingVariants(stack, sourceSlot);
                if (variants.size() <= 1) {
                    continue;
                }
                var claims = new ArrayList<Integer>(variants.size() - 1);
                for (int index = 1; index < variants.size(); index++) {
                    if (!freeSlotIterator.hasNext()) {
                        BroadenedAeMod.LOGGER.debug(
                                "GTL molecular assembler port ran out of free pattern slots while expanding "
                                        + "crafting wildcard in slot {}; exposed {} of {} variants.",
                                sourceSlot, index, variants.size());
                        break;
                    }
                    int claimedSlot = freeSlotIterator.next();
                    IPatternDetails converted = broadenedae$convertCraftVariant(variants.get(index), claimedSlot);
                    if (converted == null) {
                        continue;
                    }
                    slotMap.forcePut(converted, claimedSlot);
                    claims.add(claimedSlot);
                    freeSlotIterator.remove();
                    claimedAny = true;
                }
                if (!claims.isEmpty()) {
                    this.broadenedae$claimedVariantSlots.put(sourceSlot, claims);
                }
            }

            if (claimedAny) {
                broadenedae$setBooleanField(this, "needPatternSync", true);
            }
        } catch (RuntimeException exception) {
            broadenedae$warnConversionOnce(exception);
        }
    }

    @Unique
    private List<IPatternDetails> broadenedae$compiledCraftingVariants(ItemStack stack, int sourceSlot) {
        Level level = (Level) broadenedae$invokeNoArgs(this, "getLevel");
        if (level == null || level.isClientSide()) {
            return List.of();
        }
        var compiled = WildcardPatternCompileService.getOrQueue(level, stack,
                UniversalPatternSupport.shouldKeepByProduct(false), true, "gtl-ma", this,
                () -> broadenedae$refreshSlot(sourceSlot));
        return compiled == null ? List.of() : compiled.visiblePatterns();
    }

    @Unique
    private void broadenedae$refreshSlot(int slot) {
        try {
            Method onPatternChange = broadenedae$findMethod(this.getClass(), "onPatternChange", int.class);
            onPatternChange.setAccessible(true);
            onPatternChange.invoke(this, slot);
        } catch (ReflectiveOperationException | RuntimeException exception) {
            broadenedae$warnConversionOnce(exception);
        }
    }

    @Unique
    private IPatternDetails broadenedae$convertCraftVariant(IPatternDetails variant, int toolSlot) {
        if (!(variant instanceof IMolecularAssemblerSupportedPattern assemblerVariant)) {
            return null;
        }
        Level level = (Level) broadenedae$invokeNoArgs(this, "getLevel");
        if (level == null) {
            return null;
        }
        if (variant instanceof AECraftingPattern craftingVariant
                && broadenedae$hasContainerItems(craftingVariant)) {
            return null;
        }
        var result = AEUtils.createProcessingFromCraftPattern(assemblerVariant, level);
        if (result == null || !(result.getLeft() instanceof AEProcessingPattern processing)) {
            return null;
        }
        Object tools = result.getRight();
        if (tools instanceof java.util.Collection<?> toolCollection && !toolCollection.isEmpty()) {
            broadenedae$putTools(toolSlot, tools);
        } else {
            broadenedae$removeTools(toolSlot);
        }
        return processing;
    }

    @Unique
    private boolean broadenedae$hasContainerItems(AECraftingPattern craftingPattern) {
        try {
            Method method = broadenedae$hasContainerItemsMethod;
            if (method == null) {
                method = Class.forName(AE_UTILS_CLASS).getDeclaredMethod("hasContainerItems", AECraftingPattern.class);
                method.setAccessible(true);
                broadenedae$hasContainerItemsMethod = method;
            }
            return Boolean.TRUE.equals(method.invoke(null, craftingPattern));
        } catch (ReflectiveOperationException exception) {
            return false;
        }
    }

    @Unique
    @SuppressWarnings("unchecked")
    private void broadenedae$putTools(int slot, Object tools) {
        Int2ObjectMap<Object> toolsSlotMap = (Int2ObjectMap<Object>) broadenedae$getFieldValue(this, "toolsSlotMap");
        if (toolsSlotMap != null) {
            toolsSlotMap.put(slot, tools);
        }
    }

    @Unique
    private void broadenedae$removeTools(int slot) {
        Int2ObjectMap<?> toolsSlotMap = (Int2ObjectMap<?>) broadenedae$getFieldValue(this, "toolsSlotMap");
        if (toolsSlotMap != null) {
            toolsSlotMap.remove(slot);
        }
    }

    @Unique
    private static void broadenedae$warnConversionOnce(Exception exception) {
        if (!broadenedae$conversionWarned) {
            broadenedae$conversionWarned = true;
            BroadenedAeMod.LOGGER.warn(
                    "Failed to expand crafting universal pattern inside the GTL molecular assembler port; "
                            + "degrading to fewer visible recipes.",
                    exception);
        }
    }

    @Unique
    private static Object broadenedae$invokeNoArgs(Object owner, String methodName) {
        try {
            Method method = broadenedae$findMethod(owner.getClass(), methodName);
            method.setAccessible(true);
            return method.invoke(owner);
        } catch (ReflectiveOperationException exception) {
            throw new RuntimeException("Failed to invoke " + methodName + " reflectively", exception);
        }
    }

    @Unique
    private static Object broadenedae$invokeOneArgInt(Object owner, String methodName, int argument) {
        try {
            Method method = broadenedae$findMethod(owner.getClass(), methodName, int.class);
            method.setAccessible(true);
            return method.invoke(owner, argument);
        } catch (ReflectiveOperationException exception) {
            throw new RuntimeException("Failed to invoke " + methodName + " reflectively", exception);
        }
    }

    @Unique
    private static Method broadenedae$findMethod(Class<?> type, String methodName, Class<?>... parameterTypes)
            throws NoSuchMethodException {
        Class<?> current = type;
        while (current != null && current != Object.class) {
            try {
                return current.getDeclaredMethod(methodName, parameterTypes);
            } catch (NoSuchMethodException missing) {
                current = current.getSuperclass();
            }
        }
        throw new NoSuchMethodException(type.getName() + "#" + methodName);
    }

    @Unique
    private static Object broadenedae$getFieldValue(Object owner, String fieldName) {
        Class<?> type = owner.getClass();
        while (type != null && type != Object.class) {
            try {
                Field field = type.getDeclaredField(fieldName);
                field.setAccessible(true);
                return field.get(owner);
            } catch (NoSuchFieldException missing) {
                type = type.getSuperclass();
            } catch (IllegalAccessException exception) {
                throw new RuntimeException("Failed to read field " + fieldName, exception);
            }
        }
        return null;
    }

    @Unique
    private static void broadenedae$setBooleanField(Object owner, String fieldName, boolean value) {
        Class<?> type = owner.getClass();
        while (type != null && type != Object.class) {
            try {
                Field field = type.getDeclaredField(fieldName);
                field.setAccessible(true);
                field.setBoolean(owner, value);
                return;
            } catch (NoSuchFieldException missing) {
                type = type.getSuperclass();
            } catch (IllegalAccessException exception) {
                throw new RuntimeException("Failed to write field " + fieldName, exception);
            }
        }
    }
}
