package com.flameforge.essentialcraft5.gun;

import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;

// 照原作 ItemGun.calculateGunStats：部件自己主导的几项取全值、其余 ÷ 3，三个部件相加，再按枪种修正。
// 全程用 float、按 base → handle → device 的顺序加：double 会把魔力锭步枪的 3.333… × 6 算成 19.999… → 19 发，原作是 20 发。
public record GunStats(float damage, float durability, float reload, float recoil, float speed, float spread, float shots,
                       float zoom, int balance) {

    // 原作 128 步 × 0.5 格
    public static final double RAY_RANGE = 64D;

    // 原作 cool = 60；枪和武器工作台的预览提示都用这一个
    public static final int RELOAD_COOLDOWN_TICKS = 60;

    public int magazine() {
        return Math.max(1, Mth.floor(shots));
    }

    public int cooldownTicks() {
        return speed <= 0F ? 0 : Mth.ceil(speed * 2F);
    }

    public int reloadTicks() {
        return Math.max(1, Mth.floor(reload * 20F));
    }

    public int durabilityInt() {
        return Mth.floor(durability);
    }

    // 材料表里找不到的部件 id（数据被改过、材料删了）当贡献 0，不抛异常
    public static GunStats of(GunType type, GunParts parts) {
        float damage = 0F;
        float durability = 0F;
        float reload = 0F;
        float knockback = 0F;
        float speed = 0F;
        float spread = 0F;
        float shots = 0F;

        GunMaterials.Body base = GunMaterials.body(parts.base()).orElse(null);
        if (base != null) {
            durability += base.durability() / 3;
            damage += base.damage() / 3;
            reload += base.reload();
            knockback += base.knockback() / 3;
            spread += base.spread() / 3;
            speed += base.speed();
            shots += base.shots();
        }
        GunMaterials.Body handle = GunMaterials.body(parts.handle()).orElse(null);
        if (handle != null) {
            durability += handle.durability();
            damage += handle.damage() / 3;
            reload += handle.reload() / 3;
            knockback += handle.knockback();
            spread += handle.spread() / 3;
            speed += handle.speed() / 3;
            shots += handle.shots() / 3;
        }
        GunMaterials.Body device = GunMaterials.body(parts.device()).orElse(null);
        if (device != null) {
            durability += device.durability() / 3;
            damage += device.damage();
            reload += device.reload() / 3;
            knockback += device.knockback() / 3;
            spread += device.spread();
            speed += device.speed() / 3;
            shots += device.shots() / 3;
        }
        int balance = parts.lens() == null ? 0 : GunMaterials.lens(parts.lens()).map(GunMaterials.Lens::balance).orElse(0);
        float zoom = parts.scope() == null ? 0F : GunMaterials.scope(type, parts.scope()).map(GunMaterials.Scope::zoom).orElse(0F);

        switch (type) {
            case GATLING -> {
                speed = 0F;
                spread *= 4.5F;
                shots *= 20;
            }
            case RIFLE -> {
                speed = 0F;
                spread *= 1.3F;
                shots *= 6;
            }
            case SNIPER -> {
                speed *= 9;
                spread /= 10;
                damage *= 2;
            }
            case PISTOL -> reload /= 2;
        }
        return new GunStats(damage, durability, reload, knockback, speed, spread, shots, zoom, balance);
    }

    public static Optional<GunStats> of(ItemStack stack) {
        Optional<GunType> type = GunType.of(stack);
        if (type.isEmpty()) {
            return Optional.empty();
        }
        return GunParts.read(stack).map(parts -> of(type.get(), parts));
    }
}
