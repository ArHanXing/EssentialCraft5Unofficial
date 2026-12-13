package com.flameforge.essentialcraft5.shim.client;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import net.minecraft.client.renderer.RenderType;

public final class ChunkRenderTypeSet implements Iterable<RenderType> {
    private final List<RenderType> layers;

    private ChunkRenderTypeSet(List<RenderType> layers) {
        this.layers = List.copyOf(layers);
    }

    public static ChunkRenderTypeSet of(RenderType layer) {
        return new ChunkRenderTypeSet(List.of(layer));
    }

    public static ChunkRenderTypeSet union(ChunkRenderTypeSet first, ChunkRenderTypeSet second) {
        if (first.layers.containsAll(second.layers)) {
            return first;
        }
        if (second.layers.containsAll(first.layers)) {
            return second;
        }
        // 花纹和半透明底材按区块渲染顺序排，不能按调用方传参的先后排。
        List<RenderType> merged = new ArrayList<>(first.layers);
        for (RenderType layer : second) {
            if (!first.contains(layer)) {
                merged.add(layer);
            }
        }
        List<RenderType> order = RenderType.chunkBufferLayers();
        merged.sort((a, b) -> Integer.compare(order.indexOf(a), order.indexOf(b)));
        return new ChunkRenderTypeSet(merged);
    }

    public boolean contains(RenderType layer) {
        return layers.contains(layer);
    }

    @Override
    public Iterator<RenderType> iterator() {
        return layers.iterator();
    }
}
