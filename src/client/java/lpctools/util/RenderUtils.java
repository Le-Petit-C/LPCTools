package lpctools.util;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import fi.dy.masa.malilib.render.GuiContext;
import lpctools.LPCTools;
import lpctools.lpcfymasaapi.render.gui.BlockStateRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL11;

import java.util.Objects;
import java.util.function.IntConsumer;

public class RenderUtils {
	public static final int SLOT_PX = 16;

	public static void renderBlockState(GuiGraphicsExtractor renderContext, BlockState state, int x, int y, int w, int h) {
		BlockStateRenderer.instance.renderBlockState(renderContext, state, x, y, w, h);
	}

	public static void renderBlockState(GuiContext renderContext, BlockState state, int x, int y) {
		BlockStateRenderer.instance.renderBlockState(renderContext, state, x, y, SLOT_PX, SLOT_PX);
	}

	public static GpuTextureView colorAttachmentViewOrDef(RenderTarget target) {
		return Objects.requireNonNullElse(target.getColorTextureView(), Minecraft.getInstance().gameRenderer.mainRenderTarget().getColorTextureView());
	}

	public static GpuTextureView depthAttachmentViewOrDef(RenderTarget target) {
		return Objects.requireNonNullElse(target.useDepth ? target.getDepthTextureView() : null, Minecraft.getInstance().gameRenderer.mainRenderTarget().getDepthTextureView());
	}

	/** 检查并输出所有待处理的 OpenGL 错误到 LPCTools logger */
	public static void checkGlErrors(String label, boolean output) {
		IntConsumer outputter;
		if(output) {
			if(label != null) outputter = e -> LPCTools.LOGGER.warn("[GL Error|{}] {} (0x{})", label, getGlErrorName(e), Integer.toHexString(e));
			else outputter = e -> LPCTools.LOGGER.warn("[GL Error] {} (0x{})", getGlErrorName(e), Integer.toHexString(e));
		}
		else outputter = _ -> {};
		while (true) {
			int error = GL11.glGetError();
			if(error == GL11.GL_NO_ERROR) break;
			outputter.accept(error);
		}
	}

	public static void checkGlErrors(String label) { checkGlErrors(label, true); }
	public static void clearGlErrors() { checkGlErrors(null, false); }

	private static String getGlErrorName(int error) {
		return switch (error) {
			case GL11.GL_NO_ERROR -> "NO_ERROR";
			case GL11.GL_INVALID_ENUM -> "INVALID_ENUM";
			case GL11.GL_INVALID_VALUE -> "INVALID_VALUE";
			case GL11.GL_INVALID_OPERATION -> "INVALID_OPERATION";
			case GL11.GL_STACK_OVERFLOW -> "STACK_OVERFLOW";
			case GL11.GL_STACK_UNDERFLOW -> "STACK_UNDERFLOW";
			case GL11.GL_OUT_OF_MEMORY -> "OUT_OF_MEMORY";
			default -> "UNKNOWN";
		};
	}

	public static void closeQuiet(@Nullable GpuTextureView textureView) {
		if(textureView != null) textureView.close();
	}

	public static void closeQuiet(@Nullable GpuTexture textureView) {
		if(textureView != null) textureView.close();
	}
}
