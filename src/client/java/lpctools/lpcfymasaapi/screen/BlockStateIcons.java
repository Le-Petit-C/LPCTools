package lpctools.lpcfymasaapi.screen;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import fi.dy.masa.malilib.render.GuiContext;
import lpctools.lpcfymasaapi.Registries;
import lpctools.mixin.client.accessors.CuboidItemModelWrapperAccessor;
import lpctools.util.javaex.QuietAutoCloseable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.item.CuboidItemModelWrapper;
import net.minecraft.client.renderer.item.ModelRenderProperties;
import net.minecraft.client.renderer.state.GameRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.Items;
import net.minecraft.client.resources.model.ModelManager;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.jspecify.annotations.NonNull;

import java.util.HashMap;
import java.util.Map;

/**
 * 在 GUI 里画方块状态的图标。
 *
 * <p>没有用 malilib 的 {@code RenderUtils.renderModelInGui}：它的 pip renderer 是所有元素共用一个实例
 * （共用一张离屏纹理，而 blit 要等 draw 阶段才执行，一帧多个图标只会剩最后一个），
 * 而且它的变换和原版物品图标的行列式符号相反（外表面被背面剔除掉，炼药锅/末影箱会看到内壁，
 * 源码里那句 {@code FIXME -- Transformation} 就是没修好的痕迹）。</p>
 *
 * <p>这里的做法：每个方块状态一个 renderer 实例（纹理是实例字段，互不干扰），
 * 变换照抄原版 GUI 物品的 {@code display.gui}（rotation [30,225,0]、scale 0.625），
 * 并且只在第一次（或 guiScale 变化）时渲染，之后每帧只 blit。</p>
 */
final class BlockStateIcons {
	/** 原版 {@code assets/minecraft/models/block/block.json} 里 display.gui 的旋转 */
	private static final Quaternionf ROTATION = new Quaternionf().rotationXYZ(
		(float) Math.toRadians(30), (float) Math.toRadians(225), 0);
	/** 同一处的 display.gui.scale */
	private static final float SCALE = 0.625F;
	private static final int SIZE = 16;

	private static final Map<BlockState, IconRenderer> cache = new HashMap<>();
	/** 资源重载后模型会重新烘焙，缓存与 resolver 都要重建；清理放在渲染线程做（见 render） */
	private static volatile boolean invalidated;
	private static long lastSweepMillis;
	private static @Nullable BlockModelResolver resolver;

	static {
		Registries.CLIENT_RESOURCE_RELOAD.register(manager -> invalidated = true);
	}

	/** 画在 16×16 的框里，(x, y) 是框的左上角 */
	static void render(GuiContext context, int x, int y, BlockState state) {
		Minecraft client = Minecraft.getInstance();
		GameRenderer gameRenderer = client.gameRenderer;
		GameRenderState gameState = gameRenderer.gameRenderState();
		long now = System.currentTimeMillis();
		if(invalidated) {
			invalidated = false;
			resolver = null;
			cache.values().forEach(QuietAutoCloseable::close);
			cache.clear();
		}
		IconRenderer renderer = cache.computeIfAbsent(state, s -> new IconRenderer());
		renderer.lastUsedMillis = now;
		sweep(now);
		renderer.prepare(
			new IconState(state, x, y, SIZE, context.peekLastScissor()),
			gameState.guiRenderState, gameRenderer.featureRenderDispatcher(), gameState.windowRenderState.guiScale);
	}

	/** 顺手回收长时间没画的图标（配置页滚动时会经过很多状态） */
	private static void sweep(long now) {
		if(now - lastSweepMillis < 5000) return;
		lastSweepMillis = now;
		cache.values().removeIf(renderer -> {
			if(now - renderer.lastUsedMillis < 10000) return false;
			renderer.close();
			return true;
		});
	}

	private static BlockModelResolver resolver() {
		if(resolver == null) resolver = new BlockModelResolver(Minecraft.getInstance().getModelManager());
		return resolver;
	}

