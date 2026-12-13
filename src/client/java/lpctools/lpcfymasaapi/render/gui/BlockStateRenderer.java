package lpctools.lpcfymasaapi.render.gui;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;
import lpctools.util.RenderUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.state.BlitRenderState;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.CachedOrthoProjectionMatrixBuffer;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.joml.Matrix3x2f;
import org.joml.Quaternionf;
import org.jspecify.annotations.NonNull;

import static lpctools.util.RenderUtils.*;

public class BlockStateRenderer {
	public static BlockStateRenderer instance = new BlockStateRenderer();

	/** 每个图标都被当成"世界原点上的一个方块"，这个假世界里只有这一格有东西 */
	private static final BlockPos ICON_POS = BlockPos.ZERO;
	/** GUI 里没有 biome，水的着色用默认水色；流体贴图是灰度的，不染就是白的 */
	private static final int DEFAULT_WATER_COLOR = 0xFF3F76E4;
	/** 和原版物品栏的方块图标一致：单位立方体在 30°/225° 下投影是 1.42 倍边长，乘 0.625 才刚好填满格子 */
	private static final float ICON_FILL = 0.625F;

	private static final int timeOutLimit = 1000;
	private final PoseStack poseStack = new PoseStack();
	private final CachedOrthoProjectionMatrixBuffer projectionMatrixBuffer =
		new CachedOrthoProjectionMatrixBuffer("LPCTools block icons", -1000.0F, 1000.0F, true);
	private final Object2ObjectLinkedOpenHashMap<BlockState, TextureUV> textureMap = new Object2ObjectLinkedOpenHashMap<>();

	private int size = 0, scale = 1, used = 0;
	private GpuTexture textureAtlas = null;
	private GpuTexture depthTexture = null;
	private GpuTextureView textureAtlasView = null;
	private GpuTextureView depthTextureView = null;

	private BlockStateRenderer() {}

	private static final class TextureUV {
		final float u0, u1, v0, v1;
		final int cellX, cellY;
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

	/**
	 * 把方块图标提交到当前 GUI 图层。1.21.11 的 GuiGraphics 没有"直接 blit 一个 GpuTextureView"的重载，
	 * 所以这里自己构造 {@link BlitRenderState}（和原版 GuiRenderer 画物品图集用的是同一条路）。
	 */
	public void renderBlockState(GuiGraphics graphics, BlockState state, int x, int y, int w, int h) {
		TextureUV uv = getBlockStateTextureUV(state);
		if(textureAtlasView == null) return;
		graphics.guiRenderState.submitBlitToCurrentLayer(new BlitRenderState(
			RenderPipelines.GUI_TEXTURED_PREMULTIPLIED_ALPHA,
			TextureSetup.singleTexture(textureAtlasView, RenderSystem.getSamplerCache().getRepeat(FilterMode.NEAREST)),
			new Matrix3x2f(graphics.pose()),
			x, y, x + w, y + h,
			uv.u0, uv.u1, uv.v0, uv.v1,
			-1, null, null));
	}

	private TextureUV getBlockStateTextureUV(BlockState state) {
		Minecraft mc = Minecraft.getInstance();
		int scale = mc.getWindow().getGuiScale();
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
			float u = cellX * side;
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
		// 本帧已经提交的 BlitRenderState 还指着旧 view，只能等这一帧画完再关
		Minecraft.getInstance().schedule(()->{
			RenderUtils.closeQuiet(_textureAtlasView);
			RenderUtils.closeQuiet(_textureAtlas);
			RenderUtils.closeQuiet(_depthTextureView);
			RenderUtils.closeQuiet(_depthTexture);
		});
		int px = size * SLOT_PX * scale;
		var device = RenderSystem.getDevice();
		textureAtlas = px == 0 ? null : device.createTexture("LPCTools BlockState Texture Atlas",
			GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING,
			TextureFormat.RGBA8, px, px, 1, 1);
		textureAtlasView = textureAtlas == null ? null : device.createTextureView(textureAtlas);
		depthTexture = px == 0 ? null : device.createTexture(() -> "LPCTools block icons depth",
			GpuTexture.USAGE_RENDER_ATTACHMENT, TextureFormat.DEPTH32, px, px, 1, 1);
		depthTextureView = depthTexture == null ? null : device.createTextureView(depthTexture);
		// 1.21.11 的深度清屏值是 1.0（标准深度，近平面为 0）
		if(px != 0) device.createCommandEncoder().clearColorAndDepthTextures(textureAtlas, GuiRenderer.CLEAR_COLOR, depthTexture, 1.0);
	}

