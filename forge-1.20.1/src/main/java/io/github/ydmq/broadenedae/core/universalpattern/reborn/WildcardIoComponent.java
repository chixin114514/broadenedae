package io.github.ydmq.broadenedae.core.universalpattern.reborn;

import appeng.api.stacks.GenericStack;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import net.minecraft.nbt.CompoundTag;
import org.jetbrains.annotations.Nullable;

public interface WildcardIoComponent extends WildcardUiComponent {
    String typeId();

    CompoundTag serialize();

    default String draftIdentity() {
        return typeId() + ":" + serialize();
    }

    default boolean dependsOnMaterial() {
        return false;
    }

    default boolean dependsOnRecipe() {
        return false;
    }

    @Nullable
    GenericStack apply(Material material);
}
