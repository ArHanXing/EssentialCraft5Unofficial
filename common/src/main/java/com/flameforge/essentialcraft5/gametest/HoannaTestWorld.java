package com.flameforge.essentialcraft5.gametest;

import com.flameforge.essentialcraft5.EssentialCraft5;
import com.flameforge.essentialcraft5.registry.ECHoanna;
import com.flameforge.essentialcraft5.worldgen.hoanna.StructureForecast;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterList;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;

// GameTest 服里有真的海纳尔世界，但种子每次随机；要固定种子的生成器、群系源、结构集从这里拿，不生成区块、不建世界。
// 要一个海纳尔 ServerLevel 的测试不用这个：摆方块的用 setTestHoannaOverride，真传送用 server.getLevel(ECHoanna.LEVEL)。
// vanillaOverworld 是对照组：GameTest 服自己的主世界是超平坦，结构集走平坦预设的覆盖表，测不出东西
public final class HoannaTestWorld {

    // 随便取的固定值；不同测试要不同地形就传自己的种子
    public static final long SEED = 20260929L;
    public static final ResourceLocation DIMENSION_FILE = EssentialCraft5.id("dimension/hoanna.json");

    public record Resolved(LevelStem stem, NoiseBasedChunkGenerator generator, NoiseGeneratorSettings settings,
                           RandomState randomState, ChunkGeneratorStructureState structureState, long seed) {

        public BiomeSource biomeSource() {
            return generator.getBiomeSource();
        }

        // 取维度类型的，和真世界里结构生成的区块一样；对照组没有维度类型，取噪声设置的
        public LevelHeightAccessor height() {
            if (stem != null) {
                DimensionType type = stem.type().value();
                return LevelHeightAccessor.create(type.minY(), type.height());
            }
            return LevelHeightAccessor.create(generator.getMinY(), generator.getGenDepth());
        }

        public StructureForecast.World forecast() {
            return StructureForecast.World.of(structureState, generator, randomState, height());
        }
    }

    private HoannaTestWorld() {
    }

    // 每次调用重新解，几毫秒
    public static Resolved resolve(MinecraftServer server) {
        return resolve(server, SEED);
    }

    public static Resolved resolve(MinecraftServer server, long seed) {
        RegistryAccess access = server.registryAccess();
        JsonElement json = readDimensionJson(server);
        LevelStem stem = LevelStem.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, access), json)
                .getOrThrow(false, error -> {
                    throw new IllegalStateException("解析 " + DIMENSION_FILE + " 失败（先跑 runData？噪声设置是生成的）：" + error);
                });
        if (!(stem.generator() instanceof NoiseBasedChunkGenerator generator)) {
            throw new IllegalStateException("海纳尔的生成器应是 minecraft:noise，实际 " + stem.generator());
        }
        if (!stem.type().is(ECHoanna.DIMENSION_TYPE)) {
            throw new IllegalStateException("海纳尔的维度类型应是 " + ECHoanna.DIMENSION_TYPE.location() + "，实际 " + stem.type());
        }
        NoiseGeneratorSettings settings = generator.generatorSettings().value();
        RandomState randomState = RandomState.create(settings, access.lookupOrThrow(Registries.NOISE), seed);
        ChunkGeneratorStructureState structures = ChunkGeneratorStructureState.createForNormal(randomState, seed, generator.getBiomeSource(),
                access.lookupOrThrow(Registries.STRUCTURE_SET));
        return new Resolved(stem, generator, settings, randomState, structures, seed);
    }

    // stem 是 null，没有维度类型
    public static Resolved vanillaOverworld(MinecraftServer server, long seed) {
        RegistryAccess access = server.registryAccess();
        Holder<NoiseGeneratorSettings> settings = access.registryOrThrow(Registries.NOISE_SETTINGS).getHolderOrThrow(NoiseGeneratorSettings.OVERWORLD);
        Holder<MultiNoiseBiomeSourceParameterList> parameters = access.registryOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST)
                .getHolderOrThrow(MultiNoiseBiomeSourceParameterLists.OVERWORLD);
        NoiseBasedChunkGenerator generator = new NoiseBasedChunkGenerator(MultiNoiseBiomeSource.createFromPreset(parameters), settings);
        RandomState randomState = RandomState.create(settings.value(), access.lookupOrThrow(Registries.NOISE), seed);
        ChunkGeneratorStructureState structures = ChunkGeneratorStructureState.createForNormal(randomState, seed, generator.getBiomeSource(),
                access.lookupOrThrow(Registries.STRUCTURE_SET));
        return new Resolved(null, generator, settings.value(), randomState, structures, seed);
    }

    public static JsonElement readDimensionJson(MinecraftServer server) {
        Resource resource = server.getResourceManager().getResource(DIMENSION_FILE)
                .orElseThrow(() -> new IllegalStateException("数据包里没有 " + DIMENSION_FILE + "（tools/gen/hoanna_biomes.py 生成）"));
        try (Reader reader = resource.openAsReader()) {
            return JsonParser.parseReader(reader);
        } catch (IOException e) {
            throw new UncheckedIOException("读 " + DIMENSION_FILE + " 失败", e);
        }
    }
}
