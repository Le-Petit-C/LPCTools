package lpctools.lpcfymasaapi.render.instance;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import lpctools.lpcfymasaapi.render.translucentShapes.RenderOption;
import net.minecraft.world.phys.Vec3;

import java.util.function.Supplier;

class InstanceUtils {
	static final int renderRegionSideShift = 11; // (32 - 11) * 3 = 63 < 64
	static final int renderRegionCoordShift = 32 - renderRegionSideShift;
	static final int renderRegionSideLength = 1 << renderRegionCoordShift;
	static final int minAllowedUpdateTaskPerFrame = 16;
	static final double minUpdateTan = 0.25;
	static final String baseLabel = "LPCTools TranslucentQuadsRenderInstance";
	static final Supplier<String> renderPassLabel = () -> appendLabel("RenderPass");
	static final Object2ObjectOpenHashMap<RenderOption, RenderInstance2> renderInstances = new Object2ObjectOpenHashMap<>();
	public static boolean reorganizationDistanced = false;

	private static String appendLabel(String tail) { return baseLabel + ' ' + tail; }

	static long packedRegionCoordFromBlockPos(int x, int y, int z) {
		final int sideShift = renderRegionSideShift, coordShift = renderRegionCoordShift;
		return ((((long)(z >>> sideShift) << coordShift) | (y >>> sideShift)) << coordShift) | (x >>> sideShift);
	}

	static int breakLimit(Vec3 camPos, OctreeNode node) {
		if(reorganizationDistanced) {
			double distanceSquared = camPos.distanceToSqr(
				Math.clamp(camPos.x, node.startX, node.startX + node.side),
				Math.clamp(camPos.y, node.startY, node.startY + node.side),
				Math.clamp(camPos.z, node.startZ, node.startZ + node.side)
			);
			return (int)(1024 + Math.round(distanceSquared / 16));
		}
		else return 1024;
	}

	static int mergeLimit(Vec3 camPos, OctreeNode node) {
		if(reorganizationDistanced) {
			double distanceSquared = camPos.distanceToSqr(
				Math.clamp(camPos.x, node.startX, node.startX + node.side),
				Math.clamp(camPos.y, node.startY, node.startY + node.side),
				Math.clamp(camPos.z, node.startZ, node.startZ + node.side)
			);
			return (int) (512 + Math.round(distanceSquared / 16));
		}
		else return 512;
	}
}
