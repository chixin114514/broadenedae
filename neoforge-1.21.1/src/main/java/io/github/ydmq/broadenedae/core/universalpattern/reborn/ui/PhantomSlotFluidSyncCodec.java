package io.github.ydmq.broadenedae.core.universalpattern.reborn.ui;

import io.github.ydmq.broadenedae.core.nbt.FluidStackData;
import net.neoforged.neoforge.fluids.FluidStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/**
 * Wire codec for the client->server fluid sync channel used by
 * {@link SyncedPhantomSlotWidget}. Lifted out of the widget so unit tests can
 * exercise the round-trip without instantiating a full LDLib widget tree.
 *
 * <p>Two layers:
 * <ul>
 *   <li>{@link Wire}: pure (key, tag, amount) encode/decode. No Fluid class touched, so this is fully
 *       unit-testable in plain JVM tests.</li>
 *   <li>{@link #encode}/{@link #decode}: thin convenience wrappers that resolve the fluid via
 *       {@link BuiltInRegistries#FLUID}.</li>
 * </ul>
 *
 * <p>Encoding is deliberately defensive: oversized amounts are clamped, malformed resource locations and NBT
 * payloads are absorbed and surfaced as {@link FluidStack#empty()}, and an empty key always decodes to a null
 * fluid.
 */
final class PhantomSlotFluidSyncCodec {
    /** Maximum amount accepted from a client; mirrors {@code Integer.MAX_VALUE} since downstream FluidStacks are int-sized. */
    static final long MAX_AMOUNT = Integer.MAX_VALUE;

    private PhantomSlotFluidSyncCodec() {
    }

    static void encode(FriendlyByteBuf buf, @Nullable Fluid fluid, @Nullable CompoundTag fluidTag, long amount) {
        ResourceLocation id = fluid == null ? null : BuiltInRegistries.FLUID.getKey(fluid);
        Wire.encode(buf, id == null ? "" : id.toString(), fluidTag, amount);
    }

    static Decoded decode(FriendlyByteBuf buf) {
        return decode(buf, id -> BuiltInRegistries.FLUID.get(id));
    }

    /**
     * Decode a fluid sync packet, using the supplied lookup to resolve a {@link ResourceLocation} into a
     * {@link Fluid}. The lookup may return {@code null} (treated as "no such fluid"). Any IO/parse exception
     * is absorbed and yields {@link Decoded#EMPTY}.
     */
    static Decoded decode(FriendlyByteBuf buf, Function<ResourceLocation, Fluid> fluidLookup) {
        Wire.Decoded raw = Wire.decode(buf);
        ResourceLocation id = raw.key().isEmpty() ? null : ResourceLocation.tryParse(raw.key());
        Fluid fluid = id == null ? null : fluidLookup.apply(id);
        CompoundTag resolvedTag = raw.tag() == null || raw.tag().isEmpty() ? null : raw.tag();
        FluidStack synced = fluid == null
                ? FluidStack.EMPTY
                : FluidStackData.withExtra(fluid, raw.amount(), resolvedTag);
        return new Decoded(raw.key(), synced, raw.amount());
    }

    record Decoded(String rawKey, FluidStack stack, long amount) {
        static final Decoded EMPTY = new Decoded("", FluidStack.EMPTY, 0L);
    }

    /**
     * Pure wire layer: plain (key, tag, amount). Nothing here touches the Fluid registry, so it can run in
     * any JVM test without bootstrapping Minecraft.
     */
    static final class Wire {
        private Wire() {
        }

        static void encode(FriendlyByteBuf buf, String key, @Nullable CompoundTag fluidTag, long amount) {
            CompoundTag tag = fluidTag == null ? new CompoundTag() : fluidTag.copy();
            buf.writeUtf(key == null ? "" : key);
            buf.writeNbt(tag);
            buf.writeVarLong(clampAmount(amount));
        }

        static Decoded decode(FriendlyByteBuf buf) {
            try {
                String key = buf.readUtf();
                CompoundTag tag = buf.readNbt();
                long amount = clampAmount(buf.readVarLong());
                return new Decoded(key, tag, amount);
            } catch (RuntimeException malformed) {
                return Decoded.EMPTY;
            }
        }

        static long clampAmount(long amount) {
            if (amount < 0L) {
                return 0L;
            }
            return Math.min(MAX_AMOUNT, amount);
        }

        record Decoded(String key, @Nullable CompoundTag tag, long amount) {
            static final Decoded EMPTY = new Decoded("", null, 0L);
        }
    }
}
