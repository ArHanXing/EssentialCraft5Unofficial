package com.flameforge.essentialcraft5.dev;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.IPlayerData;
import com.flameforge.essentialcraft5.blockentity.EnrichmentControllerBlockEntity;
import com.flameforge.essentialcraft5.blockentity.EnrichmentControllerBlockEntity.CollapseValues;
import com.flameforge.essentialcraft5.blockentity.EnrichmentStateCheckerBlockEntity;
import com.flameforge.essentialcraft5.entity.HoloDecoyEntity;
import com.flameforge.essentialcraft5.entity.MRUPresenceEntity;
import com.flameforge.essentialcraft5.entity.OrbitalStrikeEntity;
import com.flameforge.essentialcraft5.entity.WindMageEntity;
import com.flameforge.essentialcraft5.entity.WindMageSummons;
import com.flameforge.essentialcraft5.gun.LensEffects;
import com.flameforge.essentialcraft5.item.EmberInlayItem;
import com.flameforge.essentialcraft5.item.MRUStaffItem;
import com.flameforge.essentialcraft5.item.ember.EmberKind;
import com.flameforge.essentialcraft5.player.PlayerDataEvents;
import com.flameforge.essentialcraft5.player.WindWishes;
import com.flameforge.essentialcraft5.registry.ECEffects;
import com.flameforge.essentialcraft5.registry.ECEmberForge;
import com.flameforge.essentialcraft5.registry.ECEnrichment;
import com.flameforge.essentialcraft5.registry.ECHoloDecoy;
import com.flameforge.essentialcraft5.registry.ECHoloWeapons;
import com.flameforge.essentialcraft5.registry.ECMaterials;
import com.flameforge.essentialcraft5.registry.ECPentacle;
import com.flameforge.essentialcraft5.registry.ECVoid;
import com.flameforge.essentialcraft5.registry.ECWind;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntFunction;

// 怪物要难度不是和平：开拍时调成简单，拍完由 DevShowroom 调回和平。
// 坍缩只把维度名单换成主世界，不动「当成海纳尔」的测试开关：那个会让辐射、天灾也把主世界当海纳尔。
public final class DevShowroomTrials {

    private DevShowroomTrials() {
    }

    static final int SCENE_SLOTS = 9;
    // 开拍约 6 秒拍坍缩前、约 8 秒开状态检测器，20 秒后才拍坍缩后
    static final int COLLAPSE_SECONDS = 20;

    // 只在服务端线程读写
    private static final List<Entity> SPAWNED = new ArrayList<>();
    @Nullable
    private static BlockPos chamberChecker;
    @Nullable
    private static Husk lockTarget;
    private static int cloudTicks;

    static void build(ServerLevel level, ServerPlayer player, IntFunction<BlockPos> sceneBase, int firstIndex) {
        buildWishScene(sceneBase.apply(firstIndex));
        buildMageScene(sceneBase.apply(firstIndex + 1));
        buildCollapseScene(level, sceneBase.apply(firstIndex + 2));
        buildLensScene(sceneBase.apply(firstIndex + 3));
        buildBisectedScene(sceneBase.apply(firstIndex + 4));
        buildOrbitalScene(sceneBase.apply(firstIndex + 5));
        buildDecoyScene(sceneBase.apply(firstIndex + 6));
        buildDeflectScene(sceneBase.apply(firstIndex + 7));
        buildEffectsHudScene(sceneBase.apply(firstIndex + 8));
        buildScreens();
    }

    static void clientFinish(Minecraft mc) {
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        if (mc.screen != null) {
            mc.setScreen(null);
        }
    }

    static void finish(ServerPlayer player) {
        discardSpawned();
        EnrichmentControllerBlockEntity.Config.setCollapseTestOverride(null);
        hold(player, ItemStack.EMPTY);
    }

    private static void scene(String name, @Nullable Consumer<ServerPlayer> prepare, Vec3 eye, Vec3 target, int delay,
                              @Nullable Consumer<Minecraft> client) {
        DevShowroom.scenes.add(new DevShowroom.SceneShot(name, prepare, eye, target, delay, client, null));
    }

    private static Vec3 at(BlockPos base, double dx, double dy, double dz) {
        return DevShowroom.at(base, dx, dy, dz);
    }

