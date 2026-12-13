package com.flameforge.essentialcraft5.blockentity;

import com.flameforge.essentialcraft5.config.ECConfig;
import com.flameforge.essentialcraft5.registry.ECFarmDevices;
import com.flameforge.essentialcraft5.util.ECEntityRules;
import com.flameforge.essentialcraft5.util.ECItemEntities;
import com.flameforge.essentialcraft5.util.ECProtection;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.animal.horse.Llama;
import net.minecraft.world.entity.animal.horse.Mule;
import net.minecraft.world.entity.animal.horse.SkeletonHorse;
import net.minecraft.world.entity.animal.horse.ZombieHorse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.ForgeConfigSpec;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

// 和原作不同：喂食距离对称（1.12 的 expand 只往正方向扩）；同种已有 max_same_type 只就不喂；不喂敌对的、别人的。
// 要驯服才能繁殖的只喂驯服的，马类只认原版让它们发情的食物；骆驼原版 isTamed() 恒为真，不用驯服；
// 骡、骷髅马、僵尸马生不出小的，不喂。确认真进了求偶状态才扣食物；桶装、带容器的不喂，直接扣会把桶一起吞掉。
// 候选表先配对、后截断：否则一地羊毛鸡蛋、或更近却没食物的一群动物，会把真正的食物和能喂的动物挤出表外
public class BreederBlockEntity extends FarmDeviceBlockEntity {

    // 原作是食物 ±0.5 再扩 3
    public static final double FEED_REACH = 3.5D;

    public static final class Config {
        public static ForgeConfigSpec.IntValue maxSameType;
        public static ForgeConfigSpec.IntValue maxPerPulse;
        public static ForgeConfigSpec.IntValue pulseInterval;

        public static void define(ForgeConfigSpec.Builder builder) {
            builder.push("breeder");
            maxSameType = builder.comment("A kind of animal is not fed when this many of it (adults and babies) are already in range.",
                            "范围内同一种动物（成年和幼崽都数）已经有这么多只时，这一种不再喂")
                    .defineInRange("max_same_type", 24, 1, 256);
            maxPerPulse = builder.comment("At most this many animals are fed per redstone pulse.",
                            "每次红石脉冲最多喂几只")
                    .defineInRange("max_per_pulse", 16, 1, 64);
            pulseInterval = builder.comment("Minimum ticks between two redstone pulses (a pulse inside the interval waits for it to end).",
                            "Not below 10: every pulse queries all animals in a 32x32x32 area.",
                            "两次红石脉冲之间至少隔几刻（间隔内来的脉冲等间隔结束再做）；每次脉冲都要查 32×32×32 的动物，所以不低于 10")
                    .defineInRange("pulse_interval", 20, 10, 1200);
            builder.pop();
        }
    }

    private final List<Animal> candidates = new ArrayList<>();
    private final List<ItemEntity> foods = new ArrayList<>();
    private final Set<ItemEntity> deniedFoods = Collections.newSetFromMap(new IdentityHashMap<>());

    public BreederBlockEntity(BlockPos pos, BlockState state) {
        super(ECFarmDevices.BREEDER_BE.get(), pos, state, () -> ECConfig.get(Config.pulseInterval));
    }

    @Override
    protected int maxPerPulse() {
        return ECConfig.get(Config.maxPerPulse);
    }

    private static boolean usableFood(ItemEntity item, @Nullable UUID owner) {
        if (!item.isAlive() || !ECItemEntities.pickableBy(item, owner) || ECItemEntities.neverPickUp(item)) {
            return false;
        }
        ItemStack stack = item.getItem();
        return !stack.isEmpty() && !(stack.getItem() instanceof BucketItem) && !stack.hasCraftingRemainingItem();
    }

    // 骆驼除外：原版 Camel.isTamed() 恒为真，野生的吃仙人掌就发情；ECEntityRules.isTamed 对骆驼只看主人 UUID，不能拿它卡
    public static boolean needsTaming(Animal animal) {
        return animal instanceof TamableAnimal || (animal instanceof AbstractHorse && !(animal instanceof Camel));
    }

    // 骡没覆盖 canMate；喂了只会发情，求偶 600 刻一过又能喂，接着红石时钟每 30 秒白吃一个金胡萝卜
    public static boolean cannotBreed(Animal animal) {
        return animal instanceof Mule || animal instanceof SkeletonHorse || animal instanceof ZombieHorse;
    }

    public static boolean canFeed(Animal animal, @Nullable UUID owner) {
        return animal.isAlive() && animal.getAge() == 0 && animal.canFallInLove() && !(animal instanceof Enemy) && !cannotBreed(animal)
                && !ECEntityRules.belongsToOther(animal, owner)
                && (!needsTaming(animal) || ECEntityRules.isTamed(animal));
    }

    // 马类照原版 handleEating 只认让它们发情的那几样；骡、骷髅马、僵尸马在这里也算吃金胡萝卜，由 canFeed 挡掉
    public static boolean isBreedingFood(Animal animal, ItemStack stack) {
        if (animal instanceof Llama) {
            return stack.is(Items.HAY_BLOCK);
        }
        if (animal instanceof Camel) {
            return animal.isFood(stack);
        }
        if (animal instanceof AbstractHorse) {
            return stack.is(Items.GOLDEN_CARROT) || stack.is(Items.GOLDEN_APPLE) || stack.is(Items.ENCHANTED_GOLDEN_APPLE);
        }
        return animal.isFood(stack);
    }

