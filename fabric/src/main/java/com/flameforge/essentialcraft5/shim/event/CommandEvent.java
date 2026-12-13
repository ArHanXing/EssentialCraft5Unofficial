package com.flameforge.essentialcraft5.shim.event;

import com.flameforge.essentialcraft5.shim.eventbus.api.Cancelable;
import com.flameforge.essentialcraft5.shim.eventbus.api.Event;
import com.mojang.brigadier.ParseResults;
import net.minecraft.commands.CommandSourceStack;

@Cancelable
public final class CommandEvent extends Event {
    private final ParseResults<CommandSourceStack> results;

    public CommandEvent(ParseResults<CommandSourceStack> results) {
        this.results = results;
    }

    public ParseResults<CommandSourceStack> getParseResults() {
        return results;
    }
}
