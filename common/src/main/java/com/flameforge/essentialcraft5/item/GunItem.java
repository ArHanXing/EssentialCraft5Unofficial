package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.api.ECCapabilities;
import com.flameforge.essentialcraft5.client.GunsClient;
import com.flameforge.essentialcraft5.gun.GunAttunement;
import com.flameforge.essentialcraft5.gun.GunMaterials;
import com.flameforge.essentialcraft5.gun.GunParts;
import com.flameforge.essentialcraft5.gun.GunStats;
import com.flameforge.essentialcraft5.gun.GunType;
import com.flameforge.essentialcraft5.gun.RayShot;
import com.flameforge.essentialcraft5.mru.MRUDrain;
import com.flameforge.essentialcraft5.util.ECProtection;
import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

// 统一按 fired < 弹量 才能打，原作右键、按住、动画三处的条件不一致；MRU 不够就不打、不计数，原作照样把子弹打掉、逼你装填。
// 假玩家拿着不开火：伤害记在假玩家头上，插件认不出是谁。
public class GunItem extends MRUStaffItem {

    public static final int USE_DURATION = 72000;
    // 原作 cool = 60；定义在 GunStats，武器工作台的预览也用
    public static final int RELOAD_COOLDOWN = GunStats.RELOAD_COOLDOWN_TICKS;
    /** 磨损满了以后每发卡壳的概率（原作 1/4） */
    public static final float JAM_CHANCE = 0.25F;
    /** 加特林拿在手上的移动速度修饰（MULTIPLY_TOTAL，等于缓慢 IV） */
    public static final double GATLING_SLOW = -0.6D;
    /** 主手、副手各用一个 UUID：共用一个的话，两只手都拿着时放下一把会把另一把的减速一起摘掉 */
    public static final UUID GATLING_SLOW_ID = UUID.fromString("7c5b3c1e-9a2d-4f61-8e0b-5d6a2f9c3e41");
    public static final UUID GATLING_SLOW_OFFHAND_ID = UUID.fromString("2e8f6d4a-51c7-4b93-a0d2-8c1b7e5f9a63");
    /** 加特林空转时每几刻响一次（原作 count % 5） */
    private static final int SPIN_SOUND_INTERVAL = 5;
    private static final int GATLING_SOUND_INTERVAL = 4;
    /** 装填时每几刻响一次（原作 count % 20） */
    private static final int RELOAD_SOUND_INTERVAL = 20;

    private final GunType type;
    @Nullable
    private Multimap<Attribute, AttributeModifier> gatlingMainModifiers;
    @Nullable
    private Multimap<Attribute, AttributeModifier> gatlingOffModifiers;

    public GunItem(GunType type, Properties properties) {
        super(properties);
        this.type = type;
    }

    public GunType type() {
        return type;
    }

    public Optional<GunStats> stats(ItemStack stack) {
        return GunParts.read(stack).map(parts -> GunStats.of(type, parts));
    }

    public static boolean needsReload(ItemStack stack, GunStats stats) {
        return GunParts.fired(stack) >= stats.magazine();
    }

