package com.flameforge.essentialcraft5.shim.common.capabilities;

import com.flameforge.essentialcraft5.shim.common.util.LazyOptional;
import com.flameforge.essentialcraft5.shim.core.bus.ShimEventBus;
import com.flameforge.essentialcraft5.shim.event.AttachCapabilitiesEvent;
import com.flameforge.essentialcraft5.shim.eventbus.api.SubscribeEvent;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public final class CapabilityTest {
    private static final Capability<String> TEXT = CapabilityManager.get(new CapabilityToken<>() {});
    private final List<String> received = new ArrayList<>();

    @SubscribeEvent
    private void text(AttachCapabilitiesEvent<String> event) {
        received.add(event.getObject().toUpperCase(java.util.Locale.ROOT));
    }

    @SubscribeEvent
    private void number(AttachCapabilitiesEvent<Integer> event) {
        received.add(Integer.toString(event.getObject() + 1));
    }

    @SubscribeEvent
    private void flag(AttachCapabilitiesEvent<Boolean> event) {
        received.add(Boolean.toString(!event.getObject()));
    }

    public static void main(String[] args) {
        CapabilityTest listener = new CapabilityTest();
        ShimEventBus bus = new ShimEventBus("attachments");
        bus.register(listener);
        AttachCapabilitiesEvent<String> attach = new AttachCapabilitiesEvent<>(String.class, "test");
        bus.post(attach);
        bus.post(new AttachCapabilitiesEvent<>(Integer.class, 4));
        bus.post(new AttachCapabilitiesEvent<>(Boolean.class, false));
        check(listener.received.equals(List.of("TEST", "5", "true")));

        AtomicInteger calls = new AtomicInteger();
        LazyOptional<String> holder = LazyOptional.of(() -> {
            calls.incrementAndGet();
            return "ok";
        });
        new RegisterCapabilitiesEvent().register(String.class);
        check(TEXT.isRegistered() && TEXT == CapabilityManager.get(new CapabilityToken<String>() {}));
        check(holder.isPresent() && calls.get() == 0);
        ResourceLocation id = new ResourceLocation("test", "text");
        ICapabilityProvider provider = new ICapabilityProvider() {
            @Override
            public <T> LazyOptional<T> getCapability(Capability<T> capability, Direction side) {
                return TEXT.orEmpty(capability, holder);
            }
        };
        attach.addCapability(id, provider);
        boolean duplicate = false;
        try {
            attach.addCapability(id, provider);
        } catch (IllegalStateException expected) {
            duplicate = true;
        }
        check(duplicate && attach.getCapabilities().size() == 1);
        check(provider.getCapability(CapabilityManager.get(new CapabilityToken<Integer>() {})).resolve().isEmpty());
        check("ok".equals(attach.getCapabilities().get(id).getCapability(TEXT).orElse(null)));
        check("ok".equals(holder.orElse(null)) && calls.get() == 1);

        AtomicInteger invalidations = new AtomicInteger();
        holder.addListener(value -> invalidations.incrementAndGet());
        attach.addListener(holder::invalidate);
        attach.getListeners().forEach(Runnable::run);
        holder.invalidate();
        check(!holder.isPresent() && holder.resolve().isEmpty() && invalidations.get() == 1);
        holder.addListener(value -> invalidations.incrementAndGet());
        check(invalidations.get() == 2);
    }

    private static void check(boolean result) {
        if (!result) {
            throw new AssertionError();
        }
    }
}
