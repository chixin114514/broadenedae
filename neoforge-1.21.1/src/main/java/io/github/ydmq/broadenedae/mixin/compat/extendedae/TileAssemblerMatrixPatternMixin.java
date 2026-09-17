package io.github.ydmq.broadenedae.mixin.compat.extendedae;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.inventories.InternalInventory;
import io.github.ydmq.broadenedae.BroadenedAeMod;
import io.github.ydmq.broadenedae.core.universalpattern.UniversalPatternSupport;
import io.github.ydmq.broadenedae.core.universalpattern.WildcardPatternCompileService;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * 把万能样板(合成)在 ExtendedAE 装配矩阵样板仓内展开成全部真实合成配方。
 * 展开产物是裸 {@code AECraftingPattern}：矩阵会把暴露实例原样推给自身 crafter
 * （无槽位重定向），裸样板走执行器快路径且按定义堆叠判等，重编译后无缝匹配。
 */
@Pseudo
@Mixin(targets = "com.glodblock.github.extendedae.common.tileentities.matrix.TileAssemblerMatrixPattern",
        remap = false)
abstract class TileAssemblerMatrixPatternMixin {
    @Unique
    private static volatile boolean broadenedae$rebuildWarned;

    @Inject(method = "updatePatterns()V",
            at = @At(value = "INVOKE",
                    target = "Lappeng/api/networking/crafting/ICraftingProvider;requestUpdate(Lappeng/api/networking/IManagedGridNode;)V",
                    shift = At.Shift.BEFORE),
            remap = false)
    private void broadenedae$expandCraftingWildcards(CallbackInfo ci) {
        try {
            BlockEntity self = (BlockEntity) (Object) this;
            Level level = self.getLevel();
            if (level == null || level.isClientSide()) {
                return;
            }

            InternalInventory inventory = (InternalInventory) broadenedae$getFieldValue(self, "patternInventory");
            if (inventory == null) {
                return;
            }
            boolean hasCraftingWildcard = false;
            for (int slot = 0; slot < inventory.size(); slot++) {
                if (UniversalPatternSupport.isCraftingWildcardPattern(inventory.getStackInSlot(slot))) {
                    hasCraftingWildcard = true;
                    break;
                }
            }
            if (!hasCraftingWildcard) {
                return;
            }

            @SuppressWarnings("unchecked")
            List<IPatternDetails> patterns = (List<IPatternDetails>) broadenedae$getFieldValue(self, "patterns");
            if (patterns == null) {
                return;
            }

            boolean keepByProduct = UniversalPatternSupport.shouldKeepByProduct(false);
            var rebuilt = new ArrayList<IPatternDetails>(Math.max(patterns.size(), 8));
            for (int slot = 0; slot < inventory.size(); slot++) {
                ItemStack stack = inventory.getStackInSlot(slot);
                if (stack.isEmpty()) {
                    continue;
                }
                if (UniversalPatternSupport.isCraftingWildcardPattern(stack)) {
                    var compiled = WildcardPatternCompileService.getOrQueue(level, stack, keepByProduct, true,
                            "eae-matrix", self, () -> broadenedae$requestMatrixRefresh(self));
                    if (compiled == null) {
                        var placeholder = UniversalPatternSupport.decodeFirstPattern(stack, level, keepByProduct);
                        if (placeholder != null) {
                            rebuilt.add(placeholder);
                        }
                        continue;
                    }
                    for (var details : compiled.visiblePatterns()) {
                        if (details != null) {
                            rebuilt.add(details);
                        }
                    }
                    continue;
                }
                var decoded = PatternDetailsHelper.decodePattern(stack, level);
                if (decoded != null) {
                    rebuilt.add(decoded);
                }
            }

            patterns.clear();
            patterns.addAll(rebuilt);
        } catch (RuntimeException exception) {
            broadenedae$warnRebuildOnce(exception);
        }
    }

    @Unique
    private static void broadenedae$requestMatrixRefresh(BlockEntity self) {
        try {
            self.getClass().getMethod("updatePatterns").invoke(self);
        } catch (ReflectiveOperationException | RuntimeException exception) {
            broadenedae$warnRebuildOnce(exception);
        }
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
                throw new RuntimeException("Failed to read ExtendedAE matrix field " + fieldName, exception);
            }
        }
        return null;
    }

    @Unique
    private static void broadenedae$warnRebuildOnce(Exception exception) {
        if (!broadenedae$rebuildWarned) {
            broadenedae$rebuildWarned = true;
            BroadenedAeMod.LOGGER.warn(
                    "Failed to expand crafting universal pattern inside the ExtendedAE assembler matrix; "
                            + "falling back to vanilla single-pattern behavior.",
                    exception);
        }
    }
}
