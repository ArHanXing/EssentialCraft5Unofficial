package com.flameforge.essentialcraft5.dev;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.item.ember.ForgedSwordData;
import com.flameforge.essentialcraft5.item.CapturedSoulItem;
import com.flameforge.essentialcraft5.api.ItemFilters;
import com.flameforge.essentialcraft5.block.FancyMaterial;
import com.flameforge.essentialcraft5.block.FancyPattern;
import com.flameforge.essentialcraft5.block.MagicalDisplayBlock;
import com.flameforge.essentialcraft5.block.MimicBlock;
import com.flameforge.essentialcraft5.block.RedstoneTransmitterBlock;
import com.flameforge.essentialcraft5.blockentity.LeyCondenserBlockEntity;
import com.flameforge.essentialcraft5.blockentity.LeyProjectorBlockEntity;
import com.flameforge.essentialcraft5.blockentity.MRUBlockEntity;
import com.flameforge.essentialcraft5.blockentity.WeaponMakerBlockEntity;
import com.flameforge.essentialcraft5.client.GunsClient;
import com.flameforge.essentialcraft5.client.boss.BossFxClient;
import com.flameforge.essentialcraft5.client.hoanna.HoannaPortalOverlay;
import com.flameforge.essentialcraft5.client.hoanna.RadiationOverlay;
import com.flameforge.essentialcraft5.client.render.BeamEffects;
import com.flameforge.essentialcraft5.client.render.MatrixHitEffects;
import com.flameforge.essentialcraft5.gun.GunParts;
import com.flameforge.essentialcraft5.gun.GunStats;
import com.flameforge.essentialcraft5.gun.GunType;
import com.flameforge.essentialcraft5.gun.RayShot;
import com.flameforge.essentialcraft5.item.GunItem;
import com.flameforge.essentialcraft5.registry.ECCreativeTabs;
import com.flameforge.essentialcraft5.registry.ECDecorations;
import com.flameforge.essentialcraft5.registry.ECDigger;
import com.flameforge.essentialcraft5.registry.ECGuns;
import com.flameforge.essentialcraft5.registry.ECLeyProjector;
import com.flameforge.essentialcraft5.blockentity.MagicalChestBlockEntity;
import com.flameforge.essentialcraft5.blockentity.MagicalDisplayBlockEntity;
import com.flameforge.essentialcraft5.blockentity.MagicalMirrorBlockEntity;
import com.flameforge.essentialcraft5.blockentity.MimicBlockEntity;
import com.flameforge.essentialcraft5.blockentity.NaturalFurnaceBlockEntity;
import com.flameforge.essentialcraft5.client.guide.GuideClient;
import com.flameforge.essentialcraft5.client.guide.GuideClientConfig;
import com.flameforge.essentialcraft5.client.guide.GuideIndexCheck;
import com.flameforge.essentialcraft5.client.guide.GuideScreen;
import com.flameforge.essentialcraft5.client.guide.GuideScreenOpener;
import com.flameforge.essentialcraft5.entity.MRUPresenceEntity;
import com.flameforge.essentialcraft5.item.ElementalCrystalItem;
import com.flameforge.essentialcraft5.registry.ECBlocks;
import com.flameforge.essentialcraft5.registry.ECCrafter;
import com.flameforge.essentialcraft5.registry.ECCrystal;
import com.flameforge.essentialcraft5.registry.ECGear;
import com.flameforge.essentialcraft5.registry.ECGuide;
import com.flameforge.essentialcraft5.registry.ECItems;
import com.flameforge.essentialcraft5.registry.ECLogistics;
import com.flameforge.essentialcraft5.registry.ECMirror;
import com.flameforge.essentialcraft5.registry.ECPentacle;
import com.flameforge.essentialcraft5.registry.ECReactor;
import com.flameforge.essentialcraft5.registry.ECRedstoneTools;
import com.flameforge.essentialcraft5.registry.ECStorage;
import com.flameforge.essentialcraft5.registry.ECTesla;
import com.flameforge.essentialcraft5.registry.ECWind;
import com.flameforge.essentialcraft5.structure.StructurePattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Rotations;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.apache.commons.io.FileUtils;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;

// 只在 -Dessentialcraft5.showroom=true（-PecShowroom）时生效。全程不发按键、不动鼠标，窗口被挡住也照常跑（已关失焦暂停）。
// 新方块和机器自动进方块排和界面；成形结构、链接、实体互动这类摆出来才看得到的，在 buildScenes 加场景。
@EventBusSubscriber(modid = EssentialCraft5.MODID, value = Dist.CLIENT)
public final class DevShowroom {

    private static final boolean ENABLED = Boolean.getBoolean("essentialcraft5.showroom");
    private static final boolean GUIDE_ONLY = Boolean.getBoolean("essentialcraft5.showroom.guideOnly");
    static final boolean HOANNA_ONLY = Boolean.getBoolean("essentialcraft5.showroom.hoannaOnly");
    static final boolean VOID_ONLY = Boolean.getBoolean("essentialcraft5.showroom.voidOnly");
    static final boolean DEMON_ONLY = Boolean.getBoolean("essentialcraft5.showroom.demonOnly");
    static final boolean HOLOGRAM_ONLY = Boolean.getBoolean("essentialcraft5.showroom.hologramOnly");
    static final boolean CONDENSER_ONLY = Boolean.getBoolean("essentialcraft5.showroom.condenserOnly");
    static final boolean SEAL_ONLY = Boolean.getBoolean("essentialcraft5.showroom.sealOnly");
    static final boolean TRIALS_ONLY = Boolean.getBoolean("essentialcraft5.showroom.trialsOnly");
    static final boolean MODULES_ONLY = Boolean.getBoolean("essentialcraft5.showroom.modulesOnly");
    static final boolean BATCH11_ONLY = Boolean.getBoolean("essentialcraft5.showroom.batch11Only");
    static final boolean BATCH12_ONLY = Boolean.getBoolean("essentialcraft5.showroom.batch12Only");
    static final boolean BATCH13A_ONLY = Boolean.getBoolean("essentialcraft5.showroom.batch13aOnly");
    static final boolean GEAR_ONLY = Boolean.getBoolean("essentialcraft5.showroom.gearOnly");
    static final boolean BUILDER_ONLY = Boolean.getBoolean("essentialcraft5.showroom.builderOnly");
    static final boolean BATCH13B_ONLY = Boolean.getBoolean("essentialcraft5.showroom.batch13bOnly");
    static final boolean BATCH13C_ONLY = Boolean.getBoolean("essentialcraft5.showroom.batch13cOnly");
    static final boolean BATCH13D_ONLY = Boolean.getBoolean("essentialcraft5.showroom.batch13dOnly");
    static final boolean BATCH13E_ONLY = Boolean.getBoolean("essentialcraft5.showroom.batch13eOnly");
    static final boolean QUOTE_ONLY = Boolean.getBoolean("essentialcraft5.showroom.quoteOnly");
    static final boolean STRUCT_ONLY = Boolean.getBoolean("essentialcraft5.showroom.structOnly");
    // 这里不能引用 JEI 的类，没装 JEI 时这个类照样要加载；超时没等到就照常退出
    public static final boolean JEI_ONLY = Boolean.getBoolean("essentialcraft5.showroom.jeiOnly");
    // 换界面缩放重跑版式检查时用；拟态方块和滤镜那几张照拍
    static final boolean SKIP_SCENES = Boolean.getBoolean("essentialcraft5.showroom.skipScenes");
    // 2 分钟：JEI 没加载、插件出错时不至于一直挂着
    private static final int JEI_TIMEOUT = 2400;
    private static volatile boolean jeiFinished;
    private static final String SAVE = "ec5_showroom";
    private static final int PER_ROW = 6;
    private static final int SPACING_X = 3;
    private static final int SPACING_Z = 10;
    // 方块排的镜头朝南拍不到这里，场景的镜头朝北，背后空无一物
    private static final int SCENE_Z = -40;
    // 镜头离场景 6~10 格，隔开 24 格隔壁场景就出不了画面
    private static final int SCENE_SPACING = 24;
    /** 刚传送过去的第一张场景图要等区块发过来、建好网格 */
    static final int FIRST_SCENE_WAIT = 120;
    // 固定刻数不够用：服务端落后几秒时传送和发区块都跟着晚，会拍成空天。超时照拍，打一行警告
    static final int READY_TIMEOUT = 600;

    private enum Stage { WAIT_TITLE, WAIT_WORLD, ROW, ROW_SHOT, SCENE, SCENE_SHOT, SCREEN, SCREEN_OPEN, SCREEN_SHOT, GUIDE, GUIDE_SHOT, JEI, DONE }

    private record GuideStep(@Nullable String shot, Consumer<Minecraft> action, int delay) { }

    // guideScale：-1 跟游戏、0 自动、1 开发入口（只看版式）；走 setShowroomGuideScale，不写配置
    private record GuideRound(String name, int guideScale) { }

    /** 三轮：427×240（跟游戏 3 倍）、640×360（自动应挑出 2 倍）、1280×720（1 倍只看版式） */
    private static final List<GuideRound> GUIDE_ROUNDS = List.of(new GuideRound("v427", -1), new GuideRound("v640", 0),
            new GuideRound("v1280", 1));
    /** 开场 / 收场关键帧、换倍数锚定在这一轮拍（手册自动挑出的默认档） */
    private static final String GUIDE_KEY_ROUND = "v640";
    /** 开场关键帧（开场时间轴毫秒，见 GuideIntro 的分镜：汇聚、法阵描线、五芒星、成形、展开、劈四角、卡角、光幕、显影、就绪、结束） */
    private static final int[] GUIDE_INTRO_FRAMES = {200, 450, 620, 760, 900, 1000, 1100, 1250, 1400, 1520, 1800};
    /** 查阅短开场关键帧（开场时间轴毫秒，短开场从 800 起） */
    private static final int[] GUIDE_QUICK_FRAMES = {820, 900, 1000, 1100};
    /** 收场关键帧（收场毫秒：封存、合卷、收线火花、光线收拢、法阵缩进光点、光粒散开） */
    private static final int[] GUIDE_CLOSE_FRAMES = {120, 260, 420, 520, 620, 700, 800, 900, 960};
    private static String guideRound = GUIDE_ROUNDS.get(0).name();

    // 每张先恢复默认（藏 HUD、关强制开镜）再跑 client，要 HUD、第一人称手持、开镜的在 client 里改回来；同一场景拍几张时后面几张 prepare 传 null。
    // eye 为 null 时由 prepare 算好位置再调 aim（有的要等区块加载完才知道地面多高）；05_、02_、b12_ 开头的原样当截图名，其余加 04_scene_。
    record SceneShot(String name, @Nullable Consumer<ServerPlayer> prepare, @Nullable Vec3 eye, @Nullable Vec3 target, int delay,
                     @Nullable Consumer<Minecraft> client, @Nullable Predicate<Minecraft> ready) {
        SceneShot(String name, @Nullable Consumer<ServerPlayer> prepare, @Nullable Vec3 eye, @Nullable Vec3 target, int delay) {
            this(name, prepare, eye, target, delay, null, null);
        }

        SceneShot(String name, @Nullable Consumer<ServerPlayer> prepare, @Nullable Vec3 eye, @Nullable Vec3 target, int delay,
                  @Nullable Consumer<Minecraft> client) {
            this(name, prepare, eye, target, delay, client, null);
        }
    }

    record ScreenShot(String name, Consumer<ServerPlayer> prepare, Consumer<ServerPlayer> open) { }

    /** 「打勾」那几张用的流程进度：每轮开头撤掉、拍打勾之前再发，每轮都从没打勾开始（打勾电弧每轮都拍得到） */
    private static final List<String> GUIDE_PROGRESS = List.of("main/root", "guide/elemental_gem", "guide/absorber_parts", "main/soul_stone", "guide/first_kill");

    private static Stage stage = Stage.WAIT_TITLE;
    private static int timer;
    // setup 在服务端线程排队执行，要找取景点、预生成区块，得好几秒；
    // 客户端不等它的话，前几张场景的传送还没执行就拍了，scenes 也可能还在往里加
    private static volatile boolean setupDone;
    private static BlockPos origin;
    private static int rows;
    private static int rowIndex;
    static final List<SceneShot> scenes = new ArrayList<>();
    private static int sceneIndex;
    static final List<ScreenShot> screens = new ArrayList<>();
    private static int machineScreens;
    private static int screenIndex;
    private static final List<GuideStep> guideSteps = new ArrayList<>();
    private static int guideIndex;
    private static int guideShots;

