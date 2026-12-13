package com.flameforge.essentialcraft5.network;

// 按序号编码，只追加、不改已有的顺序，改了要升 ECNetwork.PROTOCOL；客户端没登记画法的种类直接忽略
public enum GearFx {
    ASCEND,
    SCAR_UP,
    EXECUTE,
    LIFESTEAL,
    ARMOR_PEN,
    VERDICT_SEAL,
    VERDICT_BURST,
    ELEMENT_BURST,
    OVERLOAD_READY,
    OVERLOAD_FIRE,
    SURGE,
    STORM_STEP,
    AFTERIMAGE,
    SENTENCE,
    OVERCHARGE_PULSE,
    JET_DASH,
    VOID_DODGE,
    CONVICT,
    // 跳的人自己在本地先画了，客户端收到自己的就跳过
    AIR_JUMP,
    // param 0 表示封禁场停了
    SEAL_FIELD;

    private static final GearFx[] VALUES = values();

    public static GearFx byId(int id) {
        return id >= 0 && id < VALUES.length ? VALUES[id] : null;
    }
}
