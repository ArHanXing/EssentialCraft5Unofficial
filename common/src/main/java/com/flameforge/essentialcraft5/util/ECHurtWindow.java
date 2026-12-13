package com.flameforge.essentialcraft5.util;

import com.mojang.logging.LogUtils;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.lang.reflect.Field;

// 补一下额外伤害前记下无敌窗口、打完原样放回，目标就和只挨了原来那一下一样。
// 不能补完把 invulnerableTime 清 0：没蓄满的一下本该被无敌窗口挡掉，清 0 后连点每刻都打得进去。
public record ECHurtWindow(int invulnerableTime, float lastHurt, boolean hasLastHurt) {

    // lastHurt 是 protected，按 SRG 名反射
    public static final String LAST_HURT_SRG = "f_20898_";

    private static final Logger LOGGER = LogUtils.getLogger();
    @Nullable
    private static Field lastHurtField;
    private static boolean lastHurtFailed;

    public static ECHurtWindow of(LivingEntity entity) {
        Field field = lastHurtField();
        if (field != null) {
            try {
                return new ECHurtWindow(entity.invulnerableTime, field.getFloat(entity), true);
            } catch (IllegalAccessException | IllegalArgumentException ignored) {
            }
        }
        return new ECHurtWindow(entity.invulnerableTime, 0F, false);
    }

    // 补的那下打没打成都要放回
    public void restore(LivingEntity entity) {
        entity.invulnerableTime = invulnerableTime;
        Field field = hasLastHurt ? lastHurtField() : null;
        if (field != null) {
            try {
                field.setFloat(entity, lastHurt);
            } catch (IllegalAccessException | IllegalArgumentException ignored) {
                // 放不回 lastHurt 只是窗口里的差额按补的那下算，不影响别的
            }
        }
    }

    @Nullable
    private static Field lastHurtField() {
        if (lastHurtField == null && !lastHurtFailed) {
            try {
                lastHurtField = ObfuscationReflectionHelper.findField(LivingEntity.class, LAST_HURT_SRG);
            } catch (RuntimeException e) {
                lastHurtFailed = true;
                LOGGER.error("[EC5] 找不到 LivingEntity.lastHurt（{}），补伤害以后只放回无敌帧", LAST_HURT_SRG, e);
            }
        }
        return lastHurtField;
    }
}
