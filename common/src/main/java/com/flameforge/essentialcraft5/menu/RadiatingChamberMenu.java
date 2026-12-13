package com.flameforge.essentialcraft5.menu;

import com.flameforge.essentialcraft5.blockentity.GlitchyCoreDecoder;
import com.flameforge.essentialcraft5.blockentity.RadiatingChamberBlockEntity;
import com.flameforge.essentialcraft5.recipe.RadiatingChamberRecipe;
import com.flameforge.essentialcraft5.registry.ECRadiatingChamber;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.SlotItemHandler;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.IntSupplier;
import java.util.function.ToIntFunction;

// 槽位坐标照搬原作 ContainerRadiatingChamber；原作输出槽能放东西进去把机器堵死，这里改成只能取。
// 平衡值区间按 float 原始位传，原样还原；解码故障核心时同一组数换成解码的
public class RadiatingChamberMenu extends MachineMenu {

    public static final int EXTRA_PROGRESS = 0;
    public static final int EXTRA_REQUIRED = 2;
    public static final int EXTRA_STATUS = 4;
    public static final int EXTRA_BALANCE_MIN = 5;
    public static final int EXTRA_BALANCE_MAX = 7;
    public static final int EXTRA_COST = 9;
    public static final int EXTRA_COUNT = 11;

    public RadiatingChamberMenu(int id, Inventory playerInventory, RadiatingChamberBlockEntity be) {
        this(id, playerInventory, be.getBlockPos(), be.getInventory(), MachineData.server(be, extras(be)), be);
    }

    public RadiatingChamberMenu(int id, Inventory playerInventory, FriendlyByteBuf buf) {
        this(id, playerInventory, buf.readBlockPos(),
                clientHandler(RadiatingChamberBlockEntity.SLOTS, RadiatingChamberBlockEntity::slotRule),
                MachineData.client(EXTRA_COUNT), null);
    }

    private RadiatingChamberMenu(int id, Inventory playerInventory, BlockPos pos, IItemHandler handler, MachineData data,
                                 @Nullable RadiatingChamberBlockEntity be) {
        super(ECRadiatingChamber.RADIATING_CHAMBER_MENU.get(), id, playerInventory, pos, data,
                ECRadiatingChamber.RADIATING_CHAMBER.get(), be);
        addMachineSlot(FilteredSlot.boundGem(handler, RadiatingChamberBlockEntity.SLOT_GEM, 155, 5));
        addMachineSlot(new SlotItemHandler(handler, RadiatingChamberBlockEntity.SLOT_TOP, 108, 5));
        addMachineSlot(new SlotItemHandler(handler, RadiatingChamberBlockEntity.SLOT_BOTTOM, 108, 41));
        addMachineSlot(new OutputSlot(handler, RadiatingChamberBlockEntity.SLOT_OUTPUT, 126, 23));
        addPlayerInventory(playerInventory);
    }

    // 顺序要和上面的 EXTRA_* 一致，大数拆两格
    private static IntSupplier[] extras(RadiatingChamberBlockEntity be) {
        List<IntSupplier> list = new ArrayList<>(EXTRA_COUNT);
        // 进度只配它所属的配方显示：红石停机期间换了原料，存着的是旧配方的进度，不能配着新配方的总量显示
        Collections.addAll(list, MachineData.wide(() -> {
            GlitchyCoreDecoder.View decoding = be.decodeView();
            if (decoding != null) {
                return decoding.progress();
            }
            ResourceLocation shownId = be.getDisplayRecipeId();
            return shownId != null && shownId.equals(be.getProgressRecipe()) ? be.getProgress() : 0;
        }));
        Collections.addAll(list, MachineData.wide(value(be, RadiatingChamberRecipe::getMRU, GlitchyCoreDecoder.View::required)));
        list.add(() -> be.getStatus().ordinal());
        Collections.addAll(list, MachineData.wide(value(be, r -> Float.floatToRawIntBits(r.getBalanceMin()),
                v -> Float.floatToRawIntBits(v.balanceMin()))));
        Collections.addAll(list, MachineData.wide(value(be, r -> Float.floatToRawIntBits(r.getBalanceMax()),
                v -> Float.floatToRawIntBits(v.balanceMax()))));
        Collections.addAll(list, MachineData.wide(value(be, RadiatingChamberBlockEntity::costPerTick, GlitchyCoreDecoder.View::costPerTick)));
        return list.toArray(IntSupplier[]::new);
    }

    private static IntSupplier value(RadiatingChamberBlockEntity be, ToIntFunction<RadiatingChamberRecipe> recipeGetter,
                                     ToIntFunction<GlitchyCoreDecoder.View> decodeGetter) {
        IntSupplier recipe = recipeValue(be, recipeGetter);
        return () -> {
            GlitchyCoreDecoder.View decoding = be.decodeView();
            return decoding != null ? decodeGetter.applyAsInt(decoding) : recipe.getAsInt();
        };
    }

    private static IntSupplier recipeValue(RadiatingChamberBlockEntity be, ToIntFunction<RadiatingChamberRecipe> getter) {
        return () -> {
            RadiatingChamberRecipe recipe = be.getDisplayRecipe();
            return recipe == null ? 0 : getter.applyAsInt(recipe);
        };
    }

    public int progress() {
        return data.extraWide(EXTRA_PROGRESS);
    }

    public int required() {
        return data.extraWide(EXTRA_REQUIRED);
    }

    public RadiatingChamberBlockEntity.Status status() {
        return RadiatingChamberBlockEntity.Status.byId(data.extra(EXTRA_STATUS));
    }

    public float balanceMin() {
        return Float.intBitsToFloat(data.extraWide(EXTRA_BALANCE_MIN));
    }

    public float balanceMax() {
        return Float.intBitsToFloat(data.extraWide(EXTRA_BALANCE_MAX));
    }

    public int costPerTick() {
        return data.extraWide(EXTRA_COST);
    }
}
