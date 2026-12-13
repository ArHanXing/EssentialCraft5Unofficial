package com.flameforge.essentialcraft5.shim.core.item;

import com.flameforge.essentialcraft5.shim.common.util.BlockCapture;
import com.flameforge.essentialcraft5.util.ECProtection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.PatchedDataComponentMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;

import java.util.List;
import java.util.function.Supplier;

public final class ItemPlacement {
    private final ItemStack stack;
    private final PatchedDataComponentMap components;
    private final State before;
    private State after;
    private InteractionResult result = InteractionResult.FAIL;

    private ItemPlacement(ItemStack stack) {
        this.stack = stack;
        this.components = (PatchedDataComponentMap) stack.getComponents();
        this.before = snapshot();
    }

    public static InteractionResult useOn(UseOnContext context, Supplier<InteractionResult> use) {
        ItemStack stack = context.getItemInHand();
        if (!(context.getPlayer() instanceof ServerPlayer player) || stack.isEmpty() || stack.getItem() instanceof BucketItem) {
            return use.get();
        }
        BlockCapture capture = BlockCapture.of(context.getLevel());
        boolean nested = capture.captureBlockSnapshots;
        if (!nested && !ItemHooks.local(stack)) {
            return use.get();
        }
        try {
            return new ItemPlacement(stack).place(context, player, capture, use);
        } finally {
            // 内层独立问过权限并结算物品，外层不能再把它当作可以整段撤销的动作。
            if (nested) {
                capture.captureBlockSnapshots = false;
            }
        }
    }

    private InteractionResult place(UseOnContext context, ServerPlayer player, BlockCapture capture, Supplier<InteractionResult> use) {
        BlockPos pos = context.getClickedPos();
        boolean refund = false;
        try {
            var decision = ECProtection.captureGuarded(player, context.getLevel(), context.getClickedFace(),
                    List.of(pos, pos.relative(context.getClickedFace())), () -> {
                        result = use.get();
                        // 保护监听应看到使用前的物品，包括刚用掉的最后一个。自行结算的动作没有外层快照。
                        if (!capture.capturedBlockSnapshots.isEmpty()) {
                            after = snapshot();
                            restore(before);
                        }
                        return result.consumesAction();
                    });
            refund = decision.rejected() && decision.refundSafe();
            return decision.rejected() ? InteractionResult.FAIL : result;
        } finally {
            // 监听或提交抛异常时，世界可能仍有改动，不能把临时展示的物品留给玩家。
            if (after != null && !refund) {
                restore(after);
            }
        }
    }

    private record State(int count, DataComponentPatch patch) {
    }

    private State snapshot() {
        return new State(stack.getCount(), components.asPatch());
    }

    private void restore(State state) {
        stack.setCount(state.count());
        // 叠加组件不会清掉使用后新增的键，例如第一次损耗时增加的耐久记录。
        components.restorePatch(state.patch());
    }
}
