package lpctools.mixin.client.render;

import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.frontend.FrontendCommandEncoder;
import lpctools.lpcfymasaapi.render.instance.RenderPassTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 在 pass 提交（关闭）时清掉 {@link RenderPassTracker} 的记录。
 *
 * <p>{@code submitRenderPass} 是 {@code FrontendCommandEncoder} 里把 isInRenderPass 置回 false 的唯一汇聚点，
 * hook 它比 hook 每个 pass 的 close() 更不容易漏。</p>
 */
@Mixin(FrontendCommandEncoder.class)
public class FrontendCommandEncoderMixin {
	@Inject(method = "submitRenderPass", at = @At("HEAD"))
	void lpctools$clearTrackedPass(CallbackInfo ci) { RenderPassTracker.clear(); }
	@Inject(method = "createRenderPass(Lcom/mojang/renderpearl/api/commands/RenderPassDescriptor;)Lcom/mojang/renderpearl/api/commands/RenderPass;", at = @At("RETURN"))
	void onCreateRenderPassReturn(RenderPassDescriptor descriptor, CallbackInfoReturnable<RenderPass> cir) { RenderPassTracker.track(cir.getReturnValue()); }
}
