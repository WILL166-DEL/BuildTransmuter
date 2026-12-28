package dev.buildtransmuter.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;

import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;

import dev.buildtransmuter.block.ScanRegion;
import dev.buildtransmuter.core.ConversionMode;
import dev.buildtransmuter.net.MachineStatePayload;

/** Draws the scan region as a wireframe in the mode's colour, plus a moving scan layer while a scan runs. */
final class RegionPreviewRenderer {
	private static final int WHITE = 0xFFFFFFFF;

	private RegionPreviewRenderer() {
	}

	static void render(LevelRenderContext context) {
		MachineStatePayload state = BuildTransmuterClient.heldMachineState();

		if (state == null || !BuildTransmuterClient.isPreviewEnabled() || (state.corner1().isEmpty() && state.corner2().isEmpty())) {
			return;
		}

		Vec3 camera = context.levelState().cameraRenderState.pos;
		PoseStack pose = context.poseStack();
		VertexConsumer buffer = context.bufferSource().getBuffer(RenderTypes.debugFilledBox());
		int color = ConversionMode.byIndex(state.mode()).color();

		pose.pushPose();
		pose.translate(-camera.x, -camera.y, -camera.z);
		Matrix4f matrix = pose.last().pose();

		if (state.corner1().isPresent() && state.corner2().isPresent()) {
			ScanRegion region = ScanRegion.between(state.corner1().get(), state.corner2().get());
			wireframe(matrix, buffer, region, color, camera);

			if (state.progress() >= 0) {
				scanLayer(matrix, buffer, region, state.progress() / 100.0F, color);
			}
		} else {
			// Only one corner so far: mark it in white.
			BlockPos corner = state.corner1().or(state::corner2).orElseThrow();
			wireframe(matrix, buffer, new ScanRegion(corner, corner), WHITE, camera);
		}

		pose.popPose();
	}

	private static void wireframe(Matrix4f matrix, VertexConsumer buffer, ScanRegion region, int color, Vec3 camera) {
		// Slightly larger than the blocks, so the lines do not flicker against their faces.
		float x0 = region.min().getX() - 0.01F;
		float y0 = region.min().getY() - 0.01F;
		float z0 = region.min().getZ() - 0.01F;
		float x1 = region.max().getX() + 1.01F;
		float y1 = region.max().getY() + 1.01F;
		float z1 = region.max().getZ() + 1.01F;

		// Thicker when far away, so the box stays readable.
		double distance = camera.distanceTo(new Vec3((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2));
		float t = (float) Math.clamp(0.012 + distance * 0.0012, 0.015, 0.10);

		for (int i = 0; i < 4; i++) {
			float y = (i & 1) == 0 ? y0 : y1;
			float z = (i & 2) == 0 ? z0 : z1;
			float x = (i & 1) == 0 ? x0 : x1;

			box(matrix, buffer, x0 - t, y - t, z - t, x1 + t, y + t, z + t, color);
			box(matrix, buffer, x - t, y0 - t, z - t, x + t, y1 + t, z + t, color);

			float zEdgeY = (i & 2) == 0 ? y0 : y1;
			box(matrix, buffer, x - t, zEdgeY - t, z0 - t, x + t, zEdgeY + t, z1 + t, color);
		}
	}

	private static void scanLayer(Matrix4f matrix, VertexConsumer buffer, ScanRegion region, float progress, int color) {
		float y = region.min().getY() + region.sizeY() * progress;
		int translucent = (color & 0x00FFFFFF) | 0x50000000;

		box(matrix, buffer, region.min().getX(), y - 0.02F, region.min().getZ(),
				region.max().getX() + 1, y + 0.02F, region.max().getZ() + 1, translucent);
	}

	private static void box(Matrix4f m, VertexConsumer b, float x0, float y0, float z0, float x1, float y1, float z1, int color) {
		quad(m, b, color, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0);
		quad(m, b, color, x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1);
		quad(m, b, color, x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1);
		quad(m, b, color, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0);
		quad(m, b, color, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1);
		quad(m, b, color, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0);
	}

	private static void quad(Matrix4f m, VertexConsumer b, int color,
			float ax, float ay, float az, float bx, float by, float bz,
			float cx, float cy, float cz, float dx, float dy, float dz) {
		b.addVertex(m, ax, ay, az).setColor(color);
		b.addVertex(m, bx, by, bz).setColor(color);
		b.addVertex(m, cx, cy, cz).setColor(color);
		b.addVertex(m, dx, dy, dz).setColor(color);
	}
}
