package com.flameforge.essentialcraft5.compat.botania;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.fml.ModList;
import org.jetbrains.annotations.Nullable;

// 植物魔法是可选依赖：这一层的签名、字段、常量池里不能出现植物魔法的类型，否则没装时一加载就 NoClassDefFoundError。
// 碰植物魔法的只有 BotaniaManaBridge，装了才按类名反射加载；接收方句柄对外是不透明的 Object。
// 只推给 canReceiveManaFromBursts() && !isFull() 的接收方；魔力池、发射器超出上限的部分会丢，按剩余空间推。
// 不挂火花、不进植物魔法的魔力网络。
public abstract class ManaBridge {

    public static final String MODID = "botania";
    // 实收不超过每刻额度（Integer.MAX_VALUE / 2 以内），用不到这一位
    public static final int BLIND = 1 << 30;
    private static final String IMPL = "com.flameforge.essentialcraft5.compat.botania.BotaniaManaBridge";

    public static final ManaBridge NONE = new ManaBridge() {
        @Override
        public boolean available() {
            return false;
        }

        @Override
        public @Nullable Object find(BlockEntity blockEntity, Direction side) {
            return null;
        }

        @Override
        public boolean isPresent(Object handle) {
            return false;
        }

        @Override
        public int accept(Object handle, int amount) {
            return 0;
        }

        @Override
        public void onInvalidate(Object handle, Runnable listener) {
        }

        @Override
        public int currentMana(Object handle) {
            return 0;
        }

        @Override
        public int maxMana(Object handle) {
            return -1;
        }

        @Override
        public boolean receiving(Object handle) {
            return false;
        }
    };

    private static volatile ManaBridge instance;

    protected ManaBridge() {
    }

    public static ManaBridge get() {
        ManaBridge bridge = instance;
        if (bridge == null) {
            synchronized (ManaBridge.class) {
                bridge = instance;
                if (bridge == null) {
                    bridge = create();
                    instance = bridge;
                }
            }
        }
        return bridge;
    }

    private static ManaBridge create() {
        ModList mods = ModList.get();
        if (mods == null || !mods.isLoaded(MODID)) {
            return NONE;
        }
        try {
            return (ManaBridge) Class.forName(IMPL).getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException | LinkageError | ClassCastException e) {
            // 植物魔法的版本和编译时的 api 对不上：魔力模式当成「没装」，能量模式照常
            EssentialCraft5.LOGGER.error("[MRU 转换器] 植物魔法已加载，但魔力桥初始化失败，魔力模式不可用", e);
            return NONE;
        }
    }

    public abstract boolean available();

    // side 是从方块实体那边看过来的面。返回的是能力的 LazyOptional 本身，调用方可以按引用比较、只挂一次作废监听
    @Nullable
    public abstract Object find(BlockEntity blockEntity, Direction side);

    public abstract boolean isPresent(Object handle);

    public abstract int accept(Object handle, int amount);

    public static int taken(int result) {
        return result & ~BLIND;
    }

    public static boolean blind(int result) {
        return (result & BLIND) != 0;
    }

    // 回调里只该置标记；监听会一直挂在邻居的能力上，listener 别直接抓着方块实体，用弱引用
    public abstract void onInvalidate(Object handle, Runnable listener);

    public abstract int currentMana(Object handle);

    public abstract int maxMana(Object handle);

    public abstract boolean receiving(Object handle);
}