    private static void easy(ServerPlayer player) {
        MinecraftServer server = player.getServer();
        if (server != null && server.getWorldData().getDifficulty() != Difficulty.EASY) {
            server.setDifficulty(Difficulty.EASY, true);
        }
    }

    private static void hold(ServerPlayer player, ItemStack stack) {
        player.getInventory().setItem(player.getInventory().selected, stack);
    }

    private static void discardSpawned() {
        for (Entity entity : SPAWNED) {
            if (!entity.isRemoved()) {
                entity.discard();
            }
        }
        SPAWNED.clear();
        lockTarget = null;
    }

    // 用尸壳不用僵尸：白天不着火
    private static Husk husk(ServerLevel level, Vec3 at, float yaw) {
        Husk husk = EntityType.HUSK.create(level);
        if (husk == null) {
            throw new IllegalStateException("生成不了尸壳");
        }
        husk.moveTo(at.x, at.y, at.z, yaw, 0F);
        husk.setYHeadRot(yaw);
        husk.setYBodyRot(yaw);
        husk.setNoAi(true);
        level.addFreshEntity(husk);
        SPAWNED.add(husk);
        return husk;
    }

    // NoAI 的不会自己转头
    private static void face(Mob mob, Vec3 target) {
        double dx = target.x - mob.getX();
        double dz = target.z - mob.getZ();
        float yaw = (float) (Math.atan2(dz, dx) * 180D / Math.PI) - 90F;
        mob.setYRot(yaw);
        mob.setYHeadRot(yaw);
        mob.setYBodyRot(yaw);
    }

    @Nullable
    private static IPlayerData data(ServerPlayer player) {
        return PlayerDataEvents.get(player);
    }

    private static void buildWishScene(BlockPos base) {
        Consumer<ServerPlayer> ask = p -> {
            easy(p);
            discardSpawned();
            IPlayerData data = data(p);
            if (data == null) {
                EssentialCraft5.LOGGER.warn("[showroom] 展示玩家没有玩家数据");
                return;
            }
            data.setWindbound(true);
            data.setWindWish(new net.minecraft.nbt.CompoundTag(), true);
            WindWishes.AskResult result = WindWishes.ask(p);
            EssentialCraft5.LOGGER.info("[showroom] 问风要心愿：{}", result);
        };
        scene("trials_wish_chat", ask, at(base, 0.5, 2.6, 6), at(base, 0.5, 4, -10), DevShowroom.FIRST_SCENE_WAIT, mc -> mc.options.hideGui = false);
    }

    private static void buildMageScene(BlockPos base) {
        Consumer<ServerPlayer> summon = p -> {
            easy(p);
            discardSpawned();
            List<BlockPos> points = List.of(base.offset(0, 0, -6), base.offset(-3, 0, -5), base.offset(3, 0, -5));
            List<WindMageEntity> mages = WindMageSummons.spawn(p, new WindMageSummons.Plan(p.level().dimension(), points));
            if (mages.isEmpty()) {
                EssentialCraft5.LOGGER.warn("[showroom] 召不出风法师");
            }
            Vec3 camera = at(base, 0.5, 1.6, 4);
            for (WindMageEntity mage : mages) {
                mage.setNoAi(true);
                mage.setTarget(null);
                face(mage, camera);
                SPAWNED.add(mage);
            }
        };
        scene("trials_wind_horn_mages", summon, at(base, 0.5, 2.4, 4), at(base, 0.5, 1.4, -6), 40, null);
    }

