package com.flameforge.essentialcraft5.item;

// 操作、取料、撤销和二阶完全一样，所以直接是填充模式的 MagicalBuilderItem，施工、准星下提示、魔杖键都认它
public class PavingWandItem extends MagicalBuilderItem {

    public PavingWandItem(Properties properties) {
        super(properties, BuilderMode.FILL);
    }
}
