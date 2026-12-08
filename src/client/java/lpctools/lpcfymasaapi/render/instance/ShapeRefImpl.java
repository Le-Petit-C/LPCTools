package lpctools.lpcfymasaapi.render.instance;

import lpctools.lpcfymasaapi.render.IPositionVertex;
import lpctools.lpcfymasaapi.render.translucentShapes.Shape;
import lpctools.lpcfymasaapi.render.translucentShapes.ShapeReference;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3d;

import java.util.Arrays;

class ShapeRefImpl implements ShapeReference {
	final Shape<? extends IPositionVertex> shape;
	final ShapeElement[] elements;
	final Vec3 center;
	final RenderInstance2 instance;
	int startVertexIndex = -1;
	int indexInList = -1;
	boolean isRemoved = false;
	ShapeRefImpl(Shape<? extends IPositionVertex> shape, RenderInstance2 instance) {
		this.shape = shape;
		this.center = new Vec3(shape.center.x, shape.center.y, shape.center.z);
		this.instance = instance;
		this.elements = new ShapeElement[shape.baseIndices.length];
		Arrays.setAll(elements, i -> new ShapeElement(this, i));
	}
	@Override public void removeShape() {
		if(isRemoved) return;
		isRemoved = true;
		instance.shapeRefChanged(this);
	}

	static class ShapeElement {
		final ShapeRefImpl shape;
		final int[] baseIndices;
		final Vector3d center;
		int order;
		double distanceCache;

		void updateDistanceCache(Vector3d resortPos) {
			distanceCache
				= Math.abs(center.x - resortPos.x)
				+ Math.abs(center.y - resortPos.y)
				+ Math.abs(center.z - resortPos.z);
		}

		ShapeElement(ShapeRefImpl shape, int shapeOrder) {
			this.shape = shape;
			this.baseIndices = shape.shape.baseIndices[shapeOrder];
			this.center = shape.shape.centers[shapeOrder];
		}
	}
}
