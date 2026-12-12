package lpctools.lpcfymasaapi.render.gui;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.util.UncheckedAutoCloseable;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.Projection;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Quaternionf;

import java.util.Optional;
import java.util.OptionalDouble;

import static lpctools.util.RenderUtils.*;

public class BlockStateRenderer {
	public static BlockStateRenderer instance = new BlockStateRenderer();

	public void renderBlockState(GuiGraphicsExtractor renderContext, BlockState state, int x, int y, int w, int h) {
		TextureUV uv = getBlockStateTextureUV(state);
		renderContext.blit(textureAtlasView, RenderSystem.getSamplerCache().getRepeat(FilterMode.NEAREST),
			x, y, x + w, y + h, uv.u0, uv.u1, uv.v0, uv.v1);
	}

	private static final int timeOutLimit = 1000;
	private final SubmitNodeStorage submitNodeStorage = new SubmitNodeStorage();
	private final PoseStack poseStack = new PoseStack();
	private final Projection projection = new Projection();
	private final ProjectionMatrixBuffer projectionMatrixBuffer = new ProjectionMatrixBuffer("LPCTools block icons");
	private final BlockModelRenderState renderState = new BlockModelRenderState();
	private final BlockModelResolver blockModelResolver = new BlockModelResolver(Minecraft.getInstance().getModelManager());
	private final Object2ObjectLinkedOpenHashMap<BlockState, TextureUV> textureMap = new Object2ObjectLinkedOpenHashMap<>();

	private int size = 0, scale = 1, used = 0;
	private GpuTexture textureAtlas = null;
	private GpuTexture depthTexture = null;
	private GpuTextureView textureAtlasView = null;
	private GpuTextureView depthTextureView = null;

	private BlockStateRenderer() {}

	private static final class TextureUV {
		final float u0, u1, v0, v1;
		final int cellX, cellY;     // 新增
		long lastUsed;

		private TextureUV(float u0, float u1, float v0, float v1, int cellX, int cellY) {
			this.u0 = u0;
			this.u1 = u1;
			this.v0 = v0;
			this.v1 = v1;
			this.cellX = cellX;
			this.cellY = cellY;
		}

		private void setUsed() { lastUsed = System.currentTimeMillis(); }
	}

	private TextureUV getBlockStateTextureUV(BlockState state) {
		Minecraft mc = Minecraft.getInstance();
		int scale = mc.getWindow().calculateScale(mc.options.guiScale().get(), mc.isEnforceUnicode());
		if(scale != this.scale) {
			this.scale = scale;
			size = 0;
			recreateTexture();
		}
		TextureUV res = textureMap.getAndMoveToLast(state);
		if(res == null) {
			res = getEmptyUV();
			bakeBlockStateTexture(res, state);
			textureMap.put(state, res);
		}
		res.setUsed();
		return res;
	}

	private TextureUV getEmptyUV() {
		var firstEntry = textureMap.firstEntry();
		if(firstEntry != null && System.currentTimeMillis() - firstEntry.getValue().lastUsed > timeOutLimit)
			return textureMap.remove(firstEntry.getKey());
		else if(used < size * size) {
			float side = 1.0f / size;
			int i = used++;
			int cellX = i % size, cellY = i / size;
			float u = cellX * side, v = cellY * side;
			float v0 = 1.0F - cellY * side;   // 上边（v=1 是 GL 顶部）
			float v1 = v0 - side;             // 下边
			return new TextureUV(u, u + side, v0, v1, cellX, cellY);
		}
		else {
			size = Math.max(size * 2, 4);
			recreateTexture();
			return getEmptyUV();
		}
	}

	private void recreateTexture() {
		textureMap.clear();
		used = 0;
		var _textureAtlasView = textureAtlasView;
		var _textureAtlas = textureAtlas;
		var _depthTextureView = depthTextureView;
		var _depthTexture = depthTexture;
		Minecraft.getInstance().schedule(()->{
			UncheckedAutoCloseable.safeClose(_textureAtlasView);
			UncheckedAutoCloseable.safeClose(_textureAtlas);
			UncheckedAutoCloseable.safeClose(_depthTextureView);
			UncheckedAutoCloseable.safeClose(_depthTexture);
		});
		int px = size * SLOT_PX * scale;
		GpuDevice device = RenderSystem.getDevice();
		textureAtlas = px == 0 ? null : device.createTexture("LPCTools BlockState Texture Atlas",
			GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_DST,
			GpuFormat.RGBA8_UNORM, px, px, 1, 1);
		textureAtlasView = textureAtlas == null ? null : device.createTextureView(textureAtlas);
		depthTexture = px == 0 ? null : device.createTexture(() -> "LPCTools block icons depth", 9, GpuFormat.D32_FLOAT, px, px, 1, 1);
		depthTextureView = depthTexture == null ? null : device.createTextureView(depthTexture);
		if(px != 0) device.createCommandEncoder().clearColorAndDepthTextures(textureAtlas, GuiRenderer.CLEAR_COLOR, depthTexture, 0.0);
	}

	private void bakeBlockStateTexture(TextureUV uv, BlockState state) {
		final int slotPx = SLOT_PX * scale;
		final int texSize = size * slotPx;
		final int left = uv.cellX * slotPx;
		final int top  = uv.cellY * slotPx;

		// 1) 拿模型（内部已 clear()；自发光方块的 blockLightCoords 也在这里记下）
		blockModelResolver.update(renderState, state, BlockDisplayContext.create());
		if (renderState.isEmpty()) return;      // 水/岩浆/屏障这类没有模型，需要占位图

		// 2) 摆位：整张图集的 ortho，靠 pose 平移缩放进格子（跟 vanilla 一致）
		poseStack.pushPose();
		poseStack.translate(left + slotPx / 2.0F, top + slotPx / 2.0F, 0.0F);
		float pScale = 0.625f * slotPx;
		poseStack.scale(pScale, -pScale, pScale);
		Quaternionf rotation = new Quaternionf().rotationXYZ((float) Math.toRadians(30), (float) Math.toRadians(225), 0);
		poseStack.rotate(rotation);
		poseStack.translate(-0.5F, -0.5F, -0.5F);
		projection.setupOrtho(-1000.0F, 1000.0F, texSize, texSize, true);
		RenderSystem.setProjectionMatrix(projectionMatrixBuffer.getBuffer(projection), ProjectionType.ORTHOGRAPHIC);
		Minecraft.getInstance().gameRenderer.lighting().setupFor(Lighting.Entry.ITEMS_3D);
		renderState.submit(poseStack, submitNodeStorage, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0);

		// 3) 一次 pass：只清这一格、只画这一格
		RenderPass.RenderArea area = new RenderPass.RenderArea(left, texSize - (top + slotPx), slotPx, slotPx);
		try (FeatureRenderDispatcher.PreparedFrame frame = Minecraft.getInstance().gameRenderer
			.featureRenderDispatcher().prepareFrame(submitNodeStorage);
		     RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
				 () -> "LPCTools block icon", RenderPassLayouts.COLOR_DEPTH,
				 textureAtlasView, Optional.of(GuiRenderer.CLEAR_COLOR),
				 depthTextureView, OptionalDouble.of(0.0), area)) {
			RenderSystem.bindDefaultUniforms(pass);
			FeatureRenderDispatcher.renderAllFeatures(pass, frame);
		}
		poseStack.popPose();
	}
}
