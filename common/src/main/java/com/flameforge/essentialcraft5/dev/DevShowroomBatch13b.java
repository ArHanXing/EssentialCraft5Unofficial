package com.flameforge.essentialcraft5.dev;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.api.ECCapabilities;
import com.flameforge.essentialcraft5.corruption.Affliction;
import com.flameforge.essentialcraft5.corruption.Afflictions;
import com.flameforge.essentialcraft5.item.InquisitoriumArmorEvents;
import com.flameforge.essentialcraft5.item.MRUStaffItem;
import com.flameforge.essentialcraft5.item.VerdictBladeItem;
import com.flameforge.essentialcraft5.item.WindGearEvents;
import com.flameforge.essentialcraft5.item.attunement.Attunement;
import com.flameforge.essentialcraft5.item.ember.EmberKind;
import com.flameforge.essentialcraft5.item.ember.ForgedSwordData;
import com.flameforge.essentialcraft5.item.ember.ForgedSwordData.Element;
import com.flameforge.essentialcraft5.registry.ECEmberForge;
import com.flameforge.essentialcraft5.registry.ECGear;
import com.flameforge.essentialcraft5.registry.ECInquisitorium;
import com.flameforge.essentialcraft5.registry.ECVoidArmor;
import com.flameforge.essentialcraft5.registry.ECWindGear;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredItem;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import java.util.function.Supplier;

public final class DevShowroomBatch13b {

    private DevShowroomBatch13b() {
    }

    private static final List<Entity> SPAWNED = new ArrayList<>();
    private static final List<Husk> VERDICT_TARGETS = new ArrayList<>();
    @Nullable
    private static Husk convictionTarget;
    private static boolean built;

    static void build(ServerLevel level, ServerPlayer player, IntFunction<BlockPos> sceneBase, int firstIndex) {
        built = true;
        buildGalleryAndChargeBar(level, sceneBase.apply(firstIndex));
        buildAirJump(sceneBase.apply(firstIndex + 1));
        buildConviction(sceneBase.apply(firstIndex + 2));
        buildVerdict(sceneBase.apply(firstIndex + 3));
        buildScreens();
    }

    static void finish(ServerPlayer player) {
        if (!built) {
            return;
        }
        player.setGameMode(GameType.CREATIVE);
        Afflictions.clear(player);
        InquisitoriumArmorEvents.forgetForTest(player);
        undress(player);
        hold(player, ItemStack.EMPTY);
        for (Entity entity : SPAWNED) {
            if (!entity.isRemoved()) {
                entity.discard();
            }
        }
        SPAWNED.clear();
        VERDICT_TARGETS.clear();
        convictionTarget = null;
    }

