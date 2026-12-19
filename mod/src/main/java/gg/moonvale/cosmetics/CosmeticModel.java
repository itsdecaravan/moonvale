package gg.moonvale.cosmetics;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads a Blockbench "Java Block/Item" model (already cleaned by the Moonvale server) into quads.
 * Coordinates stay in Blockbench pixels (y up); {@link CosmeticLayer} places them on the player.
 */
public final class CosmeticModel {
    /** One textured face. corners: 4 × (x, y, z); uvs: 4 × (u, v) from 0 to 1. leftSide: for wing flapping. */
    public record Quad(float[][] corners, float[][] uvs, float[] normal, boolean leftSide) {}

    private static final int MAX_CUBES = 128;
    private static final String[] FACES = {"north", "east", "south", "west", "up", "down"};

    private CosmeticModel() {}

    public static List<Quad> parse(JsonObject model) {
        List<Quad> out = new ArrayList<>();
        JsonArray elements = model.getAsJsonArray("elements");
        for (int n = 0; n < Math.min(elements.size(), MAX_CUBES); n++) {
            JsonObject el = elements.get(n).getAsJsonObject();
            float[] a = vec(el.getAsJsonArray("from"));
            float[] b = vec(el.getAsJsonArray("to"));
            float x1 = Math.min(a[0], b[0]), y1 = Math.min(a[1], b[1]), z1 = Math.min(a[2], b[2]);
            float x2 = Math.max(a[0], b[0]), y2 = Math.max(a[1], b[1]), z2 = Math.max(a[2], b[2]);
            boolean left = (x1 + x2) / 2f < 8f;

            JsonObject rot = el.has("rotation") ? el.getAsJsonObject("rotation") : null;
            String axis = rot != null ? rot.get("axis").getAsString() : "y";
            float angle = rot != null ? (float) Math.toRadians(rot.get("angle").getAsFloat()) : 0f;
            float[] origin = rot != null ? vec(rot.getAsJsonArray("origin")) : new float[] {8, 8, 8};

            JsonObject faces = el.getAsJsonObject("faces");
            if (faces == null) continue;
            for (String face : FACES) {
                JsonElement f = faces.get(face);
                if (f == null || !f.isJsonObject()) continue;
                float[] uv = vec4(f.getAsJsonObject().getAsJsonArray("uv"));
                int turns = f.getAsJsonObject().has("rotation") ? (f.getAsJsonObject().get("rotation").getAsInt() / 90) & 3 : 0;
                float[][] c = corners(face, x1, y1, z1, x2, y2, z2);
                float[][] uvs = {{uv[0], uv[1]}, {uv[2], uv[1]}, {uv[2], uv[3]}, {uv[0], uv[3]}};
                float[][] turned = new float[4][];
                for (int i = 0; i < 4; i++) turned[i] = uvs[(i + 4 - turns) & 3]; // face texture rotation
                for (int i = 0; i < 4; i++) {
                    turned[i] = new float[] {turned[i][0] / 16f, turned[i][1] / 16f}; // Java models use 0–16 UVs
                    c[i] = rotate(c[i], axis, angle, origin);
                }
                float[] normal = rotate(normal(face), axis, angle, new float[] {0, 0, 0});
                out.add(new Quad(c, turned, normal, left));
            }
        }
        return out;
    }

    /** The face's corners in the order top-left, top-right, bottom-right, bottom-left (as seen from outside). */
    private static float[][] corners(String face, float x1, float y1, float z1, float x2, float y2, float z2) {
        return switch (face) {
            case "north" -> new float[][] {{x2, y2, z1}, {x1, y2, z1}, {x1, y1, z1}, {x2, y1, z1}};
            case "south" -> new float[][] {{x1, y2, z2}, {x2, y2, z2}, {x2, y1, z2}, {x1, y1, z2}};
            case "east" -> new float[][] {{x2, y2, z2}, {x2, y2, z1}, {x2, y1, z1}, {x2, y1, z2}};
            case "west" -> new float[][] {{x1, y2, z1}, {x1, y2, z2}, {x1, y1, z2}, {x1, y1, z1}};
            case "up" -> new float[][] {{x1, y2, z1}, {x2, y2, z1}, {x2, y2, z2}, {x1, y2, z2}};
            default -> new float[][] {{x1, y1, z2}, {x2, y1, z2}, {x2, y1, z1}, {x1, y1, z1}};
        };
    }

    private static float[] normal(String face) {
        return switch (face) {
            case "north" -> new float[] {0, 0, -1};
            case "south" -> new float[] {0, 0, 1};
            case "east" -> new float[] {1, 0, 0};
            case "west" -> new float[] {-1, 0, 0};
            case "up" -> new float[] {0, 1, 0};
            default -> new float[] {0, -1, 0};
        };
    }

    private static float[] rotate(float[] p, String axis, float angle, float[] o) {
        if (angle == 0f) return p;
        float x = p[0] - o[0], y = p[1] - o[1], z = p[2] - o[2];
        float cos = (float) Math.cos(angle), sin = (float) Math.sin(angle);
        float[] r = switch (axis) {
            case "x" -> new float[] {x, y * cos - z * sin, y * sin + z * cos};
            case "z" -> new float[] {x * cos - y * sin, x * sin + y * cos, z};
            default -> new float[] {x * cos + z * sin, y, -x * sin + z * cos};
        };
        return new float[] {r[0] + o[0], r[1] + o[1], r[2] + o[2]};
    }

    private static float[] vec(JsonArray a) {
        return new float[] {num(a, 0), num(a, 1), num(a, 2)};
    }

    private static float[] vec4(JsonArray a) {
        return new float[] {num(a, 0), num(a, 1), num(a, 2), num(a, 3)};
    }

    private static float num(JsonArray a, int i) {
        float v = a.get(i).getAsFloat();
        if (!Float.isFinite(v) || Math.abs(v) > 512) throw new IllegalArgumentException("bad number in model");
        return v;
    }
}
