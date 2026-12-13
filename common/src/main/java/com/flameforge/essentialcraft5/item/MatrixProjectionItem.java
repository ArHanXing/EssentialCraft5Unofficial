package com.flameforge.essentialcraft5.item;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.blockentity.PlayerPentacleBlockEntity;
import com.flameforge.essentialcraft5.data.StackData;
import com.flameforge.essentialcraft5.gun.GunMaterials;
import com.flameforge.essentialcraft5.matrix.MatrixRank;
import com.flameforge.essentialcraft5.matrix.MatrixResonance;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.UUID;

// 原作最后 50 刻每刻重给 2000 刻的失明，用完还要瞎约 100 秒；这里只在第 50 刻给一次、补足到同一时刻结束，省掉 50 个同步包。
// 存主人名字：原作只存 UUID，tooltip 按 UUID 反查名字，1.20.1 客户端查不到不在线的玩家。
public class MatrixProjectionItem extends Item {

    private static final String TAG_OWNER = "owner";

    public static final ResourceLocation GUIDE_SHADE_ATTUNE = EssentialCraft5.id("guide/shade/attune");
    public static final String GUIDE_SHADE_CRITERION = "attuned";
    private static final String TAG_OWNER_NAME = "ownerName";

    /** 举着的时长（原作 getMaxItemUseDuration） */
    public static final int USE_DURATION = 200;
    /** 每隔多少刻响一次传送门音效（按剩余刻数取模，同原作） */
    private static final int SOUND_INTERVAL = 40;
    /** 剩余刻数等于它时给反胃（原作 count == 100，反胃 200 刻） */
    public static final int NAUSEA_AT = 100;
    private static final int NAUSEA_TICKS = 200;
    /** 剩余刻数等于它时给失明（原作 count ≤ 50 时每刻给 2000 刻） */
    public static final int BLINDNESS_AT = 50;
    /** 原作最后一次（剩 1 刻时）给的 2000 刻在第 BLINDNESS_AT 刻看是 2000 + 49 刻 */
    private static final int BLINDNESS_TICKS = 2000 + BLINDNESS_AT - 1;
    /** 用完后几种负面效果的时长（原作 760 刻） */
    public static final int AFTERMATH_TICKS = 760;

    private final int matrixType;

    public MatrixProjectionItem(Properties properties, int matrixType) {
        super(properties);
        this.matrixType = matrixType;
    }

    public int getMatrixType() {
        return matrixType;
    }

    @Nullable
    public static UUID getOwner(ItemStack stack) {
        CompoundTag tag = StackData.peekOrNull(stack);
        return tag != null && tag.hasUUID(TAG_OWNER) ? tag.getUUID(TAG_OWNER) : null;
    }

    public static void setOwner(ItemStack stack, Player player) {
        StackData.edit(stack, tag -> {
            tag.putUUID(TAG_OWNER, player.getUUID());
            tag.putString(TAG_OWNER_NAME, player.getGameProfile().getName());
        });
    }