    public static boolean inReach(Animal animal, ItemEntity food) {
        AABB reach = new AABB(food.getX(), food.getY(), food.getZ(), food.getX(), food.getY(), food.getZ()).inflate(FEED_REACH);
        return animal.getBoundingBox().intersects(reach);
    }

    @Override
    protected void collect(ServerLevel level) {
        UUID owner = machineOwner();
        foods.addAll(level.getEntitiesOfClass(ItemEntity.class, scanArea(0D), item -> usableFood(item, owner)));
        if (foods.isEmpty()) {
            return;
        }
        List<Animal> animals = level.getEntitiesOfClass(Animal.class, scanArea(FEED_REACH));
        // 成年 + 幼崽都数：卡服的是实体数
        Object2IntOpenHashMap<EntityType<?>> perType = new Object2IntOpenHashMap<>();
        for (Animal animal : animals) {
            if (animal.isAlive()) {
                perType.addTo(animal.getType(), 1);
            }
        }
        int maxSameType = ECConfig.get(Config.maxSameType);
        Map<EntityType<?>, List<Animal>> feedable = new LinkedHashMap<>();
        for (Animal animal : animals) {
            if (perType.getInt(animal.getType()) < maxSameType && canFeed(animal, owner)) {
                feedable.computeIfAbsent(animal.getType(), type -> new ArrayList<>()).add(animal);
            }
        }
        foods.removeIf(food -> !feedsAnyone(food, feedable));
        if (foods.isEmpty()) {
            return;
        }
        nearestFirst(foods);
        for (List<Animal> group : feedable.values()) {
            for (Animal animal : group) {
                if (hasReachableFood(animal)) {
                    candidates.add(animal);
                }
            }
        }
        nearestFirst(candidates);
    }

    // 同一种动物吃的东西一样（isFood 只看物品），每种拿第一只当代表问，不让每份掉落物跟每只动物配对。
    // 只是预筛，process 喂之前还会逐只核一遍
    private static boolean feedsAnyone(ItemEntity food, Map<EntityType<?>, List<Animal>> feedable) {
        ItemStack stack = food.getItem();
        for (List<Animal> group : feedable.values()) {
            if (!isBreedingFood(group.get(0), stack)) {
                continue;
            }
            for (Animal animal : group) {
                if (inReach(animal, food)) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    protected boolean process(ServerLevel level) {
        UUID owner = machineOwner();
        // 读拾取人要反射，每轮只核一次
        foods.removeIf(food -> deniedFoods.contains(food) || !usableFood(food, owner));
        boolean unresolved = false;
        for (Iterator<Animal> it = candidates.iterator(); it.hasNext() && !full(); ) {
            Animal animal = it.next();
            // 这几刻里可能被人喂过、起了名字、被拴上
            if (!canFeed(animal, owner) || !hasReachableFood(animal)) {
                it.remove();
                continue;
            }
            ECProtection.Verdict animalCell = check(animal.blockPosition());
            if (animalCell == ECProtection.Verdict.UNKNOWN) {
                unresolved = true;
                continue;
            }
            if (animalCell == ECProtection.Verdict.DENY) {
                it.remove();
                continue;
            }
            ItemEntity chosen = null;
            boolean waiting = false;
            for (ItemEntity food : foods) {
                if (!usable(food, animal)) {
                    continue;
                }
                ECProtection.Verdict foodCell = check(food.blockPosition());
                if (foodCell == ECProtection.Verdict.ALLOW) {
                    chosen = food;
                    break;
                }
                if (foodCell == ECProtection.Verdict.DENY) {
                    deniedFoods.add(food);
                } else {
                    waiting = true;
                    break;
                }
            }
            if (chosen == null) {
                if (waiting) {
                    unresolved = true;
                } else {
                    it.remove();
                }
                continue;
            }
            it.remove();
            animal.setInLove(null);
            // setInLove 可能被别的模组或混合端插件拦下，没发情就不扣食物、不计数
            if (!animal.isInLove()) {
                continue;
            }
            consumeOne(chosen);
            markDone();
        }
        return unresolved;
    }

    private boolean hasReachableFood(Animal animal) {
        for (ItemEntity food : foods) {
            if (usable(food, animal)) {
                return true;
            }
        }
        return false;
    }

    private boolean usable(ItemEntity food, Animal animal) {
        return food.isAlive() && !food.getItem().isEmpty() && !deniedFoods.contains(food)
                && isBreedingFood(animal, food.getItem()) && inReach(animal, food);
    }

    // 换新的物品堆：原地改数量不会同步给客户端
    private static void consumeOne(ItemEntity food) {
        ItemStack rest = food.getItem().copy();
        rest.shrink(1);
        if (rest.isEmpty()) {
            food.discard();
        } else {
            food.setItem(rest);
        }
    }

    @Override
    protected void clearCandidates() {
        candidates.clear();
        foods.clear();
        deniedFoods.clear();
    }
}
