package com.flameforge.essentialcraft5.gun;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

// 工作台按 itemId() 从注册表取枪物品，不 import 枪物品的类。
// 每发 MRU 系数照原作 ItemGun：手枪、狙击伤害 × 10，步枪 × 3，加特林 × 2，取整
public enum GunType {

    PISTOL("pistol", 10, 0, 0, true, ScopeKind.NORMAL_OPTIONAL, Layout.builder()
            .slot(SlotRole.CORE, 40, 37)
            .slot(SlotRole.SOUL, 60, 57)
            .slot(SlotRole.LENS_OPT, 20, 17)
            .slot(SlotRole.SCOPE_OPT, 60, 17)
            .slot(SlotRole.BASE, 40, 17).slot(SlotRole.BASE, 60, 37).slot(SlotRole.BASE, 80, 37)
            .slot(SlotRole.DEVICE, 80, 17)
            .slot(SlotRole.HANDLE, 80, 57)
            .build()),
    RIFLE("rifle", 3, 3, 0, false, ScopeKind.NORMAL_OPTIONAL, Layout.builder()
            .slot(SlotRole.CORE, 40, 37)
            .slot(SlotRole.SOUL, 60, 37)
            .slot(SlotRole.LENS_OPT, 20, 37)
            .slot(SlotRole.SCOPE_OPT, 40, 17)
            .slot(SlotRole.BASE, 20, 17).slot(SlotRole.BASE, 60, 17).slot(SlotRole.BASE, 80, 37).slot(SlotRole.BASE, 60, 57)
            .slot(SlotRole.DEVICE, 80, 17)
            .slot(SlotRole.HANDLE, 20, 57).slot(SlotRole.HANDLE, 40, 57).slot(SlotRole.HANDLE, 80, 57)
            .build()),
    SNIPER("sniper", 10, 0, 0, true, ScopeKind.SNIPER_REQUIRED, Layout.builder()
            .slot(SlotRole.CORE, 60, 37)
            .slot(SlotRole.SOUL, 40, 57)
            .slot(SlotRole.LENS_OPT, 20, 37)
            .slot(SlotRole.SCOPE_HOUSING, 60, 17)
            .slot(SlotRole.SCOPE, 40, 17).slot(SlotRole.SCOPE, 80, 17)
            .slot(SlotRole.BASE, 40, 37).slot(SlotRole.BASE, 80, 37).slot(SlotRole.BASE, 100, 37)
            .slot(SlotRole.DEVICE, 100, 17).slot(SlotRole.DEVICE, 60, 57)
            .slot(SlotRole.HANDLE, 80, 57).slot(SlotRole.HANDLE, 100, 57)
            .build()),
    GATLING("gatling", 2, 1, 60, false, ScopeKind.NONE, Layout.builder()
            .slot(SlotRole.CORE, 80, 37)
            .slot(SlotRole.SOUL, 40, 57)
            .slot(SlotRole.LENS_HOUSING, 20, 37)
            .slot(SlotRole.LENS, 20, 17).slot(SlotRole.LENS, 20, 57)
            .slot(SlotRole.BASE, 40, 17).slot(SlotRole.BASE, 60, 17).slot(SlotRole.BASE, 80, 17).slot(SlotRole.BASE, 100, 17)
            .slot(SlotRole.BASE, 120, 17).slot(SlotRole.BASE, 40, 37).slot(SlotRole.BASE, 120, 37)
            .slot(SlotRole.DEVICE, 60, 37).slot(SlotRole.DEVICE, 100, 37)
            .slot(SlotRole.HANDLE, 60, 57).slot(SlotRole.HANDLE, 80, 57).slot(SlotRole.HANDLE, 100, 57).slot(SlotRole.HANDLE, 120, 57)
            .build());

    public static final int OUTPUT_SLOT = 0;

