package com.flameforge.essentialcraft5.api.event;

import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

import java.util.List;
import java.util.UUID;

/**
 * 两端都发，在 {@code NeoForge.EVENT_BUS} 上：服务端在压制状态翻转时发，客户端在收到的状态和本地不一样时发（客户端的 {@link #getSourceIds()} 总是空）。
 * 压制期间饰品栏内容不变、只是不生效；按饰品栏内容版本号缓存查询结果的模组听这个事件把这名玩家的缓存作废。不可取消。
 */
public class CurioSealEvent extends PlayerEvent {

    private final boolean sealed;
    private final List<UUID> sourceIds;
    private final List<String> sourceNames;
    private final int moreSources;

    public CurioSealEvent(Player player, boolean sealed, List<UUID> sourceIds, List<String> sourceNames, int moreSources) {
        super(player);
        this.sealed = sealed;
        this.sourceIds = List.copyOf(sourceIds);
        this.sourceNames = List.copyOf(sourceNames);
        this.moreSources = moreSources;
    }

    /** true = 这一刻起被压制；false = 这一刻起恢复 */
    public boolean isSealed() {
        return sealed;
    }

    /** 服务端：压制他的穿戴者（恢复时为空）；客户端总是空 */
    public List<UUID> getSourceIds() {
        return sourceIds;
    }

    /** 压制他的穿戴者名字（至多 3 个）：服务端是全部来源的前 3 个，客户端只有本人那份有 */
    public List<String> getSourceNames() {
        return sourceNames;
    }

    public int getMoreSources() {
        return moreSources;
    }
}
