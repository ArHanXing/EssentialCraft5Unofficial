package com.flameforge.essentialcraft5.shim.event.entity;

import java.util.Objects;

import com.flameforge.essentialcraft5.shim.eventbus.api.Cancelable;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.HitResult;

@Cancelable
public class ProjectileImpactEvent extends EntityEvent {
    public enum ImpactResult {
        DEFAULT, SKIP_ENTITY, STOP_AT_CURRENT, STOP_AT_CURRENT_NO_DAMAGE
    }

    private final HitResult hit;
    private ImpactResult impact = ImpactResult.DEFAULT;

    public ProjectileImpactEvent(Projectile projectile, HitResult hit) {
        super(projectile);
        this.hit = hit;
    }

    public Projectile getProjectile() {
        return (Projectile) getEntity();
    }

    public HitResult getRayTraceResult() {
        return hit;
    }

    public ImpactResult getImpactResult() {
        return impact;
    }

    public void setImpactResult(ImpactResult result) {
        impact = Objects.requireNonNull(result);
    }
}
