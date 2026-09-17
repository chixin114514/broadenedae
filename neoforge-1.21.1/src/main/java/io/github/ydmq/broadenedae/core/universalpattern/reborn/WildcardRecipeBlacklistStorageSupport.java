package io.github.ydmq.broadenedae.core.universalpattern.reborn;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

final class WildcardRecipeBlacklistStorageSupport {
    static final String RECIPE_BLACKLIST_KEY = "recipe_blacklist";
    static final String RECIPE_BLACKLIST_LEGACY_KEY = "legacy";
    static final String RECIPE_BLACKLIST_CONTEXTS_KEY = "contexts";
    static final String RECIPE_BLACKLIST_FINGERPRINTS_KEY = "fingerprints";

    private WildcardRecipeBlacklistStorageSupport() {
    }

    static List<String> readPersistedRecipeBlacklist(CompoundTag tag) {
        if (tag == null || !tag.contains(RECIPE_BLACKLIST_KEY)) {
            return List.of();
        }
        if (tag.contains(RECIPE_BLACKLIST_KEY, Tag.TAG_LIST)) {
            return readRecipeBlacklist(tag.getList(RECIPE_BLACKLIST_KEY, Tag.TAG_STRING));
        }
        if (!tag.contains(RECIPE_BLACKLIST_KEY, Tag.TAG_COMPOUND)) {
            return List.of();
        }

        CompoundTag root = tag.getCompound(RECIPE_BLACKLIST_KEY);
        var merged = new ArrayList<String>();
        merged.addAll(readRecipeBlacklist(root.getList(RECIPE_BLACKLIST_LEGACY_KEY, Tag.TAG_STRING)));

        ListTag contextList = root.getList(RECIPE_BLACKLIST_CONTEXTS_KEY, Tag.TAG_COMPOUND);
        for (Tag entry : contextList) {
            if (entry instanceof CompoundTag contextTag) {
                merged.addAll(readRecipeBlacklist(contextTag.getList(RECIPE_BLACKLIST_FINGERPRINTS_KEY, Tag.TAG_STRING)));
            }
        }

        return WildcardRecipeBlacklistSupport.normalize(merged);
    }

    static ListTag writePersistedRecipeBlacklist(List<String> recipeBlacklist) {
        ListTag listTag = new ListTag();
        for (var fingerprint : WildcardRecipeBlacklistSupport.normalize(recipeBlacklist)) {
            if (!fingerprint.isEmpty()) {
                listTag.add(StringTag.valueOf(fingerprint));
            }
        }
        return listTag;
    }

    private static List<String> readRecipeBlacklist(ListTag listTag) {
        var fingerprints = new ArrayList<String>(listTag.size());
        for (Tag entry : listTag) {
            if (entry instanceof StringTag stringTag) {
                String fingerprint = stringTag.getAsString().trim();
                if (!fingerprint.isEmpty() && !fingerprints.contains(fingerprint)) {
                    fingerprints.add(fingerprint);
                }
            }
        }
        return WildcardRecipeBlacklistSupport.normalize(fingerprints);
    }
}
