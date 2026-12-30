package dev.polygonys.targetesp;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Optional;

/** Выбор цели и эффекты на ней: "Души Новые", "Сердце", "Кот" и "Кольцо". */
public class SoulsRenderer {
    private static final Identifier GLOW = Identifier.of("targetesp", "textures/glow.png");
    private static final Identifier CAT = Identifier.of("targetesp", "textures/cat.png");
    private static final Identifier WHITE = Identifier.of("targetesp", "textures/white.png");
    private static final int FULL_BRIGHT = 0xF000F0;

    private final HeartRenderer heart = new HeartRenderer();
    private LivingEntity target;
    private long lastSeen;
    private long lastFrame;
    private float fade;

    public void render(WorldRenderContext context) {
        Config cfg = TargetEspClient.config;
        MinecraftClient client = MinecraftClient.getInstance();
        if (!cfg.enabled || client.player == null || client.world == null) {
            target = null;
            fade = 0;
            return;
        }

        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - lastFrame) / 1e9f);
        lastFrame = now;
        float tickDelta = client.getRenderTickCounter().getTickProgress(false);

        LivingEntity aimed = findAimed(client, cfg, tickDelta);
        if (aimed != null) {
            if (aimed != target) fade = 0;
            target = aimed;
            lastSeen = now;
        }
        if (target == null) return;
        if (target.getEntityWorld() != client.world || target.isRemoved()) {
            target = null;
            return;
        }

        // за стеной и на невидимках эффект не показывается
        boolean visible = target.isAlive() && !target.isInvisible() && client.player.canSee(target);
        boolean near = distanceTo(client.player.getCameraPosVec(tickDelta), target.getBoundingBox()) <= cfg.range;
        boolean wanted = visible && near && (now - lastSeen) / 1e9f <= cfg.hold;
        fade = wanted ? Math.min(1f, fade + dt * 5f) : Math.max(0f, fade - dt * 4f);
        if (!visible || fade <= 0f) {
            if (!wanted) target = null;
            return;
        }

        Vec3d camera = context.worldState().cameraRenderState.pos;
        Quaternionf rotation = context.worldState().cameraRenderState.orientation;
        Vector3f right = new Vector3f(1, 0, 0).rotate(rotation);
        Vector3f up = new Vector3f(0, 1, 0).rotate(rotation);

        Vec3d base = target.getLerpedPos(tickDelta).add(-camera.x, -camera.y, -camera.z);
        MatrixStack.Entry entry = context.matrices().peek();
        double time = (now % 3_600_000_000_000L) / 1e9;

        if (cfg.style == Config.HEART) {
            if (target instanceof PlayerEntity) {
                heart.render(target, base, rotation, entry, context.consumers(), time, tickDelta, fade);
            }
            return;
        }
        if (cfg.style == Config.CAT) {
            // картинка по центру тела, всегда лицом к тебе, без вращения
            Vec3d center = base.add(0, target.getHeight() * 0.5, 0);
            // сдвиг строго по линии взгляда: перед моделью, но на экране остаётся по центру
            double distance = center.length();
            double forward = Math.min(target.getWidth() * 0.8, distance * 0.5);
            Vec3d pos = center.multiply(1.0 - forward / Math.max(distance, 0.001));
            // уменьшаем на ту же долю, чтобы сдвиг не менял видимый размер
            float half = (float) (0.4 * cfg.catSize / 100.0 * (1.0 - forward / Math.max(distance, 0.001)));
            quad(context.consumers().getBuffer(RenderLayers.eyes(CAT)), entry,
                    (float) pos.x, (float) pos.y, (float) pos.z, right, up, half, 0xFFFFFF, fade);
            return;
        }
        if (cfg.style == Config.RING) {
            ring(context, cfg, target, base, entry, right, up, time, fade);
            return;
        }
        VertexConsumer buffer = context.consumers().getBuffer(RenderLayers.eyes(GLOW));
        float height = target.getHeight();
        float radius = target.getWidth() * 0.85f + 0.12f;
        float scale = cfg.size / 100f;
        int color = Config.COLORS[cfg.color];
        int samples = Math.max(8, 44 * cfg.tail / 100);
        double step = 0.0085; // секунды между точками хвоста при скорости 100%
        double speed = cfg.speed / 100.0;

        for (int soul = 0; soul < cfg.count; soul++) {
            double phase = soul * Math.PI * 2 / cfg.count;
            for (int i = samples - 1; i >= 0; i--) {
                float f = i / (float) samples; // 0 = голова, 1 = конец хвоста
                double t = (time - i * step) * speed;
                double angle = t * 4.2 + phase;
                double y = height * (0.5 + 0.38 * Math.sin(t * 2.3 + phase * 1.7));
                float x = (float) (base.x + Math.cos(angle) * radius);
                float z = (float) (base.z + Math.sin(angle) * radius);
                float py = (float) (base.y + y);

                float half = 0.17f * scale * (1f - 0.75f * f);
                float alpha = fade * (float) Math.pow(1f - f, 1.3) * 0.75f;
                quad(buffer, entry, x, py, z, right, up, half, color, alpha);
                if (i == 0) {
                    quad(buffer, entry, x, py, z, right, up, half * 1.9f, color, fade * 0.55f);
                }
            }
        }
    }

    /** Светящееся кольцо ездит вверх-вниз по телу и тянет за собой шлейф. */
    private static void ring(WorldRenderContext context, Config cfg, LivingEntity target, Vec3d base,
                             MatrixStack.Entry entry, Vector3f right, Vector3f up, double time, float fade) {
        int color = Config.COLORS[cfg.ringColor];
        float radius = target.getWidth() * 0.8f;
        float height = target.getHeight();
        double phase = time * 3.0 * cfg.ringSpeed / 100.0;
        float y = (float) (base.y + height * (0.5 - 0.5 * Math.cos(phase)));
        // где кольцо было чуть раньше: туда тянется шлейф
        float tail = (float) (base.y + height * (0.5 - 0.5 * Math.cos(phase - 0.75)));
        int segments = 64;

        VertexConsumer flat = context.consumers().getBuffer(RenderLayers.eyes(WHITE));
        for (int i = 0; i < segments; i++) {
            double a = Math.PI * 2 * i / segments;
            double b = Math.PI * 2 * (i + 1) / segments;
            float x1 = (float) (base.x + Math.cos(a) * radius);
            float z1 = (float) (base.z + Math.sin(a) * radius);
            float x2 = (float) (base.x + Math.cos(b) * radius);
            float z2 = (float) (base.z + Math.sin(b) * radius);
            band(flat, entry, x1, z1, x2, z2, y - 0.018f, y + 0.018f, color, fade, fade);
            band(flat, entry, x1, z1, x2, z2, tail, y, color, 0f, fade * 0.45f);
        }

        VertexConsumer glow = context.consumers().getBuffer(RenderLayers.eyes(GLOW));
        for (int i = 0; i < segments; i++) {
            double a = Math.PI * 2 * i / segments;
            quad(glow, entry, (float) (base.x + Math.cos(a) * radius), y, (float) (base.z + Math.sin(a) * radius),
                    right, up, 0.09f, color, fade * 0.3f);
        }
    }

    /** Вертикальная полоска стенки кольца, видна с обеих сторон. */
    private static void band(VertexConsumer buffer, MatrixStack.Entry entry, float x1, float z1, float x2, float z2,
                             float bottom, float top, int color, float bottomAlpha, float topAlpha) {
        float[][] p = {{x1, bottom, z1, bottomAlpha}, {x2, bottom, z2, bottomAlpha},
                {x2, top, z2, topAlpha}, {x1, top, z1, topAlpha}};
        for (int[] order : new int[][]{{0, 1, 2, 3}, {3, 2, 1, 0}}) {
            for (int i : order) {
                buffer.vertex(entry, p[i][0], p[i][1], p[i][2])
                        .color((color >> 16) & 255, (color >> 8) & 255, color & 255, (int) (p[i][3] * 255))
                        .texture(0.5f, 0.5f)
                        .overlay(net.minecraft.client.render.OverlayTexture.DEFAULT_UV)
                        .light(FULL_BRIGHT)
                        .normal(entry, 0, 1, 0);
            }
        }
    }

    /** Расстояние от глаз до ближайшей точки хитбокса. */
    private static double distanceTo(Vec3d point, Box box) {
        double dx = Math.max(0, Math.max(box.minX - point.x, point.x - box.maxX));
        double dy = Math.max(0, Math.max(box.minY - point.y, point.y - box.maxY));
        double dz = Math.max(0, Math.max(box.minZ - point.z, point.z - box.maxZ));
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private LivingEntity findAimed(MinecraftClient client, Config cfg, float tickDelta) {
        Vec3d eye = client.player.getCameraPosVec(tickDelta);
        Vec3d end = eye.add(client.player.getRotationVec(tickDelta).multiply(cfg.range));
        LivingEntity best = null;
        double bestDistance = Double.MAX_VALUE;

        for (Entity entity : client.world.getEntities()) {
            if (entity == client.player || !(entity instanceof LivingEntity living)) continue;
            if (entity instanceof ArmorStandEntity || !living.isAlive() || living.isInvisible()) continue;
            boolean isPlayer = entity instanceof PlayerEntity;
            if (isPlayer ? !cfg.players : !cfg.mobs) continue;
            if (!isPlayer && cfg.style == Config.HEART) continue; // сердце только на игроках

            Box box = entity.getBoundingBox().expand(0.15);
            Optional<Vec3d> hit = box.raycast(eye, end);
            if (hit.isEmpty()) continue;
            double distance = eye.squaredDistanceTo(hit.get());
            if (distance < bestDistance && client.player.canSee(entity)) {
                best = living;
                bestDistance = distance;
            }
        }
        return best;
    }

    /** Квадрат, всегда повёрнутый к камере. */
    private static void quad(VertexConsumer buffer, MatrixStack.Entry entry, float x, float y, float z,
                             Vector3f right, Vector3f up, float half, int color, float alpha) {
        corner(buffer, entry, x, y, z, right, up, -half, -half, 0, 1, color, alpha);
        corner(buffer, entry, x, y, z, right, up, half, -half, 1, 1, color, alpha);
        corner(buffer, entry, x, y, z, right, up, half, half, 1, 0, color, alpha);
        corner(buffer, entry, x, y, z, right, up, -half, half, 0, 0, color, alpha);
    }

    private static void corner(VertexConsumer buffer, MatrixStack.Entry entry, float x, float y, float z,
                               Vector3f right, Vector3f up, float dx, float dy, float u, float v,
                               int color, float alpha) {
        buffer.vertex(entry, x + right.x * dx + up.x * dy, y + right.y * dx + up.y * dy, z + right.z * dx + up.z * dy)
                .color((color >> 16) & 255, (color >> 8) & 255, color & 255, (int) (alpha * 255))
                .texture(u, v)
                .overlay(net.minecraft.client.render.OverlayTexture.DEFAULT_UV)
                .light(FULL_BRIGHT)
                .normal(entry, 0, 1, 0);
    }
}
