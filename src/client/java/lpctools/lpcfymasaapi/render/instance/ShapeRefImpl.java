package lpctools.lpcfymasaapi.render.instance;

import lpctools.lpcfymasaapi.render.IPositionVertex;
import lpctools.lpcfymasaapi.render.translucentShapes.Shape;
import lpctools.lpcfymasaapi.render.translucentShapes.ShapeReference;
import org.jspecify.annotations.Nullable;

class ShapeRefImpl implements ShapeReference {
	final Shape<? extends IPositionVertex> shape;
	int indexInList;
	@Nullable ShapeRefList list;

	ShapeRefImpl(Shape<? extends IPositionVertex> shape) {
		this.shape = shape;
	}

	@Override
	public void removeShape() {
		moveToList(null);
	}

	void moveToList(@Nullable ShapeRefList list) {
		if (this.list != null) {
			var prevLast = this.list.removeLast();
			if (prevLast != this) {
				prevLast.indexInList = this.indexInList;
				this.list.set(indexInList, prevLast);
			}
		}
		if (list != null) {
			indexInList = list.size();
			list.add(this);
		}
		this.list = list;
	}
}
