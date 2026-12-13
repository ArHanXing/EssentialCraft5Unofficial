package com.flameforge.essentialcraft5.player;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.network.ECNetwork;
import com.flameforge.essentialcraft5.network.S2CMatrixCodexPacket;
import com.flameforge.essentialcraft5.network.S2CPlayerDataPacket;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.attachment.IAttachmentSerializer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.function.Supplier;

// 矩阵换能器每 tick 扣 UBMRU，不限流就是每 tick 一个包。
// 原作每 20 tick 无条件发一次，还能请求别人的数据，都去掉了。
@EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class PlayerDataEvents {

    private static final int SYNC_INTERVAL = 10;

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, EssentialCraft5.MODID);

    /**
     * id 不能改：1.20.1 存档里的能力 ForgeCaps/essentialcraft5:player_data 读档时原样挪到 neoforge:attachments 下的同名键。
     * 不开 copyOnDeath，死亡重生在 {@link #clone} 里整份复制（要清掉后遗症和矩阵容量）
     */
    public static final Supplier<AttachmentType<PlayerData>> PLAYER_DATA = ATTACHMENTS.register("player_data",
            () -> AttachmentType.builder(PlayerData::new).serialize(new Serializer()).build());

    private PlayerDataEvents() {
    }

    public static void register(IEventBus modBus) {
        ATTACHMENTS.register(modBus);
    }

    /** 玩家身上总有一份（没有时现建）；返回值标成可空是沿用原来的写法，调用方的判空照留 */
    @Nullable
    public static IPlayerData get(Player player) {
        return player.getData(PLAYER_DATA);
    }

    /**
     * 死亡重生、从末地回来都会新建玩家对象：整份复制（原作按 UUID 单独存，死亡不丢）。
     * 整份 NBT 里包括腐化效果列表和存档版本号，所以腐化效果死了也不会掉，迁移也不会因为复制再跑一次。
     * 矩阵后遗症（corruption/Afflictions）是例外：死了就散，从末地回来照留。
     * 矩阵容量同样死了清零；阶、图谱、契约之誉、冷却、试炼储备、同调预算照整份复制保留，
     * 击杀台账和首领首杀也保留（死一次不该把按人递减的计数清零）。
     */
    @SubscribeEvent
    public static void clone(PlayerEvent.Clone event) {
        IPlayerData from = get(event.getOriginal());
        IPlayerData to = get(event.getEntity());
        if (from != null && to != null) {
            to.deserializeNBT(from.serializeNBT());
            if (event.isWasDeath()) {
                to.clearAfflictions();
                to.setMatrixPool(0, true);
            }
            to.markDirty();
        }
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        Player player = event.getEntity();
        // 读档时清掉的早期矩阵损伤，写一行日志给服主对账
        if (!player.level().isClientSide && get(player) instanceof PlayerData data) {
            int cleared = data.takeMigratedMatrixDamage();
            if (cleared > 0) {
                EssentialCraft5.LOGGER.info("[EC5] 玩家数据升级到版本 {}：清零 {} 在第一、二批攒下的矩阵损伤 {}（D14）",
                        PlayerData.DATA_VERSION, player.getGameProfile().getName(), cleared);
            }
        }
        syncWithCodex(player);
    }

    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        syncWithCodex(event.getEntity());
    }

    @SubscribeEvent
    public static void changeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        syncWithCodex(event.getEntity());
    }

    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post event) {
        if (!event.getEntity().level().isClientSide) {
            IPlayerData data = get(event.getEntity());
            if (data == null) {
                return;
            }
            if (data.tickCooldowns()) {
                data.markDirty();
            }
            if (data.isDirty() && event.getEntity().tickCount % SYNC_INTERVAL == 0) {
                sync(event.getEntity());
            }
        }
    }

    private static void sync(Player player) {
        if (player instanceof ServerPlayer serverPlayer) {
            IPlayerData data = get(serverPlayer);
            if (data != null) {
                data.clearDirty();
                ECNetwork.sendTo(serverPlayer, new S2CPlayerDataPacket(data.serializeForSync()));
            }
        }
    }

    // 客户端那边是新的玩家对象，图谱是空的，要另发一份整的
    private static void syncWithCodex(Player player) {
        sync(player);
        if (player instanceof ServerPlayer serverPlayer) {
            IPlayerData data = get(serverPlayer);
            if (data != null) {
                ECNetwork.sendTo(serverPlayer, S2CMatrixCodexPacket.full(data));
            }
        }
    }

    private static final class Serializer implements IAttachmentSerializer<CompoundTag, PlayerData> {

        @Override
        public PlayerData read(IAttachmentHolder holder, CompoundTag tag, HolderLookup.Provider registries) {
            PlayerData data = new PlayerData();
            data.deserializeNBT(tag);
            return data;
        }

        @Override
        public CompoundTag write(PlayerData data, HolderLookup.Provider registries) {
            return data.serializeNBT();
        }
    }
}
