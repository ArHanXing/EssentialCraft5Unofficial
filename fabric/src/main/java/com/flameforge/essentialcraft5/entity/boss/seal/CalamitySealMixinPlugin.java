package com.flameforge.essentialcraft5.entity.boss.seal;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

public final class CalamitySealMixinPlugin implements IMixinConfigPlugin {
    @Override
    public void onLoad(String mixinPackage) {
        CalamitySealMixinStatus.configLoaded = true;
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        // MixinExtras 0.5 会在这个回调之后继续写入同一个节点。这里只保留引用，不提前判断。
        if (mixinClassName.endsWith(".EnchantmentHelperSealMixin")) {
            CalamitySealMixinStatus.helper = targetClass;
        } else if (mixinClassName.endsWith(".ItemStackSealMixin")) {
            CalamitySealMixinStatus.stack = targetClass;
        }
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return true;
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
}
