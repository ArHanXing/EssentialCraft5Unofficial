package com.flameforge.essentialcraft5.datagen;

import com.flameforge.essentialcraft5.EssentialCraft5;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.DataGenerator;
import net.minecraft.data.PackOutput;
import net.minecraft.data.loot.LootTableProvider;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.data.ExistingFileHelper;
import net.neoforged.neoforge.data.event.GatherDataEvent;
import net.neoforged.bus.api.SubscribeEvent;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

// ./gradlew runData 生成到 src/generated/resources，要提交进仓库，生成出来的文件不要手改。
// 原作一个方块战利品表都没有，1.20.1 每个方块都必须有，漏了破坏后什么都不掉。
@EventBusSubscriber(modid = EssentialCraft5.MODID, bus = EventBusSubscriber.Bus.MOD)
public final class ECDataGen {

    private ECDataGen() {
    }

    @SubscribeEvent
    public static void gather(GatherDataEvent event) {
        DataGenerator generator = event.getGenerator();
        PackOutput output = generator.getPackOutput();
        ExistingFileHelper files = event.getExistingFileHelper();
        CompletableFuture<HolderLookup.Provider> lookup = event.getLookupProvider();

        generator.addProvider(event.includeClient(), new ECBlockStateProvider(output, files));
        generator.addProvider(event.includeClient(), new ECItemModelProvider(output, files));
        generator.addProvider(event.includeClient(), new ECLanguageProvider(output, "en_us"));
        generator.addProvider(event.includeClient(), new ECLanguageProvider(output, "zh_cn"));
        generator.addProvider(event.includeClient(), new ECSoundsProvider(output));
        generator.addProvider(event.includeClient(), new ConfigKeysProvider(output));

        generator.addProvider(event.includeServer(), new LootTableProvider(output, Set.of(),
                List.of(new LootTableProvider.SubProviderEntry(ECBlockLoot::new, LootContextParamSets.BLOCK)), lookup));
        ECTagProviders.Blocks blockTags = new ECTagProviders.Blocks(output, lookup, files);
        generator.addProvider(event.includeServer(), blockTags);
        generator.addProvider(event.includeServer(), new ECTagProviders.Items(output, lookup, blockTags.contentsGetter(), files));
        generator.addProvider(event.includeServer(), new ECTagProviders.EntityTypes(output, lookup, files));
        generator.addProvider(event.includeServer(), new ECWorldgenProvider(output, lookup));
    }
}
