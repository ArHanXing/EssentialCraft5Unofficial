package com.flameforge.essentialcraft5.shim.gametest;

import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestRegistry;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.server.level.ServerLevel;

import java.util.List;

@GameTestHolder("essentialcraft5")
@PrefixGameTestTemplate(false)
public final class GameTestRegistrationTest {
    private static final String BATCH = "static_callbacks";
    private static final StringBuilder calls = new StringBuilder();

    private GameTestRegistrationTest() {
        throw new AssertionError("静态测试不应创建实例");
    }

    @BeforeBatch(batch = BATCH)
    public static void before(ServerLevel level) {
        calls.append("before,");
    }

    @AfterBatch(batch = BATCH)
    public static void after(ServerLevel level) {
        calls.append("after");
    }

    @GameTest(batch = BATCH, template = "empty", timeoutTicks = 45, attempts = 3, requiredSuccesses = 2)
    public static void checkTemplate(GameTestHelper helper) {
        calls.append("test,");
    }

    @PrefixGameTestTemplate
    @GameTest(template = "other")
    public static void checkPrefix(GameTestHelper helper) {
    }

    @GameTestGenerator
    public static List<TestFunction> generate() {
        calls.append("generate,");
        return List.of();
    }

    public static void main(String[] args) {
        ShimGameTests.register(List.of(GameTestRegistrationTest.class.getName()));
        TestFunction test = GameTestRegistry.getTestFunction("checktemplate");
        TestFunction other = GameTestRegistry.getTestFunction("gametestregistrationtest.checkprefix");
        if (!test.getStructureName().equals("essentialcraft5:empty")
                || !other.getStructureName().equals("essentialcraft5:gametestregistrationtest.other")
                || test.getMaxTicks() != 45 || test.getMaxAttempts() != 3 || test.getRequiredSuccesses() != 2) {
            throw new AssertionError(test);
        }
        GameTestRegistry.getBeforeBatchFunction(BATCH).accept(null);
        test.run(null);
        GameTestRegistry.getAfterBatchFunction(BATCH).accept(null);
        if (!calls.toString().equals("generate,before,test,after")) {
            throw new AssertionError(calls);
        }
    }
}
