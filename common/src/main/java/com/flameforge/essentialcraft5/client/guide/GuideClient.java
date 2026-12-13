package com.flameforge.essentialcraft5.client.guide;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.registry.ECGuide;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

// GuideEvents、GuideLookup、GuideReloadListener 都自带订阅注解，不用在别处接线
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class GuideClient {

    public static final String KEY_CATEGORY = "key.categories." + EssentialCraft5.MODID;

    // 默认不绑定：原作研究书用 R，可整合包里 R 常有换弹、配方查看等好几个绑定，换哪个键都难保不撞
    // 日常查阅靠界面里按住 Ctrl 和手持手册潜行右键，都不占按键；冲突上下文用 UNIVERSAL，界面里也能用
    public static final KeyMapping LOOKUP = new KeyMapping("key.essentialcraft5.guide_lookup", KeyConflictContext.UNIVERSAL,
            InputConstants.UNKNOWN, KEY_CATEGORY);

    private static final double REACH = 4.5D;

    private GuideClient() {
    }

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(LOOKUP);
    }

    @SubscribeEvent
    public static void registerTooltips(RegisterClientTooltipComponentFactoriesEvent event) {
        event.register(GuideLookup.Hint.class, GuideLookup.HintRenderer::new);
    }

    public static void openBook() {
        GuideScreenOpener.open(null);
    }

    // 潜行右键方块时原版跳过方块自己的右键、直接走物品的使用，所以对着机器也能查
    public static void useBook(boolean sneaking) {
        Minecraft minecraft = Minecraft.getInstance();
        if (sneaking && minecraft.player != null && minecraft.level != null) {
            lookupInWorld(minecraft);
        } else {
            openBook();
        }
    }

    @Nullable
    public static Component lookupKeyName() {
        return LOOKUP.isUnbound() ? null : LOOKUP.getTranslatedKeyMessage();
    }

    public static boolean lookup(ItemStack stack, @Nullable Screen parent) {
        Minecraft minecraft = Minecraft.getInstance();
        if (stack.isEmpty()) {
            return false;
        }
        GuideView view = GuideView.current();
        GuideView.Target target = view.find(stack.getItem());
        GuideView.EntryView entry = target == null ? null : view.entries.get(target.entryKey());
        if (entry == null) {
            return false;
        }
        ResourceLocation locked = view.lockedBy(entry);
        if (locked != null) {
            if (minecraft.player != null) {
                minecraft.player.displayClientMessage(view.lockHint(entry, locked).copy().withStyle(ChatFormatting.GRAY), true);
            }
            return true;
        }
        GuideScreenOpener.openAt(parent, target.entryKey(), target.block());
        return true;
    }

    static boolean hasBook(LocalPlayer player) {
        for (ItemStack stack : player.getInventory().items) {
            if (stack.is(ECGuide.RESEARCH_BOOK.get())) {
                return true;
            }
        }
        for (ItemStack stack : player.getInventory().offhand) {
            if (stack.is(ECGuide.RESEARCH_BOOK.get())) {
                return true;
            }
        }
        return false;
    }

    static boolean holdsBook(LocalPlayer player) {
        return player.getMainHandItem().is(ECGuide.RESEARCH_BOOK.get()) || player.getOffhandItem().is(ECGuide.RESEARCH_BOOK.get());
    }

    // 同原作 PlayerTickHandler.client_manageBook
    static void lookupInWorld(Minecraft minecraft) {
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.level == null || !holdsBook(player)) {
            return;
        }
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getViewVector(1F).scale(REACH));

        double blockDistance = Double.MAX_VALUE;
        ItemStack blockStack = ItemStack.EMPTY;
        HitResult hit = minecraft.hitResult;
        if (hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK) {
            BlockState state = minecraft.level.getBlockState(blockHit.getBlockPos());
            // 用「选取方块」拿到的物品：多格方块（射线塔上半格）也能对上正确的物品
            blockStack = state.getCloneItemStack(blockHit, minecraft.level, blockHit.getBlockPos(), player);
            blockDistance = eye.distanceToSqr(hit.getLocation());
        }

        // 地上的物品实体不参与准星判定，自己沿视线找；比方块近才算
        ItemStack itemStack = ItemStack.EMPTY;
        double itemDistance = Double.MAX_VALUE;
        AABB area = player.getBoundingBox().expandTowards(end.subtract(eye)).inflate(1D);
        for (ItemEntity item : minecraft.level.getEntitiesOfClass(ItemEntity.class, area)) {
            Optional<Vec3> clip = item.getBoundingBox().inflate(0.25D).clip(eye, end);
            if (clip.isPresent()) {
                double distance = eye.distanceToSqr(clip.get());
                if (distance < itemDistance) {
                    itemDistance = distance;
                    itemStack = item.getItem();
                }
            }
        }

        if (!itemStack.isEmpty() && itemDistance < blockDistance && lookup(itemStack, null)) {
            return;
        }
        if (!blockStack.isEmpty() && lookup(blockStack, null)) {
            return;
        }
        if (!itemStack.isEmpty() || !blockStack.isEmpty()) {
            ItemStack shown = !itemStack.isEmpty() && itemDistance < blockDistance ? itemStack : blockStack.isEmpty() ? itemStack : blockStack;
            player.displayClientMessage(Component.translatable("guide.essentialcraft5.lookup.none", shown.getHoverName())
                    .withStyle(ChatFormatting.GRAY), true);
            return;
        }
        GuideScreenOpener.openQuick(null);
    }
}