    private DevShowroom() {
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!ENABLED) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        MinecraftServer server = mc.getSingleplayerServer();
        timer++;
        switch (stage) {
            case WAIT_TITLE -> {
                // 全新的 run/ 第一次启动先出无障碍设置的欢迎页（options.txt 还没有 onboardAccessibility:false），关掉它进标题界面
                if (mc.getOverlay() == null && mc.screen instanceof AccessibilityOnboardingScreen onboarding) {
                    onboarding.onClose();
                }
                // 等 Forge 的加载遮罩消失、停在标题界面 1 秒后再建世界
                if (mc.getOverlay() == null && mc.screen instanceof TitleScreen && timer > 20) {
                    prepareClient(mc);
                    createWorld(mc);
                    next(Stage.WAIT_WORLD);
                }
            }
            case WAIT_WORLD -> {
                if (mc.level != null && mc.player != null && server != null && mc.screen == null && timer > 40) {
                    // 启动时窗口还是默认的 854×480，那时设的缩放被夹到 2；窗口换好尺寸以后再设一次才是真的 3 倍
                    if (mc.options.guiScale().get() != baseGuiScale()) {
                        mc.options.guiScale().set(baseGuiScale());
                        mc.resizeDisplay();
                    }
                    server.execute(() -> {
                        try {
                            setup(server);
                        } finally {
                            setupDone = true;
                        }
                    });
                    next(GUIDE_ONLY ? Stage.GUIDE : JEI_ONLY ? Stage.JEI : Stage.ROW);
                }
            }
            case JEI -> {
                if (jeiFinished || timer > JEI_TIMEOUT) {
                    if (!jeiFinished) {
                        EssentialCraft5.LOGGER.warn("[showroom] 等了 {} 刻 JEI 那边还没拍完（没挂 JEI，或插件出错），退出", JEI_TIMEOUT);
                    }
                    next(Stage.DONE);
                }
            }
            case ROW -> {
                if (timer > 20 && setupDone) {
                    // 界面检查只看开着界面的那些图，方块排不拍
                    if (rowIndex >= rows || GuiAudit.ENABLED) {
                        next(Stage.SCENE);
                    } else {
                        int row = rowIndex;
                        server.execute(() -> lookAtRow(server, row));
                        next(Stage.ROW_SHOT);
                    }
                }
            }
            case ROW_SHOT -> {
                if (timer > 40) {
                    shot(mc, String.format("01_row_%02d", rowIndex));
                    rowIndex++;
                    next(Stage.ROW);
                }
            }
            case SCENE -> {
                // 拟态方块和五个滤镜同一个机位，几秒就拍完，不拍场景时也留着
                while (SKIP_SCENES && sceneIndex < scenes.size()
                        && !scenes.get(sceneIndex).name().startsWith("mimic") && !scenes.get(sceneIndex).name().startsWith("filter_")) {
                    sceneIndex++;
                }
                if (sceneIndex >= scenes.size()) {
                    mc.options.hideGui = false;
                    GunsClient.showroomForceScope = false;
                    DevShowroomHologram.clientFinish(mc);
                    DevShowroomCondenser.clientFinish();
                    DevShowroomTrials.clientFinish(mc);
                    DevShowroomModules.clientFinish(mc);
                    DevShowroomBatch13b.clientFinish(mc);
                    DevShowroomBatch13c.clientFinish(mc);
                    DevShowroomBatch13d.clientFinish(mc);
                    DevShowroomBatch13e.clientFinish(mc);
                    if (BUILDER_ONLY) {
                        DevShowroomBuilder.clientFinish(mc);
                    }
                    server.execute(() -> finishScenes(server));
                    next(Stage.SCREEN);
                } else if (timer > 5) {
                    mc.options.hideGui = true;
                    GunsClient.showroomForceScope = false;
                    SceneShot scene = scenes.get(sceneIndex);
                    if (scene.client() != null) {
                        scene.client().accept(mc);
                    }
                    server.execute(() -> {
                        ServerPlayer player = player(server);
                        if (scene.prepare() != null) {
                            scene.prepare().accept(player);
                        }
                        if (scene.eye() != null && scene.target() != null) {
                            aim(player, scene.eye(), scene.target());
                        }
                    });
                    next(Stage.SCENE_SHOT);
                }
            }
            case SCENE_SHOT -> {
                SceneShot scene = scenes.get(sceneIndex);
                if (!mc.options.hideGui) {
                    // 开着 HUD 拍的场景：等的这些刻里每刻清掉右上角的提示（新配方、进度、教程），prepare 里换装备、开试炼时弹出来的也清得掉。
                    // 截图取的是上一帧，所以要在拍之前的刻里就清
                    mc.getToasts().clear();
                }
                if (timer > scene.delay() && sceneReady(mc, scene)) {
                    shot(mc, scene.name().startsWith("05_") || scene.name().startsWith("02_") || scene.name().startsWith("b12_")
                            || scene.name().startsWith("b13a_") || scene.name().startsWith("b13b_") || scene.name().startsWith("b13c_")
                            ? scene.name() : "04_scene_" + scene.name());
                    sceneIndex++;
                    next(Stage.SCENE);
                }
            }
            case SCREEN -> {
                if (screenIndex >= screens.size()) {
                    restoreCreativeTab();
                    next(Stage.GUIDE);
                } else if (timer > 10) {
                    ScreenShot screen = screens.get(screenIndex);
                    server.execute(() -> screen.prepare().accept(player(server)));
                    next(Stage.SCREEN_OPEN);
                }
            }
            case SCREEN_OPEN -> {
                if (timer > 5) {
                    ScreenShot screen = screens.get(screenIndex);
                    server.execute(() -> screen.open().accept(player(server)));
                    next(Stage.SCREEN_SHOT);
                }
            }
            case SCREEN_SHOT -> {
                if (timer > 30) {
                    String screenName = screens.get(screenIndex).name();
                    shot(mc, screenName.startsWith("b12_") || screenName.startsWith("b13a_") || screenName.startsWith("b13b_")
                            || screenName.startsWith("b13c_") ? screenName
                            : "02_gui_" + screenName);
                    if (mc.player != null) {
                        mc.player.closeContainer();
                    }
                    screenIndex++;
                    next(Stage.SCREEN);
                }
            }
            case GUIDE -> {
                if (guideSteps.isEmpty()) {
                    buildGuideSteps(server);
                }
                if (guideIndex >= guideSteps.size()) {
                    next(Stage.DONE);
                } else if (timer > 2) {
                    guideSteps.get(guideIndex).action().accept(mc);
                    next(Stage.GUIDE_SHOT);
                }
            }
            case GUIDE_SHOT -> {
                GuideStep step = guideSteps.get(guideIndex);
                if (timer > step.delay()) {
                    if (step.shot() != null) {
                        shot(mc, step.shot().startsWith("03_") ? step.shot()
                                : step.shot().startsWith("b12_") ? "b12_guide_" + guideRound + "_" + step.shot().substring(4)
                                : step.shot().startsWith("b13a_") ? "b13a_guide_" + guideRound + "_" + step.shot().substring(5)
                                : step.shot().startsWith("b13b_") ? "b13b_guide_" + guideRound + "_" + step.shot().substring(5)
                                : step.shot().startsWith("b13c_") ? "b13c_guide_" + guideRound + "_" + step.shot().substring(5)
                                : "03_guide_" + guideRound + "_" + step.shot());
                        guideShots++;
                    }
                    guideIndex++;
                    next(Stage.GUIDE);
                }
            }
            case DONE -> {
                if (timer > 10) {
                    EssentialCraft5.LOGGER.info("[showroom] 完成：{} 排方块，{} 张场景图，{} 个界面（其中机器 {} 个），{} 张手册，退出",
                            rows, sceneIndex, screens.size(), machineScreens, guideShots);
                    mc.stop();
                }
            }
        }
    }

    public static boolean jeiStageReady() {
        return ENABLED && JEI_ONLY && stage == Stage.JEI && timer > 20 && setupDone;
    }

    public static void jeiFinished() {
        jeiFinished = true;
    }

    public static void shotNamed(Minecraft mc, String name) {
        shot(mc, name);
    }

    private static void next(Stage nextStage) {
        stage = nextStage;
        timer = 0;
    }

    // 它抛异常也照拍，不让展示厅在客户端刻里崩掉
    private static boolean sceneReady(Minecraft mc, SceneShot scene) {
        // 1.20.5 起换维度后的「加载地形中」要等脚下那段区块编译完才关，服务端忙的时候能挂好几秒
        if (mc.screen instanceof ReceivingLevelScreen && timer <= scene.delay() + READY_TIMEOUT) {
            return false;
        }
        if (scene.ready() == null) {
            return true;
        }
        boolean ready;
        try {
            ready = scene.ready().test(mc);
        } catch (RuntimeException e) {
            EssentialCraft5.LOGGER.warn("[showroom] {} 的 ready 出错，照拍", scene.name(), e);
            return true;
        }
        if (ready) {
            EssentialCraft5.LOGGER.info("[showroom] {} 等了 {} 刻（最少 {}）", scene.name(), timer, scene.delay());
            return true;
        }
        if (timer > scene.delay() + READY_TIMEOUT) {
            EssentialCraft5.LOGGER.warn("[showroom] {} 等了 {} 刻还没准备好（{}），照拍", scene.name(), timer, scene.ready());
            return true;
        }
        return false;
    }

    private static ServerPlayer player(MinecraftServer server) {
        return server.getPlayerList().getPlayers().get(0);
    }

    private static void prepareClient(Minecraft mc) {
        mc.options.pauseOnLostFocus = false;
        mc.options.guiScale().set(baseGuiScale());
        // 窗口默认 1280×720；-PecShowroomWindow=1920x1080 这类换成别的尺寸（拍大窗口下的提示框用）
        GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), Integer.getInteger("essentialcraft5.showroom.width", 1280),
                Integer.getInteger("essentialcraft5.showroom.height", 720));
        mc.resizeDisplay();
    }

    // 4 倍要窗口至少 1280×960，配 -PecShowroomWindow=1920x1080
    static int baseGuiScale() {
        return Integer.getInteger("essentialcraft5.showroom.guiScale", 3);
    }

    private static void createWorld(Minecraft mc) {
        File saveDir = new File(new File(mc.gameDirectory, "saves"), SAVE);
        try {
            FileUtils.deleteDirectory(saveDir);
        } catch (IOException e) {
            EssentialCraft5.LOGGER.warn("[showroom] 删不掉旧存档 {}", saveDir, e);
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings(SAVE, GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                rules, WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(SAVE, settings, new WorldOptions(0L, false, false),
                access -> access.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT)
                        .value().createWorldDimensions(), mc.screen);
    }

    private static void setup(MinecraftServer server) {
        ServerLevel level = server.overworld();
        ServerPlayer player = server.getPlayerList().getPlayers().get(0);
        level.setDayTime(6000);
        origin = player.blockPosition().offset(-(PER_ROW - 1) * SPACING_X / 2, 0, 6);
        if (JEI_ONLY) {
            // JEI 的配方界面盖满屏幕，不用摆场地
            return;
        }
        if (HOANNA_ONLY) {
            DevShowroomHoanna.build(level, player, DevShowroom::sceneBase, 11);
            fillHotbar(player);
            EssentialCraft5.LOGGER.info("[showroom] 只拍海纳尔：{} 张场景图，{} 个界面", scenes.size(), screens.size());
            return;
        }
        if (VOID_ONLY) {
            DevShowroomVoid.build(level, player, DevShowroom::sceneBase, 0, true);
            fillHotbar(player);
            EssentialCraft5.LOGGER.info("[showroom] 只拍 6b：{} 张场景图，{} 个界面", scenes.size(), screens.size());
            return;
        }
        if (DEMON_ONLY) {
            DevShowroomDemon.build(level, player, DevShowroom::sceneBase, 0, true);
            fillHotbar(player);
            EssentialCraft5.LOGGER.info("[showroom] 只拍第七批：{} 张场景图，{} 个界面", scenes.size(), screens.size());
            return;
        }
        if (HOLOGRAM_ONLY) {
            DevShowroomHologram.build(level, player, DevShowroom::sceneBase, 0);
            fillHotbar(player);
            EssentialCraft5.LOGGER.info("[showroom] 只拍第八批：{} 张场景图，{} 个界面", scenes.size(), screens.size());
            return;
        }
        if (CONDENSER_ONLY) {
            DevShowroomCondenser.build(level, player, DevShowroom::sceneBase, 0);
            fillHotbar(player);
            EssentialCraft5.LOGGER.info("[showroom] 只拍第九批：{} 张场景图，{} 个界面", scenes.size(), screens.size());
            return;
        }
        if (SEAL_ONLY) {
            DevShowroomSeal.build(level, player, DevShowroom::sceneBase, 0);
            fillHotbar(player);
            EssentialCraft5.LOGGER.info("[showroom] 只拍第十批 10a：{} 张场景图，{} 个界面", scenes.size(), screens.size());
            return;
        }
        if (TRIALS_ONLY) {
            DevShowroomTrials.build(level, player, DevShowroom::sceneBase, 0);
            fillHotbar(player);
            EssentialCraft5.LOGGER.info("[showroom] 只拍第十批 10b：{} 张场景图，{} 个界面", scenes.size(), screens.size());
            return;
        }
        if (MODULES_ONLY) {
            DevShowroomModules.build(level, player, DevShowroom::sceneBase, 0);
            fillHotbar(player);
            EssentialCraft5.LOGGER.info("[showroom] 只拍第十批 10c：{} 张场景图，{} 个界面", scenes.size(), screens.size());
            return;
        }
        if (BATCH11_ONLY) {
            DevShowroomBatch11.build(level, player, DevShowroom::sceneBase, 0, true);
            fillHotbar(player);
            EssentialCraft5.LOGGER.info("[showroom] 只拍第十一批：{} 张场景图，{} 个界面", scenes.size(), screens.size());
            return;
        }
        if (BATCH12_ONLY) {
            DevShowroomBatch12.build(level, player, DevShowroom::sceneBase, 0);
            fillHotbar(player);
            EssentialCraft5.LOGGER.info("[showroom] 只拍第十二批：{} 张场景图，{} 个界面", scenes.size(), screens.size());
            return;
        }
        if (BUILDER_ONLY) {
            DevShowroomBuilder.build(level, player, DevShowroom::sceneBase, 0);
            EssentialCraft5.LOGGER.info("[showroom] 只拍创世神之杖：{} 张场景图", scenes.size());
            return;
        }
        if (GEAR_ONLY) {
            DevShowroomGear.build(player);
            fillHotbar(player);
            EssentialCraft5.LOGGER.info("[showroom] 只拍成长加强：{} 个界面", screens.size());
            return;
        }
        if (BATCH13A_ONLY) {
            DevShowroomBatch13a.build(level, player, DevShowroom::sceneBase, 0);
            fillHotbar(player);
            EssentialCraft5.LOGGER.info("[showroom] 只拍第十三批 13a：{} 张场景图，{} 个界面", scenes.size(), screens.size());
            return;
        }
        if (BATCH13B_ONLY) {
            DevShowroomBatch13b.build(level, player, DevShowroom::sceneBase, 0);
            fillHotbar(player);
            EssentialCraft5.LOGGER.info("[showroom] 只拍第十三批 13b：{} 张场景图，{} 个界面", scenes.size(), screens.size());
            return;
        }
        if (BATCH13C_ONLY) {
            DevShowroomBatch13c.build(level, player, DevShowroom::sceneBase, 0);
            fillHotbar(player);
            EssentialCraft5.LOGGER.info("[showroom] 只拍第十三批 13c：{} 张场景图，{} 个界面", scenes.size(), screens.size());
            return;
        }
        if (BATCH13D_ONLY) {
            DevShowroomBatch13d.build(level, player, DevShowroom::sceneBase, 0);
            fillHotbar(player);
            EssentialCraft5.LOGGER.info("[showroom] 只拍第十三批 13d：{} 张场景图，{} 个界面", scenes.size(), screens.size());
            return;
        }
        if (BATCH13E_ONLY) {
            DevShowroomBatch13e.build(level, player, DevShowroom::sceneBase, 0);
            fillHotbar(player);
            EssentialCraft5.LOGGER.info("[showroom] 只拍第十三批 13e：{} 张场景图，{} 个界面", scenes.size(), screens.size());
            return;
        }

        // 装饰页的方块不进方块排，否则多拍约 25 张，花纹用场景拍；海纳尔之门摆在排里没有框，玩家站进去 4 秒后会被传走。
        // 无尽 MRU / ESPE 源每秒给 8 格内的机器补满，排里离得近的几台界面截图会变成满的，两个源另在场景里拍
        List<String> skipped = List.of("hoanna_portal", "infinite_mru_source", "infinite_espe_source");
        List<ECBlocks.Entry> entries = ECBlocks.entries().stream()
                .filter(entry -> !entry.spec().isDecoration() && !skipped.contains(entry.block().getId().getPath())).toList();
        rows = (entries.size() + PER_ROW - 1) / PER_ROW;
        for (int i = 0; i < entries.size(); i++) {
            Block block = entries.get(i).block().get();
            BlockPos pos = origin.offset((i % PER_ROW) * SPACING_X, 0, (i / PER_ROW) * SPACING_Z);
            BlockState state = block.defaultBlockState();
            level.setBlockAndUpdate(pos, state);
            // 走一遍放置逻辑（多格方块会在这里补上另一半）
            block.setPlacedBy(level, pos, state, player, new ItemStack(block));
            // 太阳棱镜要求同层四个方向隔一格有方块（紧挨的 8 格留空），不补支架它第一次检查就自毁
            if (entries.get(i).block().getId().getPath().equals("solar_prism")) {
                for (Direction direction : Direction.Plane.HORIZONTAL) {
                    level.setBlockAndUpdate(pos.relative(direction, 2), Blocks.STONE.defaultBlockState());
                }
            }
            // 自然熔炉放几朵花，排的截图里能看到它烧起来
            if (level.getBlockEntity(pos) instanceof NaturalFurnaceBlockEntity furnace) {
                furnace.getInventory().setStackInSlot(NaturalFurnaceBlockEntity.SLOT_PLANT, new ItemStack(Items.POPPY, 16));
            }
            // 武器工作台：放满一套能组装的材料，界面右上角有预览（02_gui_*_weapon_maker）
            if (level.getBlockEntity(pos) instanceof WeaponMakerBlockEntity maker) {
                maker.fillShowroomDemo();
            }
            // 地脉投影仪：放透镜、开「保留岩石」，到拍界面时输出格里有东西（主人 = 展示玩家，上面 setPlacedBy 记的）
            if (level.getBlockEntity(pos) instanceof LeyProjectorBlockEntity ley) {
                ley.getInventory().setStackInSlot(LeyProjectorBlockEntity.SLOT_LENS, new ItemStack(ECDigger.PALE_GEM.get()));
                ley.toggleKeepRock();
            }
            // 地脉凝聚器：选上钻石，拍界面时是「正在凝聚」（02_gui_ley_condenser）
            if (level.getBlockEntity(pos) instanceof LeyCondenserBlockEntity condenser) {
                condenser.setTarget(LeyCondenserBlockEntity.Target.DIAMOND);
            }
            if (level.getBlockEntity(pos) instanceof MRUBlockEntity be
                    && be.createMenu(0, player.getInventory(), player) != null) {
                be.getMRUStorage().setMRU(be.getMRUStorage().getMaxMRU() / 2);
                BlockPos machine = pos.immutable();
                screens.add(new ScreenShot(entries.get(i).block().getId().getPath(),
                        p -> {
                            p.teleportTo(machine.getX() + 0.5, machine.getY(), machine.getZ() - 1.5);
                            // 拍界面前再充到一半：前面几分钟里用掉 MRU 的机器（投影仪这类）界面上显示的还是「在工作」
                            if (p.serverLevel().getBlockEntity(machine) instanceof MRUBlockEntity machineBe) {
                                machineBe.getMRUStorage().setMRU(machineBe.getMRUStorage().getMaxMRU() / 2);
                            }
                        },
                        p -> {
                            if (p.serverLevel().getBlockEntity(machine) instanceof MRUBlockEntity machineBe) {
                                p.openMenu(machineBe, machine);
                            }
                        }));
            }
        }
        machineScreens = screens.size();
        BlockPos structureRow = origin.offset(0, 0, rows * SPACING_Z);
        buildStructure(level, player, ECWind.RUNE_STRUCTURE, structureRow.offset(2, 1, 0));
        buildStructure(level, player, ECPentacle.TIER_PATTERNS.get(0), structureRow.offset(12, 0, 0));
        rows++;
        // 15000 MRU 的聚集体不会自己消失，摆来看光线渲染
        BlockPos presencePos = origin.offset((PER_ROW - 1) * SPACING_X / 2, 1, rows * SPACING_Z);
        level.addFreshEntity(MRUPresenceEntity.create(level, presencePos.getX() + 0.5D, presencePos.getY() + 0.5D,
                presencePos.getZ() + 0.5D, 15000, 1F, true, true));
        rows++;
        buildScenes(level, player);
        // 第一次进世界应已收到研究手册（ResearchBookGift），下面发物品会覆盖快捷栏，先查一下
        EssentialCraft5.LOGGER.info("[showroom] 进世界时身上有研究手册：{}",
                player.getInventory().contains(new ItemStack(ECGuide.RESEARCH_BOOK.get())));
        fillHotbar(player);
        EssentialCraft5.LOGGER.info("[showroom] 摆了 {} 个方块（{} 排），其中 {} 台有界面；{} 张场景图，{} 个界面",
                entries.size(), rows, machineScreens, scenes.size(), screens.size());
    }

    // 枪的场景换过快捷栏，拍完场景再放回来
    private static void fillHotbar(ServerPlayer player) {
        List<ECItems.Entry> items = ECItems.entries();
        for (int i = 0; i < 9; i++) {
            player.getInventory().setItem(i, i < items.size() ? new ItemStack(items.get(i).item().get()) : ItemStack.EMPTY);
        }
        player.getInventory().selected = 0;
    }

    private static void buildStructure(ServerLevel level, ServerPlayer player, StructurePattern pattern, BlockPos origin) {
        pattern.rules().forEach((offset, rule) -> {
            if (rule.isAir()) {
                return;
            }
            BlockPos pos = StructurePattern.toWorld(origin, offset, Direction.NORTH);
            BlockState state = rule.displayState();
            level.setBlockAndUpdate(pos, state);
            state.getBlock().setPlacedBy(level, pos, state, player, new ItemStack(state.getBlock()));
        });
    }

    private static void lookAtRow(MinecraftServer server, int row) {
        ServerPlayer player = server.getPlayerList().getPlayers().get(0);
        double x = origin.getX() + (PER_ROW - 1) * SPACING_X / 2.0 + 0.5;
        double z = origin.getZ() + row * SPACING_Z - 7.5;
        player.connection.teleport(x, origin.getY() + 2, z, 0F, 15F);
    }

    static BlockPos sceneBase(int index) {
        return origin.offset((index - 3) * SCENE_SPACING, 0, SCENE_Z);
    }

    static Vec3 at(BlockPos base, double dx, double dy, double dz) {
        return new Vec3(base.getX() + dx, base.getY() + dy, base.getZ() + dz);
    }

    /** 服务端：静态的方块在这里摆好（结构有时间成形、区块早点建好网格）；链接、生成实体这类会过期的放进场景的 prepare */
    private static void buildScenes(ServerLevel level, ServerPlayer player) {
        buildMimicScene(level, sceneBase(0));
        buildTransmitterScene(level, sceneBase(1));
        buildDisplayScene(level, sceneBase(2));
        buildMirrorScene(level, player, sceneBase(3));
        buildTeslaScene(level, player, sceneBase(4));
        buildReactorScene(level, player, sceneBase(5));
        buildExtraScreens(level, sceneBase(6));
        buildGunsScene(level, sceneBase(7));
        buildFancyWallScene(level, sceneBase(8));
        buildFancyMimicScene(level, sceneBase(9));
        buildLeyProjectorScene(level, player, sceneBase(10));
        screens.add(new ScreenShot("creative_decorations", p -> { }, p -> Minecraft.getInstance().execute(() ->
                openCreativeTab(Minecraft.getInstance(), ECCreativeTabs.DECORATIONS.get()))));
        // 传送器往返回到主世界才结束；这几组都在主世界，要排在海纳尔部分前面
        DevShowroomVoid.build(level, player, DevShowroom::sceneBase, 11, false);
        DevShowroomDemon.build(level, player, DevShowroom::sceneBase, 11 + DevShowroomVoid.SCENE_SLOTS, false);
        DevShowroomHologram.build(level, player, DevShowroom::sceneBase, 11 + DevShowroomVoid.SCENE_SLOTS + DevShowroomDemon.SCENE_SLOTS);
        DevShowroomCondenser.build(level, player, DevShowroom::sceneBase,
                11 + DevShowroomVoid.SCENE_SLOTS + DevShowroomDemon.SCENE_SLOTS + DevShowroomHologram.SCENE_SLOTS);
        DevShowroomBatch11.build(level, player, DevShowroom::sceneBase,
                11 + DevShowroomVoid.SCENE_SLOTS + DevShowroomDemon.SCENE_SLOTS + DevShowroomHologram.SCENE_SLOTS
                        + DevShowroomCondenser.SCENE_SLOTS, false);
        DevShowroomHoanna.build(level, player, DevShowroom::sceneBase,
                11 + DevShowroomVoid.SCENE_SLOTS + DevShowroomDemon.SCENE_SLOTS + DevShowroomHologram.SCENE_SLOTS
                        + DevShowroomCondenser.SCENE_SLOTS + DevShowroomBatch11.SCENE_SLOTS);
    }

    private static void buildMimicScene(ServerLevel level, BlockPos base) {
        BlockState[] camos = {
                Blocks.GRASS_BLOCK.defaultBlockState(),
                Blocks.GLASS.defaultBlockState(),
                Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST),
                null};
        for (int i = 0; i < camos.length; i++) {
            BlockPos pos = base.offset(i * 2, 0, 0);
            level.setBlockAndUpdate(pos, ECRedstoneTools.MIMIC.get().defaultBlockState());
            BlockState camo = camos[i];
            if (camo == null) {
                continue;
            }
            if (!MimicBlock.acceptsCamo(camo)) {
                EssentialCraft5.LOGGER.warn("[showroom] 拟态方块不接受伪装 {}", camo);
            }
            if (level.getBlockEntity(pos) instanceof MimicBlockEntity mimic) {
                mimic.setCamo(camo);
            } else {
                EssentialCraft5.LOGGER.warn("[showroom] {} 没有拟态方块实体", pos);
            }
            level.setBlockAndUpdate(pos.north(2), camo);
        }
        scenes.add(new SceneShot("mimic", null, at(base, 3.5, 3, 6.5), at(base, 3.5, 0.5, -0.5), FIRST_SCENE_WAIT));
        scenes.add(new SceneShot("mimic_side", null, at(base, 9.5, 2.5, 3.5), at(base, 3.5, 0.5, -0.5), 30));
        for (String filter : List.of("art", "pencil", "desaturate", "phosphor", "flip")) {
            scenes.add(new SceneShot("filter_" + filter, null, at(base, 3.5, 3, 6.5), at(base, 3.5, 0.5, -0.5), 10,
                    mc -> mc.gameRenderer.loadEffect(ResourceLocation.fromNamespaceAndPath(EssentialCraft5.MODID, "shaders/post/" + filter + ".json"))));
        }
        scenes.add(new SceneShot("filter_none", null, at(base, 3.5, 3, 6.5), at(base, 3.5, 0.5, -0.5), 5,
                mc -> mc.gameRenderer.shutdownEffect()));
    }

    private static void buildTransmitterScene(ServerLevel level, BlockPos base) {
        Direction[] facings = Direction.values();
        for (int i = 0; i < facings.length; i++) {
            BlockPos pos = base.offset(i * 2, 1, 0);
            level.setBlockAndUpdate(pos.relative(facings[i]), Blocks.GLASS.defaultBlockState());
            level.setBlockAndUpdate(pos, ECRedstoneTools.REDSTONE_TRANSMITTER.get().defaultBlockState()
                    .setValue(RedstoneTransmitterBlock.FACING, facings[i]));
        }
        scenes.add(new SceneShot("transmitter_south", null, at(base, 5.5, 3.5, 6.5), at(base, 5.5, 1.5, 0.5), 30));
        scenes.add(new SceneShot("transmitter_northeast", null, at(base, 12.5, 5, -5.5), at(base, 5.5, 1.5, 0.5), 30));
    }

    private static void buildDisplayScene(ServerLevel level, BlockPos base) {
        for (int x = -1; x <= 8; x++) {
            for (int y = 0; y <= 2; y++) {
                level.setBlockAndUpdate(base.offset(x, y, -1), Blocks.STONE_BRICKS.defaultBlockState());
            }
        }
        for (int mode = 0; mode < MagicalDisplayBlockEntity.MODES; mode++) {
            placeDisplay(level, base.offset(mode * 3, 1, 0), Direction.SOUTH, enchantedSword(level), mode);
        }
        level.setBlockAndUpdate(base.offset(9, 1, 1), Blocks.STONE_BRICKS.defaultBlockState());
        placeDisplay(level, base.offset(10, 1, 1), Direction.EAST, enchantedSword(level), 1);
        placeDisplay(level, base.offset(3, 0, 2), Direction.UP, new ItemStack(Items.DIAMOND), 0);
        scenes.add(new SceneShot("display", null, at(base, 4.5, 2.2, 6.5), at(base, 4.5, 1.2, 0.5), 30));
        scenes.add(new SceneShot("display_mode1", null, at(base, 3.5, 1.6, 2.4), at(base, 3.5, 1.5, 0.5), 20));
        scenes.add(new SceneShot("display_mode2", null, at(base, 6.5, 1.6, 2.4), at(base, 6.5, 1.5, 0.5), 20));
        scenes.add(new SceneShot("display_side", null, at(base, 12.5, 2.2, 3.5), at(base, 10.5, 1.5, 1.5), 20));
    }

    private static ItemStack enchantedSword(ServerLevel level) {
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        HolderLookup.RegistryLookup<Enchantment> enchantments = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        sword.enchant(enchantments.getOrThrow(Enchantments.SHARPNESS), 5);
        sword.enchant(enchantments.getOrThrow(Enchantments.UNBREAKING), 3);
        return sword;
    }

    private static void placeDisplay(ServerLevel level, BlockPos pos, Direction facing, ItemStack stack, int mode) {
        level.setBlockAndUpdate(pos, ECStorage.MAGICAL_DISPLAY.get().defaultBlockState().setValue(MagicalDisplayBlock.FACING, facing));
        if (level.getBlockEntity(pos) instanceof MagicalDisplayBlockEntity display) {
            display.setDisplayed(stack);
            for (int i = 0; i < mode; i++) {
                display.cycleMode();
            }
        } else {
            EssentialCraft5.LOGGER.warn("[showroom] {} 没有显示屏方块实体", pos);
        }
    }

    // 链接放在 prepare 里，到场才开始送；送一件要 60 刻，第一张在送到一半时拍
    private static void buildMirrorScene(ServerLevel level, ServerPlayer player, BlockPos base) {
        BlockPos source = base;
        BlockPos mirror = base.above();
        BlockPos target = base.east(3);
        level.setBlockAndUpdate(source, Blocks.CHEST.defaultBlockState());
        level.setBlockAndUpdate(target, Blocks.CHEST.defaultBlockState());
        if (level.getBlockEntity(source) instanceof ChestBlockEntity chest) {
            chest.setItem(0, new ItemStack(Items.DIAMOND, 5));
            chest.setItem(1, new ItemStack(Items.IRON_INGOT, 8));
            chest.setItem(2, new ItemStack(Items.APPLE, 4));
            chest.setItem(3, new ItemStack(Items.GOLD_INGOT, 3));
        }
        BlockState state = ECMirror.MAGICAL_MIRROR.get().defaultBlockState();
        level.setBlockAndUpdate(mirror, state);
        state.getBlock().setPlacedBy(level, mirror, state, player, new ItemStack(state.getBlock()));
        Consumer<ServerPlayer> link = p -> {
            if (p.serverLevel().getBlockEntity(mirror) instanceof MagicalMirrorBlockEntity be) {
                be.link(target);
                EssentialCraft5.LOGGER.info("[showroom] 魔力镜链接到 {}，开始送：{}", target, be.tryStartTransfer());
            } else {
                EssentialCraft5.LOGGER.warn("[showroom] {} 没有魔力镜方块实体", mirror);
            }
        };
        scenes.add(new SceneShot("mirror_a", link, at(base, 1.5, 2.8, 5.5), at(base, 1.5, 1.2, 0.5), 30));
        scenes.add(new SceneShot("mirror_b", null, at(base, 1.5, 2.8, 5.5), at(base, 1.5, 1.2, 0.5), 15));
        scenes.add(new SceneShot("mirror_top", null, at(base, 1.5, 5.5, 3.5), at(base, 1.5, 1.2, 0.5), 5));
        // 镜框转向目标以后，从南边看是侧面；站到目标箱子那一侧看镜面
        scenes.add(new SceneShot("mirror_face", null, at(base, 4.5, 2.4, 1.8), at(base, 0.5, 1.4, 0.5), 10));
    }

    // 和平难度会马上删掉怪物，到场时调成简单，拍完调回和平，僵尸随之消失。
    // 僵尸 NoAI、戴钻石头盔不被太阳烧、血量 1000：线圈每 20 刻打 18，拍完之前打不死
    private static void buildTeslaScene(ServerLevel level, ServerPlayer player, BlockPos base) {
        BlockPos coil = base.above(3);
        buildStructure(level, player, ECTesla.COIL_STRUCTURE, coil);
        if (level.getBlockEntity(coil) instanceof MRUBlockEntity be) {
            be.getMRUStorage().setMRU(be.getMRUStorage().getMaxMRU());
        } else {
            EssentialCraft5.LOGGER.warn("[showroom] {} 没有线圈方块实体", coil);
        }
        Consumer<ServerPlayer> spawnZombie = p -> {
            MinecraftServer server = p.getServer();
            if (server != null) {
                server.setDifficulty(Difficulty.EASY, true);
            }
            ServerLevel serverLevel = p.serverLevel();
            Zombie zombie = EntityType.ZOMBIE.create(serverLevel);
            if (zombie == null) {
                EssentialCraft5.LOGGER.warn("[showroom] 生成不了僵尸");
                return;
            }
            zombie.moveTo(base.getX() + 5.5, base.getY(), base.getZ() + 0.5, 90F, 0F);
            zombie.setNoAi(true);
            zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
            AttributeInstance health = zombie.getAttribute(Attributes.MAX_HEALTH);
            if (health != null) {
                health.setBaseValue(1000D);
            }
            zombie.setHealth(1000F);
            serverLevel.addFreshEntity(zombie);
            EssentialCraft5.LOGGER.info("[showroom] 线圈场景放了僵尸，持久：{}", zombie.isPersistenceRequired());
        };
        scenes.add(new SceneShot("tesla_a", spawnZombie, at(base, 3, 4.5, 9.5), at(base, 2.5, 2, 0.5), 45));
        scenes.add(new SceneShot("tesla_b", null, at(base, 3, 4.5, 9.5), at(base, 2.5, 2, 0.5), 8));
        scenes.add(new SceneShot("tesla_close_a", null, at(base, 0.5, 4.2, 3.5), at(base, 0.5, 2.6, 0.5), 20));
        scenes.add(new SceneShot("tesla_close_b", null, at(base, 0.5, 4.2, 3.5), at(base, 0.5, 2.6, 0.5), 25));
        // 基座火花是客户端随机刻抽中才冒（离玩家越近越容易抽中），贴近基座多拍几张
        for (int i = 0; i < 4; i++) {
            scenes.add(new SceneShot("tesla_hardener_" + (char) ('a' + i), null, at(base, 0.5, 2.7, 2.3), at(base, 0.5, 1.8, 0.5), 10));
        }
    }

    // 支架照玩家放置那样按周围算状态（updateFromNeighbourShapes，从下往上），直接放默认状态上层会显示成「底」
    private static void buildReactorScene(ServerLevel level, ServerPlayer player, BlockPos base) {
        BlockPos core = base.above();
        List<BlockPos> supports = new ArrayList<>();
        for (Map.Entry<BlockPos, StructurePattern.Rule> entry : ECReactor.REACTOR_STRUCTURE.rules().entrySet()) {
            StructurePattern.Rule rule = entry.getValue();
            if (rule.isAir()) {
                continue;
            }
            BlockPos pos = StructurePattern.toWorld(core, entry.getKey(), ECReactor.X_AXIS);
            BlockState state = rule.displayState();
            if (state.is(ECReactor.REACTOR_SUPPORT.get())) {
                supports.add(pos);
            } else if (!state.is(ECReactor.REACTOR.get())) {
                level.setBlockAndUpdate(pos, state);
            }
        }
        supports.sort(Comparator.comparingInt(BlockPos::getY));
        for (BlockPos pos : supports) {
            level.setBlockAndUpdate(pos, Block.updateFromNeighbourShapes(ECReactor.REACTOR_SUPPORT.get().defaultBlockState(), level, pos));
        }
        BlockState coreState = ECReactor.REACTOR.get().defaultBlockState();
        level.setBlockAndUpdate(core, coreState);
        coreState.getBlock().setPlacedBy(level, core, coreState, player, new ItemStack(coreState.getBlock()));
        scenes.add(new SceneShot("reactor", null, at(base, 0.5, 3.5, 6.5), at(base, 0.5, 1.5, 0.5), 30));
        scenes.add(new SceneShot("reactor_close", null, at(base, 0.5, 2.6, 3.2), at(base, 0.5, 1.8, 0.5), 20));
    }

    // 魔力箱不继承 MRUBlockEntity，机器界面阶段拍不到；手持的几样是 HeldItemMenu，照玩家右键的路径（ItemStack.use）打开
    private static void buildExtraScreens(ServerLevel level, BlockPos base) {
        BlockPos chestPos = base;
        level.setBlockAndUpdate(chestPos, ECStorage.MAGICAL_CHEST.get().defaultBlockState());
        if (level.getBlockEntity(chestPos) instanceof MagicalChestBlockEntity chest) {
            chest.getInventory().setStackInSlot(0, new ItemStack(Items.DIAMOND, 64));
            chest.getInventory().setStackInSlot(1, enchantedSword(level));
            chest.getInventory().setStackInSlot(9, new ItemStack(Items.IRON_INGOT, 32));
            chest.getInventory().setStackInSlot(53, new ItemStack(Items.GOLDEN_APPLE, 3));
        } else {
            EssentialCraft5.LOGGER.warn("[showroom] {} 没有魔力箱方块实体", chestPos);
        }
        screens.add(new ScreenShot("magical_chest",
                p -> p.teleportTo(chestPos.getX() + 0.5, chestPos.getY(), chestPos.getZ() - 1.5),
                p -> {
                    if (p.serverLevel().getBlockEntity(chestPos) instanceof MagicalChestBlockEntity chest) {
                        p.openMenu(chest, chestPos);
                    }
                }));
        ItemStack whitelist = new ItemStack(ECLogistics.WHITELIST_FILTER.get());
        ItemFilters.setSamples(whitelist, List.of(new ItemStack(Items.DIAMOND), new ItemStack(Items.IRON_INGOT),
                new ItemStack(Items.COBBLESTONE), new ItemStack(Items.WHEAT_SEEDS)));
        screens.add(heldScreen("whitelist_filter", whitelist));
        screens.add(heldScreen("blacklist_filter", new ItemStack(ECLogistics.BLACKLIST_FILTER.get())));
        screens.add(heldScreen("crafting_frame", new ItemStack(ECCrafter.CRAFTING_FRAME.get())));
    }

    private static ScreenShot heldScreen(String name, ItemStack stack) {
        return new ScreenShot(name,
                p -> p.getInventory().setItem(p.getInventory().selected, stack.copy()),
                p -> p.getMainHandItem().use(p.level(), p, InteractionHand.MAIN_HAND));
    }

    private static ItemStack[] showroomGuns() {
        return new ItemStack[] {
                GunItem.create(GunType.PISTOL, GunParts.uniform("mru").withScope("mru").withLens("chaos"), 5000),
                GunItem.create(GunType.RIFLE, new GunParts("pale", "mru", "mithriline", "frozen", "mru"), 5000),
                GunItem.create(GunType.SNIPER, GunParts.uniform("mithriline").withScope("mithriline").withLens("pure"), 5000),
                GunItem.create(GunType.GATLING, GunParts.uniform("mru").withLens("shade"), 5000)};
    }

    // 光束只活 60 刻，所以在那一张的 client 里现生成、10 刻后就拍
    private static void buildGunsScene(ServerLevel level, BlockPos base) {
        ItemStack[] guns = showroomGuns();
        for (int i = 0; i < guns.length; i++) {
            ArmorStand stand = EntityType.ARMOR_STAND.create(level);
            if (stand == null) {
                EssentialCraft5.LOGGER.warn("[showroom] 生成不了盔甲架");
                return;
            }
            stand.moveTo(base.getX() + 0.5 + i * 3, base.getY(), base.getZ() + 0.5, -90F, 0F);
            stand.setYHeadRot(-90F);
            stand.setYBodyRot(-90F);
            stand.setShowArms(true);
            stand.setNoBasePlate(true);
            stand.setRightArmPose(new Rotations(-90F, 0F, 0F));
            stand.setItemSlot(EquipmentSlot.MAINHAND, guns[i]);
            level.addFreshEntity(stand);
            if (guns[i].isEmpty()) {
                EssentialCraft5.LOGGER.warn("[showroom] 第 {} 把枪造不出来（枪没注册？）", i);
            }
        }
        Consumer<Minecraft> beams = mc -> {
            for (int balance = 0; balance < 5; balance++) {
                double y = base.getY() + 0.6 + balance * 0.45;
                BeamEffects.spawn(new Vec3(base.getX() - 3, y, base.getZ() - 1.5), new Vec3(base.getX() + 13, y, base.getZ() - 1.5), balance);
            }
            BeamEffects.spawn(at(base, 1.4, 1.45, 0.9), at(base, 12, 3, -14), 1);
        };
        Consumer<ServerPlayer> hotbar = p -> {
            ItemStack[] held = showroomGuns();
            GunParts.setFired(held[0], 1);
            GunParts.setFired(held[1], 10);
            GunParts.setWear(held[1], 50);
            GunParts.setFired(held[2], 2);
            GunStats.of(held[2]).ifPresent(stats -> GunParts.setWear(held[2], stats.durabilityInt()));
            GunParts.setFired(held[3], 60);
            for (int i = 0; i < held.length; i++) {
                p.getInventory().setItem(i, held[i]);
            }
            p.getInventory().setItem(4, ECGuns.PISTOL.isBound() ? new ItemStack(ECGuns.PISTOL.get()) : ItemStack.EMPTY);
            for (int i = 5; i < 9; i++) {
                p.getInventory().setItem(i, ItemStack.EMPTY);
            }
            p.getInventory().selected = 0;
        };
        Consumer<ServerPlayer> sniperInHand = p -> p.getInventory().setItem(0, showroomGuns()[2]);
        Vec3 eye = at(base, 5, 1.8, 5);
        Vec3 target = at(base, 5, 1.3, 0.5);
        scenes.add(new SceneShot("guns", null, eye, target, FIRST_SCENE_WAIT));
        scenes.add(new SceneShot("guns_beams", null, eye, target, 10, beams));
        scenes.add(new SceneShot("guns_beams_far", null, at(base, 5, 4, 10), at(base, 5, 1.3, -1.5), 5));
        scenes.add(new SceneShot("gun_hand", hotbar, at(base, 5, 2, 4), at(base, 5, 1.4, 0.5), 25, mc -> mc.options.hideGui = false));
        // gun_fire_fp 紧跟 gun_hand：快捷栏第一格一直是手枪，换成新的一把不触发换手动画，拍到的是端平的枪，看得出光束是不是从枪口出来。
        // 枪口朝地面、盔甲架之间，打不到人
        Vec3 fireEye = at(base, 2, 2, 8);
        Vec3 fireTarget = at(base, 2, 0, 1.5);
        Vec3 scopeEye = at(base, 5, 2, 22);
        scenes.add(new SceneShot("gun_fire_fp", p -> fireShowroomGun(p, 0, fireEye, fireTarget), fireEye, fireTarget, 5, mc -> {
            mc.options.hideGui = false;
            BeamEffects.clear();
        }));
        scenes.add(new SceneShot("sniper_scope", sniperInHand, at(base, 5, 2, 22), target, 40, mc -> {
            mc.options.hideGui = false;
            GunsClient.showroomForceScope = true;
            BeamEffects.clear();    // 上一张的手枪光束还没散
        }));
        scenes.add(new SceneShot("sniper_fire_scoped", p -> fireShowroomGun(p, 2, scopeEye, target), scopeEye, target, 5, mc -> {
            mc.options.hideGui = false;
            GunsClient.showroomForceScope = true;
            BeamEffects.clear();
        }));
        // 展示厅只有一个玩家、打不到别的玩家，矩阵受损特效直接在客户端放；电弧寿命 8~10 刻，第 3 刻拍
        scenes.add(new SceneShot("matrix_hit", null, at(base, 6.5, 1.6, 3.2), at(base, 6.5, 1.1, 0.5), 3, mc -> {
            BeamEffects.clear();
            showroomMatrixHit(mc, at(base, 6.5, 0, 0.5));
        }));
        scenes.add(new SceneShot("matrix_hit_self", null, eye, target, 2, mc -> {
            mc.options.hideGui = false;
            BeamEffects.clear();
            MatrixHitEffects.flashSelf(3);
        }));
        // 几个 HUD 叠层同时开着，看上下次序：狙击镜在最下，矩阵晕影、首领画面、辐射晕影在镜上面，海纳尔之门的边框再在它们上面
        scenes.add(new SceneShot("hud_stack", null, eye, target, 2, mc -> hudStack(mc, true)));
        scenes.add(new SceneShot("hud_stack_noscope", null, eye, target, 2, mc -> hudStack(mc, false)));
        scenes.add(new SceneShot("hud_stack_clear", null, eye, target, 2, mc -> {
            mc.options.hideGui = false;
            RadiationOverlay.setShowroomRadiation(null);
            HoannaPortalOverlay.setShowroomStrength(null);
            BossFxClient.showroomEdge(0, 0F);
        }));
    }

    private static void hudStack(Minecraft mc, boolean scope) {
        mc.options.hideGui = false;
        GunsClient.showroomForceScope = scope;
        BeamEffects.clear();
        MatrixHitEffects.flashSelf(3);
        RadiationOverlay.setShowroomRadiation(10000);
        HoannaPortalOverlay.setShowroomStrength(0.5F);
        BossFxClient.showroomEdge(0xFF6A00, 0.8F);
    }

    private static void showroomMatrixHit(Minecraft mc, Vec3 feet) {
        if (mc.level == null) {
            return;
        }
        List<ArmorStand> stands = mc.level.getEntitiesOfClass(ArmorStand.class, new AABB(feet, feet).inflate(0.75D));
        if (stands.isEmpty()) {
            EssentialCraft5.LOGGER.warn("[showroom] 找不到放矩阵受损特效的盔甲架（{}）", feet);
            return;
        }
        MatrixHitEffects.play(stands.get(0), 3);
    }

    private static void fireShowroomGun(ServerPlayer player, int index, Vec3 eye, Vec3 target) {
        ItemStack gun = showroomGuns()[index];
        player.getInventory().setItem(0, gun);
        player.getInventory().selected = 0;
        aim(player, eye, target);
        GunType.of(gun).ifPresent(type -> GunStats.of(gun).ifPresent(stats ->
                GunItem.shoot(player, gun, type, stats, player.getRandom(), true, RayShot.PACKET)));
    }

    // 镜头高度按底材行数算（墙高 = 行数 + 1），以后加底材不用改
    private static void buildFancyWallScene(ServerLevel level, BlockPos base) {
        FancyMaterial[] materials = FancyMaterial.values();
        FancyPattern[] patterns = FancyPattern.values();
        for (int col = 0; col < patterns.length; col++) {
            for (int row = 0; row < materials.length; row++) {
                level.setBlockAndUpdate(base.offset(col, materials.length - row, 0),
                        ECDecorations.fancy(materials[row], patterns[col]).get().defaultBlockState());
            }
            level.setBlockAndUpdate(base.offset(col, 0, 0), ECDecorations.fancyMimic(patterns[col]).get().defaultBlockState());
        }
        double middle = (materials.length + 1) / 2.0D;
        scenes.add(new SceneShot("fancy_wall", null, at(base, 8, middle, 14.5), at(base, 8, middle, 0.5), 30));
        scenes.add(new SceneShot("fancy_wall_close_top", null, at(base, 2.5, materials.length - 0.5, 3.5),
                at(base, 2.5, materials.length - 0.5, 0.5), 20));
        scenes.add(new SceneShot("fancy_wall_close_mimic", null, at(base, 2.5, 1.2, 3.2), at(base, 2.5, 0.6, 0.5), 20));
    }

    private static void buildFancyMimicScene(ServerLevel level, BlockPos base) {
        FancyPattern[] patterns = {FancyPattern.RUNIC, FancyPattern.BRICK, FancyPattern.GEM, FancyPattern.MACHINE, FancyPattern.TEMPLE};
        BlockState[] camos = {
                null,
                Blocks.OAK_PLANKS.defaultBlockState(),
                Blocks.GRASS_BLOCK.defaultBlockState(),
                Blocks.GLASS.defaultBlockState(),
                Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM)};
        for (int i = 0; i < patterns.length; i++) {
            BlockPos fancy = base.offset(i * 2, 0, 0);
            BlockPos plain = fancy.north(2);
            level.setBlockAndUpdate(fancy, ECDecorations.fancyMimic(patterns[i]).get().defaultBlockState());
            level.setBlockAndUpdate(plain, ECRedstoneTools.MIMIC.get().defaultBlockState());
            if (camos[i] == null) {
                continue;
            }
            for (BlockPos pos : new BlockPos[] {fancy, plain}) {
                if (level.getBlockEntity(pos) instanceof MimicBlockEntity mimic) {
                    mimic.setCamo(camos[i]);
                } else {
                    EssentialCraft5.LOGGER.warn("[showroom] {} 没有拟态方块实体", pos);
                }
            }
        }
        scenes.add(new SceneShot("fancy_mimic", null, at(base, 4.5, 3, 6.5), at(base, 4.5, 0.5, -0.5), 30));
        scenes.add(new SceneShot("fancy_mimic_close", null, at(base, 5.5, 1.6, 2.6), at(base, 5.5, 0.5, 0.5), 20));
        scenes.add(new SceneShot("fancy_mimic_side", null, at(base, 10.5, 2.5, 3.5), at(base, 4.5, 0.5, -0.5), 20));
    }

    // 光束往下 16 格，离地 5 格悬空放才看得见；真表 1 秒一格、约 1% 出矿，开着保留岩石输出格才有东西。
    // 同一区块里再放一台同主人、晚放下的，看「已有你的投影仪」和挡路坐标
    private static void buildLeyProjectorScene(ServerLevel level, ServerPlayer player, BlockPos base) {
        BlockPos first = base.above(5);
        // 第二台放在同一区块里（隔一格）
        BlockPos second = first.east((first.getX() & 15) < 14 ? 2 : -2);
        BlockState state = ECLeyProjector.LEY_PROJECTOR.get().defaultBlockState();
        for (BlockPos pos : new BlockPos[] {first, second}) {
            level.setBlockAndUpdate(pos, state);
            state.getBlock().setPlacedBy(level, pos, state, player, new ItemStack(state.getBlock()));
        }
        if (level.getBlockEntity(first) instanceof LeyProjectorBlockEntity ley) {
            ley.getInventory().setStackInSlot(LeyProjectorBlockEntity.SLOT_LENS, new ItemStack(ECDigger.PALE_GEM.get()));
            ley.getMRUStorage().setMRU(ley.getMRUStorage().getMaxMRU());
            ley.toggleKeepRock();
        } else {
            EssentialCraft5.LOGGER.warn("[showroom] {} 没有投影仪方块实体", first);
        }
        if (level.getBlockEntity(second) instanceof LeyProjectorBlockEntity ley) {
            ley.markPlaced(level.getGameTime() + 1);
            ley.getMRUStorage().setMRU(ley.getMRUStorage().getMaxMRU());
        }
        Consumer<ServerPlayer> refill = p -> {
            if (p.serverLevel().getBlockEntity(first) instanceof LeyProjectorBlockEntity ley) {
                ley.getMRUStorage().setMRU(ley.getMRUStorage().getMaxMRU());
            }
        };
        scenes.add(new SceneShot("ley_projector", refill, at(base, 1.5, 6, 7.5), at(base, 0.5, 2.5, 0.5), 40));
        scenes.add(new SceneShot("ley_projector_close", null, at(base, 0.5, 5.8, 2.6), at(base, 0.5, 4.2, 0.5), 20));
        for (BlockPos pos : new BlockPos[] {first, second}) {
            screens.add(new ScreenShot(pos == first ? "ley_projector_scene_working" : "ley_projector_scene_duplicate",
                    p -> {
                        p.teleportTo(pos.getX() + 0.5, pos.getY(), pos.getZ() - 1.5);
                        refill.accept(p);
                        // 输出格摆成岩石两格、矿五格、空两格，截图看得出各占几格；之后出的岩石都丢掉
                        if (pos == first && p.serverLevel().getBlockEntity(pos) instanceof LeyProjectorBlockEntity ley) {
                            ley.fillShowroomDemo();
                        }
                    },
                    p -> {
                        if (p.serverLevel().getBlockEntity(pos) instanceof LeyProjectorBlockEntity ley) {
                            p.openMenu(ley, pos);
                        }
                    }));
        }
    }

    // 原版只在 init 时按静态字段 selectedTab 选页，开发环境里字段名就是 selectedTab（official 映射），反射改；改不了就停在默认页并记一行
    private static void openCreativeTab(Minecraft mc, CreativeModeTab tab) {
        if (mc.player == null) {
            return;
        }
        Object before = setCreativeTab(tab);
        if (creativeTabBefore == null) {
            creativeTabBefore = before;
        }
        mc.setScreen(new CreativeModeInventoryScreen(mc.player, mc.player.connection.enabledFeatures(),
                mc.options.operatorItemsTab().get()));
    }

    // 拍完界面放回去，后面手册那几张打开的物品栏还是原来的样子
    @Nullable
    private static Object creativeTabBefore;

    @Nullable
    private static Object setCreativeTab(Object tab) {
        try {
            Field field = CreativeModeInventoryScreen.class.getDeclaredField("selectedTab");
            field.setAccessible(true);
            Object before = field.get(null);
            field.set(null, tab);
            return before;
        } catch (ReflectiveOperationException | RuntimeException e) {
            EssentialCraft5.LOGGER.warn("[showroom] 选不了创造栏页 {}", tab, e);
            return null;
        }
    }

    private static void restoreCreativeTab() {
        if (creativeTabBefore != null) {
            setCreativeTab(creativeTabBefore);
            creativeTabBefore = null;
        }
    }

    static void aim(ServerPlayer player, Vec3 eye, Vec3 target) {
        if (!player.getAbilities().flying) {
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
        }
        double dx = target.x - eye.x;
        double dy = target.y - eye.y;
        double dz = target.z - eye.z;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        player.connection.teleport(eye.x, eye.y - player.getEyeHeight(), eye.z, yaw, pitch);
    }

    // 难度调回和平，线圈场景的僵尸、海纳尔的毒雾随之消失；后面的机器界面按主世界坐标站位，要先从海纳尔回来
    private static void finishScenes(MinecraftServer server) {
        server.setDifficulty(Difficulty.PEACEFUL, true);
        ServerPlayer player = player(server);
        DevShowroomHologram.finish(player);
        DevShowroomTrials.finish(player);
        DevShowroomModules.finish(player);
        DevShowroomBatch13a.finish(player);
        DevShowroomBatch13b.finish(player);
        DevShowroomBatch13c.finish(player);
        DevShowroomBatch13d.finish(player);
        DevShowroomBatch13e.finish(player);
        DevShowroomHoanna.finish(server, player, origin);
        if (BUILDER_ONLY) {
            DevShowroomBuilder.serverFinish(player);
        }
        fillHotbar(player);
    }

    // 阅读页按条目加那一篇里第几个某种类型的块定位，内容改写后块的位置变了也不用跟着改；条目不存在时跳过并打一行日志
    private static void buildGuideSteps(MinecraftServer server) {
        for (GuideRound round : GUIDE_ROUNDS) {
            // 界面检查时只拍一轮（-Dessentialcraft5.guiAudit.guideRound，默认 v640），三轮都拍要半个多小时
            if (GuiAudit.ENABLED && !round.name().equals(GuiAudit.GUIDE_ROUND)) {
                continue;
            }
            guideSteps.add(new GuideStep(null, mc -> {
                mc.setScreen(null);
                GuideScreen.setShowroomFreeze(-1F);
                GuideScreen.setShowroomCloseFreeze(-1F);
                GuideClientConfig.setOverride(null);
                guideRound = round.name();
                GuideScreen.setShowroomGuideScale(round.guideScale());
                // 游戏界面缩放用「自动」（1280×720 时实际 3 倍）：手册的自动档只在游戏选「自动」时替玩家挑，手动倍数跟游戏
                if (mc.options.guiScale().get() != 0) {
                    mc.options.guiScale().set(0);
                    mc.resizeDisplay();
                }
            }, 5));
            guideSteps.add(new GuideStep(null, mc -> server.execute(() -> {
                for (String id : GUIDE_PROGRESS) {
                    server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
                            "advancement revoke @a only " + EssentialCraft5.MODID + ":" + id);
                }
            }), 10));
            if (HOANNA_ONLY) {
                hoannaGuidePages();
                continue;
            }
            if (VOID_ONLY) {
                voidGuidePages(server);
                continue;
            }
            if (DEMON_ONLY) {
                demonGuidePages();
                continue;
            }
            if (HOLOGRAM_ONLY) {
                hologramGuidePages(server);
                continue;
            }
            if (CONDENSER_ONLY) {
                condenserGuidePages();
                continue;
            }
            if (SEAL_ONLY) {
                sealGuidePages();
                continue;
            }
            if (TRIALS_ONLY) {
                trialsGuidePages();
                continue;
            }
            if (MODULES_ONLY) {
                modulesGuidePages(server);
                continue;
            }
            if (BATCH11_ONLY) {
                batch11GuidePages();
                continue;
            }
            if (BATCH12_ONLY) {
                batch12GuidePages();
                continue;
            }
            if (GEAR_ONLY) {
                continue;
            }
            if (BUILDER_ONLY) {
                page("builder_shapes", "void_machines/magical_builder", "h", 3, -1);
                page("builder_undo", "void_machines/magical_builder", "h", 4, -1);
                continue;
            }
            if (BATCH13A_ONLY) {
                batch13aGuidePages();
                continue;
            }
            if (BATCH13B_ONLY) {
                batch13bGuidePages();
                continue;
            }
            if (BATCH13C_ONLY) {
                batch13cGuidePages();
                continue;
            }
            if (BATCH13D_ONLY) {
                batch13dGuidePages();
                continue;
            }
            if (BATCH13E_ONLY) {
                batch13eGuidePages();
                continue;
            }
            if (QUOTE_ONLY) {
                quoteGuidePages();
                continue;
            }
            if (STRUCT_ONLY) {
                structure3dGuidePages();
                continue;
            }
            // 首页：开场终态；日志记一行这一轮手册实际用的倍数和虚拟尺寸（v640 那一轮核对自动挑出的是 2）
            page("home", null, null, 0, -1);
            guideSteps.add(new GuideStep(null, mc -> EssentialCraft5.LOGGER.info("[showroom] 研究手册 {}：手册倍数 = {}",
                    round.name(), GuideScreen.showroomScaleInfo()), 1));
            if (round.name().equals(GUIDE_KEY_ROUND)) {
                guideKeyFrames();
            }
            arcSteps();
            page("rituals", "elements/rituals", "ritual", 0, -1);
            page("mithriline_furnace", "mithriline/furnace", "structure", 0, -1);
            page("enrichment_controller", "enrichment/controller", "structure", 0, -1);
            page("mithriline_conversions", "mithriline/conversions", "recipe", 0, -1);
            page("magmatic_smeltery", "magmatic/smeltery", "recipe", 1, -1);
            page("matrix_absorber", "mru/matrix_absorber", null, 0, -1);
            page("matrix_absorber_recipe", "mru/matrix_absorber", "recipe", 0, -1);
            page("start_glossary", "start/glossary", null, 0, -1);
            page("start_numbers", "start/numbers", null, 0, -1);
            page("solar_prism_layers", "solar/solar_prism", "structure", 1, -1);
            page("mru_image", "start/mru", "image", 0, -1);
            page("tesla_coil_structure", "tesla/mru_coil", "structure", 0, -1);
            page("ley_projector", "ley/ley_projector", "kv", 0, -1);
            page("ley_lens_table", "ley/ley_lens", "table", 0, -1);
            page("guns_weapon_maker", "guns/weapon_maker", "steps", 0, -1);
            page("guns_parts_table", "guns/parts", "table", 0, -1);
            page("guns_pistol", "guns/pistol", "kv", 0, -1);
            page("guns_firing", "guns/firing", null, 0, -1);
            page("decorations_chisel_table", "decorations/magical_chisel", "table", 0, -1);
            page("decorations_patterns", "decorations/patterns", "table", 0, -1);
            page("decorations_fancy_mimic", "decorations/fancy_mimic", null, 0, -1);
            hoannaGuidePages();
            voidGuidePages(server);
            demonGuidePages();
            hologramGuidePages(server);
            condenserGuidePages();
            sealGuidePages();
            trialsGuidePages();
            modulesGuidePages(server);
            batch11GuidePages();
            page("tip_lore", "automation/crafter", "tip", 0, -1);
            page("crystal_entry", "crystal/elemental_crystal", null, 0, -1);
            page("crystal_former_items", "crystal/crystal_former", "items", 0, -1);
            page("moon_well_recipe", "crystal/moon_well", "recipe", 0, -1);
            // 格子里画的是替身，提示要是默认栈；测试窗口在后台，不动真鼠标，先让手册找到那一格再放假鼠标
            guideSteps.add(new GuideStep(null, mc -> GuideScreen.showroomProbe(ECCrystal.ELEMENTAL_CRYSTAL.get().asItem()), 3));
            guideSteps.add(new GuideStep(null, mc -> {
                int[] at = GuideScreen.showroomProbeResult();
                if (at == null) {
                    EssentialCraft5.LOGGER.warn("[showroom] 月亮井配方里没找到元素水晶的格子");
                } else {
                    GuideScreen.showroomMouse(at[0], at[1]);
                }
            }, 6));
            guideSteps.add(new GuideStep("moon_well_tooltip", mc -> mc.getToasts().clear(), 1));
            guideSteps.add(new GuideStep(null, mc -> GuideScreen.showroomProbe(null), 1));
            page("gear_sidebar", "gear/mhs_armor", null, 0, -1);
            guideSteps.add(new GuideStep(null, mc -> {
                mc.setScreen(null);
                mc.getToasts().clear();
                GuideScreenOpener.open(null);
                if (mc.screen instanceof GuideScreen screen) {
                    screen.showroomHome();
                }
            }, 25));
            guideSteps.add(new GuideStep(null, mc -> {
                if (mc.screen instanceof GuideScreen screen) {
                    screen.showroomHomeEnd();
                }
            }, 12));
            guideSteps.add(new GuideStep("home_side", mc -> mc.getToasts().clear(), 1));
            // 创造模式打开物品栏是创造物品栏，只有快捷栏那一排是玩家自己的，所以放快捷栏（前两格留给原来的物品）
            guideSteps.add(new GuideStep(null, mc -> server.execute(() -> {
                ServerPlayer p = player(server);
                p.getInventory().setItem(2, new ItemStack(ECGear.MHS_HELMET.get()));
                p.getInventory().setItem(3, new ItemStack(ECGear.MHS_CHESTPLATE.get()));
                p.getInventory().setItem(4, new ItemStack(ECGear.MHS_LEGGINGS.get()));
                p.getInventory().setItem(5, new ItemStack(ECGear.MHS_BOOTS.get()));
                p.getInventory().setItem(6, new ItemStack(ECCrystal.ELEMENTAL_CRYSTAL.get()));
                p.getInventory().setItem(7, ElementalCrystalItem.create(100D, 0D, 0D, 0D, 0D));
                p.getInventory().setItem(8, ElementalCrystalItem.create(50D, 100D, 0D, 0D, 0D));
            }), 10));
            guideSteps.add(new GuideStep(null, mc -> {
                mc.setScreen(null);
                mc.getToasts().clear();
                if (mc.player != null) {
                    mc.setScreen(new InventoryScreen(mc.player));
                }
            }, 10));
            guideSteps.add(new GuideStep("inventory_icons", mc -> mc.getToasts().clear(), 2));
            guideSteps.add(new GuideStep(null, mc -> mc.setScreen(null), 2));
            page("mithriline_furnace_top", "mithriline/furnace", "structure", 0, 3);
            page("pentacle", "pentacle/pentacle", "structure", 0, -1);
            page("pentacle_tier_one", "pentacle/tier_one", "structure", 0, -1);
            // 走覆盖入口，不动真配置。tesla/mru_coil 第一段的机械转换里还没有 if，
            // 所以拍数值速查里线圈那张 kv 表，「打玩家每下」那一行带行级 if
            for (boolean on : new boolean[] {true, false}) {
                guideSteps.add(new GuideStep(null, mc -> GuideClientConfig.setOverride(
                        Map.of("machines.mru_coil.hurt_players", String.valueOf(on))), 1));
                page("numbers_coil_hurt_players_" + on, "start/numbers", "kv", 2, -1);
            }
            guideSteps.add(new GuideStep(null, mc -> GuideClientConfig.setOverride(null), 1));
            if (round == GUIDE_ROUNDS.get(0)) {
                // 条目 items 条件组的端到端自检（门关着时花纹方块不进查阅索引和搜索），只看日志，不拍图；跑完自己撤掉覆盖值
                guideSteps.add(new GuideStep(null, mc -> GuideIndexCheck.runGateClosed(), 1));
            }
            // 发进度之前先合上书：开着的书会在自己那一页上先看到这几步变化，左栏里看不见那几行就只记下、不闪
            guideSteps.add(new GuideStep(null, mc -> mc.setScreen(null), 2));
            guideSteps.add(new GuideStep(null, mc -> server.execute(() -> {
                for (String id : GUIDE_PROGRESS) {
                    server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
                            "advancement grant @a only " + EssentialCraft5.MODID + ":" + id);
                }
            }), 20));
            guideSteps.add(new GuideStep(null, mc -> GuideScreen.setShowroomArcAge(80F), 1));
            page("progress_home_arc", null, null, 0, -1);
            guideSteps.add(new GuideStep(null, mc -> GuideScreen.setShowroomArcAge(-1F), 1));
            page("progress_home", null, null, 0, -1);
            page("progress_sidebar", "elements/rituals", null, 0, -1);
            guideSteps.add(new GuideStep(null, mc -> server.execute(() -> {
                for (String id : List.of("guide/elemental_gem", "guide/absorber_parts")) {
                    server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
                            "advancement revoke @a only " + EssentialCraft5.MODID + ":" + id);
                }
            }), 15));
            guideSteps.add(new GuideStep(null, mc -> {
                GuideScreen.setShowroomArcAge(80F);
                server.execute(() -> {
                    for (String id : List.of("guide/elemental_gem", "guide/absorber_parts")) {
                        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
                                "advancement grant @a only " + EssentialCraft5.MODID + ":" + id);
                    }
                });
            }, 15));
            guideSteps.add(new GuideStep("progress_sidebar_arc", mc -> mc.getToasts().clear(), 1));
            guideSteps.add(new GuideStep(null, mc -> GuideScreen.setShowroomArcAge(-1F), 1));
            guideSteps.add(new GuideStep(null, mc -> {
                mc.setScreen(null);
                GuideScreenOpener.open(null);
            }, 25));
            guideSteps.add(new GuideStep("search_soul_stone", mc -> {
                if (mc.screen instanceof GuideScreen screen) {
                    screen.showroomSearch("灵魂石");
                }
            }, 15));
            guideSteps.add(new GuideStep(null, mc -> {
                mc.setScreen(null);
                mc.getToasts().clear();
                if (mc.player != null) {
                    mc.setScreen(new InventoryScreen(mc.player));
                }
            }, 10));
            guideSteps.add(new GuideStep("lookup_open", mc -> {
                ItemStack stone = new ItemStack(com.flameforge.essentialcraft5.registry.ECBootstrap.SOUL_STONE.get());
                if (!GuideClient.lookup(stone, mc.screen)) {
                    EssentialCraft5.LOGGER.warn("[showroom] 研究手册里查不到灵魂石");
                }
            }, 10));
            guideSteps.add(new GuideStep(null, mc -> {
                if (mc.screen instanceof GuideScreen screen) {
                    screen.onClose();
                }
            }, 30));
            guideSteps.add(new GuideStep("lookup_back", mc -> EssentialCraft5.LOGGER.info("[showroom] 查阅关掉后的界面：{}",
                    mc.screen == null ? "无" : mc.screen.getClass().getSimpleName()), 2));
            guideSteps.add(new GuideStep(null, mc -> mc.setScreen(null), 2));
        }
    }

    private static void hoannaGuidePages() {
        page("hoanna_legend", "hoanna/legend", null, 0, -1);
        page("hoanna_open_gate", "hoanna/open_gate", "steps", 0, -1);
        page("hoanna_sky", "hoanna/sky", null, 0, -1);
        page("hoanna_lands_table", "hoanna/lands", "table", 0, -1);
        page("hoanna_flora_items", "hoanna/flora", "items", 0, -1);
        page("hoanna_radiation_kv", "hoanna/radiation", "kv", 0, -1);
        page("hoanna_events", "hoanna/events", null, 0, -1);
        page("hoanna_ruins", "hoanna/ruins", null, 0, -1);
        page("hoanna_relics_kv", "hoanna/relics", "kv", 0, -1);
        page("hoanna_void_stone_recipe", "hoanna/void_stone", "recipe", 0, -1);
        page("hoanna_void_plating_recipe", "hoanna/void_plating", "recipe", 0, -1);
        page("baubles_radiation", "baubles/radiation", "list", 0, -1);
        page("baubles_mystical_accessory", "baubles/mystical_accessory", "kv", 0, -1);
    }

    private static void voidGuidePages(MinecraftServer server) {
        page("void_machines_ultra_heat_generator", "void_machines/ultra_heat_generator", "table", 0, -1);
        page("void_machines_ultra_natural_furnace", "void_machines/ultra_natural_furnace", "table", 0, -1);
        page("void_machines_magical_furnace", "void_machines/magical_furnace", "structure", 0, -1);
        page("void_machines_magical_teleporter", "void_machines/magical_teleporter", "structure", 0, -1);
        page("void_machines_magical_teleporter_formula", "void_machines/magical_teleporter", "formula", 0, -1);
        page("void_machines_magical_builder", "void_machines/magical_builder", "table", 0, -1);
        page("logistics_advanced_filters", "logistics/advanced_filters", "table", 0, -1);
        page("logistics_void_chest", "logistics/void_chest", null, 0, -1);
        page("magmatic_furnace_upgrades_table", "magmatic/furnace_upgrades", "table", 0, -1);
        page("creative_creative_items", "creative/creative_items", null, 0, -1);
        // 无尽道具章不带游戏模式条件：首页创造 / 生存各拍一张，两张都该有这一格；生存里直接开这一章照样能读；
        // 停在首页时切回创造、不关书，书按 GuideView.isStale（比的是 instabuild）重建一次，画面应当不变
        page("void_home_creative", null, null, 0, -1);
        guideSteps.add(new GuideStep(null, mc -> server.execute(() -> gameMode(server, "survival")), 10));
        page("void_home_survival", null, null, 0, -1);
        page("void_creative_entry_in_survival", "creative/creative_items", null, 0, -1);
        page("void_home_survival_again", null, null, 0, -1);
        guideSteps.add(new GuideStep(null, mc -> server.execute(() -> gameMode(server, "creative")), 20));
        guideSteps.add(new GuideStep("void_home_creative_without_reopen", mc -> mc.getToasts().clear(), 1));
    }

    private static void demonGuidePages() {
        page("demons_void_crystal_pillar", "demons/void_crystal_pillar", "recipe", 0, -1);
        page("demons_demonic_pentacle", "demons/demonic_pentacle", null, 0, -1);
        page("demons_demonic_pentacle_structure", "demons/demonic_pentacle", "structure", 0, -1);
        page("demons_demonic_pentacle_structure_layer0", "demons/demonic_pentacle", "structure", 0, 0);
        page("demons_summoning", "demons/summoning", "steps", 0, -1);
        page("demons_demon_entity", "demons/demon", "entity", 0, -1);
        page("demons_trade", "demons/trade", null, 0, -1);
        page("demons_trade_steps", "demons/trade", "steps", 0, -1);
        page("demons_soul_scriber", "demons/soul_scriber", null, 0, -1);
        page("demons_ackronite", "demons/ackronite", null, 0, -1);
        page("demons_demonic_plating", "demons/demonic_plating", null, 0, -1);
        page("pentacle_tier_two", "pentacle/tier_two", "structure", 0, -1);
        page("pentacle_tier_three", "pentacle/tier_three", "structure", 0, -1);
        page("gear_void_armor", "gear/void_armor", "kv", 0, -1);
        page("gear_void_armor_top", "gear/void_armor", null, 0, -1);
        page("void_machines_ember_forge", "void_machines/ember_forge", "structure", 0, -1);
        page("void_machines_ember_sword", "void_machines/ember_sword", "table", 0, -1);
        page("void_machines_ember_sword_combos", "void_machines/ember_sword", "table", 1, -1);
        page("mithriline_crystal_pillar_table", "mithriline/crystal_pillar", "table", 0, -1);
        page("guns_parts_table_ackronite", "guns/parts", "table", 0, -1);
        page("decorations_chisel_table_demonic", "decorations/magical_chisel", "table", 0, -1);
        page("start_numbers_demons", "start/numbers", "kv", 4, -1);
        page("corruption_matrix", "corruption/matrix", null, 0, -1);
        lookupStep("lookup_captured_soul", () -> CapturedSoulItem.of(EntityType.VILLAGER, 3));
        lookupStep("lookup_forged_sword", () -> DevShowroomDemon.sword(ForgedSwordData.Element.FIRE, ForgedSwordData.Element.WATER));
    }

    // 最后发全部进度拍首页「主线已完成」，拍完撤掉，后面的页照常是没打勾的样子
    private static void hologramGuidePages(MinecraftServer server) {
        page("hologram_neuronic_plating", "hologram/neuronic_plating", null, 0, -1);
        page("hologram_holopad_recipe", "hologram/holopad", "recipe", 0, -1);
        page("hologram_summoning", "hologram/summoning", null, 0, -1);
        page("hologram_hologram", "hologram/hologram", null, 0, -1);
        page("hologram_hologram_table", "hologram/hologram", "table", 0, -1);
        page("hologram_math_cores", "hologram/math_cores", null, 0, -1);
        page("hologram_orbital_remote", "hologram/orbital_remote", "kv", 0, -1);
        page("hologram_divider_gun", "hologram/divider_gun", null, 0, -1);
        page("computer_force_parts", "computer/force_parts", null, 0, -1);
        page("computer_computer_engine", "computer/computer_engine", "recipe", 0, -1);
        page("computer_suit", "computer/suit", null, 0, -1);
        page("computer_suit_table", "computer/suit", "table", 0, -1);
        page("computer_antigravity_board", "computer/antigravity_board", null, 0, -1);
        page("computer_costs", "computer/costs", "table", 0, -1);
        page("computer_epilogue", "computer/epilogue", null, 0, -1);
        page("start_overview", "start/overview", null, 0, -1);
        page("start_numbers_hologram", "start/numbers", "kv", 5, -1);
        page("logistics_after_main_line", "logistics/after_main_line", null, 0, -1);
        page("demons_ackronite_uses", "demons/ackronite", "list", 0, -1);
        lookupStep("lookup_addition_core", () -> new ItemStack(com.flameforge.essentialcraft5.registry.ECComputer.ADDITION_CORE.get()));
        guideSteps.add(new GuideStep(null, mc -> server.execute(() -> server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withSuppressedOutput(), "advancement grant @a everything")), 40));
        page("home_main_done", null, null, 0, -1);
        guideSteps.add(new GuideStep(null, mc -> server.execute(() -> server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withSuppressedOutput(), "advancement revoke @a everything")), 20));
    }

    private static void sealGuidePages() {
        page("computer_seal_field", "computer/seal_field", null, 0, -1);
        page("computer_seal_field_kv", "computer/seal_field", "kv", 0, -1);
        page("computer_seal_field_counter", "computer/seal_field", "list", 2, -1);
        page("computer_seal_field_fine_print", "computer/seal_field", "list", 3, -1);
        page("from_ec4_overview", "from_ec4/overview", null, 0, -1);
        page("from_ec4_where", "from_ec4/where", "table", 0, -1);
        page("from_ec4_new", "from_ec4/new", "table", 0, -1);
        page("from_ec4_changed", "from_ec4/changed", "table", 0, -1);
        page("from_ec4_changed_baubles", "from_ec4/changed", "table", 2, -1);
        page("from_ec4_removed", "from_ec4/removed", "table", 0, -1);
        page("from_ec4_fixed", "from_ec4/fixed", "table", 0, -1);
        page("from_ec4_how_keys", "from_ec4/how", "table", 3, -1);
        page("start_overview_from_ec4", "start/overview", "tip", 1, -1);
    }

    private static void trialsGuidePages() {
        page("trials_home", null, null, 0, -1);
        page("wind_wishes", "wind/wishes", null, 0, -1);
        page("wind_wishes_table", "wind/wishes", "table", 0, -1);
        page("wind_wind_horn", "wind/wind_horn", null, 0, -1);
        page("wind_wind_horn_list", "wind/wind_horn", "list", 0, -1);
        page("wind_archmage", "wind/archmage", null, 0, -1);
        page("wind_windbound_top", "wind/windbound", null, 0, -1);
        page("hoanna_wind_name", "hoanna/wind_name", null, 0, -1);
        page("hoanna_collapse", "hoanna/collapse", null, 0, -1);
        page("hoanna_collapse_steps", "hoanna/collapse", "steps", 0, -1);
        page("automation_assembly_line", "automation/assembly_line", null, 0, -1);
        page("demons_purge", "demons/purge", null, 0, -1);
        page("essence_crystal_controller", "essence/crystal_controller", null, 0, -1);
        page("guns_lens_effects", "guns/lens_effects", null, 0, -1);
        page("void_machines_ember_inlay", "void_machines/ember_inlay", null, 0, -1);
        page("void_machines_ember_sword_table", "void_machines/ember_sword", "table", 1, -1);
        page("wind_mage_steadfast", "wind_mage/steadfast", null, 0, -1);
        page("wind_mage_deflect", "wind_mage/deflect", null, 0, -1);
        page("hologram_decoy", "hologram/decoy", null, 0, -1);
        page("hologram_divider_gun_kv", "hologram/divider_gun", "kv", 0, -1);
        page("hologram_orbital_remote_lock", "hologram/orbital_remote", "list", 0, -1);
        page("start_overview_route", "start/overview", "table", 0, -1);
        page("start_numbers_wind", "start/numbers", "kv", 4, -1);
        page("from_ec4_new_hoanna", "from_ec4/new", "table", 1, -1);
        page("from_ec4_changed_hoanna", "from_ec4/changed", "table", 3, -1);
    }

    private static void modulesGuidePages(MinecraftServer server) {
        page("c10_home", null, null, 0, -1);
        page("c10_inquisitorium_legend", "inquisitorium/legend", null, 0, -1);
        page("c10_inquisitorium_glitchy_core", "inquisitorium/glitchy_core", null, 0, -1);
        page("c10_inquisitorium_decoding", "inquisitorium/decoding", null, 0, -1);
        page("c10_inquisitorium_journey", "inquisitorium/journey", null, 0, -1);
        page("c10_inquisitorium_beacon", "inquisitorium/beacon", null, 0, -1);
        page("c10_inquisitorium_beacon_recipe", "inquisitorium/beacon", "recipe", 0, -1);
        page("c10_inquisitorium_sentinel", "inquisitorium/sentinel", null, 0, -1);
        page("c10_inquisitorium_purify", "inquisitorium/purify", null, 0, -1);
        page("c10_inquisitorium_chip", "inquisitorium/chip", null, 0, -1);
        page("c10_inquisitorium_armor", "inquisitorium/armor", null, 0, -1);
        page("c10_computer_suit_full_set", "computer/suit", "list", 0, -1);
        page("c10_computer_force_dome", "computer/force_dome", null, 0, -1);
        page("c10_computer_force_dome_gui", "computer/force_dome", "list", 1, -1);
        page("c10_computer_epilogue", "computer/epilogue", null, 0, -1);
        page("c10_terminal_legend", "terminal/legend", null, 0, -1);
        page("c10_terminal_legend_table", "terminal/legend", "table", 0, -1);
        page("c10_terminal_blank_module", "terminal/blank_module", null, 0, -1);
        page("c10_terminal_install", "terminal/install", null, 0, -1);
        page("c10_terminal_modules", "terminal/modules", null, 0, -1);
        page("c10_terminal_rewind", "terminal/rewind", null, 0, -1);
        page("c10_terminal_matrix_filter", "terminal/matrix_filter", null, 0, -1);
        page("c10_terminal_matrix_shunt", "terminal/matrix_shunt", null, 0, -1);
        page("c10_terminal_accumulator", "terminal/accumulator", null, 0, -1);
        page("c10_terminal_shred", "terminal/shred", null, 0, -1);
        page("c10_terminal_phase_anchor", "terminal/phase_anchor", null, 0, -1);
        page("c10_terminal_epilogue", "terminal/epilogue", null, 0, -1);
        page("c10_start_overview_route", "start/overview", "table", 0, -1);
        page("c10_start_numbers_inquisitorium", "start/numbers", "h", 9, -1);
        page("c10_start_numbers_modules", "start/numbers", "h", 11, -1);
        page("c10_corruption_matrix_damage_sources", "corruption/matrix_damage", "table", 0, -1);
        page("c10_hologram_math_cores_modules", "hologram/math_cores", "list", 0, -1);
        page("c10_from_ec4_new_hoanna", "from_ec4/new", "table", 1, -1);
        lookupStep("c10_lookup_blank_module", () -> new ItemStack(com.flameforge.essentialcraft5.registry.ECModules.BLANK_MODULE.get()));
        guideSteps.add(new GuideStep(null, mc -> server.execute(() -> server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withSuppressedOutput(), "advancement grant @a everything")), 40));
        page("c10_home_main_done", null, null, 0, -1);
        guideSteps.add(new GuideStep(null, mc -> server.execute(() -> server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack().withSuppressedOutput(), "advancement revoke @a everything")), 20));
    }

    private static void quoteGuidePages() {
        page("quote_start", "start/overview", null, 0, -1);
        page("quote_hoanna", "hoanna/legend", null, 0, -1);
        page("quote_solar", "solar/sun_imbued_glass", null, 0, -1);
        page("quote_decorations", "decorations/magical_chisel", null, 0, -1);
        page("quote_hologram", "hologram/neuronic_plating", null, 0, -1);
        page("quote_inquisitorium", "inquisitorium/legend", null, 0, -1);
        page("quote_wind", "wind/wind_rune", null, 0, -1);
        page("quote_corruption", "corruption/matrix_damage", null, 0, -1);
    }

    private static void batch12GuidePages() {
        page("b12_farming_magical_cultivator", "farming/magical_cultivator", null, 0, -1);
        page("b12_essence_elemental_decomposer", "essence/elemental_decomposer", null, 0, -1);
        page("b12_gear_essential_tools", "gear/essential_tools", null, 0, -1);
        page("b12_corruption_matrix_tuner", "corruption/matrix_tuner", null, 0, -1);
        page("b12_terminal_attraction", "terminal/attraction", null, 0, -1);
        page("b12_scrolls_scrolls", "scrolls/scrolls", null, 0, -1);
        page("b12_scrolls_book_" + DevShowroomBatch12.SHOWN_VOLUME, "scrolls/book_" + DevShowroomBatch12.SHOWN_VOLUME, null, 0, -1);
    }

    // 展示玩家这时是七阶，是前面拍神圣重锤那张提示框时最后设的
    private static void batch13aGuidePages() {
        page("b13a_home", null, null, 0, -1);
        page("b13a_matrix_overview", "matrix/overview", null, 0, -1);
        page("b13a_matrix_overview_table", "matrix/overview", "table", 0, -1);
        page("b13a_matrix_ranks", "matrix/ranks", null, 0, -1);
        page("b13a_matrix_crucible", "matrix/crucible", null, 0, -1);
        page("b13a_attunement_overview", "attunement/overview", null, 0, -1);
        page("b13a_attunement_computer_armor", "attunement/computer_armor", null, 0, -1);
        page("b13a_attunement_computer_armor_recipe", "attunement/computer_armor", "recipe", 0, -1);
        page("b13a_pentacle_condensed", "pentacle/condensed", null, 0, -1);
        page("b13a_demons_standing", "demons/standing", null, 0, -1);
    }

    private static void batch13bGuidePages() {
        page("b13b_attunement_mhs_armor", "attunement/mhs_armor", null, 0, -1);
        page("b13b_attunement_mhs_armor_table", "attunement/mhs_armor", "table", 0, -1);
        page("b13b_attunement_wind_armor", "attunement/wind_armor", null, 0, -1);
        page("b13b_attunement_wind_armor_table", "attunement/wind_armor", "table", 0, -1);
        page("b13b_attunement_void_armor", "attunement/void_armor", null, 0, -1);
        page("b13b_attunement_inquisitorium_armor", "attunement/inquisitorium_armor", null, 0, -1);
        page("b13b_attunement_ember_sword", "attunement/ember_sword", null, 0, -1);
        page("b13b_attunement_verdict_blade", "attunement/verdict_blade", null, 0, -1);
        page("b13b_attunement_verdict_blade_recipe", "attunement/verdict_blade", "recipe", 0, -1);
        page("b13b_attunement_verdict_blade_judgment", "attunement/verdict_blade", "kv", 0, -1);
        page("b13b_gear_mhs_armor", "gear/mhs_armor", null, 0, -1);
        page("b13b_gear_void_armor", "gear/void_armor", null, 0, -1);
        page("b13b_wind_gear_wind_armor", "wind_gear/wind_armor", null, 0, -1);
        page("b13b_inquisitorium_armor", "inquisitorium/armor", null, 0, -1);
        page("b13b_storage_charging_chamber", "storage/charging_chamber", null, 0, -1);
        page("b13b_storage_charging_chamber_worn", "storage/charging_chamber", "h", 1, -1);
    }

    private static void batch13cGuidePages() {
        page("b13c_bestiary_overview", "bestiary/overview", null, 0, -1);
        page("b13c_bestiary_overview_elite", "bestiary/overview", "kv", 0, -1);
        for (String id : List.of("elemental_wisp", "matrix_wraith", "storm_sorcerer", "nether_imp", "void_stalker", "mru_golem", "matrix_shade")) {
            page("b13c_bestiary_" + id, "bestiary/" + id, null, 0, -1);
        }
        page("b13c_bestiary_mru_golem_moves", "bestiary/mru_golem", "table", 0, -1);
        page("b13c_bestiary_matrix_shade_phases", "bestiary/matrix_shade", "table", 0, -1);
        page("b13c_bestiary_matrix_shade_recipe", "bestiary/matrix_shade", "recipe", 0, -1);
        page("b13c_wind_mage_storm_sorcerer", "wind_mage/wind_mages", "table", 0, -1);
        page("b13c_corruption_matrix_damage_sources", "corruption/matrix_damage", "table", 0, -1);
    }

    private static void batch13dGuidePages() {
        for (String id : List.of("overview", "tide", "specialties", "ley_storm", "calamity_windows", "hotspots", "survey", "survey_trip",
                "abyssal_salt", "midscapes", "nests")) {
            page("b13d_hoanna_explore_" + id, "hoanna_explore/" + id, null, 0, -1);
        }
        page("b13d_hoanna_explore_tide_formula", "hoanna_explore/tide", "formula", 0, -1);
        page("b13d_hoanna_explore_specialties_table", "hoanna_explore/specialties", "table", 0, -1);
        page("b13d_hoanna_explore_ley_storm_kv", "hoanna_explore/ley_storm", "kv", 0, -1);
        page("b13d_hoanna_explore_calamity_table", "hoanna_explore/calamity_windows", "table", 0, -1);
        page("b13d_hoanna_explore_survey_recipe", "hoanna_explore/survey", "recipe", 0, -1);
        page("b13d_hoanna_explore_midscapes_table", "hoanna_explore/midscapes", "table", 0, -1);
        page("b13d_hoanna_explore_nests_table", "hoanna_explore/nests", "table", 0, -1);
        for (String id : List.of("frostbitten", "mana_prism", "chaos_aberrant", "ember_spirit", "hoanna_scavenger", "abyssal_eel",
                "inquisitorium_patroller", "catacomb_revenant")) {
            page("b13d_bestiary_" + id, "bestiary/" + id, null, 0, -1);
        }
        page("b13d_bestiary_chaos_larva", "bestiary/chaos_aberrant", "entity", 1, -1);
        page("b13d_hoanna_lands_table", "hoanna/lands", "table", 0, -1);
        page("b13d_hoanna_events_table", "hoanna/events", "table", 0, -1);
    }

    private static void batch13eGuidePages() {
        for (String id : List.of("intro", "attune", "umbral", "shade_core", "shade_pillar", "tier4", "oath", "rank_8")) {
            page("b13e_shade_" + id, "shade/" + id, null, 0, -1);
        }
        page("b13e_shade_tier4_structure", "shade/tier4", "structure", 0, -1);
        page("b13e_shade_shade_pillar_recipe", "shade/shade_pillar", "recipe", 0, -1);
        for (String id : List.of("intro", "beacon", "summon", "fight", "rewards", "rank_9", "ascension", "epilogue")) {
            page("b13e_apex_" + id, "apex/" + id, null, 0, -1);
        }
        page("b13e_apex_beacon_recipe", "apex/beacon", "recipe", 0, -1);
        for (String id : List.of("sealed_vault", "sunken_district", "inquisitorium_outpost")) {
            page("b13e_hoanna_explore_" + id, "hoanna_explore/" + id, null, 0, -1);
        }
        for (String id : List.of("town_sentry", "abyss_tyrant", "calamity_heart")) {
            page("b13e_bestiary_" + id, "bestiary/" + id, null, 0, -1);
            page("b13e_bestiary_" + id + "_entity", "bestiary/" + id, "entity", 0, -1);
        }
    }

    private static void batch11GuidePages() {
        structure3dGuidePages();
        page("converter_mru_converter", "converter/mru_converter", null, 0, -1);
        page("converter_mru_converter_recipe", "converter/mru_converter", "recipe", 0, -1);
        page("converter_energy", "converter/energy", null, 0, -1);
        page("converter_energy_formula", "converter/energy", "formula", 0, -1);
        page("converter_mana", "converter/mana", null, 0, -1);
        page("converter_upgrades", "converter/upgrades", null, 0, -1);
        page("converter_upgrades_table", "converter/upgrades", "table", 0, -1);
        page("converter_upgrades_table2", "converter/upgrades", "table", 1, -1);
        page("creative_items_converter", "creative/creative_items", "h", 1, -1);
        page("from_ec4_new_b11", "from_ec4/new", "table", 0, -1);
        page("from_ec4_changed_b11", "from_ec4/changed", "table", 2, -1);
        page("from_ec4_changed_b11_hoanna", "from_ec4/changed", "table", 3, -1);
        page("corruption_body_b11", "corruption/body", "table", 0, -1);
        page("corruption_matrix_b11", "corruption/matrix", "table", 0, -1);
        page("hoanna_radiation_b11", "hoanna/radiation", "kv", 0, -1);
        page("start_numbers_b11", "start/numbers", "h", 6, -1);
        page("start_mrucu_b11", "start/mrucu", null, 0, -1);
        page("computer_seal_field_fine_print_b11", "computer/seal_field", "list", 3, -1);
        lookupStep("lookup_mru_converter", () -> new ItemStack(com.flameforge.essentialcraft5.registry.ECConverters.MRU_CONVERTER.get()));
    }

    private static void structure3dGuidePages() {
        page("s3d_wind_rune", "wind/wind_rune", "structure", 0, -1);
        page("s3d_mithriline_furnace", "mithriline/furnace", "structure", 0, -1);
        page("s3d_mithriline_furnace_cut0", "mithriline/furnace", "structure", 0, 0);
        page("s3d_ley_condenser", "ley/ley_condenser", "structure", 0, -1);
        page("s3d_solar_prism_code", "solar/solar_prism", "structure", 0, -1);
        page("s3d_solar_prism_layers", "solar/solar_prism", "structure", 1, -1);
        page("s3d_heat_generator", "generators/heat_generator", "structure", 0, -1);
        page("s3d_enrichment_controller", "enrichment/controller", "structure", 0, -1);
        page("s3d_pentacle_tier_three", "pentacle/tier_three", "structure", 0, -1);
        page("s3d_demonic_pentacle", "demons/demonic_pentacle", "structure", 0, -1);
        page("s3d_tesla_coil", "tesla/mru_coil", "structure", 0, -1);
        page("s3d_reactor", "tesla/reactor", "structure", 0, -1);
        page("s3d_ember_forge", "void_machines/ember_forge", "structure", 0, -1);
        page("s3d_enchant_amplifier", "devices/enchant_amplifier", "structure", 0, -1);
        page("s3d_enchant_ascender", "devices/enchant_ascender", "structure", 0, -1);
        page("s3d_magical_enchanter", "devices/magical_enchanter", "structure", 0, -1);
        page("s3d_cold_distillator", "generators/cold_distillator", "structure", 0, -1);
        page("s3d_crystal_extractor", "essence/crystal_extractor", "structure", 0, -1);
        page("s3d_crystal_controller", "essence/crystal_controller", "structure", 0, -1);
        page("s3d_magical_mirror", "logistics/magical_mirror", "structure", 0, -1);
        structureAngles("s3d_mithriline_furnace_top", "mithriline/furnace", 20F, 80F);
        structureAngles("s3d_wind_rune_side", "wind/wind_rune", 10F, 8F);
        structureHover("s3d_wind_rune_hover", "wind/wind_rune");
        structureHover("s3d_solar_prism_hover", "solar/solar_prism");
        guideSteps.add(new GuideStep(null, mc -> GuideScreen.showroomStructureFlat(true), 1));
        page("s3d_flat_mithriline_furnace", "mithriline/furnace", "structure", 0, -1);
        guideSteps.add(new GuideStep(null, mc -> GuideScreen.showroomStructureFlat(false), 1));
    }

    private static void structureHover(String name, String entry) {
        page(null, entry, "structure", 0, -1);
        guideSteps.add(new GuideStep(null, mc -> {
            int[] at = GuideScreen.showroomStructureCenter();
            if (at != null) {
                GuideScreen.showroomMouse(at[0], at[1]);
            }
        }, 4));
        guideSteps.add(new GuideStep(name, mc -> { }, 2));
        guideSteps.add(new GuideStep(null, mc -> GuideScreen.showroomMouse(1, 1), 1));
    }

    private static void structureAngles(String name, String entry, float yaw, float pitch) {
        page(null, entry, "structure", 0, -1);
        guideSteps.add(new GuideStep(null, mc -> {
            if (mc.screen instanceof GuideScreen screen) {
                screen.showroomStructureAngles(yaw, pitch);
            }
        }, 3));
        guideSteps.add(new GuideStep(name, mc -> { }, 2));
    }

    private static void condenserGuidePages() {
        page("ley_condenser", "ley/ley_condenser", null, 0, -1);
        page("ley_condenser_recipe", "ley/ley_condenser", "recipe", 0, -1);
        page("ley_condenser_structure", "ley/ley_condenser", "structure", 0, -1);
        page("ley_condenser_list", "ley/ley_condenser", "list", 0, -1);
        page("ley_condensing", "ley/condensing", null, 0, -1);
        page("ley_condensing_table", "ley/condensing", "table", 0, -1);
        page("ley_condensing_list", "ley/condensing", "list", 0, -1);
        page("ley_projector_later", "ley/ley_projector", "tip", 2, -1);
        page("hologram_math_cores_condenser", "hologram/math_cores", "p", 2, -1);
        page("computer_costs_condenser", "computer/costs", "p", 2, -1);
        page("logistics_after_main_line_ley", "logistics/after_main_line", "list", 0, -1);
        lookupStep("lookup_ley_condenser", () -> new ItemStack(com.flameforge.essentialcraft5.registry.ECLeyCondenser.LEY_CONDENSER.get()));
    }

    private static void lookupStep(String name, java.util.function.Supplier<ItemStack> stack) {
        guideSteps.add(new GuideStep(null, mc -> {
            mc.setScreen(null);
            mc.getToasts().clear();
            if (mc.player != null) {
                mc.setScreen(new InventoryScreen(mc.player));
            }
        }, 10));
        guideSteps.add(new GuideStep(name, mc -> {
            boolean found = GuideClient.lookup(stack.get(), mc.screen);
            EssentialCraft5.LOGGER.info("[showroom] 查阅 {}：{}", name, found ? "查到了" : "查不到");
        }, 30));
        guideSteps.add(new GuideStep(null, mc -> mc.setScreen(null), 2));
    }

    private static void gameMode(MinecraftServer server, String mode) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "gamemode " + mode + " @a");
        EssentialCraft5.LOGGER.info("[showroom] 游戏模式改成 {}", mode);
    }

    // 冻结时电弧不走限速。换倍数锚定那张：数值速查滚到第 3 张键值表，换成 1 倍后那张表应当还在视口顶上
    private static void guideKeyFrames() {
        for (int ms : GUIDE_INTRO_FRAMES) {
            guideSteps.add(new GuideStep(null, mc -> {
                GuideScreen.setShowroomFreeze(ms);
                mc.setScreen(null);
                mc.getToasts().clear();
                GuideScreenOpener.open(null);
            }, 8));
            guideSteps.add(new GuideStep("03_guide_intro_" + ms, mc -> mc.getToasts().clear(), 2));
        }
        for (int ms : GUIDE_QUICK_FRAMES) {
            guideSteps.add(new GuideStep(null, mc -> {
                GuideScreen.setShowroomFreeze(ms);
                mc.setScreen(null);
                mc.getToasts().clear();
                ItemStack stone = new ItemStack(com.flameforge.essentialcraft5.registry.ECBootstrap.SOUL_STONE.get());
                if (!GuideClient.lookup(stone, null)) {
                    EssentialCraft5.LOGGER.warn("[showroom] 研究手册里查不到灵魂石（短开场关键帧）");
                }
            }, 8));
            guideSteps.add(new GuideStep("03_guide_quick_" + ms, mc -> mc.getToasts().clear(), 2));
        }
        guideSteps.add(new GuideStep(null, mc -> {
            GuideScreen.setShowroomFreeze(-1F);
            mc.setScreen(null);
        }, 2));
        for (int ms : GUIDE_CLOSE_FRAMES) {
            guideSteps.add(new GuideStep(null, mc -> {
                GuideScreen.setShowroomCloseFreeze(-1F);
                mc.setScreen(null);
                mc.getToasts().clear();
                GuideScreenOpener.open(null);
                if (mc.screen instanceof GuideScreen screen) {
                    screen.showroomHome();
                }
            }, 6));
            guideSteps.add(new GuideStep(null, mc -> {
                GuideScreen.setShowroomCloseFreeze(ms);
                if (mc.screen instanceof GuideScreen screen) {
                    screen.onClose();
                }
            }, 3));
            guideSteps.add(new GuideStep("03_guide_close_" + ms, mc -> mc.getToasts().clear(), 1));
        }
        guideSteps.add(new GuideStep(null, mc -> {
            GuideScreen.setShowroomCloseFreeze(-1F);
            mc.setScreen(null);
        }, 2));
        guideSteps.add(new GuideStep(null, mc -> {
            mc.setScreen(null);
            mc.getToasts().clear();
            GuideScreenOpener.open(null);
            if (mc.screen instanceof GuideScreen screen) {
                int block = screen.showroomFindBlock("start/numbers", "kv", 2);
                if (!screen.showroomOpen("start/numbers", block)) {
                    EssentialCraft5.LOGGER.warn("[showroom] 研究手册没有条目 start/numbers，锚定截图拍的是首页");
                }
            }
        }, 25));
        guideSteps.add(new GuideStep("anchor_x2", mc -> mc.getToasts().clear(), 1));
        guideSteps.add(new GuideStep(null, mc -> {
            GuideScreen.setShowroomGuideScale(1);
            EssentialCraft5.LOGGER.info("[showroom] 研究手册换成 1 倍：{}", GuideScreen.showroomScaleInfo());
        }, 10));
        guideSteps.add(new GuideStep("anchor_x1", mc -> mc.getToasts().clear(), 1));
        guideSteps.add(new GuideStep(null, mc -> {
            GuideScreen.setShowroomGuideScale(0);
            mc.setScreen(null);
        }, 2));
    }

    // 电弧限速是两次亮起至少隔 350ms、任意一秒至多 3 次，所以相邻两次触发之间至少等 9 刻，连着几次之后等 25 刻让窗口清空。
    // 悬停用假鼠标，不动真鼠标
    private static void arcSteps() {
        guideSteps.add(new GuideStep(null, mc -> {
            mc.setScreen(null);
            mc.getToasts().clear();
            GuideScreen.showroomMouse(1, 1);
            GuideScreenOpener.open(null);
            if (mc.screen instanceof GuideScreen screen) {
                screen.showroomHome();
            }
        }, 25));
        guideSteps.add(new GuideStep(null, mc -> {
            GuideScreen.setShowroomWipe(0.45F);
            if (mc.screen instanceof GuideScreen screen) {
                screen.showroomOpen("elements/rituals", -1);
            }
        }, 3));
        guideSteps.add(new GuideStep("wipe_arc_to_read", mc -> mc.getToasts().clear(), 1));
        guideSteps.add(new GuideStep(null, mc -> GuideScreen.setShowroomWipe(-1F), 10));
        guideSteps.add(new GuideStep(null, mc -> {
            GuideScreen.setShowroomWipe(0.45F);
            if (mc.screen instanceof GuideScreen screen) {
                screen.showroomHome();
            }
        }, 3));
        guideSteps.add(new GuideStep("wipe_arc_to_home", mc -> mc.getToasts().clear(), 1));
        guideSteps.add(new GuideStep(null, mc -> GuideScreen.setShowroomWipe(-1F), 25));
        // 鼠标刚移上格子（悬停火花亮起）、约 200ms 后就点下去：翻页电弧不被 350ms 间隔吃掉，悬停火花被收掉
        guideSteps.add(new GuideStep(null, mc -> {
            if (mc.screen instanceof GuideScreen screen) {
                screen.showroomClearArcs();
                screen.showroomHoverTile(2);
            }
        }, 0));
        guideSteps.add(new GuideStep(null, mc -> {
            GuideScreen.setShowroomWipe(0.45F);
            if (mc.screen instanceof GuideScreen screen) {
                screen.showroomOpen("elements/rituals", -1);
            }
        }, 3));
        guideSteps.add(new GuideStep("wipe_arc_after_hover", mc -> mc.getToasts().clear(), 1));
        guideSteps.add(new GuideStep(null, mc -> {
            GuideScreen.setShowroomWipe(-1F);
            GuideScreen.showroomMouse(1, 1);
        }, 4));
        guideSteps.add(new GuideStep(null, mc -> {
            if (mc.screen instanceof GuideScreen screen) {
                screen.showroomHome();
            }
        }, 30));
        guideSteps.add(new GuideStep(null, mc -> {
            GuideScreen.setShowroomArcAge(60F);
            if (mc.screen instanceof GuideScreen screen) {
                screen.showroomClearArcs();
                screen.showroomHoverTile(2);
            }
        }, 4));
        guideSteps.add(new GuideStep("hover_arc_tile", mc -> mc.getToasts().clear(), 1));
        guideSteps.add(new GuideStep(null, mc -> {
            if (mc.screen instanceof GuideScreen screen) {
                screen.showroomClearArcs();
                screen.showroomHoverContinue();
            }
        }, 9));
        guideSteps.add(new GuideStep("hover_arc_next", mc -> mc.getToasts().clear(), 1));
        guideSteps.add(new GuideStep(null, mc -> {
            if (mc.screen instanceof GuideScreen screen) {
                screen.showroomClearArcs();
                screen.showroomHoverNav(0);
            }
        }, 9));
        guideSteps.add(new GuideStep("hover_arc_nav", mc -> mc.getToasts().clear(), 1));
        String[] ambient = {"ambient_arc_header", "ambient_arc_footer", "ambient_arc_edge", "ambient_arc_outside"};
        for (int site = 0; site < ambient.length; site++) {
            int force = site;
            guideSteps.add(new GuideStep(null, mc -> {
                GuideScreen.showroomMouse(1, 1);
                if (mc.screen instanceof GuideScreen screen) {
                    screen.showroomClearArcs();
                }
                GuideScreen.showroomAmbientArc(force);
            }, 9));
            guideSteps.add(new GuideStep(ambient[site], mc -> mc.getToasts().clear(), 1));
        }
        guideSteps.add(new GuideStep(null, mc -> {
            GuideScreen.setShowroomArcAge(-1F);
            GuideScreen.showroomMouse(-1, -1);
            mc.setScreen(null);
        }, 2));
    }

    // entry 为 null 是首页，type 为 null 是篇首，layer 为 -1 是默认层
    private static void page(String name, @Nullable String entry, @Nullable String type, int nth, int layer) {
        guideSteps.add(new GuideStep(null, mc -> {
            mc.setScreen(null);
            mc.getToasts().clear();
            GuideScreenOpener.open(null);
            if (entry == null && mc.screen instanceof GuideScreen screen) {
                screen.showroomHome();
            }
            if (entry != null && mc.screen instanceof GuideScreen screen) {
                int block = type == null ? -1 : screen.showroomFindBlock(entry, type, nth);
                if (type != null && block < 0) {
                    EssentialCraft5.LOGGER.warn("[showroom] 研究手册 {} 里没有第 {} 个 {} 块，拍篇首", entry, nth + 1, type);
                }
                if (!screen.showroomOpen(entry, block)) {
                    EssentialCraft5.LOGGER.warn("[showroom] 研究手册没有条目 {}，跳过", entry);
                }
            }
        }, 25));
        if (layer >= 0) {
            guideSteps.add(new GuideStep(null, mc -> {
                if (mc.screen instanceof GuideScreen screen) {
                    screen.showroomSelectLayer(layer);
                }
            }, 3));
        }
        guideSteps.add(new GuideStep(null, mc -> { }, 11));
        // 进世界头几秒原版的「新配方已解锁」提示会一直冒出来：拍之前清一次，免得盖住顶栏
        guideSteps.add(new GuideStep(name, mc -> mc.getToasts().clear(), 1));
    }

    private static void shot(Minecraft mc, String name) {
        Screenshot.grab(mc.gameDirectory, "ec5_" + name + ".png", mc.getMainRenderTarget(),
                message -> EssentialCraft5.LOGGER.info("[showroom] 截图 {}", name));
        GuiAudit.record(mc, name);
    }
}
