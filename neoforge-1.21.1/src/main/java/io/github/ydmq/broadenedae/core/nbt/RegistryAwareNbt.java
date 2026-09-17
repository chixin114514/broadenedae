package io.github.ydmq.broadenedae.core.nbt;

import java.util.function.Supplier;

import com.mojang.serialization.DynamicOps;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * Codec context shared by the two data bridges ({@link ItemStackData}, {@link FluidStackData}).
 *
 * <p>Components that reference a datapack registry (enchantments, armour trims, ...) can only be
 * encoded when the {@link DynamicOps} carries a registry lookup; plain {@link NbtOps} returns an
 * error for them. This mod's schemas are server-authoritative, so a running server's registry
 * access is preferred, and client-only code may register an extra provider for the
 * multiplayer-client GUI path where no server runs in-process.
 *
 * <p>Wherever plain {@code NbtOps} would also succeed the produced NBT is identical, so this only
 * converts failures into successes.
 */
final class RegistryAwareNbt {
    private static volatile Supplier<HolderLookup.Provider> clientRegistryProvider;

    private RegistryAwareNbt() {
    }

    static void setClientRegistryProvider(Supplier<HolderLookup.Provider> provider) {
        clientRegistryProvider = provider;
    }

    static DynamicOps<Tag> ops() {
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            return server.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        }
        Supplier<HolderLookup.Provider> provider = clientRegistryProvider;
        HolderLookup.Provider lookup = provider == null ? null : provider.get();
        return lookup == null ? NbtOps.INSTANCE : lookup.createSerializationContext(NbtOps.INSTANCE);
    }
}
