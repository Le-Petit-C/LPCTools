package lpctools.mixin.client.accessors;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GuiGraphicsExtractor.class)
public interface GuiGraphicsExtractorAccessor {
	@Accessor void setMouseX(int x);
	@Accessor void setMouseY(int y);
	@Accessor int getMouseX();
	@Accessor int getMouseY();
}
