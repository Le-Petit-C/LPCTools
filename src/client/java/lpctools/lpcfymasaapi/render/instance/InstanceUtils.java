package lpctools.lpcfymasaapi.render.instance;

import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import lpctools.generic.RenderLimitParams;
import lpctools.lpcfymasaapi.render.translucentShapes.RenderOption;
import net.minecraft.world.phys.Vec3;

import java.util.function.Supplier;

public class InstanceUtils {
	static final int renderRegionSideShift = 11; // (32 - 11) * 3 = 63 < 64
	static final int renderRegionCoordShift = 32 - renderRegionSideShift;
	static final int renderRegionSideLength = 1 << renderRegionSideShift;
	static final int updateTaskLimit = Runtime.getRuntime().availableProcessors() * 2;
	static final int XShift = 0, YShift = XShift + renderRegionCoordShift, ZShift = YShift + renderRegionCoordShift;
	static final int coordMask = (1 << renderRegionCoordShift) - 1;
	static final double minUpdateSinSq = 0.25;
	static final String baseLabel = "LPCTools TranslucentQuadsRenderInstance";
	static final Supplier<String> renderPassLabel = () -> appendLabel("RenderPass");
	static final Supplier<String> indexBufferLabel = () -> appendLabel("IndexBuffer");
	static final Supplier<String> vertexBufferLabel = () -> appendLabel("VertexBuffer");
	static final Object2ObjectOpenHashMap<RenderOption, RenderInstance> renderInstances = new Object2ObjectOpenHashMap<>();
	private static int mergeLimitConstant, breakLimitConstant;
	private static double mergeLimitFactorPreDiv, breakLimitFactorPreDiv;
	private static double speedEffectFactor;

	private static String appendLabel(String tail) { return baseLabel + ' ' + tail; }

	public static void updateLimitParams() {
		int newMergeLimitConstant = RenderLimitParams.mergeLimitConstant.getIntegerValue();
		int newBreakLimitConstant = RenderLimitParams.breakLimitConstant.getIntegerValue();
		double newMergeLimitFactor = RenderLimitParams.mergeLimitFactor.getDoubleValue();
		double newBreakLimitFactor = RenderLimitParams.breakLimitFactor.getDoubleValue();
		if(newMergeLimitConstant > newBreakLimitConstant)
			mergeLimitConstant = breakLimitConstant = (int)Math.round(Math.sqrt(newMergeLimitConstant * newBreakLimitConstant));
		else {
			mergeLimitConstant = newMergeLimitConstant;
			breakLimitConstant = newBreakLimitConstant;
		}
		if(newMergeLimitFactor > newBreakLimitFactor)
			mergeLimitFactorPreDiv = breakLimitFactorPreDiv = Math.sqrt(newMergeLimitFactor * newBreakLimitFactor) / 256;
		else {
			mergeLimitFactorPreDiv = newMergeLimitFactor / 256;
			breakLimitFactorPreDiv = newBreakLimitFactor / 256;
		}
		speedEffectFactor = RenderLimitParams.speedEffectFactor.getDoubleValue();
	}

	static long packedRegionCoordFromBlockPos(int x, int y, int z) {
		final int sideShift = renderRegionSideShift, coordShift = renderRegionCoordShift;
		return ((((long)(z >>> sideShift) << coordShift) | (y >>> sideShift)) << coordShift) | (x >>> sideShift);
	}

	static int unpackRegionX(long packed) { return (int)((packed >> XShift) & coordMask); }
	static int unpackRegionY(long packed) { return (int)((packed >> YShift) & coordMask); }
	static int unpackRegionZ(long packed) { return (int)((packed >> ZShift) & coordMask); }

	static int regionCoord2BlockCoord(int regionCoord) { return regionCoord << renderRegionSideShift; }

	static long packedRegionCoord(Vec3 pos) {
		return packedRegionCoordFromBlockPos((int) Math.floor(pos.x), (int) Math.floor(pos.y), (int) Math.floor(pos.z));
	}

	static int breakLimit(Vec3 camPos, double moveSpeed, OctreeNode node) {
		double distanceSquared = camPos.distanceToSqr(
			Math.clamp(camPos.x, node.startX, node.startX + node.side),
			Math.clamp(camPos.y, node.startY, node.startY + node.side),
			Math.clamp(camPos.z, node.startZ, node.startZ + node.side)
		);
		double raw = breakLimitConstant + Math.round(distanceSquared * breakLimitFactorPreDiv);
		return (int)Math.max(Math.round(raw / (1 + speedEffectFactor * moveSpeed)), 1);
	}

	static int mergeLimit(Vec3 camPos, double moveSpeed, OctreeNode node) {
		double distanceSquared = camPos.distanceToSqr(
			Math.clamp(camPos.x, node.startX, node.startX + node.side),
			Math.clamp(camPos.y, node.startY, node.startY + node.side),
			Math.clamp(camPos.z, node.startZ, node.startZ + node.side)
		);
		double raw = mergeLimitConstant + Math.round(distanceSquared * mergeLimitFactorPreDiv);
		return (int)Math.max(Math.round(raw / (1 + speedEffectFactor * moveSpeed)), 1);
	}
}