    private boolean needsReload(ItemStack stack) {
        return stats(stack).map(stats -> needsReload(stack, stats)).orElse(false);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        Optional<GunParts> parts = GunParts.read(stack);
        if (parts.isEmpty()) {
            if (!level.isClientSide && !assembleRandomly(stack, type, player.getRandom())) {
                return InteractionResultHolder.fail(stack);
            }
            return InteractionResultHolder.consume(stack);
        }
        if (!level.isClientSide && !ECProtection.isRealPlayer(player)) {
            return InteractionResultHolder.fail(stack);
        }
        GunStats stats = GunStats.of(type, parts.get());
        if (needsReload(stack, stats) || type.automatic()) {
            player.startUsingItem(hand);
            return InteractionResultHolder.consume(stack);
        }
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        int cost = GunAttunement.mruPerShot(stack, type, stats);
        if (level.isClientSide) {
            // 客户端只预判：够 MRU 就把枪口抬起来（后坐只在客户端生效，服务端的朝向下一个移动包就被客户端覆盖）
            if (!MRUDrain.canAfford(player, stack, cost)) {
                return InteractionResultHolder.fail(stack);
            }
            if (type.hasRecoil() && stats.recoil() > 0F) {
                player.setXRot(Mth.clamp(player.getXRot() - stats.recoil(), -90F, 90F));
            }
            return InteractionResultHolder.consume(stack);
        }
        if (!shoot(player, stack, type, stats, player.getRandom(), true, RayShot.PACKET)) {
            tellNoMRU(player, cost);
            return InteractionResultHolder.fail(stack);
        }
        int cooldown = stats.cooldownTicks();
        if (cooldown > 0) {
            player.getCooldowns().addCooldown(this, cooldown);
        }
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity entity, ItemStack stack, int remaining) {
        if (level.isClientSide || !(entity instanceof Player player)) {
            return;
        }
        Optional<GunParts> parts = GunParts.read(stack);
        if (parts.isEmpty() || !ECProtection.isRealPlayer(player)) {
            player.releaseUsingItem();
            return;
        }
        GunStats stats = GunStats.of(type, parts.get());
        if (needsReload(stack, stats)) {
            if (remaining % RELOAD_SOUND_INTERVAL == 0) {
                level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS,
                        0.4F, 0.5F + player.getRandom().nextFloat());
            }
            return;
        }
        if (!type.automatic()) {                                  // 手枪、狙击只在装填时「按住」
            player.releaseUsingItem();
            return;
        }
        int elapsed = USE_DURATION - remaining;
        if (elapsed < type.spinUpTicks()) {
            if (elapsed % SPIN_SOUND_INTERVAL == 0) {
                level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.MINECART_INSIDE, SoundSource.PLAYERS,
                        0.1F, Math.max(0.5F, elapsed / 30F));
            }
            return;
        }
        int since = elapsed - type.spinUpTicks();
        if (since % type.autoInterval() != 0) {
            return;
        }
        boolean sound = type != GunType.GATLING || since % GATLING_SOUND_INTERVAL == 0;
        if (!shoot(player, stack, type, stats, player.getRandom(), sound, RayShot.PACKET)) {
            tellNoMRU(player, GunAttunement.mruPerShot(stack, type, stats));
            player.releaseUsingItem();
            return;
        }
        if (needsReload(stack, stats)) {
            player.releaseUsingItem();
        }
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (!level.isClientSide) {
            Optional<GunStats> stats = stats(stack);
            if (stats.isPresent() && needsReload(stack, stats.get())) {
                GunParts.setFired(stack, 0);
                if (!type.automatic() && entity instanceof Player player) {
                    player.getCooldowns().addCooldown(this, GunAttunement.reloadCooldown(stack));
                }
            }
        }
        return stack;
    }

    // Forge 默认只比物品，updatingUsingItem 每刻问一次；同一个对象，或同一种枪、部件和装填状态都一样才接着用。
    // 服务端开火原地改 NBT，对象不变；客户端每发收到同步换成新对象，部件和装填状态不变，所以不打断连发和预转。
    // 部件、装填状态不同就中止：不然在坐骑物品栏这类服务端开的界面里换枪，能借别的枪的装填时间，加特林能跳过预转。
    // 不比 fired、MRU、磨损：每发都在变，比了客户端每发都要停一次、重新按。
    @Override
    public boolean canContinueUsing(ItemStack oldStack, ItemStack newStack) {
        if (oldStack == newStack) {
            return true;
        }
        if (!oldStack.is(this) || !newStack.is(this)) {
            return false;
        }
        Optional<GunParts> parts = GunParts.read(oldStack);
        if (parts.isEmpty() || !parts.equals(GunParts.read(newStack))) {
            return false;
        }
        GunStats stats = GunStats.of(type, parts.get());
        return needsReload(oldStack, stats) == needsReload(newStack, stats);
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return stats(stack).filter(stats -> needsReload(stack, stats)).map(GunStats::reloadTicks).orElse(USE_DURATION);
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return needsReload(stack) ? UseAnim.BLOCK : UseAnim.BOW;
    }

    // 不管冷却，冷却由调用方加；GameTest 用固定种子的随机源和自己的光束出口直接调
    public static boolean shoot(Player player, ItemStack stack, GunType type, GunStats stats, RandomSource random, boolean sound,
                                RayShot.BeamSink sink) {
        if (!MRUDrain.playerUseMRU(player, stack, GunAttunement.mruPerShot(stack, type, stats))) {
            return false;
        }
        int fired = GunParts.fired(stack) + 1;
        int wear = GunParts.wear(stack);
        if (wear < stats.durabilityInt()) {
            GunParts.setWear(stack, wear + 1);
        } else if (random.nextFloat() < JAM_CHANCE) {
            fired = stats.magazine();
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 1F, 1F);
        }
        GunParts.setFired(stack, fired);
        // 过载射线：开火前就充满的这一发放过载；没满的按打没打实充能（GunAttunement.afterShot）
        boolean overload = GunAttunement.ready(stack);
        RayShot.Result result = RayShot.fire(player, stats, random, sound, sink);
        GunAttunement.afterShot(player, stack, stats, overload, result);
        return true;
    }

    // 同原作 createRandomGun
    public static boolean assembleRandomly(ItemStack stack, GunType type, RandomSource random) {
        List<GunMaterials.Body> bodies = GunMaterials.availableBodies();
        if (bodies.isEmpty()) {
            return false;
        }
        List<GunMaterials.Lens> lenses = GunMaterials.availableLenses();
        List<GunMaterials.Scope> scopes = GunMaterials.availableScopes(type);
        String lens = lenses.isEmpty() ? null : lenses.get(random.nextInt(lenses.size())).id();
        String scope = scopes.isEmpty() ? null : scopes.get(random.nextInt(scopes.size())).id();
        new GunParts(bodies.get(random.nextInt(bodies.size())).id(), bodies.get(random.nextInt(bodies.size())).id(),
                bodies.get(random.nextInt(bodies.size())).id(), lens, scope).writeTo(stack);
        return true;
    }

    public static ItemStack create(GunType type, GunParts parts, int mru) {
        Item item = ForgeRegistries.ITEMS.getValue(type.itemId());
        if (item == null || !ForgeRegistries.ITEMS.containsKey(type.itemId())) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = new ItemStack(item);
        parts.writeTo(stack);
        stack.getCapability(ECCapabilities.MRU_ITEM).ifPresent(handler -> handler.setMRU(mru));
        return stack;
    }

    // 只在客户端，不写 NBT
    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
        if (!level.isClientSide || !selected || !(entity instanceof LivingEntity living) || level.random.nextInt(2) != 0) {
            return;
        }
        Optional<GunStats> stats = stats(stack);
        if (stats.isEmpty() || GunParts.fired(stack) + 1 < stats.get().magazine()) {
            return;
        }
        Vec3 look = living.getLookAngle();
        Vec3 at = living.getEyePosition().add(look.scale(0.8D)).add(0D, -0.35D, 0D);
        level.addParticle(ParticleTypes.SMOKE, at.x, at.y, at.z, 0D, 0.01D, 0D);
    }

    // 副手也减：不然换到副手就能扛着跑；主手、副手各一个 UUID，两只手都拿时两个修饰都生效
    @Override
    public Multimap<Attribute, AttributeModifier> getAttributeModifiers(EquipmentSlot slot, ItemStack stack) {
        Multimap<Attribute, AttributeModifier> base = super.getAttributeModifiers(slot, stack);
        if (type != GunType.GATLING) {
            return base;
        }
        if (slot == EquipmentSlot.MAINHAND) {
            if (gatlingMainModifiers == null) {
                gatlingMainModifiers = withGatlingSlow(base, GATLING_SLOW_ID);
            }
            return gatlingMainModifiers;
        }
        if (slot == EquipmentSlot.OFFHAND) {
            if (gatlingOffModifiers == null) {
                gatlingOffModifiers = withGatlingSlow(base, GATLING_SLOW_OFFHAND_ID);
            }
            return gatlingOffModifiers;
        }
        return base;
    }

    private static Multimap<Attribute, AttributeModifier> withGatlingSlow(Multimap<Attribute, AttributeModifier> base, UUID id) {
        ImmutableMultimap.Builder<Attribute, AttributeModifier> builder = ImmutableMultimap.builder();
        builder.putAll(base);
        builder.put(Attributes.MOVEMENT_SPEED, new AttributeModifier(id, "Gatling weight", GATLING_SLOW, AttributeModifier.Operation.MULTIPLY_TOTAL));
        return builder.build();
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return GunParts.wear(stack) > 0 && stats(stack).isPresent();
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13F - 13F * wornFraction(stack));
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return Mth.hsvToRgb(Math.max(0F, 1F - wornFraction(stack)) / 3F, 1F, 1F);
    }

    private float wornFraction(ItemStack stack) {
        int durability = stats(stack).map(GunStats::durabilityInt).orElse(0);
        return durability <= 0 ? 1F : Mth.clamp(GunParts.wear(stack) / (float) durability, 0F, 1F);
    }

    @Override
    protected void addUsage(ItemStack stack, List<Component> tooltip) {
        Optional<GunParts> read = GunParts.read(stack);
        if (read.isEmpty()) {
            tooltip.add(usage("tooltip.essentialcraft5.gun.unassembled"));
            return;
        }
        GunParts parts = read.get();
        GunStats stats = GunStats.of(type, parts);
        tooltip.add(line("tooltip.essentialcraft5.gun.base", materialName(parts.base())));
        tooltip.add(line("tooltip.essentialcraft5.gun.handle", materialName(parts.handle())));
        tooltip.add(line("tooltip.essentialcraft5.gun.device", materialName(parts.device())));
        if (parts.scope() != null) {
            GunMaterials.scope(type, parts.scope()).ifPresent(scope -> tooltip.add(line("tooltip.essentialcraft5.gun.scope",
                    itemName(scope.item(), scope.id()), number(scope.zoom()))));
        }
        tooltip.add(line("tooltip.essentialcraft5.gun.balance", balanceName(stats.balance())));
        int fired = Math.min(GunParts.fired(stack), stats.magazine());
        tooltip.add(line("tooltip.essentialcraft5.gun.fired", fired, stats.magazine()));
        if (GunParts.wear(stack) > 0) {
            tooltip.add(line("tooltip.essentialcraft5.gun.wear", Math.min(GunParts.wear(stack), stats.durabilityInt()), stats.durabilityInt()));
        }
        if (needsReload(stack, stats)) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.gun.overheated").withStyle(ChatFormatting.RED));
        }
        int chargeMax = GunAttunement.chargeMax(stack);
        if (chargeMax > 0) {
            int charge = Math.min(GunAttunement.charge(stack), chargeMax);
            tooltip.add(Component.translatable(charge >= chargeMax ? "tooltip.essentialcraft5.gun.overload_ready" : "tooltip.essentialcraft5.gun.overload_charge",
                    charge, chargeMax).withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        Boolean shift = DistExecutor.unsafeCallWhenOn(Dist.CLIENT, () -> GunsClient::hasShiftDown);
        if (Boolean.TRUE.equals(shift)) {
            statLines(stack, stats, tooltip);
        } else {
            tooltip.add(usage("tooltip.essentialcraft5.gun.shift"));
        }
        tooltip.add(usage("tooltip.essentialcraft5.gun.use." + type.id()));
    }

    // 原作的 9 行改成如实写：射击间隔是实际的刻数、「击退」其实是后坐、装填后的 3 秒冷却写出来
    private void statLines(ItemStack stack, GunStats stats, List<Component> tooltip) {
        // 同调每阶的增伤在池里（属性栏没有伤害这一行），这里写乘过以后的数，括号注明同调那份
        double attuned = com.flameforge.essentialcraft5.item.attunement.GearStatSheet.get(stack, com.flameforge.essentialcraft5.item.attunement.GearStat.DAMAGE);
        if (attuned > 0D) {
            tooltip.add(stat("tooltip.essentialcraft5.gun.damage_attuned", number((float) (stats.damage() * (1D + attuned))),
                    com.flameforge.essentialcraft5.item.attunement.AttunementStageLines.percent(attuned)));
        } else {
            tooltip.add(stat("tooltip.essentialcraft5.gun.damage", number(stats.damage())));
        }
        tooltip.add(stat("tooltip.essentialcraft5.gun.mru_per_shot", GunAttunement.mruPerShot(stack, type, stats)));
        tooltip.add(stat("tooltip.essentialcraft5.gun.durability", stats.durabilityInt()));
        tooltip.add(stat("tooltip.essentialcraft5.gun.magazine", stats.magazine()));
        if (type.automatic()) {
            tooltip.add(stat("tooltip.essentialcraft5.gun.reload", number(stats.reloadTicks() / 20F)));
            tooltip.add(stat("tooltip.essentialcraft5.gun.interval", type.autoInterval()));
            if (type.spinUpTicks() > 0) {
                tooltip.add(stat("tooltip.essentialcraft5.gun.spin_up", number(type.spinUpTicks() / 20F)));
            }
        } else {
            tooltip.add(stat("tooltip.essentialcraft5.gun.reload_cooldown", number(stats.reloadTicks() / 20F),
                    number(GunAttunement.reloadCooldown(stack) / 20F)));
            tooltip.add(stat("tooltip.essentialcraft5.gun.interval", stats.cooldownTicks()));
        }
        if (type.hasRecoil()) {
            tooltip.add(stat("tooltip.essentialcraft5.gun.recoil", number(stats.recoil())));
        }
        tooltip.add(stat("tooltip.essentialcraft5.gun.spread", number(stats.spread())));
        if (stats.zoom() > 0F) {
            tooltip.add(stat("tooltip.essentialcraft5.gun.zoom", number(stats.zoom())));
        }
    }

    private static Component line(String key, Object... args) {
        return Component.translatable(key, args).withStyle(ChatFormatting.GRAY);
    }

    private static Component stat(String key, Object... args) {
        return Component.translatable(key, args).withStyle(ChatFormatting.DARK_AQUA);
    }

    private static Component materialName(String id) {
        return GunMaterials.body(id).map(body -> itemName(body.item(), id)).orElse(Component.literal(id));
    }

    private static Component itemName(ResourceLocation item, String fallback) {
        return ForgeRegistries.ITEMS.containsKey(item) ? ForgeRegistries.ITEMS.getValue(item).getDescription() : Component.literal(fallback);
    }

    public static Component balanceName(int balance) {
        String key = switch (balance) {
            case 1 -> "chaos";
            case 2 -> "frozen";
            case 3 -> "magic";
            case 4 -> "shade";
            default -> "neutral";
        };
        return Component.translatable("gui.essentialcraft5.matrix_type." + key);
    }

    public static String number(float value) {
        String text = String.format(Locale.ROOT, "%.1f", value);
        return text.endsWith(".0") ? text.substring(0, text.length() - 2) : text;
    }

    @Override
    public net.minecraft.network.chat.Component getName(ItemStack stack) {
        return com.flameforge.essentialcraft5.item.attunement.AttunementLook.name(stack, super.getName(stack));
    }
}