	private void bakeBlockStateTexture(TextureUV uv, BlockState state) {
		final int slotPx = SLOT_PX * scale;
		final int texSize = size * slotPx;
		final int left = uv.cellX * slotPx;
		final int top  = uv.cellY * slotPx;
		// GL 的 y 是从下往上数的，清屏/scissor 都要用这个坐标
		final int gpuY = texSize - (top + slotPx);

		// 1) 先把这一格清干净（LRU 复用的格子会留着上一个方块的图）
		RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(
			textureAtlas, GuiRenderer.CLEAR_COLOR, depthTexture, 1.0, left, gpuY, slotPx, slotPx);

		// 2) 摆位，并把渲染输出重定向到图集的这一格
		poseStack.pushPose();
		poseStack.translate(left + slotPx / 2.0F, top + slotPx / 2.0F, 0.0F);
		float pScale = ICON_FILL * slotPx;
		poseStack.scale(pScale, -pScale, pScale);
		poseStack.mulPose(new Quaternionf().rotationXYZ((float) Math.toRadians(30), (float) Math.toRadians(225), 0));
		poseStack.translate(-0.5F, -0.5F, -0.5F);

		RenderSystem.outputColorTextureOverride = textureAtlasView;
		RenderSystem.outputDepthTextureOverride = depthTextureView;
		// 烘焙只是临时借用一下投影，画完要还原（和 PostPass 一样）
		RenderSystem.backupProjectionMatrix();
		RenderSystem.setProjectionMatrix(projectionMatrixBuffer.getBuffer(texSize, texSize), ProjectionType.ORTHOGRAPHIC);
		RenderSystem.enableScissorForRenderTypeDraws(left, gpuY, slotPx, slotPx);
		Minecraft.getInstance().gameRenderer.getLighting().setupFor(Lighting.Entry.ITEMS_3D);

		// 3) 方块本体（水/岩浆的 RenderShape 是 INVISIBLE，这里什么都不画）
		BlockRenderDispatcher blockRenderer = Minecraft.getInstance().getBlockRenderer();
		MultiBufferSource.BufferSource bufferSource = Minecraft.getInstance().renderBuffers().bufferSource();
		blockRenderer.renderSingleBlock(state, poseStack, bufferSource, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);

		// 4) 流体（纯水/岩浆，以及水浸方块里那部分水）
		FluidState fluid = state.getFluidState();
		if(!fluid.isEmpty()) {
			// 流体面贴在方块图集上，所以用 Sheets 的 block 版 RenderType；
			// 水是半透明层、岩浆是实心层，按 getRenderLayer 选
			RenderType renderType = ItemBlockRenderTypes.getRenderLayer(fluid) == ChunkSectionLayer.TRANSLUCENT
				? Sheets.translucentBlockItemSheet()
				: Sheets.cutoutBlockSheet();
			blockRenderer.renderLiquid(ICON_POS, new IconLevel(state, fluid),
				new PosedVertexConsumer(bufferSource.getBuffer(renderType), poseStack.last().copy()),
				state, fluid);
		}
		bufferSource.endBatch();

		RenderSystem.disableScissorForRenderTypeDraws();
		RenderSystem.restoreProjectionMatrix();
		RenderSystem.outputColorTextureOverride = null;
		RenderSystem.outputDepthTextureOverride = null;
		poseStack.popPose();
	}

