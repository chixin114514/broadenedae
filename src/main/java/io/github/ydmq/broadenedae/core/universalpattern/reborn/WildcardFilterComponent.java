package io.github.ydmq.broadenedae.core.universalpattern.reborn;

import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import net.minecraft.nbt.CompoundTag;

public interface WildcardFilterComponent extends WildcardUiComponent {
    String typeId();

    CompoundTag serialize();

    boolean test(Material material);

    boolean isWhitelist();

    void setWhitelist(boolean whitelist);
}
