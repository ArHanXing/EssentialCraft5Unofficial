package com.flameforge.essentialcraft5.dev;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.ECCapabilities;
import com.flameforge.essentialcraft5.item.BuilderActions;
import com.flameforge.essentialcraft5.item.BuilderJobs;
import com.flameforge.essentialcraft5.item.BuilderMaterials;
import com.flameforge.essentialcraft5.item.BuilderMix;
import com.flameforge.essentialcraft5.item.BuilderMode;
import com.flameforge.essentialcraft5.item.BuilderModules;
import com.flameforge.essentialcraft5.item.BuilderSalvage;
import com.flameforge.essentialcraft5.item.BuilderSelection;
import com.flameforge.essentialcraft5.item.BuilderShape;
import com.flameforge.essentialcraft5.item.BuilderTier;
import com.flameforge.essentialcraft5.item.MRUStaffItem;
import com.flameforge.essentialcraft5.registry.ECBuilder;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.registries.ForgeRegistries;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

// 正式版 jar 里什么都不做。随身容器取料、排队、被拒退料这些 GameTest 里只能用假容器测的，放到装着背包类模组的真单人游戏里测。
// 测试工具用 setstatic 往 request 写一行，内置服务端下一刻读走（几条用分号隔开）；玩家取在线列表里的第一个。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID)
public final class BuilderFieldTest {

    public static volatile String request = "";
    public static volatile String result = "";

    @Nullable
    private static BoundingBox denyBox;
    @Nullable
    private static ServerPlayer phantom;
    // 0 为没排
    private static int stopCountdown;

    private BuilderFieldTest() {
    }

