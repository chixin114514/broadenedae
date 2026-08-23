package io.github.ydmq.broadenedae.mixin.compat.gtl;

import java.util.List;
import java.util.Set;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import net.minecraftforge.fml.loading.FMLLoader;

public final class BroadenedAeGtlMixinPlugin implements IMixinConfigPlugin {
    private static final Set<String> REQUIRED_MODS = Set.of("gtceu", "ldlib", "gtlcore");
    // GTLCore 1.2.3.0 ships its own wildcard pattern buffer; broadenedae must not mix into it.
    private static final Set<String> DENIED_TARGETS = Set.of(
            "org.gtlcore.gtlcore.integration.wildcard.MEWildcardPatternBufferPartMachine");

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (DENIED_TARGETS.contains(targetClassName)) {
            return false;
        }
        var modList = FMLLoader.getLoadingModList();
        return modList != null && REQUIRED_MODS.stream().allMatch(modId -> modList.getModFileById(modId) != null);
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
