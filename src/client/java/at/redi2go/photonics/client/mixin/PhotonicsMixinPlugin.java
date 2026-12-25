package at.redi2go.photonics.client.mixin;

import java.util.List;
import java.util.Set;
import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Applies the mixins into other mods only when that mod is installed. */
public final class PhotonicsMixinPlugin implements IMixinConfigPlugin {
    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        String mod = requiredMod(targetClassName);
        return mod == null || FabricLoader.getInstance().isModLoaded(mod);
    }

    static String requiredMod(String targetClassName) {
        if (targetClassName.startsWith("net.irisshaders.")) return "iris";
        if (targetClassName.startsWith("dev.vitrail.")) return "vitrail";
        if (targetClassName.startsWith("me.earth.mc_runtime_test.")) return "mc_runtime_test";
        return null;
    }

    @Override public void onLoad(String mixinPackage) { }
    @Override public String getRefMapperConfig() { return null; }
    @Override public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) { }
    @Override public List<String> getMixins() { return null; }
    @Override public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) { }
    @Override public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) { }
}
