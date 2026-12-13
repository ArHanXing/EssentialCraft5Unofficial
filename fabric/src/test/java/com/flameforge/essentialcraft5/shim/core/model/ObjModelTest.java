package com.flameforge.essentialcraft5.shim.core.model;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

public final class ObjModelTest {
    private static final Map<String, Integer> FACE_COUNTS = Map.ofEntries(
            Map.entry("charging_chamber", 560), Map.entry("cold_distillator", 656),
            Map.entry("crystal_controller", 576), Map.entry("crystal_extractor", 640), Map.entry("crystal_former", 464),
            Map.entry("demonic_crystal_pillar_floating", 40), Map.entry("ender_generator", 504),
            Map.entry("heat_generator", 1888), Map.entry("magical_enchanter", 320), Map.entry("magical_jukebox", 2658),
            Map.entry("magical_mirror_frame", 112), Map.entry("magical_mirror_glass", 2), Map.entry("magical_mirror_inventory", 116),
            Map.entry("magical_repairer", 496), Map.entry("magician_table", 1744), Map.entry("magmatic_smeltery", 624),
            Map.entry("matrix_absorber", 868), Map.entry("mithriline_crystal_pillar_floating", 40),
            Map.entry("mithriline_furnace", 582), Map.entry("mru_coil_hardener", 546), Map.entry("natural_furnace", 976),
            Map.entry("pale_crystal_pillar_floating", 40), Map.entry("potion_spreader", 456), Map.entry("radiating_chamber", 640),
            Map.entry("reactor", 224), Map.entry("reactor_sphere", 400), Map.entry("shade_crystal_pillar_floating", 40),
            Map.entry("sun_ray_absorber", 1728), Map.entry("ultra_heat_generator", 1888), Map.entry("ultra_natural_furnace", 976),
            Map.entry("void_crystal_pillar_floating", 40), Map.entry("computer_board_flying", 6));

    public static void main(String[] args) throws IOException {
        Path src = Path.of(args[0]).resolve("common/src");
        Path assets = src.resolve("main/resources/assets");
        Path models = src.resolve("generated/resources/assets/essentialcraft5/models");
        Set<String> objects = new HashSet<>();
        Set<String> libraries = new HashSet<>();
        Set<String> names = new HashSet<>();
        Set<String> textures = new HashSet<>();
        int overrides = 0;
        int faces = 0;
        try (var files = Files.walk(models)) {
            for (Path file : files.filter(f -> f.toString().endsWith(".json")).sorted().toList()) {
                JsonObject json = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                if (!json.has("loader") || !ObjDefinition.supports(json.get("loader").getAsString())) {
                    continue;
                }
                String name = file.getFileName().toString().replace(".json", "");
                require(names.add(name), name);
                ObjDefinition def = ObjDefinition.read(json);
                ObjMesh mesh = ObjMesh.read(def, id -> {
                    (id.endsWith(".obj") ? objects : libraries).add(id);
                    return Files.newBufferedReader(assets.resolve(id.replace(':', '/')));
                });
                require(FACE_COUNTS.getOrDefault(name, -1) == mesh.quads().size(), name + " " + mesh.quads().size());
                require(def.flipV() && def.shade() && def.cull(), name);
                String particle = json.getAsJsonObject("textures").get("particle").getAsString();
                if (def.override() != null) {
                    overrides++;
                }
                for (ObjMesh.Quad face : mesh.quads()) {
                    String texture = face.surface().texture();
                    require(texture != null && face.vertices().size() == 4, name);
                    require(face.surface().emission() == 0 && face.surface().tint() == -1, name);
                    textures.add(texture);
                    if (def.override() != null || name.equals("magical_mirror_frame") || name.equals("magical_mirror_glass")) {
                        require(texture.equals(particle), name + " " + texture);
                    }
                    if (name.equals("computer_board_flying")) {
                        require(face.surface().color() == 0xFFA3A3A3, name);
                        for (ObjMesh.Vertex point : face.vertices()) {
                            float length = point.nx() * point.nx() + point.ny() * point.ny() + point.nz() * point.nz();
                            require(Math.abs(length - 1) < 1e-5F, name);
                        }
                    }
                }
                faces += mesh.quads().size();
            }
        }
        for (String id : textures) {
            String[] parts = id.split(":", 2);
            require(Files.isRegularFile(assets.resolve(parts[0]).resolve("textures").resolve(parts[1] + ".png")), id);
        }
        require(names.equals(FACE_COUNTS.keySet()), "加载的模型 " + names);
        require(objects.size() == 25 && libraries.size() == 31 && overrides == 6 && faces == 20850,
                "OBJ " + objects.size() + ", MTL " + libraries.size() + ", 覆盖 " + overrides + ", 四边形 " + faces);
        checkIndices();
        System.out.printf("OBJ models %d, meshes %d, materials %d, quads %d%n", names.size(), objects.size(), libraries.size(), faces);
    }

    private static void checkIndices() throws IOException {
        String model = """
                mtllib sample.mtl
                usemtl mat
                v 0 0 0
                v 1 0 0
                v 1 1 0
                v 0 1 0
                f -4/1 -3/1 -2/1 -1/1
                vt 0.2 0.25
                v 0 0 1
                """;
        String material = """
                newmtl mat
                Kd 1 0.5 0
                Ka 0.2 0.2 0.2
                map_Kd test:block/face
                """;
        JsonObject json = new JsonObject();
        json.addProperty("model", "test:models/sample.obj");
        json.addProperty("flip_v", true);
        ObjDefinition definition = ObjDefinition.read(json);
        ObjMesh.Source source = id -> new BufferedReader(new StringReader(switch (id) {
            case "test:models/sample.obj" -> model;
            case "test:models/sample.mtl" -> material;
            default -> throw new AssertionError(id);
        }));
        ObjMesh.Quad face = ObjMesh.read(definition, source).quads().get(0);
        require(face.surface().color() == 0xFF007FFF && face.surface().emission() == 3, "材质颜色");
        ObjMesh.Vertex first = face.vertices().get(0);
        require(first.x() == 0 && first.nz() == 1 && first.v() == 0.75F && first.u() == 0.2F, "法线与 UV");
        for (String invalid : new String[]{"0/1", "9/1", "-4/9", "-4/1/1", "-4/1 -4/1"}) {
            try {
                ObjMesh.read(definition, id -> id.endsWith(".obj")
                        ? new BufferedReader(new StringReader(model.replace("-4/1", invalid))) : source.open(id));
                throw new AssertionError("错误的面被接受 " + invalid);
            } catch (IOException expected) {
                require(expected.getMessage().contains("sample.obj:7"), expected.toString());
            }
        }
    }

    private static void require(boolean condition, String detail) {
        if (!condition) {
            throw new AssertionError(detail);
        }
    }
}
