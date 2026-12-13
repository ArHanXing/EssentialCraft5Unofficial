package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.data.StackData;
import com.flameforge.essentialcraft5.registry.ECDemonic;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.core.registries.BuiltInRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

// 交易只比物品和 entity 字符串，改过名、带别的 NBT 照样认（原作要求 NBT 完全相同，改过名就不收）。
// 恶魔交易和灵魂刻刀都用这里的方法，两边不互相引用。
public class CapturedSoulItem extends Item implements CreativeVariants {

    // 键名照原作
    public static final String ENTITY_TAG = "entity";
    public static final String NAME_WITH_ENTITY = "item.essentialcraft5.captured_soul.with_entity";
    public static final String TOOLTIP_KEY = "tooltip.essentialcraft5.captured_soul";

    private static final List<ResourceLocation> CREATIVE_ENTITIES = List.of(
            ResourceLocation.withDefaultNamespace("villager"),
            ResourceLocation.withDefaultNamespace("enderman"),
            EssentialCraft5.id("wind_mage"));

    public CapturedSoulItem(Properties properties) {
        super(properties);
    }

    public static ItemStack of(EntityType<?> type, int count) {
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
        return id == null ? ItemStack.EMPTY : of(id, count);
    }

    public static ItemStack of(ResourceLocation entityId, int count) {
        ItemStack stack = new ItemStack(ECDemonic.CAPTURED_SOUL.get(), count);
        StackData.edit(stack, d -> d.putString(ENTITY_TAG, entityId.toString()));
        return stack;
    }

    @Nullable
    public static ResourceLocation entityId(ItemStack stack) {
        if (!stack.is(ECDemonic.CAPTURED_SOUL.get())) {
            return null;
        }
        CompoundTag tag = StackData.peekOrNull(stack);
        if (tag == null || !tag.contains(ENTITY_TAG, Tag.TAG_STRING)) {
            return null;
        }
        return ResourceLocation.tryParse(tag.getString(ENTITY_TAG));
    }

    public static boolean matches(ItemStack stack, EntityType<?> type) {
        ResourceLocation id = entityId(stack);
        return id != null && id.equals(BuiltInRegistries.ENTITY_TYPE.getKey(type));
    }

    @Nullable
    public static Component entityName(ItemStack stack) {
        ResourceLocation id = entityId(stack);
        if (id == null) {
            return null;
        }
        EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.containsKey(id) ? BuiltInRegistries.ENTITY_TYPE.get(id) : null;
        return type != null ? type.getDescription() : Component.literal(id.toString());
    }

    @Override
    public Component getName(ItemStack stack) {
        Component entity = entityName(stack);
        return entity == null ? super.getName(stack) : Component.translatable(NAME_WITH_ENTITY, entity);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(TOOLTIP_KEY).withStyle(ChatFormatting.GRAY));
    }

    @Override
    public List<ItemStack> creativeVariants() {
        List<ItemStack> out = new ArrayList<>();
        for (ResourceLocation id : CREATIVE_ENTITIES) {
            if (BuiltInRegistries.ENTITY_TYPE.containsKey(id)) {
                out.add(of(id, 1));
            }
        }
        return out;
    }
}
