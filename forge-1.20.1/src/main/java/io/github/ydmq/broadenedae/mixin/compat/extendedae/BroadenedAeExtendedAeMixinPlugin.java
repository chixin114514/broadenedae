package io.github.ydmq.broadenedae.mixin.compat.extendedae;

import java.util.List;
import java.util.Set;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import net.minecraftforge.fml.loading.FMLLoader;

public final class BroadenedAeExtendedAeMixinPlugin implements IMixinConfigPlugin {
    private static final Set<String> REQUIRED_MODS = Set.of("expatternprovider", "gtceu", "ldlib");

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        var modList = FMLLoader.getLoadingModList();
        if (modList == null) {
            return false;
        }
        return REQUIRED_MODS.stream().allMatch(modId -> modList.getModFileById(modId) != null);
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