    @SubscribeEvent
    public static void onBuilderFieldTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || FMLEnvironment.production) {
            return;
        }
        if (stopCountdown > 0 && --stopCountdown == 0 && !event.getServer().getPlayerList().getPlayers().isEmpty()) {
            ServerPlayer first = event.getServer().getPlayerList().getPlayers().get(0);
            EssentialCraft5.LOGGER.info("[魔杖实测] flightdemo 停下 => {}", BuilderJobs.stop(first));
        }
        String line = request;
        if (line == null || line.isBlank()) {
            return;
        }
        request = "";
        MinecraftServer server = event.getServer();
        if (server.getPlayerList().getPlayers().isEmpty()) {
            result = "error 没有玩家";
            return;
        }
        ServerPlayer player = server.getPlayerList().getPlayers().get(0);
        StringBuilder out = new StringBuilder();
        for (String command : line.split(";")) {
            String c = command.trim();
            if (c.isEmpty()) {
                continue;
            }
            String r;
            try {
                r = run(player, c);
            } catch (RuntimeException e) {
                r = "error " + e;
                EssentialCraft5.LOGGER.warn("[魔杖实测] 指令出错：{}", c, e);
            }
            EssentialCraft5.LOGGER.info("[魔杖实测] {} => {}", c, r);
            out.append(out.length() == 0 ? "" : " | ").append(r);
        }
        result = out.toString();
    }

    // 只取消放置、破坏照常放行：探测能过、真放被拒，等于领地只拒放置
    @SubscribeEvent
    public static void onBuilderFieldPlace(BlockEvent.EntityPlaceEvent event) {
        BoundingBox box = denyBox;
        if (box != null && box.isInside(event.getPos())) {
            event.setCanceled(true);
        }
    }

    private static String run(ServerPlayer player, String command) {
        String[] a = command.split(" +");
        switch (a[0].toLowerCase(Locale.ROOT)) {
            case "reset" -> {
                if (phantom != null) {
                    BuilderJobs.stop(phantom);
                    phantom = null;
                }
                BuilderJobs.stop(player);
                ECBuilder.Config.Test.reset();
                ECBuilder.Config.setTestOverrides(null, null, null);
                denyBox = null;
                player.setGameMode(GameType.SURVIVAL);
                player.getInventory().clearContent();
                player.inventoryMenu.broadcastChanges();
                return "reset";
            }
            case "wand" -> {
                BuilderShape shape = BuilderShape.valueOf(a[1].toUpperCase(Locale.ROOT));
                ItemStack wand = MRUStaffItem.full(ECBuilder.MAGICAL_BUILDER_FILL.get());
                BuilderSelection.setStoredBlock(wand, ForgeRegistries.BLOCKS.getKey(Blocks.COBBLESTONE));
                BuilderSelection.setShape(wand, shape);
                if (shape.resizable()) {
                    BuilderSelection.setSize(wand, shape, Integer.parseInt(a[2]), Integer.parseInt(a[3]));
                }
                player.getInventory().selected = 0;
                player.getInventory().setItem(0, wand);
                player.inventoryMenu.broadcastChanges();
                return "wand " + shape;
            }
            case "put" -> {
                int slot = Integer.parseInt(a[1]);
                Item item = item(a[2]);
                player.getInventory().setItem(slot, new ItemStack(item, a.length > 3 ? Integer.parseInt(a[3]) : 1));
                player.inventoryMenu.broadcastChanges();
                return "put " + slot + " " + player.getInventory().getItem(slot);
            }
            case "fill" -> {
                IItemHandler handler = handler(player, Integer.parseInt(a[1]));
                ItemStack rest = ItemHandlerHelper.insertItemStacked(handler, new ItemStack(item(a[2]), Integer.parseInt(a[3])), false);
                player.inventoryMenu.broadcastChanges();
                return "fill 塞进 " + (Integer.parseInt(a[3]) - rest.getCount()) + " 剩 " + rest.getCount();
            }
            case "nest" -> {
                IItemHandler outer = handler(player, Integer.parseInt(a[1]));
                int innerSlot = Integer.parseInt(a[2]);
                ItemStack inner = player.getInventory().getItem(innerSlot);
                ItemStack rest = ItemHandlerHelper.insertItemStacked(outer, inner.copy(), false);
                if (rest.getCount() != inner.getCount()) {
                    player.getInventory().setItem(innerSlot, rest);
                }
                player.inventoryMenu.broadcastChanges();
                return "nest " + (rest.isEmpty() ? "塞进去了" : "没塞进去（处理器拒收）");
            }
            case "bag" -> {
                return "bag " + describe(handler(player, Integer.parseInt(a[1])), true);
            }
            case "count" -> {
                long[] counted = BuilderMaterials.count(player, Items.COBBLESTONE, player.getMainHandItem());
                int loose = 0;
                for (ItemStack stack : player.getInventory().items) {
                    if (stack.is(Items.COBBLESTONE)) {
                        loose += stack.getCount();
                    }
                }
                UUID id = player.getUUID();
                return "count 背包圆石 " + loose + " 魔杖数 " + Arrays.toString(counted) + " 在做 " + BuilderJobs.isRunning(id)
                        + " 快照 " + BuilderJobs.snapshot(id, player.serverLevel().getGameTime()) + " 上一单 " + BuilderJobs.lastResult(id);
            }
            case "blocks" -> {
                BlockPos from = new BlockPos(Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3]));
                BlockPos to = new BlockPos(Integer.parseInt(a[4]), Integer.parseInt(a[5]), Integer.parseInt(a[6]));
                int n = 0;
                for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
                    if (player.level().getBlockState(pos).is(Blocks.COBBLESTONE)) {
                        n++;
                    }
                }
                return "blocks " + n;
            }
            case "start" -> {
                return "start " + BuilderJobs.request(player, InteractionHand.MAIN_HAND, null, a.length > 1 && a[1].equals("confirm"));
            }
            case "undo" -> {
                return "undo " + BuilderJobs.undo(player);
            }
            case "stop" -> {
                return "stop " + BuilderJobs.stop(player);
            }
            case "jobs" -> {
                ECBuilder.Config.Test.maxJobsTotal = number(a[1]);
                return "jobs " + ECBuilder.Config.maxJobsTotal();
            }
            case "rate" -> {
                ECBuilder.Config.setTestOverrides(null, number(a[1]), null);
                return "rate " + ECBuilder.Config.cellsPerTick();
            }
            case "pause" -> {
                ECBuilder.Config.Test.materialPauseSeconds = number(a[1]);
                return "pause " + ECBuilder.Config.materialPauseSeconds();
            }
            case "deny" -> {
                if (a[1].equals("off")) {
                    denyBox = null;
                    return "deny off";
                }
                BlockPos from = new BlockPos(Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3]));
                BlockPos to = new BlockPos(Integer.parseInt(a[4]), Integer.parseInt(a[5]), Integer.parseInt(a[6]));
                denyBox = BoundingBox.fromCorners(from, to);
                return "deny " + denyBox;
            }
            case "phantom" -> {
                if (a[1].equals("off")) {
                    if (phantom != null) {
                        BuilderJobs.stop(phantom);
                        phantom = null;
                    }
                    return "phantom off";
                }
                return "phantom " + startPhantom(player, Integer.parseInt(a[1]), Integer.parseInt(a[2]), Integer.parseInt(a[3]));
            }
            case "kit" -> {
                return "kit " + kit(player, a);
            }
            case "module" -> {
                ItemStack wand = player.getMainHandItem();
                StringBuilder b = new StringBuilder("module");
                for (String name : a[1].split(",")) {
                    ItemStack next = BuilderModules.install(wand, BuilderModules.Kind.valueOf(name.toUpperCase(Locale.ROOT)));
                    b.append(' ').append(name).append(next.isEmpty() ? " 没装上" : " 装上");
                    if (!next.isEmpty()) {
                        wand = next;
                    }
                }
                player.getInventory().setItem(player.getInventory().selected, wand);
                player.inventoryMenu.broadcastChanges();
                return b.toString();
            }
            case "mix" -> {
                List<BuilderMix.Entry> entries = new ArrayList<>();
                for (String part : a[1].split(",")) {
                    String[] kv = part.split("=");
                    Block block = ForgeRegistries.BLOCKS.getValue(ResourceLocation.tryParse(kv[0]));
                    entries.add(new BuilderMix.Entry(block, Integer.parseInt(kv[1])));
                }
                BuilderMix.write(player.getMainHandItem(), entries, 7);
                player.inventoryMenu.broadcastChanges();
                return "mix " + entries.size();
            }
            case "discard" -> {
                List<Item> items = new ArrayList<>();
                for (String id : a[1].split(",")) {
                    items.add(item(id));
                }
                BuilderSalvage.writeDiscard(player.getMainHandItem(), items);
                player.inventoryMenu.broadcastChanges();
                return "discard " + items.size();
            }
            case "mode" -> {
                return "mode " + BuilderActions.setMode(player, InteractionHand.MAIN_HAND,
                        BuilderMode.valueOf(a[1].toUpperCase(Locale.ROOT)).ordinal());
            }
            case "flightdemo" -> {
                return "flightdemo " + flightDemo(player, a);
            }
            case "fly" -> {
                player.getAbilities().mayfly = true;
                player.getAbilities().flying = a.length < 2 || !a[1].equals("off");
                player.onUpdateAbilities();
                return "fly " + player.getAbilities().flying;
            }
            default -> {
                return "error 不认识的指令 " + a[0];
            }
        }
    }

    private static String kit(ServerPlayer player, String[] a) {
        Item item = switch (a[1].toLowerCase(Locale.ROOT)) {
            case "paver" -> ECBuilder.PAVING_WAND.get();
            case "builder", "ascended" -> ECBuilder.MAGICAL_BUILDER_FILL.get();
            default -> throw new IllegalArgumentException("没有这一档 " + a[1]);
        };
        ItemStack wand = new ItemStack(item);
        if (a[1].equalsIgnoreCase("ascended")) {
            wand.getOrCreateTag().putInt(BuilderTier.TAG_TIER, BuilderTier.ASCENDED.level());
        }
        wand.getCapability(ECCapabilities.MRU_ITEM).ifPresent(handler -> handler.setMRU(handler.getMaxMRU()));
        BuilderShape shape = BuilderShape.valueOf(a[2].toUpperCase(Locale.ROOT));
        BuilderSelection.setStoredBlock(wand, ResourceLocation.tryParse(a[5]));
        BuilderSelection.setShape(wand, shape);
        if (shape.resizable()) {
            BuilderSelection.setSize(wand, shape, Integer.parseInt(a[3]), Integer.parseInt(a[4]));
        }
        int slot = a.length > 6 ? Integer.parseInt(a[6]) : 0;
        player.getInventory().selected = slot;
        player.getInventory().setItem(slot, wand);
        player.inventoryMenu.broadcastChanges();
        return BuilderTier.of(wand) + " " + shape + " 格 " + slot;
    }

    private static String flightDemo(ServerPlayer player, String[] a) {
        String scene = a.length > 1 ? a[1].toLowerCase(Locale.ROOT) : "plane";
        if (scene.equals("undo")) {
            return "undo " + BuilderJobs.undo(player);
        }
        player.setGameMode(GameType.CREATIVE);
        BuilderJobs.stop(player);
        switch (scene) {
            case "plane", "stop" -> run(player, "kit builder plane 9 9 minecraft:stone_bricks");
            case "wall" -> run(player, "kit builder wall 7 5 minecraft:oak_planks");
            case "mix" -> {
                run(player, "kit ascended plane 9 9 minecraft:stone_bricks");
                run(player, "module mix");
                run(player, "mix minecraft:stone_bricks=2,minecraft:mossy_stone_bricks=1,minecraft:cracked_stone_bricks=1");
            }
            default -> throw new IllegalArgumentException("没有这一段 " + scene);
        }
        String started = run(player, "start");
        if (scene.equals("stop")) {
            stopCountdown = a.length > 2 ? Math.max(1, Integer.parseInt(a[2])) : 20;
        }
        return scene + " " + started;
    }

    // 替身挂一个没有网络通道的连接、不进世界，同 GameTest 的做法
    private static BuilderJobs.StartResult startPhantom(ServerPlayer player, int dx, int dz, int side) {
        ServerLevel level = player.serverLevel();
        ServerPlayer stand = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "ec5-field-phantom"));
        new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), stand);
        // 替身从不走刻，onGround 一直是 false，脚下锚点取 floor(y) − 1；
        // 不抬一格就铺进地面那层，全是占着的格子，一下做完、占不住名额
        stand.moveTo(player.getX() + dx, player.getY() + 1, player.getZ() + dz, 0F, 90F);
        ItemStack wand = MRUStaffItem.full(ECBuilder.MAGICAL_BUILDER_FILL.get());
        BuilderSelection.setStoredBlock(wand, ForgeRegistries.BLOCKS.getKey(Blocks.COBBLESTONE));
        BuilderSelection.setShape(wand, BuilderShape.PLANE);
        BuilderSelection.setSize(wand, BuilderShape.PLANE, side, side);
        stand.setItemInHand(InteractionHand.MAIN_HAND, wand);
        for (int i = 1; i < 36 && i * 64 <= side * side + 64; i++) {
            stand.getInventory().items.set(i, new ItemStack(Items.COBBLESTONE, 64));
        }
        phantom = stand;
        return BuilderJobs.start(stand, InteractionHand.MAIN_HAND);
    }

    private static IItemHandler handler(ServerPlayer player, int slot) {
        ItemStack stack = player.getInventory().getItem(slot);
        return stack.getCapability(ForgeCapabilities.ITEM_HANDLER).resolve()
                .orElseThrow(() -> new IllegalStateException("第 " + slot + " 格不是容器物品：" + stack));
    }

    private static String describe(IItemHandler handler, boolean deeper) {
        StringBuilder b = new StringBuilder("格数 ").append(handler.getSlots());
        for (int i = 0; i < handler.getSlots(); i++) {
            ItemStack stack = handler.getStackInSlot(i);
            if (stack.isEmpty()) {
                continue;
            }
            b.append(' ').append(i).append(':').append(ForgeRegistries.ITEMS.getKey(stack.getItem())).append('x').append(stack.getCount());
            if (stack.hasTag() && !stack.is(Items.COBBLESTONE)) {
                b.append("(带NBT)");
            }
            if (deeper) {
                stack.getCapability(ForgeCapabilities.ITEM_HANDLER).ifPresent(inner -> b.append(" [").append(describe(inner, false)).append(']'));
            }
        }
        return b.toString();
    }

    private static Item item(String id) {
        Item item = ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(id));
        if (item == null || item == Items.AIR) {
            throw new IllegalArgumentException("没有这种物品 " + id);
        }
        return item;
    }

    @Nullable
    private static Integer number(String text) {
        return text.equals("off") ? null : Integer.valueOf(text);
    }
}
