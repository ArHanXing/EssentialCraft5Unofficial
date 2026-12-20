package com.flameforge.essentialcraft5.entity.boss.seal;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

public final class SealHooksTest {
    private static final String SEAL = "com/flameforge/essentialcraft5/entity/boss/seal/CalamitySeal";
    private static final CalamitySealMixinPlugin PLUGIN = new CalamitySealMixinPlugin();

    public static void main(String[] args) {
        ClassNode helper = new ClassNode();
        helper.name = "EnchantmentHelper";
        ClassNode stack = new ClassNode();
        stack.name = "ItemStack";
        hook(helper, "Level", "level");
        hook(helper, "Table", "filterTable");
        hook(helper, "Restore", "restoreHidden");
        MethodNode level = method(stack, "getEnchantmentLevel", SEAL, "level");
        MethodNode all = method(stack, "getAllEnchantments", SEAL, "filterEffects");
        observe(helper, stack);
        require(CalamitySealMixinStatus.describe().contains("helper=3/4"), "晚注入前应只有三项");

        MethodNode effects = hook(helper, "Effects", "isSealedStack");
        MethodNode handler = helper.methods.stream().filter(m -> m.name.endsWith("$sealEffects")).findFirst().orElseThrow();
        handler.instructions.add(call(SEAL, "isSealed"));
        require(!CalamitySealMixinStatus.complete(), "缺少配置时不能启用");
        PLUGIN.onLoad("test");
        require(CalamitySealMixinStatus.complete(), "必须检查晚注入后的调用");
        require(CalamitySealMixinStatus.helper == null && CalamitySealMixinStatus.stack == null
                && CalamitySealMixinStatus.complete(), "检查后应只保留结果");

        helper.methods.remove(effects);
        MethodNode duplicate = method(helper, "duplicate", helper.name, "handler$ec5$sealTable");
        observe(helper, stack);
        require(!CalamitySealMixinStatus.complete() && CalamitySealMixinStatus.describe().contains("helper=3/4"),
                "另一个调用点重复使用同一处理器不能补齐缺项");
        helper.methods.remove(duplicate);
        helper.methods.add(effects);
        observe(helper, stack);
        require(CalamitySealMixinStatus.complete(), "普通注入完成后四项都应有效");

        for (String partial : new String[]{"isSealedStack", "isSealed"}) {
            handler.instructions.clear();
            handler.instructions.add(call(SEAL, partial));
            observe(helper, stack);
            require(!CalamitySealMixinStatus.complete(), "效果遍历必须同时检查整栈和单条附魔");
        }
        handler.instructions.add(call(SEAL, "isSealedStack"));
        observe(helper, stack);
        require(CalamitySealMixinStatus.complete(), "补全遍历检查后应能启用");

        for (MethodNode missing : new MethodNode[]{level, all}) {
            stack.methods.remove(missing);
            observe(helper, stack);
            require(!CalamitySealMixinStatus.complete() && CalamitySealMixinStatus.describe().contains("helper=4/4 stack=1/2"),
                    "物品栈检查必须独立检测缺项");
            stack.methods.add(missing);
        }
    }

    private static void observe(ClassNode helper, ClassNode stack) {
        PLUGIN.postApply(helper.name, helper, "test.EnchantmentHelperSealMixin", null);
        PLUGIN.postApply(stack.name, stack, "test.ItemStackSealMixin", null);
    }

    private static MethodNode hook(ClassNode node, String name, String target) {
        String handler = "handler$ec5$seal" + name;
        method(node, handler, SEAL, target);
        return method(node, "method" + name, node.name, handler);
    }

    private static MethodNode method(ClassNode node, String name, String owner, String target) {
        MethodNode method = new MethodNode(Opcodes.ACC_STATIC, name, "()V", null, null);
        method.instructions.add(call(owner, target));
        node.methods.add(method);
        return method;
    }

    private static MethodInsnNode call(String owner, String target) {
        return new MethodInsnNode(Opcodes.INVOKESTATIC, owner, target, "()V", false);
    }

    private static void require(boolean passed, String message) {
        if (!passed) {
            throw new AssertionError(message + " " + CalamitySealMixinStatus.describe());
        }
    }
}
