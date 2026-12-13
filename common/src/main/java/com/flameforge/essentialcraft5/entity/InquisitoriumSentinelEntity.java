package com.flameforge.essentialcraft5.entity;

import com.flameforge.essentialcraft5.block.InquisitoriumBeaconBlock;
import com.flameforge.essentialcraft5.blockentity.PlayerPentacleBlockEntity;
import com.flameforge.essentialcraft5.data.StackData;
import com.flameforge.essentialcraft5.item.InquisitoriumCoordinatesItem;
import com.flameforge.essentialcraft5.registry.ECHologram;
import com.flameforge.essentialcraft5.registry.ECInquisitorium;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.LootTable;
import org.jetbrains.annotations.Nullable;

// 下一招和上一招是同一招时这一轮没有回声：同一种实体不会翻倍，技能实体合计仍不超过全息投影的上限
// 回声出的克隆体、破坏者、二分场和本招共用这一只的上限
public class InquisitoriumSentinelEntity extends HologramEntity {

    public static final int ECHO_CLONE_TICK = 60;

    private static final EntityDataAccessor<Byte> DATA_ECHO = SynchedEntityData.defineId(InquisitoriumSentinelEntity.class, EntityDataSerializers.BYTE);
    private static final String TAG_BEACON = "beacon_target";

    private int echoOrbitalCount;
    @Nullable
    private InquisitoriumCoordinatesItem.Target beaconTarget;
    @Nullable
    private Integer testNextAttack;

    public InquisitoriumSentinelEntity(EntityType<? extends InquisitoriumSentinelEntity> type, Level level) {
        super(type, level);
        setBossBarColor(BossEvent.BossBarColor.PURPLE);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, ECInquisitorium.Rules.DEFAULTS.maxHealth())
                .add(Attributes.MOVEMENT_SPEED, 0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1D);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_ECHO, (byte) REST);
    }

    @Override
    protected double configuredMaxHealth() {
        return ECInquisitorium.Rules.values().maxHealth();
    }

    @Override
    public boolean allowedIn(Level level) {
        return InquisitoriumBeaconBlock.dimensionAllowed(level);
    }

    @Override
    protected int chooseAttack() {
        Integer forced = testNextAttack;
        if (forced != null) {
            testNextAttack = null;
            return forced;
        }
        return super.chooseAttack();
    }

    @Override
    protected void onAttackStart(ServerLevel server, int attack) {
        int previous = prevAttackId();
        boolean echo = ECInquisitorium.Rules.values().echoRatio() > 0D && previous >= ADDITION && previous <= DIVISION && previous != attack;
        echoOrbitalCount = 0;
        setEchoAttack(echo ? previous : REST);
    }

    @Override
    protected void echoStep(ServerLevel server, int timer, float h) {
        int echo = echoAttack();
        double ratio = ECInquisitorium.Rules.values().echoRatio();
        if (echo == REST || ratio <= 0D) {
            return;
        }
        switch (echo) {
            case ADDITION -> {
                if (timer == ECHO_CLONE_TICK) {
                    spawnClones(server, scaled(cloneCount(h), ratio));
                }
            }
            case SUBTRACTION -> {
                int interval = echoDestroyerInterval(ratio);
                if (timer % interval == interval / 2) {
                    shootDestroyers(server);
                }
            }
            case MULTIPLICATION -> {
                if (timer % ORBITAL_INTERVAL == ORBITAL_INTERVAL / 2) {
                    float damage = strikeDamage(echoOrbitalCount++, ECHologram.Config.values().orbitalMaxDamage()) * (float) ratio;
                    strikeRandomFighter(server, damage, orbitalDelay(h));
                }
            }
            case DIVISION -> {
                if (timer % DIVIDER_INTERVAL == DIVIDER_INTERVAL / 2) {
                    placeDividers(server, scaled(dividerCount(h), ratio));
                }
            }
            default -> {
            }
        }
    }

    @Override
    protected void onAttackEnd(ServerLevel server, int attack) {
        setEchoAttack(REST);
    }

    public static int scaled(int count, double ratio) {
        return Math.max(1, (int) Math.round(count * ratio));
    }

    public static int echoDestroyerInterval(double ratio) {
        return Math.max(DESTROYER_INTERVAL, (int) Math.round(DESTROYER_INTERVAL / Math.max(ratio, 1.0E-3D)));
    }

    @Override
    protected void awardVictory(ServerPlayer player) {
        PlayerPentacleBlockEntity.award(player, ECInquisitorium.ADVANCEMENT_SENTINEL, ECHologram.ADVANCEMENT_CRITERION);
    }

    @Override
    protected ItemStack returnedSummoningItem() {
        ItemStack stack = new ItemStack(ECInquisitorium.INQUISITORIUM_BEACON.get());
        InquisitoriumCoordinatesItem.Target target = beaconTarget;
        if (target != null) {
            StackData.edit(stack, target::write);
        }
        return stack;
    }

    @Override
    protected ResourceKey<LootTable> getDefaultLootTable() {
        return getType().getDefaultLootTable();
    }

    public int echoAttack() {
        return entityData.get(DATA_ECHO);
    }

    private void setEchoAttack(int attack) {
        entityData.set(DATA_ECHO, (byte) (attack < ADDITION || attack > DIVISION ? REST : attack));
    }

    @Nullable
    public InquisitoriumCoordinatesItem.Target beaconTarget() {
        return beaconTarget;
    }

    public void setBeaconTarget(@Nullable InquisitoriumCoordinatesItem.Target target) {
        this.beaconTarget = target;
    }

    public void setTestNextAttack(@Nullable Integer attack) {
        this.testNextAttack = attack;
    }

    public void setTestEcho(int attack) {
        echoOrbitalCount = 0;
        setEchoAttack(attack);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (beaconTarget != null) {
            CompoundTag at = new CompoundTag();
            beaconTarget.write(at);
            tag.put(TAG_BEACON, at);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        beaconTarget = tag.contains(TAG_BEACON, Tag.TAG_COMPOUND) ? InquisitoriumCoordinatesItem.Target.read(tag.getCompound(TAG_BEACON)) : null;
        echoOrbitalCount = 0;
        setEchoAttack(REST);
    }
}