    static void clientFinish(Minecraft mc) {
        if (built) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
        }
    }

    private static Vec3 at(BlockPos base, double dx, double dy, double dz) {
        return DevShowroom.at(base, dx, dy, dz);
    }

    private static void scene(String name, @Nullable Consumer<ServerPlayer> prepare, @Nullable Vec3 eye, @Nullable Vec3 target, int delay,
                              @Nullable Consumer<Minecraft> client) {
        DevShowroom.scenes.add(new DevShowroom.SceneShot(name, prepare, eye, target, delay, client, null));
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

    // 先设阶再充：虚空、魔力防护的容量随阶变大，先按 0 阶充满再升阶就只剩一半
    private static ItemStack attuned(Item item, int stage) {
        ItemStack stack = new ItemStack(item);
        Attunement.set(stack, Math.min(stage, Attunement.maxStage(stack)), 0);
        return charged(stack, 1F);
    }

    private static ItemStack charged(ItemStack stack, float fraction) {
        ECCapabilities.mruItem(stack).ifPresent(handler -> handler.setMRU(Math.round(handler.getMaxMRU() * fraction)));
        return stack;
    }

    private static ForgedSwordData forged() {
        List<ResourceLocation> embers = List.of(EmberKind.COMMON.id(), EmberKind.FLAME.id(), EmberKind.COMMON.id(), EmberKind.FLAME.id());
        List<ResourceLocation> foci = List.of(Element.FIRE.focus(), Element.FIRE.focus(), Element.FIRE.focus(), Element.FIRE.focus());
        return new ForgedSwordData(embers, foci, Element.WATER, Element.FIRE);
    }

    private static ItemStack verdictBlade(int stage) {
        ItemStack stack = MRUStaffItem.full(ECEmberForge.VERDICT_BLADE.get());
        forged().writeTo(stack);
        Attunement.set(stack, stage, 0);
        return stack;
    }

    private static ItemStack emberSword(int stage) {
        ItemStack stack = MRUStaffItem.full(ECEmberForge.FORGED_ELEMENTAL_SWORD.get());
        forged().writeTo(stack);
        Attunement.set(stack, stage, 0);
        return stack;
    }

    private static List<ItemStack> set(List<? extends DeferredItem<? extends ArmorItem>> pieces, int stage, float fraction) {
        List<ItemStack> stacks = new ArrayList<>(pieces.size());
        for (DeferredItem<? extends ArmorItem> piece : pieces) {
            stacks.add(charged(attuned(piece.get(), stage), fraction));
        }
        return stacks;
    }

    private static void wear(ServerPlayer player, List<ItemStack> pieces) {
        for (ItemStack piece : pieces) {
            if (piece.getItem() instanceof ArmorItem armor) {
                player.setItemSlot(armor.getEquipmentSlot(), piece);
            }
        }
    }

    private static void undress(ServerPlayer player) {
        for (EquipmentSlot slot : Attunement.ARMOR_SLOTS) {
            player.setItemSlot(slot, ItemStack.EMPTY);
        }
    }

    private static List<DeferredItem<? extends ArmorItem>> mhs() {
        return List.of(ECGear.MHS_HELMET, ECGear.MHS_CHESTPLATE, ECGear.MHS_LEGGINGS, ECGear.MHS_BOOTS);
    }

    private static List<DeferredItem<? extends ArmorItem>> wind() {
        return List.of(ECWindGear.WIND_HELMET, ECWindGear.WIND_CHESTPLATE, ECWindGear.WIND_LEGGINGS, ECWindGear.WIND_BOOTS);
    }

    private static List<DeferredItem<? extends ArmorItem>> voidSet() {
        return List.of(ECVoidArmor.VOID_HELMET, ECVoidArmor.VOID_CHESTPLATE, ECVoidArmor.VOID_LEGGINGS, ECVoidArmor.VOID_BOOTS);
    }

    private static List<DeferredItem<? extends ArmorItem>> inquisitorium() {
        return List.of(ECInquisitorium.INQUISITORIUM_HELMET, ECInquisitorium.INQUISITORIUM_CHESTPLATE, ECInquisitorium.INQUISITORIUM_LEGGINGS,
                ECInquisitorium.INQUISITORIUM_BOOTS);
    }

    private static ArmorStand armorStand(ServerLevel level, double x, double y, double z) {
        ArmorStand stand = EntityType.ARMOR_STAND.create(level);
        if (stand == null) {
            throw new IllegalStateException("生成不了盔甲架");
        }
        stand.moveTo(x, y, z, 0F, 0F);
        stand.setYHeadRot(0F);
        stand.setYBodyRot(0F);
        stand.setShowArms(true);
        stand.setNoBasePlate(true);
        return stand;
    }

    @Nullable
    private static Husk husk(ServerLevel level, Vec3 pos) {
        Husk husk = EntityType.HUSK.create(level);
        if (husk == null) {
            EssentialCraft5.LOGGER.warn("[showroom] 生成不了尸壳");
            return null;
        }
        husk.moveTo(pos.x, pos.y, pos.z, 0F, 0F);
        husk.setYHeadRot(0F);
        husk.setYBodyRot(0F);
        husk.setNoAi(true);
        husk.setPersistenceRequired();
        AttributeInstance health = husk.getAttribute(Attributes.MAX_HEALTH);
        if (health != null) {
            health.setBaseValue(200D);
        }
        husk.setHealth(husk.getMaxHealth());
        level.addFreshEntity(husk);
        SPAWNED.add(husk);
        return husk;
    }

    private static void buildGalleryAndChargeBar(ServerLevel level, BlockPos base) {
        List<List<DeferredItem<? extends ArmorItem>>> sets = List.of(mhs(), wind(), voidSet(), inquisitorium());
        for (int i = 0; i < sets.size(); i++) {
            ArmorStand stand = armorStand(level, base.getX() - 3.5D + i * 2, base.getY(), base.getZ() - 3.5D);
            for (ItemStack piece : set(sets.get(i), Attunement.MAX_STAGE, 1F)) {
                if (piece.getItem() instanceof ArmorItem armor) {
                    stand.setItemSlot(armor.getEquipmentSlot(), piece);
                }
            }
            level.addFreshEntity(stand);
            SPAWNED.add(stand);
        }
        ArmorStand swords = armorStand(level, base.getX() + 4.5D, base.getY(), base.getZ() - 3.5D);
        swords.setItemSlot(EquipmentSlot.MAINHAND, verdictBlade(VerdictBladeItem.BISECT_STAGE));
        swords.setItemSlot(EquipmentSlot.OFFHAND, emberSword(2));
        level.addFreshEntity(swords);
        SPAWNED.add(swords);

        Vec3 eye = at(base, 0.5, 1.9, 3.0);
        Vec3 look = at(base, 0.5, 1.0, -3.5);
        scene("b13b_armor_gallery", null, eye, look, DevShowroom.FIRST_SCENE_WAIT, null);
        scene("b13b_armor_gallery_close", null, at(base, -0.5, 1.7, 0.2), at(base, -0.5, 1.1, -3.5), 15, null);

        Consumer<Minecraft> hud = mc -> {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.hideGui = false;
        };
        scene("b13b_charge_bar", p -> {
            Afflictions.clear(p);
            wear(p, set(mhs(), 2, 0.6F));
        }, eye, look, 20, hud);
        scene("b13b_charge_bar_low", p -> wear(p, set(mhs(), 2, 0.12F)), eye, look, 10, hud);
        scene("b13b_charge_bar_affliction", p -> Afflictions.give(p, Affliction.HEAVY_HANDS, 1200, 0), eye, look, 15, hud);
        scene("b13b_charge_bar_void", p -> {
            Afflictions.clear(p);
            wear(p, set(voidSet(), 1, 0.45F));
        }, eye, look, 15, hud);
    }

    // 创造模式能飞，空中跳不认，所以临时切生存；两张之间隔着 delay 加 5 刻，掉得不多，第二跳时离地面还远
    private static void buildAirJump(BlockPos base) {
        Consumer<ServerPlayer> lift = p -> {
            Afflictions.clear(p);
            undress(p);
            wear(p, set(wind(), 2, 1F));
            p.setGameMode(GameType.SURVIVAL);
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            p.resetFallDistance();
            p.connection.teleport(base.getX() + 0.5D, base.getY() + 9D, base.getZ() - 3.5D, 180F, 25F);
        };
        Consumer<Minecraft> thirdPerson = mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        scene("b13b_wind_air_jump_fall", lift, null, null, 6, thirdPerson);
        scene("b13b_wind_air_jump", null, null, null, 3, mc -> jumpOnce(mc, 0));
        scene("b13b_wind_air_jump_second", null, null, null, 3, mc -> jumpOnce(mc, 1));
    }

    // used 为这次离地以后已经跳过几次
    private static void jumpOnce(Minecraft mc, int used) {
        LocalPlayer player = mc.player;
        if (player == null) {
            return;
        }
        if (WindGearEvents.airJump(player, used)) {
            WindGearEvents.airJumpEffects(player);
        } else {
            EssentialCraft5.LOGGER.warn("[showroom] 空中跳没跳起来（第 {} 次；在地上 {}，能飞 {}）", used + 1, player.onGround(),
                    player.getAbilities().mayfly);
        }
    }

    private static void buildConviction(BlockPos base) {
        Vec3 eye = at(base, 0.5, 1.8, 0.5);
        Vec3 look = at(base, 0.5, 1.2, -3.5);
        Consumer<ServerPlayer> stand = p -> {
            // 上一张还在空中：先回创造模式（不摔），再脱掉风之护甲
            p.setGameMode(GameType.CREATIVE);
            undress(p);
            easy(p);
            wear(p, set(inquisitorium(), InquisitoriumArmorEvents.CONVICTION_STAGE, 1F));
            if (convictionTarget == null || !convictionTarget.isAlive()) {
                convictionTarget = husk(p.serverLevel(), at(base, 0.5, 0, -3.5));
            }
        };
        Consumer<Minecraft> firstPerson = mc -> mc.options.setCameraType(CameraType.FIRST_PERSON);
        scene("b13b_conviction_stand", stand, eye, look, 30, firstPerson);
        Consumer<ServerPlayer> convict = p -> {
            InquisitoriumArmorEvents.forgetForTest(p);
            if (convictionTarget == null || !InquisitoriumArmorEvents.convict(p, convictionTarget)) {
                EssentialCraft5.LOGGER.warn("[showroom] 定罪没记上（全套阶 {}）", InquisitoriumArmorEvents.setStage(p));
            }
        };
        scene("b13b_conviction", convict, eye, look, 3, null);
    }

    private static void buildVerdict(BlockPos base) {
        Vec3 eye = at(base, 0.5, 1.62, -3.5);
        Vec3 look = at(base, 0.5, 1.62 - 4.2, -8.5);
        Consumer<ServerPlayer> stance = p -> {
            undress(p);
            InquisitoriumArmorEvents.forgetForTest(p);
            easy(p);
            hold(p, verdictBlade(3));
            p.getCooldowns().removeCooldown(ECEmberForge.VERDICT_BLADE.get());
            VERDICT_TARGETS.removeIf(husk -> !husk.isAlive());
            if (VERDICT_TARGETS.isEmpty()) {
                double[][] spots = {{-2.5, -1.5}, {-1.0, -3.0}, {1.0, -3.0}, {2.5, -1.5}, {0.0, -4.5}};
                for (double[] spot : spots) {
                    Husk husk = husk(p.serverLevel(), at(base, 0.5 + spot[0], 0, -3.5 + spot[1]));
                    if (husk != null) {
                        VERDICT_TARGETS.add(husk);
                    }
                }
            }
        };
        Consumer<Minecraft> thirdPerson = mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        scene("b13b_verdict_stance", stance, eye, look, 30, thirdPerson);
        Consumer<ServerPlayer> judgment = p -> {
            VerdictBladeItem.Judgment result = VerdictBladeItem.judgment(p, p.getItemInHand(InteractionHand.MAIN_HAND));
            if (result.outcome() != VerdictBladeItem.Outcome.DONE) {
                EssentialCraft5.LOGGER.warn("[showroom] 断罪没放出来：{}", result.outcome());
            }
        };
        scene("b13b_verdict_judgment", judgment, null, null, 3, null);
        scene("b13b_verdict_after", p -> hold(p, ItemStack.EMPTY), at(base, 0.5, 2.4, 2.0), at(base, 0.5, 0.8, -6.0), 15,
                mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
    }

    private static void buildScreens() {
        tooltip("b13b_mhs_chestplate_stage0", () -> attuned(ECGear.MHS_CHESTPLATE.get(), 0));
        tooltip("b13b_mhs_chestplate_stage2", () -> charged(attuned(ECGear.MHS_CHESTPLATE.get(), 2), 0.7F));
        tooltip("b13b_wind_chestplate_stage0", () -> attuned(ECWindGear.WIND_CHESTPLATE.get(), 0));
        tooltip("b13b_wind_chestplate_stage3", () -> attuned(ECWindGear.WIND_CHESTPLATE.get(), 3));
        tooltip("b13b_void_chestplate_stage3", () -> attuned(ECVoidArmor.VOID_CHESTPLATE.get(), 3));
        tooltip("b13b_void_boots_stage2", () -> attuned(ECVoidArmor.VOID_BOOTS.get(), 2));
        tooltip("b13b_inquisitorium_chestplate_stage0", () -> attuned(ECInquisitorium.INQUISITORIUM_CHESTPLATE.get(), 0));
        tooltip("b13b_inquisitorium_chestplate_stage4", () -> attuned(ECInquisitorium.INQUISITORIUM_CHESTPLATE.get(), InquisitoriumArmorEvents.TOP_STAGE));
        tooltip("b13b_verdict_blade_stage1", () -> verdictBlade(1));
        tooltip("b13b_verdict_blade_stage5", () -> verdictBlade(VerdictBladeItem.BISECT_STAGE));
        tooltip("b13b_ember_sword_stage2", () -> emberSword(2));
    }

    private static void tooltip(String name, Supplier<ItemStack> stack) {
        DevShowroom.screens.add(new DevShowroom.ScreenShot(name, p -> { }, p -> {
            ItemStack shown = stack.get();
            Minecraft.getInstance().execute(() -> {
                Minecraft mc = Minecraft.getInstance();
                mc.getToasts().clear();
                mc.setScreen(new TooltipShot(shown));
            });
        }));
    }

    private static final class TooltipShot extends Screen {
        private final ItemStack stack;

        TooltipShot(ItemStack stack) {
            super(Component.empty());
            this.stack = stack;
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            renderBackground(graphics, mouseX, mouseY, partialTick);
            graphics.renderItem(stack, 16, 16);
            graphics.renderTooltip(font, stack, 30, 30);
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }
    }
}
