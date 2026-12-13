package com.flameforge.essentialcraft5.client;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.corruption.Affliction;
import com.flameforge.essentialcraft5.corruption.Afflictions;
import com.flameforge.essentialcraft5.registry.ECCorruption;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.resources.sounds.EntityBoundSoundInstance;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

// 原作 renderParadox 的调用在 1.12 版里被注释掉了，发作那一段老玩家从没见过，这里照原作的设计做出来，只砍掉自定义天空。
// 原作往上飘挂在每帧的界面渲染上，60 帧时每 tick +0.12，超过重力会一路飞上天、被当成飞行踢下线；这里按每 tick +0.04 算。
// 假爆炸音原作每 tick 两声，这里隔几 tick 一声，免得占满音效通道；白闪改成渐隐；「隐藏闪电闪烁」开着时不画黑屏白闪，「画面扭曲效果」为 0 时不加滤镜。
// 滤镜只在没有别的后处理效果时加，只关自己加的，关完按当前视角恢复；效果一没就复原，牛奶清不掉。
@Mod.EventBusSubscriber(modid = EssentialCraft5.MODID, value = Dist.CLIENT)
public final class CorruptionClient {

    /** 一次发作多长（原作 currentParadoxTicks = 200） */
    static final int EPISODE_TICKS = 200;
    static final int FLASH_TICKS = 10;
    /** 剩余多少 tick 以下才会发作（原作 duration &lt; 1700） */
    static final int EPISODE_START_BELOW = 1700;
    /** 开头的滤镜在剩余多少 tick 以下关掉（原作 duration &lt; 1600） */
    static final int OPENING_END_BELOW = 1600;
    /** 剩余多少 tick 以下全部停下（原作 duration &gt; 100 才跑） */
    static final int QUIET_BELOW = 100;
    /** 心跳间隔（原作 duration % 100 == 0） */
    static final int HEARTBEAT_INTERVAL = 100;
    /** 没在发作时每 tick 开始发作的几率（原作 0.005F） */
    static final float EPISODE_CHANCE = 0.005F;
    static final int EXPLOSION_SOUND_INTERVAL = 4;
    /** 往上飘每 tick 加多少竖直速度（原作 motionY += 0.04F） */
    static final double FLOAT_PER_TICK = 0.04D;
    static final int FRESH_TICKS = 40;

    private static final ResourceLocation OPENING_SHADER = shader("art");
    /** 四种发作的滤镜（原作 setShaders(5 / 16 / 12 / 8)，1.20.1 的 GameRenderer.EFFECTS 顺序和 1.12 相同） */
    private static final ResourceLocation[] EPISODE_SHADERS = {shader("pencil"), shader("desaturate"), shader("phosphor"), shader("flip")};
    /** 发作 0 的粉尘（原作 REDSTONE 粒子传了 -1 的红色分量，画出来是黑的；这里取发黑的暗红） */
    private static final DustParticleOptions DARK_DUST = new DustParticleOptions(new Vector3f(0.12F, 0F, 0F), 1F);

    private static final RandomSource RANDOM = RandomSource.create();

    private static boolean hadEffect;
    private static boolean episodeActive;
    private static int episode = -1;
    private static int episodeTicks;
    @Nullable
    private static String loadedShader;
    private static boolean explosionActive;
    private static double explosionX;
    private static double explosionY;
    private static double explosionZ;

    private CorruptionClient() {
    }

