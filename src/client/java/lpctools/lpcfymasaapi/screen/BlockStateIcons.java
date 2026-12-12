package lpctools.lpcfymasaapi.screen;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import fi.dy.masa.malilib.render.GuiContext;
import fi.dy.masa.malilib.render.RenderUtils;
import lpctools.lpcfymasaapi.Registries;
import lpctools.mixin.client.accessors.CuboidItemModelWrapperAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.block.BlockModelRenderState;
import net.minecraft.client.renderer.block.BlockModelResolver;
import net.minecraft.client.renderer.block.model.BlockDisplayContext;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.item.CuboidItemModelWrapper;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.item.ModelRenderProperties;
import net.minecraft.client.renderer.state.GameRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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
 * <p>没有用 malilib 的 {@code WidgetBlockStateIcon}：它渲染的是 <b>物品</b> 图标（{@code Block#asItem()}），
 * 只能表现方块默认状态的样子，楼梯朝向、活板门开合、红石强度这些属性变化全都看不出来。</p>
 *
 * <p>绘制复用原版自己的 GUI 物品 PIP 写法（见 {@code OversizedItemRenderer#renderToTexture}）：
 * 26.1.2 的 {@code PictureInPictureRenderer#renderToTexture} 虽然没有 {@code SubmitNodeCollector} 参数，
 * 但可以拿 {@code GameRenderer#getFeatureRenderDispatcher()} 的 {@code getSubmitNodeStorage()} 当收集器，
 * 把 {@link BlockModelRenderState} submit 进去，再 {@code renderAllFeatures()} 让它自己开 pass 画完——
 * 这样方块模型的 render type、面剔除、着色、光照全部走原版 {@code BlockModelFeatureRenderer}。</p>
 *
 * <p>每个方块状态一个 renderer 实例（纹理是实例字段，互不干扰）；变换照抄原版 GUI 物品的
 * {@code display.gui}（普通方块旋转 [30,225,0]、缩放 0.625，楼梯是 135°），
 * 并且只在第一次（或 guiScale 变化）时渲染，之后每帧只 blit。</p>
 */
final class BlockStateIcons {
	/** 原版 {@code assets/minecraft/models/block/block.json} 里 display.gui 的旋转 */
	private static final Quaternionf ROTATION = new Quaternionf().rotationXYZ(
		(float) Math.toRadians(30), (float) Math.toRadians(225), 0);
	/** 同一处的 display.gui.scale */
	private static final float SCALE = 0.625F;
	private static final int SIZE = 16;
	private static final int FULL_LIGHT = LightCoordsUtil.pack(15, 15);

	private static final Map<BlockState, IconRenderer> cache = new HashMap<>();
	/** 方块模型里到底有没有 quad（箱子、告示牌、床这类由方块实体渲染的方块，模型是空的） */
	private static final Map<BlockState, Boolean> hasModelCache = new HashMap<>();
	/** 资源重载后模型会重新烘焙，缓存与 resolver 都要重建；清理放在渲染线程做（见 render） */
	private static volatile boolean invalidated;
	private static long lastSweepMillis;
	private static @Nullable BlockModelResolver resolver;

	static {
		Registries.CLIENT_RESOURCE_RELOAD.register(manager -> invalidated = true);
	}

	private BlockStateIcons() {}

	static int size() { return SIZE; }

	/** 画在 16×16 的框里，(x, y) 是框的左上角 */
	static void render(GuiContext context, int x, int y, BlockState state) {
		GameRenderState gameState = Minecraft.getInstance().gameRenderer.getGameRenderState();
		long now = System.currentTimeMillis();
		if(invalidated) {
			invalidated = false;
			resolver = null;
			cache.values().forEach(PictureInPictureRenderer::close);
			cache.clear();
			hasModelCache.clear();
		}
		IconRenderer renderer = cache.computeIfAbsent(state, s -> new IconRenderer());
		renderer.lastUsedMillis = now;
		sweep(now);
		renderer.prepare(
			new IconState(state, x, y, SIZE, context.peekLastScissor()),
			gameState.guiRenderState, gameState.windowRenderState.guiScale);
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

	/** 该状态有没有可画的方块模型（结果会缓存，资源重载后失效） */
	private static boolean hasBlockModel(BlockState state) {
		return hasModelCache.computeIfAbsent(state,
			s -> s.getRenderShape() == RenderShape.MODEL && RenderUtils.stateModelHasQuads(s));
	}

	private static BlockModelResolver resolver() {
		if(resolver == null) resolver = new BlockModelResolver(Minecraft.getInstance().getModelManager());
		return resolver;
	}

	/** 一次图标绘制：状态 + 位置 + 裁剪区；图标固定 16×16，缩放由 renderer 自己加 */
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
		private final BlockModelRenderState blockRenderState = new BlockModelRenderState();
		private final ItemStackRenderState itemRenderState = new ItemStackRenderState();
		private boolean rendered;
		private @Nullable ItemGuiTransform look;
		private long lastUsedMillis;

		IconRenderer() {
			// 26.1.2 的 PictureInPictureRenderer 还需要我们给它一个 buffer source（26.4 起改成内部自建）；
			// 我们走 submit 路径，这个 buffer source 只是构造参数
			super(Minecraft.getInstance().renderBuffers().bufferSource());
		}

		@Override public @NonNull Class<IconState> getRenderStateClass() { return IconState.class; }

		@Override protected @NonNull String getTextureLabel() { return "lpctools:block_state_icon"; }

		/** 画过就复用，每帧只 blit；guiScale 变化时基类会强制重画（needsAResize） */
		@Override protected boolean textureIsReadyToBlit(@NonNull IconState state) { return rendered; }

		/** 基准 pose 默认把原点放在纹理底边，这里放到中心，模型就能居中 */
		@Override protected float getTranslateY(int height, int guiScale) { return height / 2.0F; }

		@Override protected void renderToTexture(IconState state, @NonNull PoseStack poseStack) {
			BlockState blockState = state.state();
			if(blockState.getRenderShape() != RenderShape.MODEL) {
				rendered = true;
				return;
			}
			Minecraft client = Minecraft.getInstance();
			FeatureRenderDispatcher dispatcher = client.gameRenderer.getFeatureRenderDispatcher();
			poseStack.pushPose();
			// Y、Z 都取负：和原版物品渲染保持相同的行列式符号（不然背面剔除会剔掉外表面），
			// 其中 Y 取负同时决定了纹理里上下方向与 blit 的 V 翻转相抵
			float size = state.size();
			poseStack.scale(size, -size, -size);
			// 两种路径都可能“这次画不了”（例如还没进世界、物品组件未绑定），这时不能标记成已渲染，
			// 否则会缓存一张空纹理、之后再也不重画
			rendered = hasBlockModel(blockState)
				? submitBlockModel(client, blockState, poseStack, dispatcher)
				: submitItemModel(client, blockState, poseStack, dispatcher);
			poseStack.popPose();
		}

		/** 普通方块：走原版方块模型的提交路径，能反映楼梯朝向、活板门开合这类状态差异 */
		private boolean submitBlockModel(Minecraft client, BlockState blockState, PoseStack poseStack, FeatureRenderDispatcher dispatcher) {
			ItemGuiTransform look = look(blockState);
			client.gameRenderer.getLighting().setupFor(
				look.usesBlockLight() ? Lighting.Entry.ITEMS_3D : Lighting.Entry.ITEMS_FLAT);
			ItemTransform transform = look.transform();
			if(transform != null)
				// 和物品栏里的图标用同一个 display.gui 变换（楼梯是 135°、普通方块是 225°）
				transform.apply(false, poseStack.last());
			else {
				// 方块没有对应物品（水、火、传送门等）时退回父模型 block/block 的默认角度
				poseStack.mulPose(ROTATION);
				poseStack.scale(SCALE, SCALE, SCALE);
				poseStack.translate(-0.5F, -0.5F, -0.5F);
			}
			blockRenderState.clear();
			resolver().update(blockRenderState, blockState, BlockDisplayContext.create());
			// 和原版 OversizedItemRenderer 一样：submit 进共享存储，再让它自己开 pass 画完
			blockRenderState.submit(poseStack, dispatcher.getSubmitNodeStorage(), FULL_LIGHT, OverlayTexture.NO_OVERLAY, -1);
			dispatcher.renderAllFeatures();
			return true;
		}

		/**
		 * 方块实体渲染的方块（箱子、告示牌、床、头颅……）——它们的方块模型是空的，
		 * 退回物品模型：这些物品的模型走 {@code builtin/entity} 特殊渲染，原版 GUI 里本身就是 3D 的。
		 *
		 * <p>{@code display.gui} 变换由 {@link ItemStackRenderState#submit} 自己带上，
		 * 这里只提供与方块模型一致的基准缩放。</p>
		 *
		 * <p>注意不能直接 {@code new ItemStack(item)}：物品组件尚未绑定时（还没进世界，从主菜单直接开配置界面）
		 * 那样会抛 {@code Components not bound yet}。用 holder 版本并先检查 {@link Holder#areComponentsBound()}，
		 * 未绑定就先不画，等进世界后组件绑定完自然补上。</p>
		 */
		private boolean submitItemModel(Minecraft client, BlockState blockState, PoseStack poseStack, FeatureRenderDispatcher dispatcher) {
			Item item = blockState.getBlock().asItem();
			if(item == Items.AIR) return false;
			Holder<Item> holder = BuiltInRegistries.ITEM.wrapAsHolder(item);
			if(!holder.areComponentsBound()) return false;
			itemRenderState.clear();
			client.getItemModelResolver().updateForTopItem(itemRenderState,
				new ItemStack(holder), ItemDisplayContext.GUI, client.level, null, 0);
			if(itemRenderState.isEmpty()) return false;
			client.gameRenderer.getLighting().setupFor(
				itemRenderState.usesBlockLight() ? Lighting.Entry.ITEMS_3D : Lighting.Entry.ITEMS_FLAT);
			itemRenderState.submit(poseStack, dispatcher.getSubmitNodeStorage(), FULL_LIGHT, OverlayTexture.NO_OVERLAY, -1);
			dispatcher.renderAllFeatures();
			return true;
		}

		private ItemGuiTransform look(BlockState blockState) {
			if(look == null) look = resolveItemGuiTransform(blockState);
			return look;
		}
	}

	/** 方块对应物品在 GUI 里的显示变换，以及它用方块光照还是平面光照 */
	private record ItemGuiTransform(@Nullable ItemTransform transform, boolean usesBlockLight) {}

	private static ItemGuiTransform resolveItemGuiTransform(BlockState state) {
		Item item = state.getBlock().asItem();
		if(item == Items.AIR) return defaultTransform();
		Identifier id = BuiltInRegistries.ITEM.getKey(item);
		var modelManager = Minecraft.getInstance().getModelManager();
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
