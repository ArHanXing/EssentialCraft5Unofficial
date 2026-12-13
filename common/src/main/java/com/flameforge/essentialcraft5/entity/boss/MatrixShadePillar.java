package com.flameforge.essentialcraft5.entity.boss;

import com.flameforge.essentialcraft5.registry.ECDamageTypes;
import com.flameforge.essentialcraft5.network.S2CBossWarningPacket;
import com.flameforge.essentialcraft5.registry.ECMatrixShade;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

// 攻击者和直接实体都填矩阵之影：柱子当直接实体会被别的模组当成召唤物挥砍，不再算魔法
public class MatrixShadePillar extends Entity {

    public static final float RADIUS = 2.5F;
    public static final int WARN = 30;
    public static final int LINGER = 20;
    public static final double REACH_Y = 3D;

    @Nullable
    private MatrixShadeEntity owner;
    private boolean struck;

    public MatrixShadePillar(EntityType<? extends MatrixShadePillar> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    public void bind(MatrixShadeEntity shade) {
        owner = shade;
    }

    @Nullable
    public MatrixShadeEntity owner() {
        return owner;
    }

    public boolean struck() {
        return struck;
    }

    public float warnProgress(float partialTick) {
        return Math.min(1F, (tickCount + partialTick) / WARN);
    }

    @Override
    protected void defineSynchedData() {
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel server)) {
            return;
        }
        MatrixShadeEntity shade = owner;
        if (!struck && (shade == null || shade.isRemoved() || shade.isDeadOrDying() || shade.dissipating())) {
            BossWarnings.cancel(this);
            discard();
            return;
        }
        if (!struck) {
            if (tickCount >= WARN && shade != null) {
                strike(server, shade);
            }
        } else if (tickCount >= WARN + LINGER) {
            discard();
        }
    }

    public List<ServerPlayer> strike(ServerLevel server, MatrixShadeEntity shade) {
        struck = true;
        List<ServerPlayer> hit = new ArrayList<>();
        ECMatrixShade.Config.Skills s = ECMatrixShade.Config.values().skills();
        BossWarnings.resolve(this, S2CBossWarningPacket.FX_DISORDER, position(), RADIUS, BossWarnings.MATRIX);
        server.playSound(null, getX(), getY(), getZ(), ECMatrixShade.SOUND_PILLAR.get(), SoundSource.HOSTILE, 1.5F, 1F);
        for (ServerPlayer player : shade.bossRoster().online()) {
            if (!shade.isSkillTarget(player) || !inside(player.position())) {
                continue;
            }
            float amount = MatrixShadeSkills.damageFor(player, s.pillarDamage(), s.pillarPercent());
            if (amount > 0F && player.hurt(ECDamageTypes.matrixRend(shade), amount)) {
                hit.add(player);
            }
        }
        return hit;
    }

    public boolean inside(Vec3 pos) {
        return Math.hypot(pos.x - getX(), pos.z - getZ()) <= RADIUS && Math.abs(pos.y - getY()) <= REACH_Y;
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean canBeCollidedWith() {
        return false;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean canChangeDimensions() {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    protected boolean canRide(Entity vehicle) {
        return false;
    }

    @Override
    public boolean canAddPassenger(Entity passenger) {
        return false;
    }

    @Override
    public boolean isIgnoringBlockTriggers() {
        return true;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return new ClientboundAddEntityPacket(this);
    }

    @Override
    public void playerTouch(Player player) {
    }
}