    // 南墙中间 3 × 3 用虚空玻璃：凑够 8 块虚空级方块，也当窗户
    private static void buildCollapseScene(ServerLevel level, BlockPos base) {
        BlockPos min = base.offset(-2, 0, -8);
        BlockPos max = base.offset(2, 2, -4);
        Block stone = ECMaterials.FORTIFIED_STONE.get();
        for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
            boolean shell = pos.getX() == min.getX() || pos.getX() == max.getX() || pos.getY() == min.getY() || pos.getY() == max.getY()
                    || pos.getZ() == min.getZ() || pos.getZ() == max.getZ();
            if (shell) {
                level.setBlockAndUpdate(pos, stone.defaultBlockState());
            }
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = 0; dy <= 2; dy++) {
                level.setBlockAndUpdate(new BlockPos(base.getX() + dx, min.getY() + dy, max.getZ()), ECVoid.VOID_GLASS.get().defaultBlockState());
            }
        }
        BlockPos controller = new BlockPos(base.getX(), min.getY() + 1, min.getZ());
        level.setBlockAndUpdate(controller, ECEnrichment.EC_CONTROLLER.get().defaultBlockState());
        level.setBlockAndUpdate(new BlockPos(min.getX(), min.getY() + 1, base.getZ() - 6), ECEnrichment.EC_HOLDING_CHAMBER.get().defaultBlockState());
        level.setBlockAndUpdate(new BlockPos(max.getX(), min.getY() + 1, base.getZ() - 6), ECPentacle.EC_BALANCER.get().defaultBlockState());
        BlockPos checker = new BlockPos(base.getX(), min.getY(), base.getZ() - 6);
        level.setBlockAndUpdate(checker, ECEnrichment.EC_STATE_CHECKER.get().defaultBlockState());
        chamberChecker = checker;
        Vec3 center = Vec3.atCenterOf(new BlockPos(base.getX(), min.getY() + 1, base.getZ() - 6));

        Consumer<ServerPlayer> start = p -> {
            discardSpawned();
            EnrichmentControllerBlockEntity.Config.setCollapseTestOverride(new CollapseValues(true, 100_000, COLLAPSE_SECONDS, 3, 8,
                    List.of(p.level().dimension().location().toString()), MRUPresenceEntity.MAX_MRU, 0.5D, 1.5D));
            if (!(p.level().getBlockEntity(controller) instanceof EnrichmentControllerBlockEntity ec)) {
                EssentialCraft5.LOGGER.warn("[showroom] 富集仓控制器没放上");
                return;
            }
            EssentialCraft5.LOGGER.info("[showroom] 富集仓外壳：{}，虚空级方块 {} 块", ec.checkNow(), ec.voidCasing());
            ec.storage().setMRU(120_000);
            ec.storage().setBalance(0.4F);
            MRUPresenceEntity presence = MRUPresenceEntity.create(p.level(), center.x, center.y, center.z, MRUPresenceEntity.MAX_MRU, 1F, false, true);
            p.level().addFreshEntity(presence);
            SPAWNED.add(presence);
        };
        Vec3 eye = at(base, 0.5, 2.2, 0.5);
        Vec3 look = Vec3.atCenterOf(new BlockPos(base.getX(), min.getY() + 1, base.getZ() - 6));
        scene("trials_collapse_before", start, eye, look, DevShowroom.FIRST_SCENE_WAIT, null);
        // 名字以 02_ 开头会原样当截图名；界面由下一张场景的 client 关掉
        Consumer<ServerPlayer> openChecker = p -> {
            if (chamberChecker != null && p.level().getBlockEntity(chamberChecker) instanceof EnrichmentStateCheckerBlockEntity be) {
                p.openMenu(be, chamberChecker);
            } else {
                EssentialCraft5.LOGGER.warn("[showroom] 找不到状态检测器");
            }
        };
        scene("02_gui_trials_state_checker", openChecker, eye, look, 40, null);
        scene("trials_collapse_after", null, eye, look, (COLLAPSE_SECONDS - 6) * 20, mc -> {
            if (mc.player != null) {
                mc.player.closeContainer();
            }
            mc.setScreen(null);
        });
        BlockPos window = new BlockPos(base.getX(), min.getY() + 1, max.getZ());
        scene("trials_collapse_opened", p -> {
            ServerLevel world = p.serverLevel();
            List<net.minecraft.world.entity.item.ItemEntity> items = world.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    new net.minecraft.world.phys.AABB(net.minecraft.world.phys.Vec3.atLowerCornerOf(min), net.minecraft.world.phys.Vec3.atLowerCornerOf(max.offset(1, 1, 1))), e -> true);
            String state = world.getBlockEntity(controller) instanceof EnrichmentControllerBlockEntity ec
                    ? ec.collapseState() + " 进度 " + ec.collapseProgress() + " MRU " + ec.storage().getMRU() : "没有控制器";
            EssentialCraft5.LOGGER.info("[showroom] 坍缩以后：{}；仓里的掉落物 {}", state, items.stream().map(e -> e.getItem().toString()).toList());
            world.removeBlock(window, false);
        }, eye, look, 20, null);
    }

    // 冻值每刻自己退 2，这里一次给够，拍的时候还冻着
    private static void buildLensScene(BlockPos base) {
        Consumer<ServerPlayer> hits = p -> {
            easy(p);
            discardSpawned();
            ServerLevel level = p.serverLevel();
            Husk corroded = husk(level, at(base, -3, 0, -4), 0F);
            LensEffects.corrode(corroded, p, 6000);
            Husk frozen = husk(level, at(base, -1, 0, -4), 0F);
            frozen.setTicksFrozen(frozen.getTicksRequiredToFreeze() + 2 * (DevShowroom.FIRST_SCENE_WAIT + 60));
            // 冻僵每 2 秒挨一下冻伤，受击时会红一下：设成无敌，只看发抖
            frozen.setInvulnerable(true);
            Husk before = husk(level, at(base, 1, 0, -4), 0F);
            before.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 6000, 1));
            Husk after = husk(level, at(base, 3, 0, -4), 0F);
            after.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 6000, 1));
            MobEffect dispelled = LensEffects.dispelOne(after);
            EssentialCraft5.LOGGER.info("[showroom] 魔力透镜剥掉：{}", dispelled);
        };
        scene("trials_lens_hits", hits, at(base, 0.5, 2.2, 2.5), at(base, 0.5, 1.2, -4), DevShowroom.FIRST_SCENE_WAIT, null);
    }

    // 原版首领拍不出这个画面：凋灵对状态效果免疫，首领模式只走 addEffect、照设计不吃；末影龙过不了探测，所以直接给尸壳加效果
    private static void buildBisectedScene(BlockPos base) {
        Consumer<ServerPlayer> bisect = p -> {
            easy(p);
            discardSpawned();
            Husk bisected = husk(p.serverLevel(), at(base, 0.5, 0, -4), 0F);
            bisected.addEffect(new MobEffectInstance(ECEffects.BISECTED, 6000, 0), p);
        };
        scene("trials_divider_bisected", bisect, at(base, 0.5, 2.2, 2.5), at(base, 0.5, 1.2, -4), DevShowroom.FIRST_SCENE_WAIT, null);
    }

    private static void buildOrbitalScene(BlockPos base) {
        Consumer<ServerPlayer> aimAt = p -> {
            easy(p);
            discardSpawned();
            lockTarget = husk(p.serverLevel(), at(base, 0.5, 0, -10), 0F);
            hold(p, MRUStaffItem.full(ECHoloWeapons.ORBITAL_REMOTE.get()));
        };
        scene("trials_orbital_lock_preview", aimAt, at(base, 0.5, 2.6, 2), at(base, 0.5, 1.1, -10), DevShowroom.FIRST_SCENE_WAIT, null);
        Consumer<ServerPlayer> follow = p -> {
            hold(p, ItemStack.EMPTY);
            Husk target = lockTarget;
            if (target == null || target.isRemoved()) {
                EssentialCraft5.LOGGER.warn("[showroom] 锁定的尸壳没了");
                return;
            }
            OrbitalStrikeEntity strike = OrbitalStrikeEntity.spawn(p.serverLevel(), target.position(), 0F, 1F, 400, p, entity -> false, target);
            if (strike != null) {
                SPAWNED.add(strike);
            }
            target.teleportTo(target.getX() + 3D, target.getY(), target.getZ() + 1D);
        };
        scene("trials_orbital_lock_follow", follow, at(base, 1.5, 7, 9), at(base, 3, 1, -9), 30, null);
    }

    private static void buildDecoyScene(BlockPos base) {
        Consumer<ServerPlayer> decoy = p -> {
            easy(p);
            discardSpawned();
            ServerLevel level = p.serverLevel();
            List<Husk> husks = List.of(husk(level, at(base, -3, 0, -7), 0F), husk(level, at(base, 3.5, 0, -7.5), 0F), husk(level, at(base, 0.5, 0, -10), 0F));
            for (Husk husk : husks) {
                husk.setTarget(p);
            }
            Vec3 spot = at(base, 0.5, 0, -6.5);
            HoloDecoyEntity entity = HoloDecoyEntity.spawn(level, p, spot, new ECHoloDecoy.Config.Values(5000, 600, 6000, 16, 8, 60));
            if (entity == null) {
                EssentialCraft5.LOGGER.warn("[showroom] 全息诱饵没生成出来");
                return;
            }
            entity.setYRot(180F);
            entity.setYHeadRot(180F);
            entity.yBodyRot = 180F;
            entity.activate();
            SPAWNED.add(entity);
            for (Husk husk : husks) {
                face(husk, spot);
                EssentialCraft5.LOGGER.info("[showroom] 尸壳的目标：{}", HoloDecoyEntity.currentTarget(husk));
            }
        };
        scene("trials_holo_decoy", decoy, at(base, 0.5, 2.6, -1), at(base, 0.5, 1.2, -8), DevShowroom.FIRST_SCENE_WAIT, null);
    }

    // 白雾在客户端最后几刻补出来：粒子活不了几刻
    private static void buildDeflectScene(BlockPos base) {
        Consumer<ServerPlayer> arrow = p -> {
            discardSpawned();
            Arrow shot = EntityType.ARROW.create(p.serverLevel());
            if (shot == null) {
                return;
            }
            Vec3 at = at(base, 1.2, 1.4, 0.5);
            shot.moveTo(at.x, at.y, at.z, 90F, 0F);
            shot.setNoGravity(true);
            shot.setDeltaMovement(Vec3.ZERO);
            p.serverLevel().addFreshEntity(shot);
            SPAWNED.add(shot);
            cloudTicks = 0;
        };
        DevShowroom.scenes.add(new DevShowroom.SceneShot("trials_deflect_cloud", arrow, at(base, 0.5, 1.62, 0.5), at(base, 0.5, 1.62, -6),
                DevShowroom.FIRST_SCENE_WAIT, mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT), mc -> {
            if (mc.level != null && mc.player != null && cloudTicks % 2 == 0) {
                Vec3 at = mc.player.position().add(0.7D, 1.2D, 0D);
                for (int i = 0; i < 6; i++) {
                    mc.level.addParticle(ParticleTypes.CLOUD, at.x + (mc.level.random.nextDouble() - 0.5D) * 0.6D, at.y + mc.level.random.nextDouble() * 0.6D,
                            at.z + (mc.level.random.nextDouble() - 0.5D) * 0.6D, 0D, 0.02D, 0D);
                }
            }
            return ++cloudTicks > 10;
        }));
    }

    private static void buildEffectsHudScene(BlockPos base) {
        Consumer<ServerPlayer> effects = p -> {
            discardSpawned();
            applyEffects(p);
            cloudTicks = 0;
        };
        DevShowroom.scenes.add(new DevShowroom.SceneShot("trials_effects_hud", effects, at(base, 0.5, 2.6, 4), at(base, 0.5, 6, -10), 20, mc -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.hideGui = false;
        }, mc -> {
            // 进度弹窗会盖住右上角的效果图标：等它们清掉
            mc.getToasts().clear();
            return ++cloudTicks > 30;
        }));
    }

    // 不冒粒子：自己身上的效果粒子会飘到镜头前
    private static void applyEffects(ServerPlayer player) {
        int ticks = 20 * 60 * 20;
        player.addEffect(new MobEffectInstance(ECEffects.CORROSION, ticks, 0, false, false, true));
        player.addEffect(new MobEffectInstance(ECEffects.ARMOR_SHRED, ticks, 2, false, false, true));
        player.addEffect(new MobEffectInstance(ECEffects.BISECTED, ticks, 0, false, false, true));
        player.addEffect(new MobEffectInstance(ECEffects.ANCHORED, ticks, 0, false, false, true));
    }

    private static ItemStack inlay() {
        return ECEmberForge.EMBER_INLAY.get().create(EmberInlayItem.Pair.of(EmberKind.DIVINE, EmberKind.MAGICAL));
    }

    private static ItemStack inlaidSword() {
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        EmberInlayItem.setInlay(sword, EmberInlayItem.Pair.of(EmberKind.DIVINE, EmberKind.MAGICAL));
        return sword;
    }

    private static void tooltip(String name, Consumer<ServerPlayer> prepare, java.util.function.Supplier<ItemStack> stack) {
        DevShowroom.screens.add(new DevShowroom.ScreenShot(name, prepare, p -> Minecraft.getInstance().execute(() -> {
            Minecraft mc = Minecraft.getInstance();
            mc.getToasts().clear();
            mc.setScreen(new TooltipShot(List.of(stack.get())));
        })));
    }

    private static void buildScreens() {
        tooltip("trials_tablet_tooltip", p -> {
            IPlayerData data = data(p);
            if (data != null) {
                data.setWindPoints(ECWind.Config.tabletPoints());
                data.setWindWishes(3);
            }
        }, () -> new ItemStack(ECWind.WIND_TABLET.get()));
        tooltip("trials_wind_horn_tooltip", p -> { }, () -> new ItemStack(ECWind.WIND_HORN.get()));
        tooltip("trials_inlay_tooltip", p -> { }, DevShowroomTrials::inlay);
        tooltip("trials_inlaid_sword_tooltip", p -> { }, DevShowroomTrials::inlaidSword);
        tooltip("trials_decoy_projector_tooltip", p -> { }, () -> MRUStaffItem.full(ECHoloDecoy.HOLO_DECOY_PROJECTOR.get()));
        DevShowroom.screens.add(new DevShowroom.ScreenShot("trials_inlay_wall", p -> { }, p -> Minecraft.getInstance().execute(() -> {
            Minecraft mc = Minecraft.getInstance();
            mc.getToasts().clear();
            List<ItemStack> all = new ArrayList<>();
            for (EmberInlayItem.Pair pair : EmberInlayItem.craftablePairs()) {
                all.add(ECEmberForge.EMBER_INLAY.get().create(pair));
            }
            mc.setScreen(new ItemWall(all));
        })));
        DevShowroom.screens.add(new DevShowroom.ScreenShot("trials_anvil_inlay", p -> { }, p -> {
            p.openMenu(new SimpleMenuProvider((id, inventory, who) -> new AnvilMenu(id, inventory, ContainerLevelAccess.NULL),
                    Component.translatable("container.repair")));
            if (p.containerMenu instanceof AnvilMenu anvil) {
                anvil.getSlot(0).set(new ItemStack(Items.IRON_SWORD));
                anvil.getSlot(1).set(inlay());
                anvil.createResult();
                anvil.broadcastChanges();
                EssentialCraft5.LOGGER.info("[showroom] 铁砧出口：{}", anvil.getSlot(2).getItem());
            }
        }));
        // 创造模式开背包是创造栏，临时换成生存
        DevShowroom.screens.add(new DevShowroom.ScreenShot("trials_effects_inventory_s3", p -> {
            p.setGameMode(GameType.SURVIVAL);
            applyEffects(p);
        }, p -> Minecraft.getInstance().execute(() -> openInventory(3))));
        DevShowroom.screens.add(new DevShowroom.ScreenShot("trials_effects_inventory_s2", p -> applyEffects(p),
                p -> Minecraft.getInstance().execute(() -> openInventory(2))));
        DevShowroom.screens.add(new DevShowroom.ScreenShot("trials_effects_done", p -> {
            p.setGameMode(GameType.CREATIVE);
            p.removeAllEffects();
        }, p -> Minecraft.getInstance().execute(() -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.options.guiScale().get() != DevShowroom.baseGuiScale()) {
                mc.options.guiScale().set(DevShowroom.baseGuiScale());
                mc.resizeDisplay();
            }
        })));
    }

    private static void openInventory(int scale) {
        Minecraft mc = Minecraft.getInstance();
        mc.getToasts().clear();
        if (mc.options.guiScale().get() != scale) {
            mc.options.guiScale().set(scale);
            mc.resizeDisplay();
        }
        if (mc.player != null) {
            mc.setScreen(new InventoryScreen(mc.player));
        }
    }

    private static final class TooltipShot extends Screen {
        private final List<ItemStack> stacks;

        TooltipShot(List<ItemStack> stacks) {
            super(Component.empty());
            this.stacks = stacks;
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            renderBackground(graphics, mouseX, mouseY, partialTick);
            ItemStack stack = stacks.get(0);
            graphics.renderItem(stack, 16, 16);
            graphics.renderTooltip(font, stack, 30, 30);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }

    private static final class ItemWall extends Screen {
        private final List<ItemStack> stacks;

        ItemWall(List<ItemStack> stacks) {
            super(Component.empty());
            this.stacks = stacks;
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            renderBackground(graphics, mouseX, mouseY, partialTick);
            graphics.pose().pushPose();
            graphics.pose().scale(2F, 2F, 1F);
            for (int i = 0; i < stacks.size(); i++) {
                graphics.renderItem(stacks.get(i), 8 + (i % 7) * 20, 8 + (i / 7) * 22);
            }
            graphics.pose().popPose();
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