    private final String id;
    private final int mruFactor;
    private final int autoInterval;
    private final int spinUpTicks;
    private final boolean recoil;
    private final ScopeKind scopeKind;
    private final Layout layout;
    private final ResourceLocation itemId;
    private final ResourceLocation makerBlockId;

    GunType(String id, int mruFactor, int autoInterval, int spinUpTicks, boolean recoil, ScopeKind scopeKind, Layout layout) {
        this.id = id;
        this.mruFactor = mruFactor;
        this.autoInterval = autoInterval;
        this.spinUpTicks = spinUpTicks;
        this.recoil = recoil;
        this.scopeKind = scopeKind;
        this.layout = layout;
        this.itemId = EssentialCraft5.id(id);
        this.makerBlockId = EssentialCraft5.id(id + "_weapon_maker");
    }

    // 也是贴图目录 item/guns/<id>/ 的名字
    public String id() {
        return id;
    }

    public ResourceLocation itemId() {
        return itemId;
    }

    public ResourceLocation makerBlockId() {
        return makerBlockId;
    }

    public int mruFactor() {
        return mruFactor;
    }

    // 照原作向零取整
    public int mruPerShot(GunStats stats) {
        return (int) (stats.damage() * mruFactor);
    }

    public boolean automatic() {
        return autoInterval > 0;
    }

    public int autoInterval() {
        return autoInterval;
    }

    public int spinUpTicks() {
        return spinUpTicks;
    }

    public boolean hasRecoil() {
        return recoil;
    }

    public ScopeKind scopeKind() {
        return scopeKind;
    }

    public Layout layout() {
        return layout;
    }

    @Nullable
    public static GunType byId(String id) {
        for (GunType type : values()) {
            if (type.id.equals(id)) {
                return type;
            }
        }
        return null;
    }

    public static Optional<GunType> of(ItemStack stack) {
        if (stack.isEmpty()) {
            return Optional.empty();
        }
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        for (GunType type : values()) {
            if (type.itemId.equals(key)) {
                return Optional.of(type);
            }
        }
        return Optional.empty();
    }

    public static Optional<GunType> ofMaker(@Nullable ResourceLocation blockId) {
        for (GunType type : values()) {
            if (type.makerBlockId.equals(blockId)) {
                return Optional.of(type);
            }
        }
        return Optional.empty();
    }

    public enum ScopeKind {
        NONE,
        NORMAL_OPTIONAL,
        SNIPER_REQUIRED
    }

    public enum SlotRole {
        OUTPUT,
        CORE,
        SOUL,
        LENS_OPT,
        LENS_HOUSING,
        LENS,
        SCOPE_OPT,
        SCOPE_HOUSING,
        SCOPE,
        BASE,
        DEVICE,
        HANDLE
    }

    public record Slot(int index, SlotRole role, int x, int y) {
    }

    public static final class Layout {

        private final List<Slot> slots;

        private Layout(List<Slot> slots) {
            this.slots = Collections.unmodifiableList(slots);
        }

        static Builder builder() {
            return new Builder();
        }

        public int size() {
            return slots.size();
        }

        public List<Slot> slots() {
            return slots;
        }

        public Slot slot(int index) {
            return slots.get(index);
        }

        @Nullable
        public SlotRole role(int index) {
            return index >= 0 && index < slots.size() ? slots.get(index).role() : null;
        }

        public int[] indicesOf(SlotRole role) {
            return slots.stream().filter(slot -> slot.role() == role).mapToInt(Slot::index).toArray();
        }

        public boolean has(SlotRole role) {
            return indicesOf(role).length > 0;
        }

        static final class Builder {
            private final List<Slot> slots = new ArrayList<>(List.of(new Slot(OUTPUT_SLOT, SlotRole.OUTPUT, 152, 37)));

            Builder slot(SlotRole role, int x, int y) {
                slots.add(new Slot(slots.size(), role, x, y));
                return this;
            }

            Layout build() {
                return new Layout(slots);
            }
        }
    }
}
