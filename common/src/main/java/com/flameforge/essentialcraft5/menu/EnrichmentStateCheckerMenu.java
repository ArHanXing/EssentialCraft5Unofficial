package com.flameforge.essentialcraft5.menu;

import com.flameforge.essentialcraft5.blockentity.EnrichmentControllerBlockEntity;
import com.flameforge.essentialcraft5.blockentity.EnrichmentControllerBlockEntity.CollapseState;
import com.flameforge.essentialcraft5.blockentity.EnrichmentControllerBlockEntity.CondenseState;
import com.flameforge.essentialcraft5.blockentity.EnrichmentControllerBlockEntity.ShadeHint;
import com.flameforge.essentialcraft5.blockentity.EnrichmentStateCheckerBlockEntity;
import com.flameforge.essentialcraft5.registry.ECEnrichment;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import org.jetbrains.annotations.Nullable;

import java.util.function.IntSupplier;
import java.util.function.ToIntFunction;

// 原作 ContainerMRUInfo，没有机器槽。MRU、上限、平衡值走 MachineData 的基础格，连着仓时方块实体的 getMRUStorage 就是控制器的存储
public class EnrichmentStateCheckerMenu extends MachineMenu {

    public static final int EXTRA_COUNT = 21;

    private static final int LINKED = 2;
    private static final int COLLAPSE_PROGRESS = 3;
    private static final int COLLAPSE_SECONDS = 5;
    private static final int COLLAPSE_STATE = 7;
    private static final int VOID_CASING = 8;
    private static final int PRESENCE_MRU = 9;
    private static final int COLLAPSE_EVENT = 10;
    private static final int CONDENSE_PROGRESS = 11;
    private static final int CONDENSE_SECONDS = 13;
    private static final int CONDENSE_STATE = 15;
    private static final int CONDENSE_CASING = 16;
    private static final int CONDENSE_PRESENCE_MRU = 17;
    private static final int CONDENSE_EVENT = 18;
    private static final int SHADE_HINT = 19;
    private static final int UMBRAL = 20;

    public EnrichmentStateCheckerMenu(int id, Inventory playerInventory, EnrichmentStateCheckerBlockEntity be) {
        this(id, playerInventory, be.getBlockPos(), serverData(be), be);
    }

    public EnrichmentStateCheckerMenu(int id, Inventory playerInventory, FriendlyByteBuf buf) {
        this(id, playerInventory, buf.readBlockPos(), MachineData.client(EXTRA_COUNT), null);
    }

    private EnrichmentStateCheckerMenu(int id, Inventory playerInventory, BlockPos pos, MachineData data,
                                       @Nullable EnrichmentStateCheckerBlockEntity be) {
        super(ECEnrichment.EC_STATE_CHECKER_MENU.get(), id, playerInventory, pos, data, ECEnrichment.EC_STATE_CHECKER.get(), be);
        addPlayerInventory(playerInventory);
    }

    private static MachineData serverData(EnrichmentStateCheckerBlockEntity be) {
        IntSupplier[] resistance = MachineData.wideFixed(be::resistance);
        IntSupplier[] progress = MachineData.wide(fromController(be, EnrichmentControllerBlockEntity::collapseProgress));
        IntSupplier[] seconds = MachineData.wide(() -> {
            EnrichmentControllerBlockEntity controller = be.controller();
            return controller == null ? EnrichmentControllerBlockEntity.Config.collapse().seconds() : controller.collapseSecondsNeeded();
        });
        IntSupplier[] condenseProgress = MachineData.wide(fromController(be, EnrichmentControllerBlockEntity::condenseProgress));
        IntSupplier[] condenseSeconds = MachineData.wide(() -> EnrichmentControllerBlockEntity.Config.condense().seconds());
        return MachineData.server(be, resistance[0], resistance[1], () -> be.isLinked() ? 1 : 0,
                progress[0], progress[1], seconds[0], seconds[1],
                fromController(be, c -> c.collapseState().ordinal()),
                fromController(be, EnrichmentControllerBlockEntity::voidCasing),
                fromController(be, EnrichmentControllerBlockEntity::collapsePresenceMRU),
                fromController(be, c -> c.collapseEvent() ? 1 : 0),
                condenseProgress[0], condenseProgress[1], condenseSeconds[0], condenseSeconds[1],
                fromController(be, c -> c.condenseState().ordinal()),
                fromController(be, c -> Math.min(Short.MAX_VALUE, c.condenseCasing())),
                fromController(be, EnrichmentControllerBlockEntity::condensePresenceMRU),
                fromController(be, c -> c.condenseEvent() ? 1 : 0),
                fromController(be, c -> c.shadeHint().ordinal()),
                fromController(be, c -> Math.min(Short.MAX_VALUE, c.umbralCount())));
    }

    private static IntSupplier fromController(EnrichmentStateCheckerBlockEntity be, ToIntFunction<EnrichmentControllerBlockEntity> getter) {
        return () -> {
            EnrichmentControllerBlockEntity controller = be.controller();
            return controller == null ? 0 : getter.applyAsInt(controller);
        };
    }

    public double resistance() {
        return data.extraFixed(0);
    }

    public boolean linked() {
        return data.extra(LINKED) != 0;
    }

    public int collapseProgress() {
        return data.extraWide(COLLAPSE_PROGRESS);
    }

    public int collapseSeconds() {
        return data.extraWide(COLLAPSE_SECONDS);
    }

    public CollapseState collapseState() {
        return CollapseState.byId(data.extra(COLLAPSE_STATE));
    }

    public int voidCasing() {
        return data.extra(VOID_CASING);
    }

    public int presenceMRU() {
        return data.extra(PRESENCE_MRU);
    }

    public boolean collapseEvent() {
        return data.extra(COLLAPSE_EVENT) != 0;
    }

    // 早期在主世界搭的富集仓看不到坍缩这一条
    public boolean showsCollapse() {
        if (!linked()) {
            return false;
        }
        CollapseState state = collapseState();
        return collapseProgress() > 0 || shadeHint() != ShadeHint.NONE
                || (state != CollapseState.DISABLED && state != CollapseState.NOT_FORMED && state != CollapseState.WRONG_DIMENSION);
    }

    public ShadeHint shadeHint() {
        return ShadeHint.byId(data.extra(SHADE_HINT));
    }

    public int umbral() {
        return data.extra(UMBRAL);
    }

    public int condenseProgress() {
        return data.extraWide(CONDENSE_PROGRESS);
    }

    public int condenseSeconds() {
        return data.extraWide(CONDENSE_SECONDS);
    }

    public CondenseState condenseState() {
        return CondenseState.byId(data.extra(CONDENSE_STATE));
    }

    public int condenseCasing() {
        return data.extra(CONDENSE_CASING);
    }

    public int condensePresenceMRU() {
        return data.extra(CONDENSE_PRESENCE_MRU);
    }

    public boolean condenseEvent() {
        return data.extra(CONDENSE_EVENT) != 0;
    }

    public boolean showsCondense() {
        if (!linked()) {
            return false;
        }
        CondenseState state = condenseState();
        return condenseProgress() > 0
                || (state != CondenseState.DISABLED && state != CondenseState.NOT_FORMED && state != CondenseState.WRONG_DIMENSION);
    }
}
