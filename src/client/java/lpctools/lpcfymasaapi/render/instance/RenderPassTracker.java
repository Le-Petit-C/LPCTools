package lpctools.lpcfymasaapi.render.instance;

import com.mojang.renderpearl.api.commands.RenderPass;
import org.jetbrains.annotations.Nullable;

/**
 * 记录「当前打开的那个 {@link RenderPass}」。
 *
 * <p>26.3 的 Fabric 关卡渲染事件（{@code BEFORE_TRANSLUCENT_TERRAIN}、{@code END_MAIN} 等）都发生在
 * 关卡主 pass <b>内部</b>，但事件上下文里没有 pass —— {@code LevelRenderPassRenderContext#renderPass()}
 * 是 26.4 才加的。与此同时 {@code FrontendCommandEncoder} 又不允许在 pass 内再 {@code createRenderPass}，
 * 所以只能自己记一份：pass 创建时登记，{@code FrontendCommandEncoder#submitRenderPass}（pass 关闭的唯一汇聚点）时清空。</p>
 *
 * <p>登记者见 {@code lpctools.mixin.client.render.FrontendRenderPassMixin}，
 * 只在渲染线程访问；用 volatile 是为了防御性地避免读到半个引用。</p>
 */
public final class RenderPassTracker {
	private static @Nullable RenderPass current;

	private RenderPassTracker() {}

	/** 由 mixin 在 pass 构造完成时调用 */
	public static void track(RenderPass pass) { current = pass; }

	/** 由 mixin 在 pass 提交（关闭）时调用 */
	public static void clear() { current = null; }

	/** 当前打开的 pass；没有则为 null */
	public static @Nullable RenderPass current() { return current; }
}
