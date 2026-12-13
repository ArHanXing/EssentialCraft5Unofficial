package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.ECCapabilities;
import com.flameforge.essentialcraft5.block.WeaponMakerBlock;
import com.flameforge.essentialcraft5.gun.GunAssembly;
import com.flameforge.essentialcraft5.gun.GunType;
import com.flameforge.essentialcraft5.menu.WeaponMakerMenu;
import com.flameforge.essentialcraft5.registry.ECWeaponMaker;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

// 原作 isItemValidForSlot 只看下标，什么都能塞进任何格；这里各格只收自己那一类已开放的材料，漏斗照原作能塞，同一份规则。
// 不存预览：原作把 previewStack 写进 NBT，界面自己算就够了。
public class WeaponMakerBlockEntity extends MRUBlockEntity {

    // super 构造器里还没赋值，gunType() 兜底
    @Nullable
    private final GunType gunType;

    public WeaponMakerBlockEntity(BlockPos pos, BlockState state) {
        super(ECWeaponMaker.WEAPON_MAKER_BE.get(), pos, state, () -> 0, typeOf(state).layout().size());
        this.gunType = typeOf(state);
    }

    public static GunType typeOf(BlockState state) {
        return state.getBlock() instanceof WeaponMakerBlock maker ? maker.gunType() : GunType.PISTOL;
    }

    public GunType gunType() {
        return gunType != null ? gunType : typeOf(getBlockState());
    }

    public static boolean slotRule(GunType type, int slot, ItemStack stack) {
        return GunAssembly.accepts(type, slot, stack);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return slotRule(gunType(), slot, stack);
    }

    @Override
    protected boolean hasBoundGemSlot() {
        return false;
    }

    @Override
    protected boolean isOutputSlot(int slot) {
        return slot == GunType.OUTPUT_SLOT;
    }

    @Override
    protected boolean syncInventoryToClient() {
        return false;
    }

    @Override
    protected boolean syncBalanceToClient() {
        return false;
    }

    // 灵魂格物品连同里面的 MRU 一起用掉，MRU 已经转进新枪；只在服务端调
    public boolean assemble() {
        if (level == null || level.isClientSide) {
            return false;
        }
        Optional<GunAssembly.Result> result = GunAssembly.assemble(gunType(), inventory);
        if (result.isEmpty()) {
            return false;
        }
        for (int slot : result.get().consumeSlots()) {
            inventory.extractItem(slot, 1, false);
        }
        inventory.setStackInSlot(GunType.OUTPUT_SLOT, result.get().gun());
        return true;
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new WeaponMakerMenu(id, inventory, this);
    }

    public void fillShowroomDemo() {
        for (GunType.Slot slot : gunType().layout().slots()) {
            ItemStack stack = switch (slot.role()) {
                case OUTPUT -> ItemStack.EMPTY;
                case CORE -> demoItem("elemental_core");
                case SOUL -> demoItem("soul_sphere");
                case LENS_OPT, LENS -> demoItem("chaos_matrix_projection");
                case LENS_HOUSING -> demoItem("sun_imbued_glass");
                case SCOPE_OPT, SCOPE_HOUSING -> demoItem("magic_purified_glass_alloy");
                case SCOPE, DEVICE -> demoItem("mithriline_ingot");
                case BASE -> demoItem("magical_ingot");
                case HANDLE -> demoItem("pale_ingot");
            };
            if (slot.role() == GunType.SlotRole.SOUL) {
                stack.getCapability(ECCapabilities.MRU_ITEM).ifPresent(handler -> handler.setMRU(2500));
            }
            inventory.setStackInSlot(slot.index(), stack);
        }
    }

    private static ItemStack demoItem(String path) {
        ResourceLocation id = EssentialCraft5.id(path);
        return ForgeRegistries.ITEMS.containsKey(id) ? new ItemStack(ForgeRegistries.ITEMS.getValue(id)) : ItemStack.EMPTY;
    }
}
