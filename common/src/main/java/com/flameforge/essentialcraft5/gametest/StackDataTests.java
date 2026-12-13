package com.flameforge.essentialcraft5.gametest;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.data.LegacyItems;
import com.flameforge.essentialcraft5.data.LegacyPos;
import com.flameforge.essentialcraft5.data.StackData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(EssentialCraft5.MODID)
@PrefixGameTestTemplate(false)
public final class StackDataTests {

    private static final String EMPTY = "empty";

    private StackDataTests() {
    }

    // peek 拿到的是组件里那一份，复制出来的物品共用它，只能读，要改走 edit
    @GameTest(template = EMPTY)
    public static void stackDataPeekIsReadOnly(GameTestHelper helper) {
        ItemStack a = new ItemStack(Items.STICK);
        StackData.edit(a, t -> t.putInt("n", 1));
        ItemStack b = a.copy();
        StackData.edit(b, t -> t.putInt("n", 2));
        helper.assertTrue(StackData.peek(a).getInt("n") == 1, "改副本不该改到原物品");
        helper.assertTrue(StackData.peek(b).getInt("n") == 2, "副本应改成 2");

        ItemStack plain = new ItemStack(Items.STICK);
        CompoundTag scratch = StackData.peek(plain);
        scratch.putInt("leak", 1);
        helper.assertTrue(StackData.isPlain(plain), "空物品 peek 出来的标签改了不该落到物品上");
        helper.assertTrue(!StackData.peek(new ItemStack(Items.STICK)).contains("leak"), "也不该落到别的物品上");
        helper.assertTrue(StackData.peekOrNull(plain) == null, "没有数据时 peekOrNull 为 null");

        StackData.edit(a, "child", t -> t.putString("k", "v"));
        helper.assertTrue(!StackData.has(b, "child") && StackData.peek(b).getInt("n") == 2, "改原物品不该改到副本");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void stackDataEditAndIdentity(GameTestHelper helper) {
        ItemStack stack = new ItemStack(Items.STICK);
        helper.assertTrue(StackData.identity(stack) == null, "没有数据时 identity 为 null");
        StackData.edit(stack, t -> t.putBoolean("flag", true));
        Object first = StackData.identity(stack);
        helper.assertTrue(first != null && StackData.identity(stack) == first, "没改时 identity 不变");
        StackData.edit(stack, t -> t.putBoolean("other", true));
        helper.assertTrue(StackData.identity(stack) != first, "改过以后 identity 要变");

        StackData.edit(stack, "sub", t -> {
        });
        helper.assertTrue(StackData.has(stack, "sub"), "edit 子标签时空的子标签照样留着");
        StackData.remove(stack, "flag", "other", "sub");
        helper.assertTrue(StackData.isPlain(stack), "键全删了以后组件应去掉，物品回到没有附加数据");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void stackDataLegacyItemFormat(GameTestHelper helper) {
        HolderLookup.Provider registries = helper.getLevel().registryAccess();
        CompoundTag own = new CompoundTag();
        own.putInt("mru", 250);
        CompoundTag old = new CompoundTag();
        old.putString("id", "minecraft:gold_ingot");
        old.putByte("Count", (byte) 37);
        old.put("tag", own);
        ItemStack stack = StackData.load(old, registries);
        helper.assertTrue(stack.is(Items.GOLD_INGOT) && stack.getCount() == 37, "旧格式的数量要读对");
        helper.assertTrue(StackData.peek(stack).getInt("mru") == 250, "旧格式 tag 里的自有键要进 custom_data");

        ItemStack again = StackData.load(StackData.save(stack, registries), registries);
        helper.assertTrue(ItemStack.matches(stack, again), "新格式存了再读应一样");

        CompoundTag air = new CompoundTag();
        air.putString("id", "minecraft:air");
        air.putByte("Count", (byte) 0);
        helper.assertTrue(LegacyItems.parse(registries, air).isEmpty(), "1.20.1 的空格子读成空物品");
        helper.assertTrue(StackData.save(ItemStack.EMPTY, registries).isEmpty(), "空物品存成空标签");
        helper.succeed();
    }

    @GameTest(template = EMPTY)
    public static void stackDataLegacyPos(GameTestHelper helper) {
        BlockPos pos = new BlockPos(12, -7, 300);
        CompoundTag tag = new CompoundTag();
        tag.put("now", NbtUtils.writeBlockPos(pos));
        CompoundTag old = new CompoundTag();
        old.putInt("X", 12);
        old.putInt("Y", -7);
        old.putInt("Z", 300);
        tag.put("old", old);
        helper.assertTrue(LegacyPos.read(tag, "now").orElse(null) != null && LegacyPos.read(tag, "now").get().equals(pos), "新存法");
        helper.assertTrue(LegacyPos.read(tag, "old").orElse(null) != null && LegacyPos.read(tag, "old").get().equals(pos), "{X,Y,Z} 存法");
        helper.assertTrue(LegacyPos.read(tag, "missing").isEmpty(), "没有的键");
        helper.assertTrue(LegacyPos.readOrOrigin(tag, "missing").equals(BlockPos.ZERO), "没有时给原点");
        helper.succeed();
    }
}
