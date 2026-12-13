package com.flameforge.essentialcraft5.registry;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.client.GunsClient;
import com.flameforge.essentialcraft5.client.model.GunModelBuilder;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.gun.GunConfig;
import com.flameforge.essentialcraft5.gun.GunType;
import com.flameforge.essentialcraft5.item.GunItem;
import com.flameforge.essentialcraft5.network.ECNetwork;
import com.flameforge.essentialcraft5.network.S2CGunBeamPacket;
import com.flameforge.essentialcraft5.network.S2CGunMatrixHitPacket;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

// 伤害类型 mru_ray 不带 minecraft:is_projectile，伤害源直接实体为空、causing = 射手：PvP 开关、队伍友伤、领地和插件的伤害事件都照攻击者管。
// 伤害源没有位置，盾挡不住、末影人打得到（带 is_projectile 末影人会瞬移躲开）、弹射物保护不减伤，同原作；护甲照算，打死的怪照常掉落。
// 武器工作台按 GunType.itemId() 从注册表取枪物品，不 import 本模块的类。
// 音效 beam_start.ogg 是原作自带的，Vorbis 注释里没有第三方素材标记。
public final class ECGuns {

    public static final ResourceKey<DamageType> MRU_RAY = ResourceKey.create(Registries.DAMAGE_TYPE, EssentialCraft5.id("mru_ray"));

    public static final DeferredHolder<SoundEvent, SoundEvent> BEAM = ECSounds.register("sound.beam");

    public static final DeferredHolder<SoundEvent, SoundEvent> MATRIX_DAMAGE = ECSounds.register("sound.matrix_damage");

    // 四把枪的物品模型用自定义 loader essentialcraft5:gun，部件图层按 NBT 现拼；创造栏每种放空 / 满两把没组装的，右键随机组装

    public static final DeferredItem<GunItem> PISTOL = gun(GunType.PISTOL);
    public static final DeferredItem<GunItem> RIFLE = gun(GunType.RIFLE);
    public static final DeferredItem<GunItem> SNIPER = gun(GunType.SNIPER);
    public static final DeferredItem<GunItem> GATLING = gun(GunType.GATLING);

    private ECGuns() {
    }

    // 模型 lambda 只在 datagen 时执行，GunModelBuilder 在 client 包，专用服不会加载
    private static DeferredItem<GunItem> gun(GunType type) {
        return ECItems.register(type.id(), () -> new GunItem(type, new Item.Properties().stacksTo(1)),
                ItemSpec.of((provider, item) -> GunModelBuilder.gunItem(provider, item, type)));
    }

    public static void init() {
        ECConfig.general(GunConfig::define);
        // 处理器只在客户端调（registerS2C 已套 DistExecutor）；lambda 体里的 GunsClient 到执行时才加载，专用服碰不到。
        // GunsClient 按射手是不是自己定起点（自己的从枪口、别人的从眼睛往前让开），再交给 BeamEffects 画
        ECNetwork.registerS2C(S2CGunBeamPacket.class, S2CGunBeamPacket::encode, S2CGunBeamPacket::decode,
                packet -> GunsClient.onBeamPacket(packet));
        ECNetwork.registerS2C(S2CGunMatrixHitPacket.class, S2CGunMatrixHitPacket::encode, S2CGunMatrixHitPacket::decode,
                packet -> GunsClient.onMatrixHitPacket(packet));
    }
}
