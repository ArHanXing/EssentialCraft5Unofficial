package com.flameforge.essentialcraft5.item.armor;

import com.flameforge.essentialcraft5.item.attunement.Attunement;
import com.flameforge.essentialcraft5.client.armor.ECArmorClientExtensions;
import com.flameforge.essentialcraft5.datagen.ECItemModelProvider;
import com.flameforge.essentialcraft5.registry.ItemSpec;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.client.model.generators.ModelFile;
import org.jetbrains.annotations.Nullable;

import java.util.function.Consumer;

// Item.Properties 的 durability(n) 优先于材料的耐久（ArmorItem 构造器只在没设时用材料的值），照原作 setMaxDamage 写。
// 魔力防护套装（MHSArmorItem）是这套的原型，行为不变、没改成继承本类；新盔甲一律用本类。
public class ECArmorItem extends ArmorItem {

    private final ArmorLook look;
    private final ArmorBonus bonus;
    @Nullable
    private volatile Multimap<Attribute, AttributeModifier> modifiers;

    public ECArmorItem(ArmorMaterial material, Type type, Properties properties, ArmorLook look) {
        this(material, type, properties, look, ArmorBonus.none());
    }

    public ECArmorItem(ArmorMaterial material, Type type, Properties properties, ArmorLook look, ArmorBonus bonus) {
        super(material, type, properties);
        this.look = look;
        this.bonus = bonus;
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
    public String getArmorTexture(ItemStack stack, Entity entity, EquipmentSlot slot, String type) {
        return look.texture(slot).toString();
    }

    @Override
    public Multimap<Attribute, AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot) {
        Multimap<Attribute, AttributeModifier> base = super.getDefaultAttributeModifiers(slot);
        if (slot != getEquipmentSlot() || bonus.isEmpty()) {
            return base;
        }
        Multimap<Attribute, AttributeModifier> merged = modifiers;
        if (merged == null) {
            ImmutableMultimap.Builder<Attribute, AttributeModifier> builder = ImmutableMultimap.builder();
            builder.putAll(base);
            builder.putAll(bonus.modifiers(getType()));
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