	/**
	 * 渲染单个图标用的"假世界"：只有 {@link #ICON_POS} 那一格有方块和流体，四周全是空气。
	 * 邻居是空气，所以孤立水源会自然形成 8/9 高的液面和四个侧面（和游戏里单个水方块一致）。
	 */
	private record IconLevel(BlockState state, FluidState fluid) implements BlockAndTintGetter {
		@Override public @NonNull BlockState getBlockState(@NonNull BlockPos pos) {
			return ICON_POS.equals(pos) ? state : Blocks.AIR.defaultBlockState();
		}
		@Override public @NonNull FluidState getFluidState(@NonNull BlockPos pos) {
			return ICON_POS.equals(pos) ? fluid : Fluids.EMPTY.defaultFluidState();
		}
		@Override public BlockEntity getBlockEntity(@NonNull BlockPos pos) { return null; }
		@Override public @NonNull LevelLightEngine getLightEngine() { return LevelLightEngine.EMPTY; }
		/** EMPTY 的光照引擎返回 0，不覆写的话流体是黑的 */
		@Override public int getBrightness(@NonNull LightLayer layer, @NonNull BlockPos pos) { return 15; }
		/** 水的贴图是灰度的，靠这里上色；返回 -1 会得到白色的水 */
		@Override public int getBlockTint(@NonNull BlockPos pos, @NonNull ColorResolver resolver) {
			return resolver == BiomeColors.WATER_COLOR_RESOLVER ? DEFAULT_WATER_COLOR : -1;
		}
		/** 流体的顶/底/侧面明暗，和 Level#getShade 保持一致 */
		@Override public float getShade(@NonNull Direction direction, boolean shaded) {
			return switch(direction) {
				case DOWN -> 0.5F;
				case UP -> 1.0F;
				case NORTH, SOUTH -> 0.8F;
				case WEST, EAST -> 0.6F;
			};
		}
		@Override public int getHeight() { return 384; }
		@Override public int getMinY() { return -64; }
	}

	/**
	 * 给 {@link BlockRenderDispatcher#renderLiquid} 用的 VertexConsumer 装饰器：
	 * 它写的是 0..1 的局部坐标、不带 pose（内部走 11 参 addVertex → addVertex(x,y,z) + setXxx），
	 * 这里把位置和法线乘上 pose 再转发。
	 */
	private record PosedVertexConsumer(VertexConsumer delegate, PoseStack.Pose pose) implements VertexConsumer {
		@Override public @NonNull VertexConsumer addVertex(float x, float y, float z) {
			// LiquidBlockRenderer 的顶点不带 overlay（UV1），但我们写进去的 RenderType 是 BLOCK 格式
			// （POSITION/COLOR/UV0/UV1/UV2/NORMAL），不补 UV1 的话 BufferBuilder 会在下一个顶点开始时
			// 抛 "Missing elements in vertex: UV1"。这里在开新顶点时就顺手把 overlay 补上。
			delegate.addVertex(pose, x, y, z).setOverlay(OverlayTexture.NO_OVERLAY);
			return this;
		}
		@Override public @NonNull VertexConsumer setColor(int r, int g, int b, int a) { delegate.setColor(r, g, b, a); return this; }
		@Override public @NonNull VertexConsumer setColor(int color) { delegate.setColor(color); return this; }
		@Override public @NonNull VertexConsumer setUv(float u, float v) { delegate.setUv(u, v); return this; }
		@Override public @NonNull VertexConsumer setUv1(int u, int v) { delegate.setUv1(u, v); return this; }
		@Override public @NonNull VertexConsumer setUv2(int u, int v) { delegate.setUv2(u, v); return this; }
		@Override public @NonNull VertexConsumer setNormal(float x, float y, float z) { delegate.setNormal(pose, x, y, z); return this; }
		@Override public @NonNull VertexConsumer setLineWidth(float width) { delegate.setLineWidth(width); return this; }
	}
}
