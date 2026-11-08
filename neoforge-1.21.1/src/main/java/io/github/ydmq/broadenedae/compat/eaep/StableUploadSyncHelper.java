package io.github.ydmq.broadenedae.compat.eaep;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import appeng.api.crafting.PatternDetailsHelper;
import appeng.helpers.patternprovider.PatternContainer;
import appeng.menu.me.items.PatternEncodingTermMenu;
import appeng.menu.slot.RestrictedInputSlot;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

import io.github.ydmq.broadenedae.compat.gtceu.StablePatternMetadata;

public final class StableUploadSyncHelper {
    private StableUploadSyncHelper() {
    }

    public static boolean isStableEncodedPattern(ItemStack stack) {
        return stack != null
                && !stack.isEmpty()
                && PatternDetailsHelper.isEncodedPattern(stack)
                && StablePatternMetadata.readTargetRecipeId(stack) != null;
    }

    public static boolean menuHasStableEncodedPattern(PatternEncodingTermMenu menu) {
        return isStableEncodedPattern(getEncodedPatternStack(menu));
    }

    public static void clearAnyEncodedPatternSlotAndBroadcast(PatternEncodingTermMenu menu, String reason) {
        if (menu == null) {
            return;
        }

        var stack = getEncodedPatternStack(menu);
        if (!stack.isEmpty() && PatternDetailsHelper.isEncodedPattern(stack)) {
            setEncodedPatternStack(menu, ItemStack.EMPTY);
        }

        forceFullMenuSync(menu);
    }

    public static void syncEncodedPatternSlotAfterMatrixUpload(ServerPlayer player, RestrictedInputSlot encodedPatternSlot,
            ItemStack originalStack, String reason) {
        if (player == null) {
            return;
        }

        AbstractContainerMenu containerMenu = player.containerMenu;
        if (!(containerMenu instanceof PatternEncodingTermMenu patternEncodingTermMenu)) {
            if (encodedPatternSlot != null) {
                encodedPatternSlot.setChanged();
            }
            containerMenu.broadcastChanges();
            return;
        }

        var currentStack = getEncodedPatternStack(patternEncodingTermMenu);
        if (currentStack.isEmpty()) {
            var currentSlot = getEncodedPatternSlot(patternEncodingTermMenu);
            if (isStableEncodedPattern(originalStack) && currentSlot != null && currentSlot == encodedPatternSlot) {
                setEncodedPatternStack(patternEncodingTermMenu, originalStack.copy());
                forceFullMenuSync(patternEncodingTermMenu);
                return;
            }

            forceFullMenuSync(patternEncodingTermMenu);
            return;
        }

        if (!matchesUploadedPatternIdentity(currentStack, originalStack)) {
            forceFullMenuSync(patternEncodingTermMenu);
            return;
        }

        if (isStableEncodedPattern(currentStack)) {
            forceFullMenuSync(patternEncodingTermMenu);
            return;
        }

        if (originalStack != null && !originalStack.isEmpty() && PatternDetailsHelper.isEncodedPattern(originalStack)) {
            forceFullMenuSync(patternEncodingTermMenu);
            return;
        }

        forceFullMenuSync(patternEncodingTermMenu);
    }

    public static boolean ensurePendingStableMetadataOnEncodedPattern(PatternEncodingTermMenu menu, String reason) {
        if (menu instanceof StablePatternMenuHost stableMenu) {
            return stableMenu.broadenedae$applyPendingStableMetadataToEncodedPattern(reason);
        }
        return false;
    }

    public static void scheduleClearAfterVisibleProviderInsert(ServerPlayer player, PatternEncodingTermMenu menu,
            String reason) {
        if (player == null || menu == null) {
            return;
        }

        var expectedPattern = getEncodedPatternStack(menu);
        if (!isStableEncodedPattern(expectedPattern)) {
            return;
        }

        var providers = listVisibleProvidersFromGrid(menu);
        if (providers.isEmpty()) {
            return;
        }

        var expectedCopy = expectedPattern.copy();
        int beforeCount = countMatchingStablePatterns(providers, expectedCopy);
        player.server.execute(() -> {
            int afterCount = countMatchingStablePatterns(providers, expectedCopy);
            if (afterCount > beforeCount) {
                clearAnyEncodedPatternSlotAndBroadcast(menu, reason);
            }
        });
    }

    public static RestrictedInputSlot getEncodedPatternSlot(PatternEncodingTermMenu menu) {
        if (menu == null) {
            return null;
        }

        if (menu instanceof io.github.ydmq.broadenedae.mixin.core.PatternEncodingTermMenuAccessor accessor) {
            return accessor.broadenedae$getEncodedPatternSlot();
        }
        return null;
    }

