package com.flameforge.essentialcraft5.entity.boss;

import com.flameforge.essentialcraft5.network.S2CBossWarningPacket;
import com.flameforge.essentialcraft5.registry.ECCalamityHeart;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

// 落地即消失，不放方块、不碰方块；穿过树叶、屋顶直接落到记下的地面高度，挖洞躲不开，只能看影子挪开
// 不存盘，读档后不会回来；天灾之心没了就跟着消失
public class CalamityRubbleEntity extends Entity {

    public static final double FALL_HEIGHT = 14D;
    public static final double RADIUS = 1.5D;
    private static final int RUBBLE_DUST = 0x8C8478;

    @Nullable
    private CalamityHeartEntity heart;
    private double groundY;
    private double speed = 0.7D;
    private boolean armed;

    public CalamityRubbleEntity(EntityType<? extends CalamityRubbleEntity> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    public void bind(CalamityHeartEntity owner, Vec3 ground, int warnTicks) {
        heart = owner;
        groundY = ground.y;
        speed = FALL_HEIGHT / Math.max(1, warnTicks);
        armed = true;
        moveTo(ground.x, ground.y + FALL_HEIGHT, ground.z, 0F, 0F);
    }

    public double groundY() {
        return groundY;
    }

    public void announce() {
        int ticks = (int) Math.ceil((getY() - groundY) / Math.max(1.0E-3D, speed));
        BossWarnings.circle(this, null, new Vec3(getX(), groundY, getZ()), RADIUS, ticks, BossWarnings.DANGER);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel server)) {
            return;
        }
        CalamityHeartEntity owner = heart;
        if (!armed || owner == null || owner.isRemoved() || !owner.isAlive() || owner.dissipating()) {
            BossWarnings.cancel(this);
            discard();
            return;
        }
        double next = getY() - speed;
        if (next > groundY) {
            setPos(getX(), next, getZ());
            return;
        }
        setPos(getX(), groundY, getZ());
        land(server, owner);
    }

    public int land(ServerLevel server, CalamityHeartEntity owner) {
        int hit = 0;
        double damage = ECCalamityHeart.Config.values().skills().rubbleDamage();
        for (ServerPlayer player : owner.heartSkills().targets(Double.MAX_VALUE)) {
            if (Math.hypot(player.getX() - getX(), player.getZ() - getZ()) <= RADIUS && Math.abs(player.getY() - groundY) <= 2.5D
                    && damage > 0D && player.hurt(owner.damageSources().mobAttack(owner), (float) damage)) {
                hit++;
            }
        }
        server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState()), getX(), groundY + 0.2D, getZ(),
                20, 0.5D, 0.2D, 0.5D, 0.1D);
        BossWarnings.resolve(this, S2CBossWarningPacket.FX_RUBBLE, new Vec3(getX(), groundY, getZ()), RADIUS, 0D, Vec3.ZERO, 0, BossWarnings.QUAKE,
                RUBBLE_DUST);
        server.playSound(null, getX(), groundY, getZ(), ECCalamityHeart.SOUND_RUBBLE.get(), SoundSource.HOSTILE, 1.5F, 0.7F);
        armed = false;
        discard();
        return hit;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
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
    public boolean isIgnoringBlockTriggers() {
        return true;
    }

    @Override
    public boolean canChangeDimensions(Level from, Level to) {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }
}