	/** 一次图标绘制：状态 + 位置 + 裁剪区；icons 固定 16×16，缩放由 renderer 自己加 */
	record IconState(BlockState state, int x0, int y0, int size,
					 @Nullable ScreenRectangle scissorArea, @Nullable ScreenRectangle bounds)
		implements PictureInPictureRenderState {
		IconState(BlockState state, int x0, int y0, int size, @Nullable ScreenRectangle scissorArea) {
			this(state, x0, y0, size, scissorArea,
				PictureInPictureRenderState.getBounds(x0, y0, x0 + size, y0 + size, scissorArea));
		}
		@Override public int x1() { return x0 + size; }
		@Override public int y1() { return y0 + size; }
		/** 基准 pose 不再额外缩放，display.gui 的 0.625 只由 renderToTexture 加一次 */
		@Override public float scale() { return 1.0F; }
	}

	private static final class IconRenderer extends PictureInPictureRenderer<IconState> {
		private boolean rendered;
		private @Nullable ItemGuiTransform look;
		private long lastUsedMillis;

		@Override public @NonNull Class<IconState> getRenderStateClass() { return IconState.class; }

		@Override protected @NonNull String getTextureLabel() { return "lpctools:block_state_icon"; }

		/** 画过就复用，每帧只 blit；guiScale 变化时 needsAResize 会强制重画 */
		@Override protected boolean textureIsReadyToBlit(@NonNull IconState state) { return rendered; }

		/** 基准 pose 默认把原点放在纹理底边，这里放到中心，模型就能居中 */
		@Override protected float getTranslateY(int height, int guiScale) { return height / 2.0F; }

		@Override protected void renderToTexture(IconState state, @NonNull PoseStack poseStack, @NonNull SubmitNodeCollector nodes) {
			rendered = true;
			if(state.state().getRenderShape() != RenderShape.MODEL) return;
			ItemGuiTransform look = look(state.state());
			Minecraft.getInstance().gameRenderer.lighting().setupFor(
				look.usesBlockLight() ? Lighting.Entry.ITEMS_3D : Lighting.Entry.ITEMS_FLAT);
			poseStack.pushPose();
			// Y、Z 都取负：和原版物品渲染保持相同的行列式符号（不然背面剔除会剔掉外表面），
			// 其中 Y 取负同时决定了纹理里上下方向与 blit 的 V 翻转相抵
			float size = state.size();
			poseStack.scale(size, -size, -size);
			ItemTransform transform = look.transform();
			if(transform != null)
				// 和物品栏里的图标用同一个 display.gui 变换（楼梯是 135°、普通方块是 225°）
				transform.apply(false, poseStack.last());
			else {
				// 方块没有对应物品（水、火、传送门等）时退回父模型 block/block 的默认角度
				poseStack.rotate(ROTATION);
				poseStack.scale(SCALE, SCALE, SCALE);
				poseStack.translate(-0.5F, -0.5F, -0.5F);
			}
			BlockModelRenderState renderState = new BlockModelRenderState();
			resolver().update(renderState, state.state(), BlockDisplayContext.create());
			renderState.submit(poseStack, nodes, LightCoordsUtil.pack(15, 15), OverlayTexture.NO_OVERLAY, -1);
			poseStack.popPose();
		}

		private ItemGuiTransform look(BlockState state) {
			if(look == null) look = resolveItemGuiTransform(state);
			return look;
		}
	}

	/** 方块对应物品在 GUI 里的显示变换，以及它用方块光照还是平面光照 */
	private record ItemGuiTransform(@Nullable ItemTransform transform, boolean usesBlockLight) {}

	private static ItemGuiTransform resolveItemGuiTransform(BlockState state) {
		Item item = state.getBlock().asItem();
		if(item == Items.AIR) return defaultTransform();
		Identifier id = BuiltInRegistries.ITEM.getKey(item);
		ModelManager modelManager = Minecraft.getInstance().getModelManager();
		if(modelManager.getItemModel(id) instanceof CuboidItemModelWrapper wrapper) {
			ModelRenderProperties properties = ((CuboidItemModelWrapperAccessor)wrapper).lpctools$getRenderProperties();
			// 只借用“本身就用方块模型渲染的物品”的变换：平面物品（种子、告示牌之类）的
			// display.gui 和 gui_light 是按平面贴图调的，套到方块状态上会明显不对
			if(properties.usesBlockLight())
				return new ItemGuiTransform(properties.transforms().getTransform(ItemDisplayContext.GUI), true);
		}
		return defaultTransform();
	}

	/** 没有可用物品模型时的默认表现：父模型 block/block 的角度 + 方块光照 */
	private static ItemGuiTransform defaultTransform() { return new ItemGuiTransform(null, true); }
}
