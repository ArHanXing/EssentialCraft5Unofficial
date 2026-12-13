package com.flameforge.essentialcraft5.item.armor;

import com.flameforge.essentialcraft5.item.attunement.Attunement;
import com.flameforge.essentialcraft5.client.armor.ECArmorClientExtensions;
import com.flameforge.essentialcraft5.datagen.ECItemModelProvider;
import com.flameforge.essentialcraft5.registry.ItemSpec;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.model.generators.ModelFile;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

// 收 ECArmorMaterial 的构造器按部位把耐久写进 Item.Properties，会盖掉先前设的；用原版材料（皮革）时照原作 setMaxDamage 在 durability(n) 里给。
// 魔力防护套装（MHSArmorItem）是这套的原型，行为不变、没改成继承本类；新盔甲一律用本类。
public class ECArmorItem extends ArmorItem {

    private final ArmorLook look;
    private final ArmorBonus bonus;
    @Nullable
    private volatile ItemAttributeModifiers modifiers;

    public ECArmorItem(Holder<ArmorMaterial> material, Type type, Properties properties, ArmorLook look) {
        this(material, type, properties, look, ArmorBonus.none());
    }

    public ECArmorItem(Holder<ArmorMaterial> material, Type type, Properties properties, ArmorLook look, ArmorBonus bonus) {
        super(material, type, properties);
        this.look = look;
        this.bonus = bonus;
    }

    public ECArmorItem(ECArmorMaterial material, Type type, Properties properties, ArmorLook look) {
        this(material, type, properties, look, ArmorBonus.none());
    }

    public ECArmorItem(ECArmorMaterial material, Type type, Properties properties, ArmorLook look, ArmorBonus bonus) {
        this(material.holder(), type, withDurability(material, type, properties), look, bonus);
    }

    private static Properties withDurability(ECArmorMaterial material, Type type, Properties properties) {
        int durability = material.getDurabilityForType(type);
        return durability > 0 ? properties.durability(durability) : properties;
    }

    public ArmorLook look() {
        return look;
    }

    public ArmorBonus bonus() {
        return bonus;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return super.isFoil(stack) || Attunement.hasGlint(stack);
    }

    @Override
    public ResourceLocation getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot, ArmorMaterial.Layer layer, boolean innerModel) {
        return look.texture(slot);
    }

    @Override
    @SuppressWarnings("deprecation")
    public ItemAttributeModifiers getDefaultAttributeModifiers() {
        ItemAttributeModifiers base = super.getDefaultAttributeModifiers();
        if (bonus.isEmpty()) {
            return base;
        }
        ItemAttributeModifiers merged = modifiers;
        if (merged == null) {
            ItemAttributeModifiers.Builder builder = ItemAttributeModifiers.builder();
            for (ItemAttributeModifiers.Entry entry : base.modifiers()) {
                builder.add(entry.attribute(), entry.modifier(), entry.slot());
            }
            bonus.addTo(builder, getType());
            merged = builder.build();
            modifiers = merged;
        }
        return merged;
    }

    /**
     * 这个方法在 Item 的构造器里就被调用（只在客户端、非 datagen），这时本类的字段还没赋值，
     * 所以渲染属性是共用的单例，渲染时才按物品栈现查 {@link #look()}。
     */
    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(ECArmorClientExtensions.INSTANCE);
    }

    // 显示变换照原版方块，原作 ArmorRenderer 用的是 DEFAULT_BLOCK。
    // 盔甲贴图不在图集里，particleTexture 借一张物品贴图，路径相对 textures/。
    public static ItemSpec icon3d(String particleTexture) {
        return ItemSpec.of((provider, item) -> builtinIconModel(provider, item, particleTexture));
    }

    private static void builtinIconModel(ECItemModelProvider provider, Item item, String particleTexture) {
        provider.getBuilder(provider.name(item))
                .parent(new ModelFile.UncheckedModelFile("builtin/entity"))
                .texture("particle", provider.tex(particleTexture))
                .transforms()
                .transform(ItemDisplayContext.GUI).rotation(30F, 225F, 0F).scale(0.625F).end()
                .transform(ItemDisplayContext.GROUND).translation(0F, 3F, 0F).scale(0.25F).end()
                .transform(ItemDisplayContext.FIXED).scale(0.5F).end()
                .transform(ItemDisplayContext.THIRD_PERSON_RIGHT_HAND).rotation(75F, 45F, 0F).translation(0F, 2.5F, 0F).scale(0.375F).end()
                .transform(ItemDisplayContext.FIRST_PERSON_RIGHT_HAND).rotation(0F, 45F, 0F).scale(0.4F).end()
                .transform(ItemDisplayContext.FIRST_PERSON_LEFT_HAND).rotation(0F, 225F, 0F).scale(0.4F).end()
                .end();
    }

    @Override
    public net.minecraft.network.chat.Component getName(ItemStack stack) {
        return com.flameforge.essentialcraft5.item.attunement.AttunementLook.name(stack, super.getName(stack));
    }
}
