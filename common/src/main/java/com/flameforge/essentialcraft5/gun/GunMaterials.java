package com.flameforge.essentialcraft5.gun;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

// 材料物品没注册时这种材料在工作台里不认、随机组装也不抽；物品数据里已经写着的 id 照查，老枪的属性照算。
// 原作暗影透镜的暗影伤害 ShadeUtils 是空方法，这里补成吸取。
public final class GunMaterials {

    public record Body(String id, ResourceLocation item, float durability, float damage, float reload, float knockback,
                       float spread, float speed, float shots) {
        public boolean available() {
            return BuiltInRegistries.ITEM.containsKey(item);
        }
    }

    public record Scope(String id, ResourceLocation item, float zoom) {
        public boolean available() {
            return BuiltInRegistries.ITEM.containsKey(item);
        }
    }

    // balance：1 混沌、2 冰冻、3 魔力（原作 id「pure」）、4 暗影，没装透镜是 0 = 中性
    public record Lens(String id, ResourceLocation item, int balance) {
        public boolean available() {
            return BuiltInRegistries.ITEM.containsKey(item);
        }
    }

    public static final List<Body> BODIES = List.of(
            new Body("mru", id("magical_ingot"), 120, 8, 5, 6, 3, 3, 2),
            new Body("pale", id("pale_ingot"), 160, 11, 8, 2, 6, 1, 2),
            new Body("mithriline", id("mithriline_ingot"), 300, 14, 12, 12, 1, 6, 12),
            new Body("void", id("void_plating"), 1200, 18, 4, 2, 6, 2, 8),
            new Body("demonic", id("ackronite_ingot"), 3000, 26, 2, 0, 1, 1, 20));

    public static final List<Scope> SCOPES = List.of(
            new Scope("mru", id("magic_purified_glass_alloy"), 1.2F));

    // 虚空 12×、恶魔 16× 在原作里实际被原版 FOV 下限压成 10×，客户端修
    public static final List<Scope> SNIPER_SCOPES = List.of(
            new Scope("mru", id("magical_ingot"), 3F),
            new Scope("pale", id("pale_ingot"), 5F),
            new Scope("mithriline", id("mithriline_ingot"), 7F),
            new Scope("void", id("void_plating"), 12F),
            new Scope("demonic", id("ackronite_ingot"), 16F));

    // id 沿用原作，也是贴图目录名 item/guns/<枪>/lense/<id>
    public static final List<Lens> LENSES = List.of(
            new Lens("chaos", id("chaos_matrix_projection"), 1),
            new Lens("frozen", id("frozen_matrix_projection"), 2),
            new Lens("pure", id("magic_matrix_projection"), 3),
            new Lens("shade", id("shade_matrix_projection"), 4));

    public static final ResourceLocation SNIPER_SCOPE_HOUSING = id("magic_purified_glass_alloy");
    public static final ResourceLocation GATLING_LENS_HOUSING = id("sun_imbued_glass");

    private GunMaterials() {
    }

    private static ResourceLocation id(String path) {
        return EssentialCraft5.id(path);
    }

    public static Optional<Body> body(String id) {
        return BODIES.stream().filter(body -> body.id().equals(id)).findFirst();
    }

    public static Optional<Scope> scope(GunType type, String id) {
        return scopesFor(type).stream().filter(scope -> scope.id().equals(id)).findFirst();
    }

    public static Optional<Lens> lens(String id) {
        return LENSES.stream().filter(lens -> lens.id().equals(id)).findFirst();
    }

    public static List<Scope> scopesFor(GunType type) {
        return switch (type.scopeKind()) {
            case NONE -> List.of();
            case NORMAL_OPTIONAL -> SCOPES;
            case SNIPER_REQUIRED -> SNIPER_SCOPES;
        };
    }

    public static Optional<Body> bodyByItem(ItemStack stack) {
        ResourceLocation key = keyOf(stack);
        return key == null ? Optional.empty()
                : BODIES.stream().filter(body -> body.item().equals(key) && body.available()).findFirst();
    }

    public static Optional<Scope> scopeByItem(GunType type, ItemStack stack) {
        ResourceLocation key = keyOf(stack);
        return key == null ? Optional.empty()
                : scopesFor(type).stream().filter(scope -> scope.item().equals(key) && scope.available()).findFirst();
    }

    public static Optional<Lens> lensByItem(ItemStack stack) {
        ResourceLocation key = keyOf(stack);
        return key == null ? Optional.empty()
                : LENSES.stream().filter(lens -> lens.item().equals(key) && lens.available()).findFirst();
    }

    public static boolean isSniperScopeHousing(ItemStack stack) {
        return SNIPER_SCOPE_HOUSING.equals(keyOf(stack));
    }

    public static boolean isGatlingLensHousing(ItemStack stack) {
        return GATLING_LENS_HOUSING.equals(keyOf(stack));
    }

    public static List<Body> availableBodies() {
        return BODIES.stream().filter(Body::available).toList();
    }

    public static List<Scope> availableScopes(GunType type) {
        return scopesFor(type).stream().filter(Scope::available).toList();
    }

    public static List<Lens> availableLenses() {
        return LENSES.stream().filter(Lens::available).toList();
    }

    @Nullable
    private static ResourceLocation keyOf(ItemStack stack) {
        return stack.isEmpty() ? null : BuiltInRegistries.ITEM.getKey(stack.getItem());
    }
}
