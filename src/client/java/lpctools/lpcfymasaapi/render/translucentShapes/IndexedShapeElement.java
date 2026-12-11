package lpctools.lpcfymasaapi.render.translucentShapes;

import org.joml.Vector3d;

// TODO: 使用此类替换 Shape 中的 baseIndices 和 centers？

public abstract class IndexedShapeElement {
	final int[] indexes;
	final Vector3d center;

	protected IndexedShapeElement(int[] indexes, Vector3d center) {
		this.indexes = indexes;
		this.center = center;
	}
}
