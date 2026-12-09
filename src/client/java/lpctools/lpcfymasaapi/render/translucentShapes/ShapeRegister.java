package lpctools.lpcfymasaapi.render.translucentShapes;

import lpctools.lpcfymasaapi.render.IPositionVertex;
import lpctools.lpcfymasaapi.render.instance.RenderInstance2;

public class ShapeRegister<U extends Shape<? extends IPositionVertex>> {
	private final RenderInstance2 renderInstance;
	ShapeRegister(RenderInstance2 renderInstance) {
		this.renderInstance = renderInstance;
	}
	public ShapeReference register(U shape) {
		return renderInstance.addShape(shape);
	}
}