    public static boolean isOwner(ItemStack stack, Player player) {
        return player.getUUID().equals(getOwner(stack));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        UUID owner = getOwner(stack);
        if (owner == null) {
            if (player.isShiftKeyDown()) {
                return InteractionResultHolder.pass(stack);
            }
            if (!level.isClientSide) {
                setOwner(stack, player);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        if (owner.equals(player.getUUID())) {
            player.startUsingItem(hand);
            return InteractionResultHolder.consume(stack);
        }
        if (!level.isClientSide) {
            player.displayClientMessage(Component.translatable("message.essentialcraft5.matrix_projection.not_owner")
                    .withStyle(ChatFormatting.RED), true);
        }
        return InteractionResultHolder.fail(stack);
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BLOCK;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        return USE_DURATION;
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int remainingUseDuration) {
        if (level.isClientSide) {
            return;
        }
        if (remainingUseDuration % SOUND_INTERVAL == 0) {
            playSound(level, user, SoundEvents.PORTAL_TRAVEL, 2F);
            playSound(level, user, SoundEvents.PORTAL_TRIGGER, 2F);
        }
        if (remainingUseDuration == NAUSEA_AT) {
            user.addEffect(effect(MobEffects.CONFUSION, NAUSEA_TICKS, 0));
        }
        if (remainingUseDuration == BLINDNESS_AT) {
            user.addEffect(effect(MobEffects.BLINDNESS, BLINDNESS_TICKS, 0));
        }
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
        if (!(user instanceof Player player) || !isOwner(stack, player)) {
            return stack;
        }
        // 原作音调 0.01，1.20 客户端把音调夹到 0.5~2
        playSound(level, player, SoundEvents.PORTAL_TRIGGER, 0.5F);
        if (!level.isClientSide) {
            player.addEffect(effect(MobEffects.WITHER, AFTERMATH_TICKS, 0));
            player.addEffect(effect(MobEffects.WEAKNESS, AFTERMATH_TICKS, 4));
            player.addEffect(effect(MobEffects.MOVEMENT_SLOWDOWN, AFTERMATH_TICKS, 4));
            player.addEffect(effect(MobEffects.DIG_SLOWDOWN, AFTERMATH_TICKS, 4));
            player.addEffect(effect(MobEffects.HUNGER, AFTERMATH_TICKS, 0));
            IPlayerData data = PlayerDataEvents.get(player);
            if (data != null) {
                data.setMatrixType(matrixType);
            }
            player.sendSystemMessage(Component.translatable("message.essentialcraft5.matrix_projection.used")
                    .withStyle(ChatFormatting.AQUA));
            if (matrixType == MatrixResonance.SHADE && data != null && MatrixRank.enabled()
                    && data.getMatrixRank() < MatrixResonance.SHADE_RANK) {
                player.sendSystemMessage(Component.translatable("message.essentialcraft5.matrix_projection.shade_locked",
                        MatrixRank.rankName(MatrixResonance.SHADE_RANK)).withStyle(ChatFormatting.GRAY));
            }
            if (player instanceof ServerPlayer serverPlayer) {
                CriteriaTriggers.CONSUME_ITEM.trigger(serverPlayer, stack);
                if (matrixType == MatrixResonance.SHADE) {
                    PlayerPentacleBlockEntity.award(serverPlayer, GUIDE_SHADE_ATTUNE, GUIDE_SHADE_CRITERION);
                }
            }
        }
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        return stack;
    }

    private static void playSound(Level level, LivingEntity user, SoundEvent sound, float pitch) {
        if (!level.isClientSide) {
            level.playSound(null, user.getX(), user.getY(), user.getZ(), sound, SoundSource.PLAYERS, 0.3F, pitch);
        }
    }

    private static MobEffectInstance effect(Holder<MobEffect> effect, int ticks, int amplifier) {
        return new MobEffectInstance(effect, ticks, amplifier, true, true);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        CompoundTag tag = StackData.peekOrNull(stack);
        if (tag != null && tag.contains(TAG_OWNER_NAME, Tag.TAG_STRING)) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.matrix_projection.owner",
                            Component.literal(tag.getString(TAG_OWNER_NAME)).withStyle(ChatFormatting.GOLD))
                    .withStyle(ChatFormatting.DARK_GRAY));
            tooltip.add(Component.translatable("tooltip.essentialcraft5.matrix_projection.use").withStyle(ChatFormatting.GRAY));
        } else if (getOwner(stack) == null) {
            tooltip.add(Component.translatable("tooltip.essentialcraft5.matrix_projection.bind").withStyle(ChatFormatting.GRAY));
        }
        // 四种有色投影也是枪的透镜：写上装进透镜格的命中效果（效果见 gun/LensEffects）
        GunMaterials.lensByItem(stack).ifPresent(lens -> tooltip.add(
                Component.translatable("tooltip.essentialcraft5.matrix_projection.lens." + lens.id()).withStyle(ChatFormatting.DARK_PURPLE)));
    }
}
