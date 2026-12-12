package lpctools.lpcfymasaapi.render.translucentShapes;

import lpctools.lpcfymasaapi.Registries;
import lpctools.lpcfymasaapi.UnregistrableRegistry;
import lpctools.lpcfymasaapi.UnregistrableRegistryBase;
import lpctools.lpcfymasaapi.interfaces.IUnregistrableRegistryBase;
import lpctools.lpcfymasaapi.render.instance.RenderInstance;

import java.util.function.Function;

public enum RenderTiming implements IUnregistrableRegistryBase<Iterable<RenderInstance>, RenderInstance> {
	START_MAIN(Registries.START_MAIN, timing->_->timing.forEachRender()),
	// TODO(1.21.11 适配): 26.1 的 LevelRenderEvents 里这两个事件在 1.21.11 的 WorldRenderEvents 中没有同名项。
	//  这里故意保留上游的 Registries 名字，让编译错误指出需要决策的位置（大概率对应 AFTER_ENTITIES / BEFORE_TRANSLUCENT）。
	AFTER_ENTITIES(Registries.AFTER_TRANSLUCENT_FEATURES, timing->_->timing.forEachRender()),
	BEFORE_TRANSLUCENT(Registries.BEFORE_TRANSLUCENT_TERRAIN, timing->_->timing.forEachRender()),
	BEFORE_BLOCK_OUTLINE(Registries.BEFORE_BLOCK_OUTLINE, timing->(_, _)->{timing.forEachRender(); return true;}),
	END_MAIN(Registries.END_MAIN, timing->_->timing.forEachRender());
	<T> RenderTiming(UnregistrableRegistry<T> registry, Function<RenderTiming, T> mappingFunction) {
		this.registry = new UnregistrableRegistryBase<>(i -> i);
		registry.register(mappingFunction.apply(this));
	}
	private final UnregistrableRegistryBase<Iterable<RenderInstance>, RenderInstance> registry;
	// 渲染实例按注册顺序保存在 registry 里（LinkedHashSet），prepare 与 render 都按这个顺序遍历
	@Override public boolean register(RenderInstance instance, boolean register) { return registry.register(instance, register); }
	@Override public boolean isEmpty() { return registry.isEmpty(); }
	@Override public Iterable<RenderInstance> runner() { return registry.runner(); }
	private void forEachRender() { runner().forEach(RenderInstance::render); }
}
