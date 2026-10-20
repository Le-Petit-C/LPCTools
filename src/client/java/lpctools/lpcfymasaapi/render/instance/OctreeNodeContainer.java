package lpctools.lpcfymasaapi.render.instance;

import lpctools.lpcfymasaapi.render.IVertex;
import org.jspecify.annotations.Nullable;

class OctreeNodeContainer<T extends IVertex> {
	@Nullable OctreeNode<T> node;

	public OctreeNodeContainer() {}
	public void setNode(@Nullable OctreeNode<T> node) { this.node = node; }
	public @Nullable OctreeNode<T> getNode() { return node; }
}
