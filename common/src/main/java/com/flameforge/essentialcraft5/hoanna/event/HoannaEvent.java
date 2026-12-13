package com.flameforge.essentialcraft5.hoanna.event;

import net.minecraft.util.RandomSource;

import javax.annotation.Nullable;

// id 是网络包和存档里用的编号，上线后不许改；未知 id 当 NONE。
// 常规掷骰每 20 tick 先 nextInt(4) 挑一种、再按 chance × chance_multiplier；日阵只在黎明单独掷，原作要求 worldTime % 24000 == 0，等于只在日出掷。
// 合计约每 6 个游戏日一次：日阵 7.5%、毒雾约 5.1%、黑暗约 1.5%、地震约 3.0% / 日。
// 地脉风暴不进 rollable()，常规掷骰仍是四种、频率不变；按事件分支的地方对它都要有显式分支或 default。
public enum HoannaEvent {

    NONE(0, "none", 0F, 0),
    SUN_ARRAY(1, "sun_array", 0.3F, 12_000),
    FUMES(2, "fumes", 0.000175F, 12_000),
    DARKNESS(3, "darkness", 0.00005F, 24_000),
    EARTHQUAKE(4, "earthquake", 0.0001F, 5_000),
    // 不走常规掷骰，chance() 填 0；几率读配置 ley_storm_chance
    LEY_STORM(5, "ley_storm", 0F, 6_000);

    private static final HoannaEvent[] ROLLABLE = {SUN_ARRAY, FUMES, DARKNESS, EARTHQUAKE};
    private static final HoannaEvent[] BY_ID = values();

    private final int id;
    private final String name;
    private final float chance;
    private final int baseDuration;

    HoannaEvent(int id, String name, float chance, int baseDuration) {
        this.id = id;
        this.name = name;
        this.chance = chance;
        this.baseDuration = baseDuration;
    }

    public int id() {
        return id;
    }

    public String key() {
        return name;
    }

    public float chance() {
        return chance;
    }

    public boolean dawnOnly() {
        return this == SUN_ARRAY;
    }

    public int baseDuration() {
        return baseDuration;
    }

    public int duration(RandomSource random) {
        return this == DARKNESS ? baseDuration * (random.nextInt(3) + 1) : baseDuration;
    }

    public boolean isNone() {
        return this == NONE;
    }

    public String startKey() {
        return "message.essentialcraft5.hoanna_event." + name + ".start";
    }

    public String endKey() {
        return "message.essentialcraft5.hoanna_event." + name + ".end";
    }

    public String nameKey() {
        return "hoanna_event.essentialcraft5." + name;
    }

    /** 未知编号（新客户端连旧服、存档被改）一律当没有事件 */
    public static HoannaEvent fromId(int id) {
        return id >= 0 && id < BY_ID.length && BY_ID[id].id == id ? BY_ID[id] : NONE;
    }

    @Nullable
    public static HoannaEvent byName(String name) {
        for (HoannaEvent event : BY_ID) {
            if (event.name.equals(name)) {
                return event;
            }
        }
        return null;
    }

    public static HoannaEvent[] rollable() {
        return ROLLABLE.clone();
    }
}
