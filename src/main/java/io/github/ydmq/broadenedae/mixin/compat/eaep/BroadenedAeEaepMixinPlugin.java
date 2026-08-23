package io.github.ydmq.broadenedae.mixin.compat.eaep;

import java.util.List;
import java.util.Set;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import net.minecraftforge.fml.loading.FMLLoader;

public final class BroadenedAeEaepMixinPlugin implements IMixinConfigPlugin {
    private static final Set<String> REQUIRED_MODS = Set.of("extendedae_plus");
    private static final Set<String> GTL_ADD_REQUIRED_MODS = Set.of("extendedae_plus", "extendedae_plus_gtladd");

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
        if (mixinClassName.endsWith("GTMatrixUploadUtilMixin")) {
            return GTL_ADD_REQUIRED_MODS.stream().allMatch(modId -> modList.getModFileById(modId) != null);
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
