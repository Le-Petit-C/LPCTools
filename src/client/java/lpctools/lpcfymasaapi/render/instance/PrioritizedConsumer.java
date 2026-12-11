package lpctools.lpcfymasaapi.render.instance;

interface PrioritizedConsumer<T> {
	void add(double priority, T node);
}
