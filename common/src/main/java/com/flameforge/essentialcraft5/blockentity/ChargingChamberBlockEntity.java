package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.ambience.MachineAmbience;
import com.flameforge.essentialcraft5.ambience.MachineAmbiences;
import com.flameforge.essentialcraft5.api.ECCapabilities;
import com.flameforge.essentialcraft5.api.IMRUHandlerItem;
import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.menu.ChargingChamberMenu;
import com.flameforge.essentialcraft5.registry.ECBlockEntities;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.ForgeConfigSpec;
import org.jetbrains.annotations.Nullable;

// 只认主人一个人、不做范围查询，防蹭电。充电只改盔甲自己的 NBT，原版按 NBT 变了发换装事件，
// 各套的换装处理器把同一件当成没脱
public class ChargingChamberBlockEntity extends MRUBlockEntity {

    public static final class Config {
        public static ForgeConfigSpec.IntValue maxMRU;
        public static ForgeConfigSpec.DoubleValue chargeCostModifier;
        public static ForgeConfigSpec.BooleanValue chargeWornArmor;
        // 不碰真配置：服务端配置会自动存盘，文件监视器重读会冲掉改的值
        @Nullable
        private static volatile Boolean testChargeWornArmor;

        public static boolean chargesWornArmor() {
            Boolean override = testChargeWornArmor;
            return override != null ? override : ECConfig.get(chargeWornArmor);
        }

        // 会跨刻生效，用它的测试要单独成组跑，别和别的测试并行
        public static void setTestChargeWornArmor(@Nullable Boolean value) {
            testChargeWornArmor = value;
        }

        public static void define(ForgeConfigSpec.Builder builder) {
            builder.push("charging_chamber");
            maxMRU = builder.defineInRange("max_mru", ECConfig.DEVICE_MAX_MRU, 1, Integer.MAX_VALUE);
            chargeCostModifier = builder.comment("MRU taken from the chamber per 1 MRU charged into the item.",
                            "给物品充 1 MRU 要消耗充能仓多少 MRU")
                    .defineInRange("charge_cost_modifier", 1D, 0.0001D, 1000D);
            chargeWornArmor = builder.comment("Also charge the MRU armor worn by the chamber's owner while they stand on top of it,",
                            "taking turns with the item slot. Nobody else gets charged.",
                            "主人站在充能仓正上方时，和物品格轮流给他身上可充能的盔甲充电（别人站上去不充）")
                    .define("charge_worn_armor", true);
            builder.pop();
        }
    }

    public static final int SLOT_GEM = 0;
    public static final int SLOT_ITEM = 1;
    public static final int WEARER_CHECK_INTERVAL = 10;
    private static final EquipmentSlot[] ARMOR_ORDER = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final int TARGETS = 1 + ARMOR_ORDER.length;

    private boolean chargedThisTick;
    @Nullable
    private ServerPlayer wearer;
    private int turn;

    public ChargingChamberBlockEntity(BlockPos pos, BlockState state) {
        super(ECBlockEntities.CHARGING_CHAMBER.get(), pos, state, () -> ECConfig.get(Config.maxMRU), 2);
    }

    public static boolean slotRule(int slot, ItemStack stack) {
        return defaultSlotRule(slot, stack);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return slotRule(slot, stack);
    }

    @Override
    protected boolean isOutputSlot(int slot) {
        return slot == SLOT_ITEM;
    }

    @Override
    protected void serverTick() {
        chargedThisTick = false;
        if (level == null || neighborPowered()) {
            wearer = null;
            return;
        }
        refreshWearer();
        for (int i = 0; i < TARGETS; i++) {
            int index = (turn + i) % TARGETS;
            ItemStack stack = target(index);
            if (stack.isEmpty()) {
                continue;
            }
            Charge result = charge(stack);
            if (result == Charge.NOTHING) {
                continue;
            }
            if (result == Charge.CHARGED) {
                chargedThisTick = true;
                if (index == 0) {
                    // 改的是物品自身的 NBT，ItemStackHandler 不知道，要手动标记（存盘、客户端显示都要）
                    inventoryContentsChanged(SLOT_ITEM);
                }
            }
            turn = (index + 1) % TARGETS;
            return;
        }
    }

    private void refreshWearer() {
        if (!Config.chargesWornArmor()) {
            wearer = null;
            return;
        }
        if (wearer != null && !chargeable(wearer)) {
            wearer = null;
        }
        // 各台错开查看的刻，一片充能仓不挤在同一刻
        if ((level.getGameTime() + Math.floorMod(worldPosition.asLong(), WEARER_CHECK_INTERVAL)) % WEARER_CHECK_INTERVAL != 0) {
            return;
        }
        ServerPlayer owner = ECProtection.onlineOwner(this);
        wearer = owner != null && chargeable(owner) && standsOn(worldPosition, owner) ? owner : null;
    }

    private boolean chargeable(ServerPlayer player) {
        return !player.isRemoved() && player.level() == level && player.isAlive() && !player.isSpectator();
    }

    // 第二格只在正上方那格不到一整格高时算：正上方是整格方块（比如另一台充能仓）时，脚在第二格就是站在那个方块上
    public static boolean standsOn(BlockPos pos, Entity entity) {
        double y = entity.getY();
        if (Mth.floor(entity.getX()) != pos.getX() || Mth.floor(entity.getZ()) != pos.getZ() || y < pos.getY() + 1 || y >= pos.getY() + 3) {
            return false;
        }
        if (y < pos.getY() + 2) {
            return true;
        }
        BlockPos above = pos.above();
        VoxelShape shape = entity.level().getBlockState(above).getCollisionShape(entity.level(), above);
        return shape.isEmpty() || shape.max(Direction.Axis.Y) < 1D;
    }

    private ItemStack target(int index) {
        if (index == 0) {
            return inventory.getStackInSlot(SLOT_ITEM);
        }
        ServerPlayer player = wearer;
        if (player == null) {
            return ItemStack.EMPTY;
        }
        EquipmentSlot slot = ARMOR_ORDER[index - 1];
        ItemStack stack = player.getItemBySlot(slot);
        return stack.getItem() instanceof ArmorItem armor && armor.getEquipmentSlot() == slot ? stack : ItemStack.EMPTY;
    }

    private enum Charge {
        NOTHING,
        // 耗费倍数大到剩下的电换不来 1 MRU 时照样扣电，同原作
        SPENT,
        CHARGED
    }

    private Charge charge(ItemStack stack) {
        IMRUHandlerItem target = stack.getCapability(ECCapabilities.MRU_ITEM).orElse(null);
        if (target == null) {
            return Charge.NOTHING;
        }
        int current = target.getMRU();
        int max = target.getMaxMRU();
        if (current >= max) {
            return Charge.NOTHING;
        }
        double costModifier = ECConfig.get(Config.chargeCostModifier);
        int step = max / 20;
        int wanted = current + step < max ? step : max - current;
        if (wanted <= 0) {
            return Charge.NOTHING;
        }
        int taken = mru.extractMRU((int) (wanted * costModifier), true);
        int charged = (int) (taken / costModifier);
        if (charged > 0) {
            target.addMRU(charged, true);
            return Charge.CHARGED;
        }
        return taken > 0 ? Charge.SPENT : Charge.NOTHING;
    }

    @Nullable
    public ServerPlayer wearer() {
        return wearer;
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new ChargingChamberMenu(id, inventory, this);
    }

    @Override
    protected boolean ambientWorking() {
        return chargedThisTick;
    }

    @Override
    protected MachineAmbience.Profile ambience() {
        return MachineAmbiences.CHARGER;
    }
}
