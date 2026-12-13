package com.flameforge.essentialcraft5.shim.event;

import com.flameforge.essentialcraft5.shim.bus.api.ICancellableEvent;
import com.flameforge.essentialcraft5.shim.bus.api.Event;
import com.mojang.brigadier.ParseResults;
import net.minecraft.commands.CommandSourceStack;

public final class CommandEvent extends Event implements ICancellableEvent {
    private final ParseResults<CommandSourceStack> results;

    public CommandEvent(ParseResults<CommandSourceStack> results) {
        this.results = results;
    }

    public ParseResults<CommandSourceStack> getParseResults() {
        return results;
    }
}
