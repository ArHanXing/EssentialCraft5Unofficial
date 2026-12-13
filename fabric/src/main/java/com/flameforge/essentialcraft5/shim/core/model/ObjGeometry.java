package com.flameforge.essentialcraft5.shim.core.model;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import com.flameforge.essentialcraft5.shim.client.model.geometry.IGeometryBakingContext;
import com.flameforge.essentialcraft5.shim.client.model.geometry.IUnbakedGeometry;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import static net.minecraft.client.renderer.block.model.FaceBakery.VERTEX_COUNT;
import static net.minecraft.client.renderer.block.model.FaceBakery.VERTEX_INT_SIZE;

record ObjGeometry(ObjDefinition definition, ObjMesh mesh) implements IUnbakedGeometry<ObjGeometry> {
    @Override
    public BakedModel bake(IGeometryBakingContext context, ModelBaker baker, Function<Material, TextureAtlasSprite> sprites,
                           ModelState state, ItemOverrides overrides, ResourceLocation id) {
        Matrix4f pose = new Matrix4f().translation(0.5F, 0.5F, 0.5F)
                .mul(state.getRotation().getMatrix()).translate(-0.5F, -0.5F, -0.5F);
        Matrix3f normals = new Matrix3f(pose).invert().transpose();
        List<BakedQuad> general = new ArrayList<>();
        Map<Direction, List<BakedQuad>> sides = new EnumMap<>(Direction.class);
        for (Direction side : Direction.values()) {
            sides.put(side, new ArrayList<>());
        }
        Map<ObjMesh.Surface, TextureAtlasSprite> textures = new HashMap<>();
        Vector3f position = new Vector3f();
        Vector3f normal = new Vector3f();
        Vector3f firstNormal = new Vector3f();
        for (ObjMesh.Quad face : mesh.quads()) {
            ObjMesh.Surface surface = face.surface();
            TextureAtlasSprite sprite = textures.computeIfAbsent(surface, key -> sprites.apply(material(context, key.texture())));
            int light = definition.emissive() ? surface.emission() : 0;
            int[] data = new int[VERTEX_COUNT * VERTEX_INT_SIZE];
            for (int i = 0; i < VERTEX_COUNT; i++) {
                ObjMesh.Vertex vertex = face.vertices().get(i);
                pose.transformPosition(position.set(vertex.x(), vertex.y(), vertex.z()));
                normals.transform(normal.set(vertex.nx(), vertex.ny(), vertex.nz()));
                if (i == 0) {
                    firstNormal.set(normal);
                }
                int offset = VERTEX_INT_SIZE * i;
                data[offset] = Float.floatToRawIntBits(position.x);
                data[offset + 1] = Float.floatToRawIntBits(position.y);
                data[offset + 2] = Float.floatToRawIntBits(position.z);
                data[offset + 3] = surface.color();
                data[offset + 4] = Float.floatToRawIntBits(sprite.getU(vertex.u() * 16));
                data[offset + 5] = Float.floatToRawIntBits(sprite.getV(vertex.v() * 16));
                data[offset + 6] = LightTexture.pack(light, light);
                data[offset + 7] = packNormal(normal);
            }
            Direction direction = Direction.getNearest(firstNormal.x, firstNormal.y, firstNormal.z);
            BakedQuad quad = new BakedQuad(data, surface.tint(), direction, sprite, definition.shade() && light == 0);
            Direction cull = definition.cull() ? cullFace(data, firstNormal) : null;
            (cull == null ? general : sides.get(cull)).add(quad);
        }
        // 原模型的面只按朝向明暗，不受周围方块的环境光遮蔽影响。
        return new SimpleBakedModel(general, sides, false, context.isGui3d(), context.useBlockLight(),
                sprites.apply(context.getMaterial("particle")), context.getTransforms(), overrides);
    }

    private static Material material(IGeometryBakingContext context, String texture) {
        if (texture == null) {
            return context.getMaterial("particle");
        }
        return texture.startsWith("#") ? context.getMaterial(texture.substring(1))
                : new Material(InventoryMenu.BLOCK_ATLAS, new ResourceLocation(texture));
    }

    private static int packNormal(Vector3f n) {
        return (int) (n.x * 127) & 255 | ((int) (n.y * 127) & 255) << 8 | ((int) (n.z * 127) & 255) << 16;
    }

    private static Direction cullFace(int[] data, Vector3f normal) {
        if (normal.x < 0 && onPlane(data, 0, 0)) return Direction.WEST;
        if (normal.x > 0 && onPlane(data, 0, 1)) return Direction.EAST;
        if (normal.z < 0 && onPlane(data, 2, 0)) return Direction.NORTH;
        if (normal.z > 0 && onPlane(data, 2, 1)) return Direction.SOUTH;
        if (normal.y < 0 && onPlane(data, 1, 0)) return Direction.DOWN;
        if (normal.y > 0 && onPlane(data, 1, 1)) return Direction.UP;
        return null;
    }

    private static boolean onPlane(int[] data, int coordinate, float plane) {
        for (int i = coordinate; i < data.length; i += VERTEX_INT_SIZE) {
            if (!Mth.equal(Float.intBitsToFloat(data[i]), plane)) {
                return false;
            }
        }
        return true;
    }
}
