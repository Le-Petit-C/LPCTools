package lpctools.mixin.client.accessors;

import net.minecraft.client.renderer.item.CuboidItemModelWrapper;
import net.minecraft.client.renderer.item.ModelRenderProperties;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * 取物品模型烘焙时保存的渲染属性。
 *
 * <p>方块模型的 {@code display.gui} 变换在烘焙时会被丢掉（{@code BlockStateModel} 只剩四边形），
 * 只有物品模型保留着 {@code ItemTransforms}，而它没有公开的 getter。
 * 有了这个 accessor 就能让方块状态图标和物品栏里的图标用完全相同的角度和缩放。</p>
 */
@Mixin(CuboidItemModelWrapper.class)
public interface CuboidItemModelWrapperAccessor {
	@Accessor("properties") ModelRenderProperties lpctools$getRenderProperties();
}
