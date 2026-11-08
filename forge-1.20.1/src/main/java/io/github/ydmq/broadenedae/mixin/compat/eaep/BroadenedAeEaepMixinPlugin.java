package io.github.ydmq.broadenedae.mixin.compat.eaep;

import java.util.List;
import java.util.Set;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import net.minecraftforge.fml.loading.FMLLoader;

import io.github.ydmq.broadenedae.compat.eaep.EaepVersion;

public final class BroadenedAeEaepMixinPlugin implements IMixinConfigPlugin {
    private static final String EAEP_MOD_ID = "extendedae_plus";
    private static final String GTL_ADD_MOD_ID = "extendedae_plus_gtladd";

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
        if (modList == null || modList.getModFileById(EAEP_MOD_ID) == null) {
            return false;
        }

        if (mixinClassName.endsWith("GTMatrixUploadUtilMixin")) {
            return modList.getModFileById(GTL_ADD_MOD_ID) != null;
        }

        String version = eaepVersion();
        boolean uploadOutcome = EaepVersion.usesUploadOutcome(version);
        boolean sixArgumentMatrix = EaepVersion.usesSixArgumentMatrixCompletion(version);

        if (mixinClassName.endsWith("ProviderUploadUtilModernMixin")) {
            return uploadOutcome;
        }
        if (mixinClassName.endsWith("ProviderUploadUtilLegacyMixin")) {
            return !uploadOutcome;
        }
        if (mixinClassName.endsWith("MatrixUploadUtilSixArgMixin")) {
            return sixArgumentMatrix;
        }
        if (mixinClassName.endsWith("MatrixUploadUtilFourArgMixin")) {
            return !sixArgumentMatrix;
        }
        return true;
    }

    private static String eaepVersion() {
        var modList = FMLLoader.getLoadingModList();
        if (modList == null) {
            return "";
        }
        var modFile = modList.getModFileById(EAEP_MOD_ID);
        return modFile == null ? "" : modFile.versionString();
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
