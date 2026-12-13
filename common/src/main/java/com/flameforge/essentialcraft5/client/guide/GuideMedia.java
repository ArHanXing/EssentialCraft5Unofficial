package com.flameforge.essentialcraft5.client.guide;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.registries.ForgeRegistries;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

// 配方从客户端配方表现查：数据包改了配方书跟着变，删了的整块不显示，不画做不出来的东西。
// 建实体不便宜、滚动时每帧都要画，所以按类型加 nbt 缓存；建不出来记一次失败，之后只显示名字、不再重试。
@OnlyIn(Dist.CLIENT)
final class GuideMedia {

    private final Map<FigureSpec.Recipes, List<Recipe<?>>> recipes = new HashMap<>();

    private final Map<String, LivingEntity> entities = new HashMap<>();
    private final Map<String, Boolean> failedEntities = new HashMap<>();

    void clearRecipes() {
        recipes.clear();
    }

    List<Recipe<?>> recipes(FigureSpec.Recipes spec) {
        List<Recipe<?>> cached = recipes.get(spec);
        if (cached == null) {
            Level level = Minecraft.getInstance().level;
            if (level == null) {
                // 没进世界时（理论上不会，书只能在世界里打开）别把「查不到」缓存下来
                return List.of();
            }
            RecipeManager manager = level.getRecipeManager();
            RegistryAccess access = level.registryAccess();
            try {
                cached = List.copyOf(RecipeFinder.forPage(manager, access, spec));
            } catch (RuntimeException e) {
                GuideLog.warnOnce("recipe:" + spec, "查配方失败: " + e);
                cached = List.of();
            }
            recipes.put(spec, cached);
        }
        return cached;
    }

    // nbt 合并失败不算建失败，退回不合并的实体
    @Nullable
    LivingEntity entity(String id, @Nullable String nbt) {
        String key = EntityPreviewSpec.cacheKey(id, nbt);
        LivingEntity cached = entities.get(key);
        if (cached != null) {
            return cached;
        }
        if (failedEntities.containsKey(key)) {
            return null;
        }
        Level level = Minecraft.getInstance().level;
        if (level == null) {
            return null;
        }
        try {
            Optional<EntityType<?>> type = EntityType.byString(id);
            Entity e = type.isPresent() ? type.get().create(level) : null;
            if (e instanceof LivingEntity living) {
                applyNbt(living, id, nbt);
                entities.put(key, living);
                return living;
            }
            GuideLog.warnOnce("entity:" + id, "实体预览：" + id + (type.isPresent() ? " 不是活体" : " 不存在") + "，只显示名字");
        } catch (Throwable t) {
            GuideLog.warnOnce("entity:" + id, "实体预览：创建 " + id + " 失败，只显示名字 —— " + t);
        }
        failedEntities.put(key, Boolean.TRUE);
        return null;
    }

    // 先存完整数据再把 nbt 并进去读回，只写一部分键时别的字段才保持原样
    private static void applyNbt(LivingEntity living, String id, @Nullable String nbt) {
        CompoundTag parsed = EntityPreviewSpec.parseNbt(nbt);
        if (parsed == null) {
            return;
        }
        try {
            EntityPreviewSpec.merge(living, parsed);
        } catch (Throwable t) {
            GuideLog.warnOnce("entitynbt:" + id + "|" + nbt, "实体预览：" + id + " 合并 nbt 失败，按默认样子显示 —— " + t);
        }
    }

    void markEntityFailed(String id, @Nullable String nbt, Throwable t) {
        String key = EntityPreviewSpec.cacheKey(id, nbt);
        entities.remove(key);
        failedEntities.put(key, Boolean.TRUE);
        GuideLog.warnOnce("entityrender:" + key, "实体预览：渲染 " + id + " 失败，改为只显示名字 —— " + t);
    }

    static String entityName(String id, @Nullable String nameKey) {
        if (nameKey != null) {
            if (I18n.exists(nameKey)) {
                return I18n.get(nameKey);
            }
            GuideLog.warnOnce("entityname:" + nameKey, "实体预览：" + id + " 的 name 键 " + nameKey + " 不存在，改用类型名");
        }
        return entityName(id);
    }

    static String entityName(String id) {
        // 内容里的 id 是人写的：格式不对、实体不存在都只退回原文，不能让排版抛出去
        try {
            ResourceLocation rl = ResourceLocation.tryParse(id);
            if (rl == null || !ForgeRegistries.ENTITY_TYPES.containsKey(rl)) {
                return id;
            }
            EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(rl);
            return type == null ? id : type.getDescription().getString();
        } catch (RuntimeException e) {
            return id;
        }
    }
}
