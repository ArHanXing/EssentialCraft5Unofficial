package com.flameforge.essentialcraft5.shim.client.event;

import com.flameforge.essentialcraft5.shim.eventbus.api.Event;
import net.minecraft.world.item.crafting.RecipeManager;

public final class RecipesUpdatedEvent extends Event {
    private final RecipeManager recipes;

    public RecipesUpdatedEvent(RecipeManager recipes) {
        this.recipes = recipes;
    }

    public RecipeManager getRecipeManager() {
        return recipes;
    }
}
