package com.flameforge.essentialcraft5.corruption;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.registry.ECCorruption;
import com.flameforge.essentialcraft5.registry.ECMRUCU;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

// 后遗症不做成药水效果：牛奶、不死图腾、净化道具清的都是药水效果，矩阵本身的伤清不掉，死一次才散。
// 存档按 id 读，只往末尾加、id 不改。
public enum Affliction {

    /** 腐化 #0「双手迟钝」：挖得慢、挥得慢（等同挖掘疲劳；原作这里是药水效果） */
    HEAVY_HANDS("heavy_hands", () -> MobEffects.DIG_SLOWDOWN, true),
    /** 腐化 #1「双手无力」：近战伤害打折（原作是虚弱） */
    WEAK_GRIP("weak_grip", () -> MobEffects.WEAKNESS, true),
    /** 腐化 #3「双腿迟缓」：走得慢（等同缓慢） */
    LEADEN_LEGS("leaden_legs", () -> MobEffects.MOVEMENT_SLOWDOWN, true),
    /** 腐化 #5「宇宙崩裂」给的心智悖论：客户端的耳鸣、心跳、滤镜和四种发作（{@code client/CorruptionClient}）。照原作不显示剩余时间 */
    PARADOX("paradox", () -> ECCorruption.MINDFOLD_PARADOX, false),
    /** 守在漏 MRU 的机器旁边叠上来的 MRU 腐化：每秒按等级掷骰扣一下血（{@link MRUCorruption}） */
    MRU_CORRUPTION("mru_corruption", () -> ECMRUCU.MRU_CORRUPTION, true);

    private static final Affliction[] VALUES = values();

    private final String id;
    private final Supplier<Holder<MobEffect>> icon;
    private final boolean showsTime;

    Affliction(String id, Supplier<Holder<MobEffect>> icon, boolean showsTime) {
        this.id = id;
        this.icon = icon;
        this.showsTime = showsTime;
    }

    public String id() {
        return id;
    }

    public MobEffect icon() {
        return icon.get().value();
    }

    public Holder<MobEffect> iconHolder() {
        return icon.get();
    }

    public boolean showsTime() {
        return showsTime;
    }

    public String nameKey() {
        return "affliction." + EssentialCraft5.MODID + "." + id;
    }

    public String descKey() {
        return nameKey() + ".desc";
    }

    @Nullable
    public static Affliction byId(String id) {
        for (Affliction affliction : VALUES) {
            if (affliction.id.equals(id)) {
                return affliction;
            }
        }
        return null;
    }

    /** 全部种类（共享的数组，别改） */
    public static Affliction[] all() {
        return VALUES;
    }
}
