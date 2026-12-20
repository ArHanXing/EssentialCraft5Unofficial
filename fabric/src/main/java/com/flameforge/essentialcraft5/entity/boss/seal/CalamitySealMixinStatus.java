package com.flameforge.essentialcraft5.entity.boss.seal;

import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

// 混入插件会提前加载这个类，不能在这里加载游戏类。
public final class CalamitySealMixinStatus {
    private static final String SEAL = "com/flameforge/essentialcraft5/entity/boss/seal/CalamitySeal";
    private static final Map<String, Set<String>> HELPER_HOOKS = Map.of(
            "ec5$sealLevel", Set.of("level"),
            "ec5$sealTable", Set.of("filterTable"),
            "ec5$sealRestore", Set.of("restoreHidden"),
            "ec5$sealEffects", Set.of("isSealedStack", "isSealed"));
    private static final Map<String, String> STACK_HOOKS = Map.of(
            "getEnchantmentLevel", "level",
            "getAllEnchantments", "filterEffects");

    static volatile boolean configLoaded;
    static volatile ClassNode helper;
    static volatile ClassNode stack;
    private static Set<String> helperHooks = Set.of();
    private static Set<String> stackHooks = Set.of();

    private CalamitySealMixinStatus() {
    }

    // CalamitySealSetup 在两个目标类加载完毕后调用。只缓存检查结果，释放字节码。
    public static synchronized boolean complete() {
        if (helper != null) {
            helperHooks = checkHelper(helper);
            helper = null;
        }
        if (stack != null) {
            stackHooks = checkStack(stack);
            stack = null;
        }
        return configLoaded && helperHooks.equals(HELPER_HOOKS.keySet()) && stackHooks.equals(STACK_HOOKS.keySet());
    }

    public static synchronized String describe() {
        Set<String> checkedHelper = helper == null ? helperHooks : checkHelper(helper);
        Set<String> checkedStack = stack == null ? stackHooks : checkStack(stack);
        return "config=" + configLoaded + " helper=" + checkedHelper.size() + "/" + HELPER_HOOKS.size()
                + " stack=" + checkedStack.size() + "/" + STACK_HOOKS.size();
    }

    private static Set<String> checkHelper(ClassNode node) {
        // 处理器本身存在不代表已接入。核对原版方法到处理器、处理器到封印逻辑的两段调用。
        Map<String, String> handlers = new HashMap<>();
        for (MethodNode method : node.methods) {
            int start = method.name.indexOf("ec5$seal");
            if (start < 0) {
                continue;
            }
            String hook = method.name.substring(start);
            Set<String> required = HELPER_HOOKS.get(hook);
            if (required != null && required.stream().allMatch(name -> callsSeal(method, name))) {
                handlers.put(method.name + method.desc, hook);
            }
        }
        Set<String> found = new HashSet<>();
        for (MethodNode method : node.methods) {
            if (method.name.contains("ec5$seal")) {
                continue;
            }
            for (var insn : method.instructions) {
                if (insn instanceof MethodInsnNode call && node.name.equals(call.owner)) {
                    String hook = handlers.get(call.name + call.desc);
                    if (hook != null && found.add(hook)) {
                        break;
                    }
                }
            }
        }
        return found;
    }

    private static Set<String> checkStack(ClassNode node) {
        Set<String> found = new HashSet<>();
        for (MethodNode method : node.methods) {
            if (callsSeal(method, STACK_HOOKS.get(method.name))) {
                found.add(method.name);
            }
        }
        return found;
    }

    private static boolean callsSeal(MethodNode method, String name) {
        if (name != null) {
            for (var insn : method.instructions) {
                if (insn instanceof MethodInsnNode call && SEAL.equals(call.owner) && name.equals(call.name)) {
                    return true;
                }
            }
        }
        return false;
    }
}
