package lpctools.lpcfymasaapi.render.translucentShapes;

import lpctools.lpcfymasaapi.render.IPositionColorVertex;
import lpctools.lpcfymasaapi.render.instance.RenderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.joml.Vector3d;

public class CubeSurfaceQuad extends PositionedShape<CubeSurfaceQuad.CubeSurfaceVertex> {
	public static final int[][] cullIndices = {{0, 1, 2, 2, 1, 3}};
	public static final int[][] noCullIndices = {{0, 1, 2, 2, 1, 0, 2, 1, 3, 3, 1, 2}};
	// 与 Quad.fullCubeSurface 的顶点顺序（base、base+u、base+v、base+u+v）一致
	private static final byte[][] vertexShiftMasks = new byte[Direction.values().length][];
	static {
		vertexShiftMasks[Direction.DOWN .get3DDataValue()] = new byte[]{0, 1, 4, 5};
		vertexShiftMasks[Direction.UP   .get3DDataValue()] = new byte[]{2, 6, 3, 7};
		vertexShiftMasks[Direction.NORTH.get3DDataValue()] = new byte[]{0, 2, 1, 3};
		vertexShiftMasks[Direction.SOUTH.get3DDataValue()] = new byte[]{4, 5, 6, 7};
		vertexShiftMasks[Direction.WEST .get3DDataValue()] = new byte[]{0, 4, 2, 6};
		vertexShiftMasks[Direction.EAST .get3DDataValue()] = new byte[]{1, 3, 5, 7};
	}
	private final BlockPos pos;
	public Direction direction;
	public int color;

	public CubeSurfaceQuad(BlockPos pos, Direction direction, int color, boolean cull) {
		super(new CubeSurfaceVertex[4], cull ? cullIndices : noCullIndices, new Vector3d());
		this.pos = pos.immutable();
		this.direction = direction;
		this.color = color;
		byte[] masks = vertexShiftMasks[direction.get3DDataValue()];
		for (int i = 0; i < vertices.length; ++i) vertices[i] = new CubeSurfaceVertex(masks[i]);
		centers[0] = center.set(
			pos.getX() + 0.5 + direction.getStepX() * 0.5,
			pos.getY() + 0.5 + direction.getStepY() * 0.5,
			pos.getZ() + 0.5 + direction.getStepZ() * 0.5
		);
	}

	public class CubeSurfaceVertex implements IPositionColorVertex {
		final byte shiftMask;
		public CubeSurfaceVertex(byte shiftMask) { this.shiftMask = shiftMask; }
		@Override public void setColor(int color) { throw new UnsupportedOperationException(); }
		@Override public int getColor() { return color; }
		@Override public double getX() { return pos.getX() + ((shiftMask & 1) != 0 ? 1 : 0); }
		@Override public double getY() { return pos.getY() + ((shiftMask & 2) != 0 ? 1 : 0); }
		@Override public double getZ() { return pos.getZ() + ((shiftMask & 4) != 0 ? 1 : 0); }
		@Override public void setX(double x) { throw new UnsupportedOperationException(); }
		@Override public void setY(double y) { throw new UnsupportedOperationException(); }
		@Override public void setZ(double z) { throw new UnsupportedOperationException(); }
	}
	
	public static ShapeRegister<CubeSurfaceQuad> register(boolean xrays){
		return genShapeRegister(RenderInstance.defaultRenderInstance(false, xrays));
	}
}
