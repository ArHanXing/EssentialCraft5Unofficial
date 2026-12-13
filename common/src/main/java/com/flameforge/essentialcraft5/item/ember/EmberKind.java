package com.flameforge.essentialcraft5.item.ember;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.registry.ECVoid;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredItem;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.function.Supplier;

// 顺序照原作，EmberEffect.COMBOS 按这个顺序两两配对。
// 按注册名认：原作把翻译键里的种类名（embercorrupted）当 id，剑的效果表却按 "corruption" 匹配，腐化余烬的 7 对从没生效。
public enum EmberKind {

    ACIDIC(ECVoid.ACIDIC_EMBER),
    CHAOS(ECVoid.CHAOS_EMBER),
    COMMON(ECVoid.COMMON_EMBER),
    CORRUPTED(ECVoid.CORRUPTED_EMBER),
    CRYSTAL(ECVoid.CRYSTAL_EMBER),
    DIVINE(ECVoid.DIVINE_EMBER),
    MAGICAL(ECVoid.MAGICAL_EMBER),
    FLAME(ECVoid.FLAME_EMBER);

    private static final EmberKind[] VALUES = values();

    private final Supplier<Item> item;
    private final ResourceLocation id;

    EmberKind(DeferredItem<Item> item) {
        this.item = item;
        this.id = EssentialCraft5.id(name().toLowerCase(Locale.ROOT) + "_ember");
    }

    // 不用等注册表，剑的 NBT 和纯函数都按它比
    public ResourceLocation id() {
        return id;
    }

    public Item item() {
        return item.get();
    }

    @Nullable
    public static EmberKind byId(@Nullable ResourceLocation id) {
        if (id == null) {
            return null;
        }
        for (EmberKind kind : VALUES) {
            if (kind.id.equals(id)) {
                return kind;
            }
        }
        return null;
    }

    @Nullable
    public static EmberKind of(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        Item target = stack.getItem();
        for (EmberKind kind : VALUES) {
            if (kind.item() == target) {
                return kind;
            }
        }
        return null;
    }
}
