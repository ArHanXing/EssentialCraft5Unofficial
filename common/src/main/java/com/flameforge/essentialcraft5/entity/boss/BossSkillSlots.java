package com.flameforge.essentialcraft5.entity.boss;

import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// 技能实体不存盘，读档后这份是空的，旧的也不会读回来。只在服务端主线程用
public final class BossSkillSlots {

    private final Map<String, List<Entity>> live = new LinkedHashMap<>();

    public boolean hasRoom(String kind, int max) {
        return max > 0 && count(kind) < max;
    }

    // 加进世界成功以后再登记
    public <E extends Entity> E track(String kind, E entity) {
        live.computeIfAbsent(kind, key -> new ArrayList<>()).add(entity);
        return entity;
    }

    public int count(String kind) {
        List<Entity> list = live.get(kind);
        if (list == null) {
            return 0;
        }
        list.removeIf(Entity::isRemoved);
        return list.size();
    }

    public List<Entity> alive(String kind) {
        count(kind);
        List<Entity> list = live.get(kind);
        return list == null ? List.of() : List.copyOf(list);
    }

    public int total() {
        int sum = 0;
        for (String kind : List.copyOf(live.keySet())) {
            sum += count(kind);
        }
        return sum;
    }

    public void discardAll() {
        for (List<Entity> list : live.values()) {
            for (Entity entity : list) {
                if (!entity.isRemoved()) {
                    entity.discard();
                }
            }
        }
        live.clear();
    }
}
