package io.github.ydmq.broadenedae.core.universalpattern.reborn.ui;

import com.lowdragmc.lowdraglib.gui.widget.PhantomSlotWidget;
import io.github.ydmq.broadenedae.core.nbt.ItemStackData;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;

import java.util.function.BiConsumer;

/**
 * PhantomSlotWidget that exposes explicit client->server channels for both ItemStack and Fluid identity.
 *
 * <p>LDLib's {@link com.lowdragmc.lowdraglib.gui.widget.Widget#writeClientAction(int, java.util.function.Consumer)
 * Widget.writeClientAction} short-circuits when the widget is flagged as client-side, but it still requires a
 * non-null {@code uiAccess} (which only exists on the client). The earlier {@code if (isClientSideWidget())}
 * guards in this class were inverted: they only ran when the widget was a single-side client widget — exactly
 * the case where {@code writeClientAction} would refuse to dispatch — meaning the channels never actually
 * delivered anything to the server. Any sync that appeared to "work" was happening through vanilla
 * {@code slotClickPhantom} packets (item only); fluid drops had no fallback and silently never reached the
 * server, which is why fluids in the wildcard pattern UI failed to persist.
 *
 * <p>This rewrite uses {@link #isRemote()} (true on the rendering client, false on the logical server) as the
 * gate for outgoing actions, keeps item sync on the same explicit channel for both carrier buckets and ordinary
 * phantom slot edits, and surfaces a deterministic test seam via
 * {@link #handleClientAction(int, RegistryFriendlyByteBuf)} for offline verification.
 */
public class SyncedPhantomSlotWidget extends PhantomSlotWidget {
    static final int ACTION_SYNC_ITEM = 100;
    static final int ACTION_SYNC_FLUID = 101;

    private @Nullable BiConsumer<FluidStack, Long> fluidSyncReceiver;
    private String lastSyncedItemSignature = "";
    private String syncToken = "";

    public SyncedPhantomSlotWidget(IItemHandlerModifiable itemTransfer, int slotIndex, int x, int y) {
        super(itemTransfer, slotIndex, x, y);
    }

    public SyncedPhantomSlotWidget setSyncToken(String token) {
        this.syncToken = token == null ? "" : token;
        return this;
    }

    /**
     * Set the visible item locally and, when invoked on the rendering client, push it to the server. Used to
     * keep the carrier-bucket display in sync after a fluid drop. Server-side invocations only update the local
     * slot (no packet is sent — there's no client to send to).
     */
    public void setItemAndSync(ItemStack stack) {
        ItemStack snapshot = stack == null ? ItemStack.EMPTY : stack.copy();
        Slot slot = getHandler();
        if (slot != null) {
            slot.set(snapshot.copy());
        }
        syncItemToServerIfChanged(snapshot);
    }

    /**
     * Owning component registers this to receive a server-side update whenever the client pushes a fluid
     * through {@link #syncFluidToServer(Fluid, CompoundTag, long)}. The Long argument is the desired component
     * amount as transmitted by the client (already clamped to a safe range).
     */
    public void setFluidSyncReceiver(@Nullable BiConsumer<FluidStack, Long> receiver) {
        this.fluidSyncReceiver = receiver;
    }

    /**
     * Push a fluid identity (and an optional amount) from the rendering client to the server. Owning
     * components install a receiver via {@link #setFluidSyncReceiver(BiConsumer)} so server-side state can be
     * updated authoritatively, without relying on fragile item-slot encoding.
     */
    public void syncFluidToServer(@Nullable Fluid fluid, @Nullable CompoundTag fluidTag, long amount) {
        if (!isRemote()) {
            return;
        }
        writeClientAction(ACTION_SYNC_FLUID, buf -> {
            buf.writeUtf(this.syncToken);
            PhantomSlotFluidSyncCodec.encode(buf, fluid, fluidTag, amount);
        });
    }

    @Override
    public void onSlotChanged() {
        super.onSlotChanged();
        Slot slot = getHandler();
        if (slot != null) {
            syncItemToServerIfChanged(slot.getItem());
        }
    }

    @Override
    public void handleClientAction(int id, RegistryFriendlyByteBuf buffer) {
        if (id == ACTION_SYNC_ITEM) {
            String token;
            ItemStack stack;
            try {
                token = buffer.readUtf();
                stack = ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer);
            } catch (RuntimeException ignored) {
                return;
            }
            if (!this.syncToken.equals(token)) {
                return;
            }
            Slot slot = getHandler();
            if (slot != null) {
                slot.set(stack);
            }
            return;
        }
        if (id == ACTION_SYNC_FLUID) {
            String token;
            try {
                token = buffer.readUtf();
            } catch (RuntimeException ignored) {
                return;
            }
            if (!this.syncToken.equals(token)) {
                return;
            }
            PhantomSlotFluidSyncCodec.Decoded decoded = PhantomSlotFluidSyncCodec.decode(buffer);
            if (this.fluidSyncReceiver != null) {
                this.fluidSyncReceiver.accept(decoded.stack(), decoded.amount());
            }
            return;
        }
        super.handleClientAction(id, buffer);
    }

    private void syncItemToServerIfChanged(ItemStack stack) {
        ItemStack snapshot = stack == null ? ItemStack.EMPTY : stack.copy();
        String signature = itemSignature(snapshot);
        if (signature.equals(this.lastSyncedItemSignature)) {
            return;
        }

        if (!isRemote()) {
            this.lastSyncedItemSignature = signature;
            return;
        }

        if (this.uiAccess == null || isClientSideWidget()) {
            if (!this.initialized) {
                this.lastSyncedItemSignature = signature;
            }
            return;
        }

        this.lastSyncedItemSignature = signature;
        writeClientAction(ACTION_SYNC_ITEM, buf -> {
            buf.writeUtf(this.syncToken);
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, snapshot);
        });
    }

    private static String itemSignature(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return "empty";
        }
        CompoundTag tag = ItemStackData.readOrNull(stack);
        return BuiltInRegistries.ITEM.getKey(stack.getItem()) + "|" + stack.getCount() + "|"
                + (tag == null || tag.isEmpty() ? 0 : tag.hashCode());
    }
}
