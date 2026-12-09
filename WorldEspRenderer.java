package dev.criticalx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** World-space player boxes and tracer lines. Runs only on the client renderer. */
public final class WorldEspRenderer {
    private static final float LINE_WIDTH = 2.0f;

    private WorldEspRenderer() {}

    public static void render(WorldRenderContext context) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        boolean boxes = ModuleState.PLAYER_ESP.enabled;
        boolean tags = ModuleState.NAMETAGS.enabled;
        boolean tracers = ModuleState.TRACERS.enabled;
        if (!boxes && !tags && !tracers) return;

        PoseStack matrices = context.matrices();
        if (matrices == null) return;
        Vec3 camera = mc.gameRenderer.getMainCamera().getPosition();
        MultiBufferSource consumers = context.consumers();
        if (consumers == null) return;

        matrices.pushPose();
        matrices.translate(-camera.x, -camera.y, -camera.z);
        try {
            VertexConsumer lines = consumers.getBuffer(RenderTypes.LINES);
            Matrix4f pose = matrices.last().pose();
            for (Player other : mc.level.players()) {
                if (other == mc.player || other.isRemoved() || !other.isAlive()) continue;
                double distance = mc.player.distanceTo(other);
                if (!withinEnabledRange(distance, boxes, tags, tracers)) continue;
                if (!mc.player.hasLineOfSight(other)) continue;

                float r = 0.32f, g = 0.84f, b = 1.0f, a = 0.95f;
                if (boxes) drawBox(lines, pose, other.getBoundingBox().inflate(0.035), r, g, b, a);
                if (tracers) {
                    Vec3 start = camera.add(0, -0.12, 0);
                    Vec3 end = other.position().add(0, other.getBbHeight() * 0.55, 0);
                    line(lines, pose, start.x, start.y, start.z, end.x, end.y, end.z, r, g, b, 0.9f);
                }
            }
        } finally {
            matrices.popPose();
        }
    }

    private static void drawBox(VertexConsumer buf, Matrix4f pose, AABB bb, float r, float g, float b, float a) {
        double x0 = bb.minX, y0 = bb.minY, z0 = bb.minZ, x1 = bb.maxX, y1 = bb.maxY, z1 = bb.maxZ;
        // bottom
        line(buf, pose, x0, y0, z0, x1, y0, z0, r, g, b, a);
        line(buf, pose, x1, y0, z0, x1, y0, z1, r, g, b, a);
        line(buf, pose, x1, y0, z1, x0, y0, z1, r, g, b, a);
        line(buf, pose, x0, y0, z1, x0, y0, z0, r, g, b, a);
        // top
        line(buf, pose, x0, y1, z0, x1, y1, z0, r, g, b, a);
        line(buf, pose, x1, y1, z0, x1, y1, z1, r, g, b, a);
        line(buf, pose, x1, y1, z1, x0, y1, z1, r, g, b, a);
        line(buf, pose, x0, y1, z1, x0, y1, z0, r, g, b, a);
        // verticals
        line(buf, pose, x0, y0, z0, x0, y1, z0, r, g, b, a);
        line(buf, pose, x1, y0, z0, x1, y1, z0, r, g, b, a);
        line(buf, pose, x1, y0, z1, x1, y1, z1, r, g, b, a);
        line(buf, pose, x0, y0, z1, x0, y1, z1, r, g, b, a);
    }

    /** In 1.21.11 the LINES render type needs a normal and a width on every vertex. */
    private static void line(VertexConsumer buf, Matrix4f pose,
                             double ax, double ay, double az, double bx, double by, double bz,
                             float r, float g, float b, float a) {
        float nx = (float) (bx - ax), ny = (float) (by - ay), nz = (float) (bz - az);
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (len < 1.0E-6f) return;
        nx /= len; ny /= len; nz /= len;
        buf.addVertex(pose, (float) ax, (float) ay, (float) az)
                .setColor(r, g, b, a).setNormal(nx, ny, nz).setLineWidth(LINE_WIDTH);
        buf.addVertex(pose, (float) bx, (float) by, (float) bz)
                .setColor(r, g, b, a).setNormal(nx, ny, nz).setLineWidth(LINE_WIDTH);
    }

    private static boolean withinEnabledRange(double distance, boolean boxes, boolean tags, boolean tracers) {
        boolean accepted = false;
        if (boxes) accepted |= distance <= setting(ModuleState.PLAYER_ESP, "Detection range (blocks)", 64);
        if (tags) accepted |= distance <= setting(ModuleState.NAMETAGS, "Detection range (blocks)", 64);
        if (tracers) accepted |= distance <= setting(ModuleState.TRACERS, "Detection range (blocks)", 64);
        return accepted;
    }

    private static double setting(ModuleState module, String name, double fallback) {
        for (ModuleSetting s : module.settings)
            if (s.name.equals(name) && s.type == ModuleSetting.Type.NUMBER) return s.number;
        return fallback;
    }
}