    private static ResourceLocation shader(String name) {
        return ResourceLocation.withDefaultNamespace("shaders/post/" + name + ".json");
    }

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            if (hadEffect || loadedShader != null) {
                reset(mc);
                hadEffect = false;
            }
            return;
        }
        if (mc.isPaused()) {
            return;
        }
        int duration = Afflictions.remaining(player, Affliction.PARADOX);
        if (duration <= 0) {
            if (hadEffect) {
                reset(mc);
                hadEffect = false;
            }
            return;
        }
        if (!hadEffect) {
            hadEffect = true;
            start(mc, player, duration);
        }
        if (duration <= QUIET_BELOW) {
            reset(mc);
            return;
        }
        if (duration % HEARTBEAT_INTERVAL == 0) {
            playAt(player, ECCorruption.HEARTBEAT.get(), SoundSource.PLAYERS, 1F, 1F);
        }
        if (episodeTicks > 0) {
            --episodeTicks;
        }
        if (episodeTicks == 0 && duration < OPENING_END_BELOW) {
            episodeActive = false;
            episode = -1;
            explosionActive = false;
            unloadShader(mc);
        }
        if (duration < EPISODE_START_BELOW && !episodeActive && RANDOM.nextFloat() < EPISODE_CHANCE) {
            episode = RANDOM.nextInt(EPISODE_SHADERS.length);
            episodeTicks = EPISODE_TICKS;
            episodeActive = true;
        }
        if (episodeActive) {
            tickEpisode(mc, player);
        }
    }

    // 换维度、重生时本地玩家对象会换掉、效果重新发过来，所以耳鸣只在刚给上的 2 秒内响。
    // 耳鸣用跟着玩家走的 EntityBoundSoundInstance，不用 playAt：定点声音按 16 × 音量格线性衰减，疾跑 3 秒就听不见了。
    // 原作靠音量 100 把衰减距离拉到 1600 格，效果等于跟着人；不照抄是因为那样「玩家」音量滑块调低了也还是满音量。
    // 心跳很短，照旧 playAt。
    private static void start(Minecraft mc, LocalPlayer player, int duration) {
        if (duration >= Afflictions.PARADOX_TICKS - FRESH_TICKS) {
            mc.getSoundManager().play(new EntityBoundSoundInstance(ECCorruption.TINNITUS.get(), SoundSource.PLAYERS, 1F, 1F, player, RANDOM.nextLong()));
        }
        if (duration >= OPENING_END_BELOW) {
            loadShader(mc, OPENING_SHADER);
        }
    }

    private static void tickEpisode(Minecraft mc, LocalPlayer player) {
        int t = episodeTicks;
        switch (episode) {
            case 0 -> {
                if (t == EPISODE_TICKS - 1) {
                    playAt(player, SoundEvents.AMBIENT_CAVE.value(), SoundSource.AMBIENT, 1F, 0.5F);
                    loadShader(mc, EPISODE_SHADERS[0]);
                }
                if (t >= FLASH_TICKS) {
                    for (int i = 0; i < 20; i++) {
                        mc.level.addParticle(DARK_DUST, player.getX() + spread(16D), player.getY() + spread(16D), player.getZ() + spread(16D), 0D, 0D, 0D);
                    }
                }
            }
            case 1, 3 -> {
                if (t == EPISODE_TICKS - FLASH_TICKS) {
                    loadShader(mc, EPISODE_SHADERS[episode]);
                }
                if (episode == 3) {
                    player.setDeltaMovement(player.getDeltaMovement().add(0D, FLOAT_PER_TICK, 0D));
                }
            }
            case 2 -> {
                if (t == EPISODE_TICKS - FLASH_TICKS) {
                    loadShader(mc, EPISODE_SHADERS[2]);
                }
                if (t < EPISODE_TICKS - FLASH_TICKS && t > FLASH_TICKS) {
                    tickFakeExplosion(mc, player, t);
                }
            }
            default -> {
            }
        }
        if (t <= FLASH_TICKS) {
            unloadShader(mc);
        }
    }

    /** 原作：在头顶 32 格、水平 ±32 格随机选一点，每 tick 往下落 0.5 格、在那里「爆炸」一次，落到脚下 10 格再重新选点 */
    private static void tickFakeExplosion(Minecraft mc, LocalPlayer player, int t) {
        if (!explosionActive) {
            explosionActive = true;
            explosionX = player.getX() + spread(32D);
            explosionY = player.getY() + 32D;
            explosionZ = player.getZ() + spread(32D);
            return;
        }
        mc.level.addParticle(ParticleTypes.EXPLOSION, explosionX, explosionY, explosionZ, 1D, 0D, 0D);
        if (t % EXPLOSION_SOUND_INTERVAL == 0) {
            mc.level.playLocalSound(explosionX, explosionY, explosionZ, SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS, 3F, 0.5F, true);
        }
        explosionY -= 0.5D;
        if (explosionY < player.getY() - 10D) {
            explosionActive = false;
        }
    }

    private static double spread(double range) {
        return (RANDOM.nextDouble() * 2D - 1D) * range;
    }

    private static void playAt(LocalPlayer player, SoundEvent sound, SoundSource source, float volume, float pitch) {
        player.level().playLocalSound(player.getX(), player.getY(), player.getZ(), sound, source, volume, pitch, false);
    }

    private static void loadShader(Minecraft mc, ResourceLocation id) {
        if (mc.options.screenEffectScale().get() <= 0D || mc.getCameraEntity() != mc.player) {
            return;
        }
        PostChain current = mc.gameRenderer.currentEffect();
        if (current != null && !current.getName().equals(loadedShader)) {
            return;   // 别人的滤镜（旁观视角、别的模组）不抢
        }
        mc.gameRenderer.loadEffect(id);
        PostChain loaded = mc.gameRenderer.currentEffect();
        loadedShader = loaded != null ? loaded.getName() : null;
    }

    private static void unloadShader(Minecraft mc) {
        if (loadedShader == null) {
            return;
        }
        PostChain current = mc.gameRenderer.currentEffect();
        if (current != null && current.getName().equals(loadedShader)) {
            // 按当前视角恢复原版该有的效果（附身苦力怕 / 蜘蛛 / 末影人的旁观视角），自己的视角就是关掉
            Entity camera = mc.getCameraEntity();
            if (camera != null) {
                mc.gameRenderer.checkEntityPostEffect(camera);
            } else {
                mc.gameRenderer.shutdownEffect();
            }
        }
        loadedShader = null;
    }

    private static void reset(Minecraft mc) {
        episodeActive = false;
        episode = -1;
        episodeTicks = 0;
        explosionActive = false;
        unloadShader(mc);
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        reset(Minecraft.getInstance());
        hadEffect = false;
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        if (!episodeActive) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideLightningFlash().get()) {
            return;
        }
        float partial = event.getPartialTick();
        GuiGraphics graphics = event.getGuiGraphics();
        float remaining = episodeTicks - partial;
        if (episodeTicks >= EPISODE_TICKS - FLASH_TICKS) {
            // 开头黑屏：前一半全黑，后一半渐亮
            float alpha = Mth.clamp((remaining - (EPISODE_TICKS - FLASH_TICKS)) / (FLASH_TICKS / 2F), 0F, 1F);
            fill(graphics, alpha, 0x000000);
        } else if (episodeTicks <= FLASH_TICKS) {
            fill(graphics, Mth.clamp(remaining / FLASH_TICKS, 0F, 1F), 0xFFFFFF);
        }
    }

    private static void fill(GuiGraphics graphics, float alpha, int rgb) {
        int a = Mth.clamp((int) (alpha * 255F), 0, 255);
        if (a > 0) {
            graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), a << 24 | rgb);
        }
    }
}
