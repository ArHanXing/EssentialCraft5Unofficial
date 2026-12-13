package com.flameforge.essentialcraft5.shim.client.event;

import com.flameforge.essentialcraft5.shim.bus.api.Event;
import com.flameforge.essentialcraft5.shim.bus.api.ICancellableEvent;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.world.level.material.FogType;

public abstract class ViewportEvent extends Event {
    private final Camera camera;
    private final double partialTick;

    private ViewportEvent(Camera camera, double partialTick) {
        this.camera = camera;
        this.partialTick = partialTick;
    }

    public Camera getCamera() {
        return camera;
    }

    public double getPartialTick() {
        return partialTick;
    }

    public static final class ComputeFov extends ViewportEvent {
        private double fov;
        private final boolean configured;

        public ComputeFov(Camera camera, double partialTick, double fov, boolean configured) {
            super(camera, partialTick);
            this.fov = fov;
            this.configured = configured;
        }

        public double getFOV() {
            return fov;
        }

        public void setFOV(double fov) {
            this.fov = fov;
        }

        public boolean usedConfiguredFov() {
            return configured;
        }
    }

    public static final class ComputeCameraAngles extends ViewportEvent {
        private float pitch;
        private float roll;

        public ComputeCameraAngles(Camera camera, double partialTick, float pitch, float roll) {
            super(camera, partialTick);
            this.pitch = pitch;
            this.roll = roll;
        }

        public float getPitch() {
            return pitch;
        }

        public void setPitch(float pitch) {
            this.pitch = pitch;
        }

        public float getRoll() {
            return roll;
        }

        public void setRoll(float roll) {
            this.roll = roll;
        }
    }

    public static final class ComputeFogColor extends ViewportEvent {
        private float red;
        private float green;
        private float blue;

        public ComputeFogColor(Camera camera, float partialTick, float red, float green, float blue) {
            super(camera, partialTick);
            this.red = red;
            this.green = green;
            this.blue = blue;
        }

        public float getRed() {
            return red;
        }

        public void setRed(float red) {
            this.red = red;
        }

        public float getGreen() {
            return green;
        }

        public void setGreen(float green) {
            this.green = green;
        }

        public float getBlue() {
            return blue;
        }

        public void setBlue(float blue) {
            this.blue = blue;
        }
    }

    public static final class RenderFog extends ViewportEvent implements ICancellableEvent {
        private final FogRenderer.FogMode mode;
        private final FogType type;
        private float nearPlaneDistance;
        private float farPlaneDistance;

        public RenderFog(FogRenderer.FogMode mode, FogType type, Camera camera, float partialTick,
                         float nearPlaneDistance, float farPlaneDistance) {
            super(camera, partialTick);
            this.mode = mode;
            this.type = type;
            this.nearPlaneDistance = nearPlaneDistance;
            this.farPlaneDistance = farPlaneDistance;
        }

        public FogRenderer.FogMode getMode() {
            return mode;
        }

        public FogType getType() {
            return type;
        }

        public float getNearPlaneDistance() {
            return nearPlaneDistance;
        }

        public void setNearPlaneDistance(float distance) {
            nearPlaneDistance = distance;
        }

        public float getFarPlaneDistance() {
            return farPlaneDistance;
        }

        public void setFarPlaneDistance(float distance) {
            farPlaneDistance = distance;
        }
    }
}
