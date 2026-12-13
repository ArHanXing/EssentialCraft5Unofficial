package com.flameforge.essentialcraft5.shim.core.model;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

record ObjMesh(List<Quad> quads) {
    private static final Pattern SPACE = Pattern.compile("\\s+");

    @FunctionalInterface
    interface Source {
        BufferedReader open(String name) throws IOException;
    }

    record Surface(String texture, int color, int emission, int tint) {}
    record Vertex(float x, float y, float z, float u, float v, float nx, float ny, float nz) {}
    record Quad(Surface surface, List<Vertex> vertices) {}
    private record Face(int line, Surface surface, int[] indices) {}

    static ObjMesh read(ObjDefinition definition, Source source) throws IOException {
        List<float[]> positions = new ArrayList<>();
        List<float[]> coords = new ArrayList<>();
        List<float[]> normals = new ArrayList<>();
        Map<String, Surface> materials = new HashMap<>();
        List<Face> faces = new ArrayList<>();
        if (definition.override() != null) {
            readMaterials(source, definition.materialFile(definition.override()), materials);
        }
        String group = "";
        String object = "";
        Surface surface = null;
        int line = 0;
        try (BufferedReader reader = source.open(definition.model())) {
            for (String text; (text = reader.readLine()) != null;) {
                line++;
                String[] words = fields(text);
                switch (words[0]) {
                    case "mtllib" -> {
                        if (definition.override() == null) {
                            readMaterials(source, definition.materialFile(words[1]), materials);
                        }
                    }
                    case "usemtl" -> {
                        surface = materials.get(words[1]);
                        if (surface == null) {
                            throw new IllegalArgumentException("材质不存在 " + words[1]);
                        }
                    }
                    case "o" -> object = words.length > 1 ? words[1] : "";
                    case "g" -> group = words.length > 1 ? words[1] : "";
                    case "v" -> positions.add(vector(words));
                    case "vt" -> coords.add(new float[]{number(words[1]), number(words[2])});
                    case "vn" -> normals.add(vector(words));
                    case "f" -> {
                        if (!definition.visible(group) || !definition.visible(object)) {
                            continue;
                        }
                        if (surface == null || words.length != 5) {
                            throw new IllegalArgumentException("需要带材质的四边形");
                        }
                        int[] indices = new int[12];
                        for (int i = 0; i < 4; i++) {
                            String[] corner = words[i + 1].split("/");
                            indices[3 * i] = index(corner[0], positions.size());
                            indices[3 * i + 1] = index(corner[1], coords.size());
                            indices[3 * i + 2] = corner.length < 3 ? -1 : index(corner[2], normals.size());
                        }
                        faces.add(new Face(line, surface, indices));
                    }
                }
            }
            // 修过贴图的机器把新增的 vt 追加在文件末尾，正索引要读完整张表才能取值。
            List<Quad> quads = new ArrayList<>(faces.size());
            for (Face face : faces) {
                line = face.line();
                quads.add(quad(face, positions, coords, normals, definition.flipV()));
            }
            return new ObjMesh(List.copyOf(quads));
        } catch (RuntimeException e) {
            throw malformed(definition.model(), line, e);
        }
    }

    private static Quad quad(Face face, List<float[]> positions, List<float[]> coords,
                             List<float[]> normals, boolean flipV) {
        int[] indices = face.indices();
        // 飞板只给了位置和贴图坐标，四个顶点共用面法线。
        float[] normal = null;
        Vertex[] vertices = new Vertex[4];
        for (int i = 0; i < 4; i++) {
            float[] p = positions.get(indices[3 * i]);
            float[] uv = coords.get(indices[3 * i + 1]);
            int n = indices[3 * i + 2];
            if (n < 0 && normal == null) {
                normal = faceNormal(positions.get(indices[0]), positions.get(indices[3]), positions.get(indices[6]));
            }
            float[] v = n < 0 ? normal : normals.get(n);
            vertices[i] = new Vertex(p[0], p[1], p[2], uv[0], flipV ? 1 - uv[1] : uv[1],
                    v[0], v[1], v[2]);
        }
        return new Quad(face.surface(), List.of(vertices));
    }

    private static int index(String index, int size) {
        int i = Integer.parseInt(index);
        if (i == 0 || i < -size) {
            throw new IllegalArgumentException("无效索引 " + index);
        }
        return i < 0 ? size + i : i - 1;
    }

    private static float[] faceNormal(float[] a, float[] b, float[] c) {
        float x = b[0] - a[0], y = b[1] - a[1], z = b[2] - a[2];
        float u = c[0] - a[0], v = c[1] - a[1], w = c[2] - a[2];
        float nx = y * w - z * v, ny = z * u - x * w, nz = x * v - y * u;
        float length = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (length == 0 || !Float.isFinite(length)) {
            throw new IllegalArgumentException("无法计算面法线");
        }
        return new float[]{nx / length, ny / length, nz / length};
    }

    private static void readMaterials(Source source, String file, Map<String, Surface> result) throws IOException {
        int line = 0;
        String name = null;
        String texture = null;
        int color = -1;
        int emission = 0;
        int tint = -1;
        try (BufferedReader reader = source.open(file)) {
            for (String text; (text = reader.readLine()) != null;) {
                line++;
                String[] words = fields(text);
                switch (words[0]) {
                    case "newmtl" -> {
                        if (name != null) {
                            result.put(name, new Surface(texture, color, emission, tint));
                        }
                        name = words[1];
                        texture = null;
                        color = -1;
                        emission = 0;
                        tint = -1;
                    }
                    case "map_Kd" -> texture = words[words.length - 1];
                    case "Kd" -> {
                        int alpha = words.length > 4 ? channel(words[4]) : 255;
                        color = channel(words[1]) | channel(words[2]) << 8 | channel(words[3]) << 16 | alpha << 24;
                    }
                    case "Ka" -> {
                        float sum = number(words[1]) + number(words[2]) + number(words[3]);
                        emission = Math.max(0, Math.min(15, (int) (sum * 5)));
                    }
                    case "forge_TintIndex", "neoforge_TintIndex" -> tint = Integer.parseInt(words[1]);
                }
            }
            if (name != null) {
                result.put(name, new Surface(texture, color, emission, tint));
            }
        } catch (RuntimeException e) {
            throw malformed(file, line, e);
        }
    }

    private static String[] fields(String line) {
        int comment = line.indexOf('#');
        if (comment > 0 && line.substring(0, comment).trim().equals("map_Kd")) {
            comment = line.indexOf('#', comment + 1);
        }
        return SPACE.split((comment < 0 ? line : line.substring(0, comment)).trim());
    }

    private static float[] vector(String[] words) {
        return new float[]{number(words[1]), number(words[2]), number(words[3])};
    }

    private static int channel(String value) {
        return Math.max(0, Math.min(255, (int) (number(value) * 255)));
    }

    private static float number(String value) {
        float result = Float.parseFloat(value);
        if (!Float.isFinite(result)) {
            throw new IllegalArgumentException(value);
        }
        return result;
    }

    private static IOException malformed(String file, int line, RuntimeException reason) {
        return new IOException(file + ":" + line + " " + reason.getMessage(), reason);
    }
}