    public static ItemStack getEncodedPatternStack(PatternEncodingTermMenu menu) {
        if (menu instanceof StablePatternMenuHost stableMenu) {
            var stack = stableMenu.broadenedae$getEncodedPatternStack();
            return stack == null ? ItemStack.EMPTY : stack;
        }

        var slot = getEncodedPatternSlot(menu);
        return slot == null ? ItemStack.EMPTY : slot.getItem();
    }

    public static void setEncodedPatternStack(PatternEncodingTermMenu menu, ItemStack stack) {
        if (menu instanceof StablePatternMenuHost stableMenu) {
            stableMenu.broadenedae$setEncodedPatternStack(stack);
            return;
        }

        var slot = getEncodedPatternSlot(menu);
        if (slot == null) {
            return;
        }

        slot.set(stack == null ? ItemStack.EMPTY : stack);
        slot.setChanged();
    }

    public static void clearMatchingEncodedPatternFromOpenMenus(ServerLevel level, ItemStack insertedPattern, String reason) {
        if (level == null || insertedPattern == null || insertedPattern.isEmpty() || !isStableEncodedPattern(insertedPattern)) {
            return;
        }

        for (ServerPlayer player : level.players()) {
            if (!(player.containerMenu instanceof PatternEncodingTermMenu menu)) {
                continue;
            }

            var stack = getEncodedPatternStack(menu);
            if (!matchesStablePatternIdentity(stack, insertedPattern)) {
                continue;
            }

            setEncodedPatternStack(menu, ItemStack.EMPTY);
            forceFullMenuSync(menu);
        }
    }

    @SuppressWarnings("unchecked")
    private static List<Object> listVisibleProvidersFromGrid(PatternEncodingTermMenu menu) {
        for (String className : new String[]{
                "com.extendedae_plus.util.PatternTerminalUtil",
                "com.extendedae_plus.util.uploadPattern.ProviderUploadUtil",
                "com.extendedae_plus.util.uploadPattern.ExtendedAEPatternUploadUtil"
        }) {
            try {
                Class<?> utilClass = Class.forName(className, false, StableUploadSyncHelper.class.getClassLoader());
                Object result = utilClass.getMethod("listAvailableProvidersFromGrid", PatternEncodingTermMenu.class)
                        .invoke(null, menu);
                if (result instanceof Collection<?> collection) {
                    return new ArrayList<>((Collection<Object>) collection);
                }
            } catch (ReflectiveOperationException | LinkageError ignored) {
            }
        }
        return List.of();
    }

    private static int countMatchingStablePatterns(Collection<?> providers, ItemStack expectedPattern) {
        int matches = 0;
        for (Object providerObject : providers) {
            if (!(providerObject instanceof PatternContainer provider)) {
                continue;
            }

            var inventory = provider.getTerminalPatternInventory();
            if (inventory == null) {
                continue;
            }

            for (int slot = 0; slot < inventory.size(); slot++) {
                if (matchesStablePatternIdentity(inventory.getStackInSlot(slot), expectedPattern)) {
                    matches++;
                }
            }
        }
        return matches;
    }

    private static void forceFullMenuSync(PatternEncodingTermMenu menu) {
        menu.broadcastChanges();
    }

    private static boolean matchesUploadedPatternIdentity(ItemStack currentStack, ItemStack uploadedStack) {
        if (currentStack == null || uploadedStack == null || currentStack.isEmpty() || uploadedStack.isEmpty()) {
            return false;
        }
        if (!ItemStack.isSameItemSameComponents(currentStack, uploadedStack)) {
            return false;
        }
        if (isStableEncodedPattern(currentStack) || isStableEncodedPattern(uploadedStack)) {
            return matchesStablePatternIdentity(currentStack, uploadedStack);
        }
        return true;
    }

    private static boolean matchesStablePatternIdentity(ItemStack left, ItemStack right) {
        if (left == null || right == null || left.isEmpty() || right.isEmpty()) {
            return false;
        }
        if (!isStableEncodedPattern(left) || !isStableEncodedPattern(right)) {
            return false;
        }

        var leftRecipeId = StablePatternMetadata.readTargetRecipeId(left);
        var rightRecipeId = StablePatternMetadata.readTargetRecipeId(right);
        if (leftRecipeId == null || rightRecipeId == null || !leftRecipeId.equals(rightRecipeId)) {
            return false;
        }

        String leftFingerprint = StablePatternMetadata.readOutputFingerprint(left);
        String rightFingerprint = StablePatternMetadata.readOutputFingerprint(right);
        if (leftFingerprint.isBlank() || rightFingerprint.isBlank()) {
            return true;
        }
        return leftFingerprint.equals(rightFingerprint);
    }
}
