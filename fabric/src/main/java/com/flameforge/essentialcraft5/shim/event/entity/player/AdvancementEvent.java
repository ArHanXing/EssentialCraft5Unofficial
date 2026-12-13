package com.flameforge.essentialcraft5.shim.event.entity.player;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.world.entity.player.Player;

public abstract class AdvancementEvent extends PlayerEvent {
    private final AdvancementHolder advancement;

    public AdvancementEvent(Player player, AdvancementHolder advancement) {
        super(player);
        this.advancement = advancement;
    }

    public AdvancementHolder getAdvancement() {
        return advancement;
    }

    public static class AdvancementProgressEvent extends AdvancementEvent {
        public enum ProgressType {
            GRANT, REVOKE
        }

        private final AdvancementProgress progress;
        private final String criterion;
        private final ProgressType type;

        public AdvancementProgressEvent(Player player, AdvancementHolder advancement, AdvancementProgress progress,
                                        String criterion, ProgressType type) {
            super(player, advancement);
            this.progress = progress;
            this.criterion = criterion;
            this.type = type;
        }

        public AdvancementProgress getAdvancementProgress() {
            return progress;
        }

        public String getCriterionName() {
            return criterion;
        }

        public ProgressType getProgressType() {
            return type;
        }
    }
}
