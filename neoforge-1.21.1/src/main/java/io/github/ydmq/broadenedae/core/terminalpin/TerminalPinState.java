package io.github.ydmq.broadenedae.core.terminalpin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import appeng.api.stacks.AEKey;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

/**
 * Ordered terminal pin list with NBT round-tripping. Instance state only; no client imports.
 */
public final class TerminalPinState {
    private static final int VERSION = 1;
    private static final String TAG_VERSION = "version";
    private static final String TAG_PINS = "pins";

    private final List<AEKey> order = new ArrayList<>();
    private final Map<AEKey, Integer> index = new HashMap<>();

    public List<AEKey> pins() {
        return List.copyOf(this.order);
    }

    public boolean isEmpty() {
        return this.order.isEmpty();
    }

    public boolean isPinned(@Nullable AEKey what) {
        return what != null && this.index.containsKey(what);
    }

    public int indexOf(@Nullable AEKey what) {
        if (what == null) {
            return -1;
        }
        return this.index.getOrDefault(what, -1);
    }

    /**
     * Toggles the pin for the given key.
     *
     * @return true when the key is pinned afterwards, false when unpinned or {@code what} is null.
     */
    public boolean toggle(@Nullable AEKey what) {
        if (what == null) {
            return false;
        }
        if (this.index.containsKey(what)) {
            this.order.remove(what);
            rebuildIndex();
            return false;
        }
        this.order.add(what);
        this.index.put(what, this.order.size() - 1);
        return true;
    }

    private void rebuildIndex() {
        this.index.clear();
        for (int i = 0; i < this.order.size(); i++) {
            this.index.put(this.order.get(i), i);
        }
    }

    public CompoundTag save(HolderLookup.Provider registries) {
        var tag = new CompoundTag();
        tag.putInt(TAG_VERSION, VERSION);
        var pins = new ListTag();
        for (var key : this.order) {
            pins.add(key.toTagGeneric(registries));
        }
        tag.put(TAG_PINS, pins);
        return tag;
    }

    public static TerminalPinState load(@Nullable CompoundTag tag, HolderLookup.Provider registries) {
        var state = new TerminalPinState();
        if (tag == null || !tag.contains(TAG_PINS, Tag.TAG_LIST)) {
            return state;
        }
        var pins = tag.getList(TAG_PINS, Tag.TAG_COMPOUND);
        for (int i = 0; i < pins.size(); i++) {
            AEKey key;
            try {
                key = AEKey.fromTagGeneric(registries, pins.getCompound(i));
            } catch (Exception exception) {
                continue;
            }
            if (key == null || state.index.containsKey(key)) {
                continue;
            }
            state.order.add(key);
            state.index.put(key, state.order.size() - 1);
        }
        return state;
    }
}
