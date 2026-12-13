package com.flameforge.essentialcraft5.block;

import com.flameforge.essentialcraft5.api.IColdBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

// 挖什么掉什么，原作挖任何花纹都掉 meta 0 的远古砖；冷值按底材字段给，原作按注册列表下标认霜冻石，顺序一变就错。
// 不进任何原料、结构标签，也拆不回底材：原作手册说能用在结构里，那几行在 1.12 的结构登记里已经注释掉了。
public class FancyBlock extends Block implements IColdBlock {

    private final FancyMaterial material;
    private final FancyPattern pattern;

    public FancyBlock(FancyMaterial material, FancyPattern pattern) {
        super(material.properties());
        this.material = material;
        this.pattern = pattern;
    }

    public FancyMaterial material() {
        return material;
    }

    public FancyPattern pattern() {
        return pattern;
    }

    @Override
    public float getColdModifier(BlockGetter level, BlockPos pos, BlockState state) {
        return material.coldModifier();
    }
}
