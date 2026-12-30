package dev.polygonys.targetesp;

import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** 3D полупрозрачное сердце перед грудью игрока, краснеет при уроне. */
public class HeartRenderer {
    private static final Identifier WHITE = Identifier.of("targetesp", "textures/white.png");
    private static final float BASE_HEIGHT = 0.55f; // блоки при размере 100%
    private static final double NO_GROW_DISTANCE = 3.0; // блоки
    private static final int HIT_COLOR = 0xFF2030;

    private final float[][] vertices; // x, y, z, затемнение
    private final int[][] faces;

    public HeartRenderer() {
        List<float[]> v = new ArrayList<>();
        List<int[]> f = new ArrayList<>();
        try (InputStream in = HeartRenderer.class.getResourceAsStream("/assets/targetesp/heart.mesh");
             BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] p = line.split(" ");
                if (p[0].equals("v")) {
                    v.add(new float[]{Float.parseFloat(p[1]), Float.parseFloat(p[2]),
                            Float.parseFloat(p[3]), Float.parseFloat(p[4])});
                } else if (p[0].equals("f")) {
                    f.add(new int[]{Integer.parseInt(p[1]), Integer.parseInt(p[2]), Integer.parseInt(p[3])});
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        vertices = v.toArray(new float[0][]);
        faces = f.toArray(new int[0][]);
    }

    public void render(LivingEntity target, Vec3d base, Quaternionf camera, MatrixStack.Entry entry,
                       VertexConsumerProvider consumers, double time, float tickDelta, float fade) {
        Config cfg = TargetEspClient.config;

        // точка на груди, чуть ниже плеч
        double ax = base.x;
        double ay = base.y + target.getHeight() * 0.68;
        double az = base.z;
        double distance = Math.max(0.05, Math.sqrt(ax * ax + ay * ay + az * az));

        float size = BASE_HEIGHT * cfg.heartSize / 100f;
        // ближе этого расстояния сердце на экране больше не растёт
        size *= (float) Math.min(1.0, distance / NO_GROW_DISTANCE);

        // выдвигаем перед телом строго по линии взгляда, чтобы на экране оно оставалось на груди
        double forward = Math.min(target.getWidth() * 0.5 + 0.25, distance * 0.5);
        double keep = 1.0 - forward / distance;
        float cx = (float) (ax * keep);
        float cy = (float) (ay * keep);
        float cz = (float) (az * keep);
        size *= (float) keep;

        // только что ударили: 1, дальше плавно гаснет
        float hit = Math.max(0f, Math.min(1f, (target.hurtTime - tickDelta) / 8f));
        double toCameraX = -base.x;
        double toCameraZ = -base.z;

        // сердцебиение: два толчка подряд
        double beat = (time % 0.85) / 0.85;
        double pulse = Math.exp(-Math.pow((beat - 0.10) / 0.06, 2)) + 0.6 * Math.exp(-Math.pow((beat - 0.32) / 0.07, 2));
        float scale = size * (float) (1.0 + 0.09 * pulse + 0.18 * hit);

        // лицом к камере, с лёгким покачиванием, чтобы был виден объём
        double yaw = Math.atan2(toCameraX, toCameraZ) + 0.55 * Math.sin(time * 1.3);
        float cos = (float) Math.cos(yaw);
        float sin = (float) Math.sin(yaw);

        int count = vertices.length;
        float[] px = new float[count];
        float[] py = new float[count];
        float[] pz = new float[count];
        for (int i = 0; i < count; i++) {
            float x = vertices[i][0] * scale;
            float z = vertices[i][2] * scale;
            px[i] = cx + x * cos + z * sin;
            py[i] = cy + vertices[i][1] * scale;
            pz[i] = cz - x * sin + z * cos;
        }

        // нормали вершин для плавного освещения
        Vector3f[] normals = new Vector3f[count];
        for (int i = 0; i < count; i++) normals[i] = new Vector3f();

        // только грани, смотрящие на камеру, от дальних к ближним (для прозрачности)
        int[] visible = new int[faces.length];
        float[] depth = new float[faces.length];
        int total = 0;
        for (int i = 0; i < faces.length; i++) {
            int a = faces[i][0], b = faces[i][1], c = faces[i][2];
            Vector3f n = new Vector3f(px[b] - px[a], py[b] - py[a], pz[b] - pz[a])
                    .cross(px[c] - px[a], py[c] - py[a], pz[c] - pz[a]);
            normals[a].add(n);
            normals[b].add(n);
            normals[c].add(n);
            if (n.x * px[a] + n.y * py[a] + n.z * pz[a] >= 0) continue;
            float mx = px[a] + px[b] + px[c];
            float my = py[a] + py[b] + py[c];
            float mz = pz[a] + pz[b] + pz[c];
            depth[i] = mx * mx + my * my + mz * mz;
            visible[total++] = i;
        }
        Integer[] order = new Integer[total];
        for (int i = 0; i < total; i++) order[i] = visible[i];
        Arrays.sort(order, (a, b) -> Float.compare(depth[b], depth[a]));

        int color = mix(Config.HEART_COLORS[cfg.heartColor], HIT_COLOR, hit);

        Vector3f light = new Vector3f(-0.4f, 0.6f, 0.7f).normalize().rotate(camera);
        Vector3f back = new Vector3f(0, 0, 1).rotate(camera);
        int[] shaded = new int[count];
        for (int i = 0; i < count; i++) {
            Vector3f n = normals[i].normalize();
            float diffuse = Math.max(0f, n.dot(light));
            float rim = 1f - Math.max(0f, n.dot(back));
            float k = (0.34f + 0.66f * diffuse) * vertices[i][3] + 0.5f * rim * rim;
            shaded[i] = scaleColor(color, k);
        }

        VertexConsumer buffer = consumers.getBuffer(RenderLayers.eyes(WHITE));
        int alpha = (int) (fade * 185);
        for (int face : order) {
            int a = faces[face][0], b = faces[face][1], c = faces[face][2];
            // слой рисует четырёхугольники, поэтому последняя вершина повторяется
            for (int i : new int[]{a, b, c, c}) {
                buffer.vertex(entry, px[i], py[i], pz[i])
                        .color((shaded[i] >> 16) & 255, (shaded[i] >> 8) & 255, shaded[i] & 255, alpha)
                        .texture(0.5f, 0.5f)
                        .overlay(OverlayTexture.DEFAULT_UV)
                        .light(0xF000F0)
                        .normal(entry, 0, 1, 0);
            }
        }
    }

    private static int mix(int from, int to, float k) {
        int r = (int) (((from >> 16) & 255) * (1 - k) + ((to >> 16) & 255) * k);
        int g = (int) (((from >> 8) & 255) * (1 - k) + ((to >> 8) & 255) * k);
        int b = (int) ((from & 255) * (1 - k) + (to & 255) * k);
        return r << 16 | g << 8 | b;
    }

    private static int scaleColor(int color, float k) {
        int r = Math.min(255, (int) (((color >> 16) & 255) * k));
        int g = Math.min(255, (int) (((color >> 8) & 255) * k));
        int b = Math.min(255, (int) ((color & 255) * k));
        return r << 16 | g << 8 | b;
    }
}
