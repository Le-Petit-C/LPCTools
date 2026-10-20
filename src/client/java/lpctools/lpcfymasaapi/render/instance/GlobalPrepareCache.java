package lpctools.lpcfymasaapi.render.instance;

import lpctools.lpcfymasaapi.render.IVertex;

public class GlobalPrepareCache<T extends IVertex> {
	LimitedHeap<OctreeNode<T>> taskHeap = new LimitedHeap<>();
}
