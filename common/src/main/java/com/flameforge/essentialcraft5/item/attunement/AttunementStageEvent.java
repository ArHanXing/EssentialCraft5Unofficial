package com.flameforge.essentialcraft5.item.attunement;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.Event;
import org.jetbrains.annotations.Nullable;

// 工作台升阶、升格时没有玩家，getPlayer() 是 null，产物还在输出格里；同调转移不改阶，不发。
public class AttunementStageEvent extends Event {

    public enum Cause {
        ASCENSION,
        COMMAND
    }

    @Nullable
    private final Player player;
    private final ItemStack stack;
    private final AttunementFamily family;
    private final int oldStage;
    private final int newStage;
    private final Cause cause;

    public AttunementStageEvent(@Nullable Player player, ItemStack stack, AttunementFamily family, int oldStage, int newStage, Cause cause) {
        this.player = player;
        this.stack = stack;
        this.family = family;
        this.oldStage = oldStage;
        this.newStage = newStage;
        this.cause = cause;
    }

    @Nullable
    public Player getPlayer() {
        return player;
    }

    /** 改过以后的那件（就是放进输出格 / 装备槽的那个对象） */
    public ItemStack getStack() {
        return stack;
    }

    public AttunementFamily getFamily() {
        return family;
    }

    public int getOldStage() {
        return oldStage;
    }

    public int getNewStage() {
        return newStage;
    }

    public Cause getCause() {
        return cause;
    }
}
