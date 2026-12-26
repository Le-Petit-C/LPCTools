package lpctools.lpcfymasaapi.render.translucentShapes;

import com.mojang.renderpearl.api.commands.RenderPass;
import lpctools.lpcfymasaapi.Registries;
import lpctools.lpcfymasaapi.UnregistrableRegistry;
import lpctools.lpcfymasaapi.UnregistrableRegistryBase;
import lpctools.lpcfymasaapi.interfaces.IUnregistrableRegistryBase;
import lpctools.lpcfymasaapi.render.instance.RenderInstance;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderPassRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelTranslucentRenderContext;
import org.jetbrains.annotations.Nullable;

import java.util.function.Function;

/**
 * 形状在关卡渲染的哪个时机画。
 *
 * <p>26.4 起这些事件都在主 render pass 内部触发，并且它们的 context 都把正在使用的
 * {@link RenderPass} 交给我们（{@code LevelRenderPassRenderContext#renderPass()}）。
 * 必须用它来画：自己再开 pass 会撞上 {@code FrontendCommandEncoder} 的“已有 pass 未关闭”检查。</p>
 */
public enum RenderTiming implements IUnregistrableRegistryBase<Iterable<RenderInstance>, RenderInstance> {
	START_MAIN(Registries.START_MAIN, timing->(LevelRenderPassRenderContext context)->timing.forEachRender(context.renderPass())),
	AFTER_ENTITIES(Registries.AFTER_TRANSLUCENT_FEATURES, timing->(LevelTranslucentRenderContext context)->timing.forEachRender(context.renderPass())),
	BEFORE_TRANSLUCENT(Registries.BEFORE_TRANSLUCENT_TERRAIN, timing->(LevelTranslucentRenderContext context)->timing.forEachRender(context.renderPass())),
	AFTER_TRANSLUCENT(Registries.AFTER_TRANSLUCENT_TERRAIN, timing->(LevelTranslucentRenderContext context)->timing.forEachRender(context.renderPass())),
	// 这个事件只有 submit 上下文、没有 pass，只能让它自己开；如果那时已有 pass 开着就会跳过一帧
	BEFORE_BLOCK_OUTLINE(Registries.BEFORE_BLOCK_OUTLINE, timing->(_, _)->{timing.forEachRender(null); return true;}),
	END_MAIN(Registries.END_MAIN, timing->(LevelRenderPassRenderContext context)->timing.forEachRender(context.renderPass()));
	<T> RenderTiming(UnregistrableRegistry<T> registry, Function<RenderTiming, T> mappingFunction) {
		this.registry = new UnregistrableRegistryBase<>(i -> i);
		registry.register(mappingFunction.apply(this));
	}
	private final UnregistrableRegistryBase<Iterable<RenderInstance>, RenderInstance> registry;
	// 渲染实例按注册顺序保存在 registry 里（LinkedHashSet），prepare 与 render 都按这个顺序遍历
	@Override public boolean register(RenderInstance instance, boolean register) { return registry.register(instance, register); }
	@Override public boolean isEmpty() { return registry.isEmpty(); }
	@Override public Iterable<RenderInstance> runner() { return registry.runner(); }
	private void forEachRender(@Nullable RenderPass pass) { runner().forEach(instance->instance.render(pass)); }
}
