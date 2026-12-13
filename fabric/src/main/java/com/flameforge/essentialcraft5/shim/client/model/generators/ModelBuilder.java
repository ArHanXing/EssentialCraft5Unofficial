package com.flameforge.essentialcraft5.shim.client.model.generators;

import java.util.function.BiFunction;

import com.flameforge.essentialcraft5.shim.common.data.ExistingFileHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;

import static com.flameforge.essentialcraft5.shim.common.data.ExistingFileHelper.unsupported;

public abstract class ModelBuilder<T extends ModelBuilder<T>> extends ModelFile {
    public T parent(ModelFile model) {
        throw unsupported();
    }

    public T texture(String key, ResourceLocation texture) {
        throw unsupported();
    }

    public T renderType(String type) {
        throw unsupported();
    }

    public <L extends CustomLoaderBuilder<T>> L customLoader(BiFunction<T, ExistingFileHelper, L> factory) {
        throw unsupported();
    }

    public TransformsBuilder transforms() {
        throw unsupported();
    }

    public final class TransformsBuilder {
        public TransformVecBuilder transform(ItemDisplayContext context) {
            throw unsupported();
        }

        public T end() {
            throw unsupported();
        }

        public final class TransformVecBuilder {
            public TransformVecBuilder rotation(float x, float y, float z) {
                throw unsupported();
            }

            public TransformVecBuilder translation(float x, float y, float z) {
                throw unsupported();
            }

            public TransformVecBuilder scale(float value) {
                throw unsupported();
            }

            public TransformsBuilder end() {
                throw unsupported();
            }
        }
    }
}
