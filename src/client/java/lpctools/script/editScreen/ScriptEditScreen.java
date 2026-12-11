package lpctools.script.editScreen;

import com.mojang.blaze3d.platform.InputConstants;
import fi.dy.masa.malilib.gui.*;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.gui.widgets.WidgetBase;
import fi.dy.masa.malilib.gui.widgets.WidgetListConfigOptions;
import fi.dy.masa.malilib.render.GuiContext;
import fi.dy.masa.malilib.util.position.Vec2d;
import it.unimi.dsi.fastutil.objects.Object2LongOpenHashMap;
import lpctools.script.*;
import lpctools.util.GuiUtils;
import lpctools.util.RenderUtils;
import lpctools.util.data.Rect2d;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3x2f;
import org.jspecify.annotations.NonNull;

import java.util.*;

import static lpctools.script.ScriptConfigs.*;

public class ScriptEditScreen extends GuiConfigsBase {
	public final Script script;
	@Nullable ScriptHoldingData scriptHoldingData;
	//鼠标左键按下抓住背景时移动鼠标应当能够移动整个界面
	//此变量为鼠标按下时鼠标按下位置相对于显示区域左上角的坐标，为null表示未按下
	private Vec2d holdingScreenBackground = null;
	//移动后左上角坐标
	private double x = 10, y = 40;
	//缩放
	private double stretch = 1.0;
	private @Nullable GuiEventListener scriptFocused;
	private final ButtonGeneric copyButton = createGenericSquareButton("C", "lpctools.script.trigger.chooseScreen.copy");
	private final ButtonGeneric pasteButton = createGenericSquareButton("P", "lpctools.script.trigger.chooseScreen.paste");
	private final ButtonGeneric dragButton = createGenericSquareButton("≡", "lpctools.script.trigger.chooseScreen.drag");
	private final ButtonGeneric insertButton = createGenericSquareButton("+", "lpctools.script.trigger.chooseScreen.insert");
	private final ButtonGeneric removeButton = createGenericSquareButton("-", "lpctools.script.trigger.chooseScreen.remove");
	private final Object2LongOpenHashMap<WidgetBase> infoWidgets = new Object2LongOpenHashMap<>();
	private final HoveredRenderer hoveredRenderer = new HoveredRenderer(this);
	
	private double calcFixedX(double mouseX){return (mouseX - x) / stretch;}
	private double calcFixedY(double mouseY){return (mouseY - y) / stretch;}
	
	private void adjustPosition(){
		var root = getRootDisplayWidget();
		int width = root.getRight();
		int height = root.getSize() * 22;
		Rect2d bound = new Rect2d(x - reservedDistance.left.getIntegerValue() * stretch, y - reservedDistance.top.getIntegerValue() * stretch,
			x + (width + reservedDistance.right.getIntegerValue()) * stretch, y + (height + reservedDistance.bottom.getIntegerValue()) * stretch);
		int SCRW = getScreenWidth(), SCRH = getScreenHeight();
		boolean b1 = bound.right - bound.left > SCRW;
		boolean b2 = bound.bottom - bound.top > SCRH;
		if((bound.left > 0) == b1) x -= bound.left;
		else if((bound.right < SCRW) == b1) x -= bound.right - SCRW;
		if((bound.top > 0) == b2) y -= bound.top;
		else if((bound.bottom < SCRH) == b2) y -= bound.bottom - SCRH;
	}
	
	public ScriptEditScreen(Script script) {
		super(0, 0, "lpctools", null, "lpctools.script.editScreen.title");
		this.script = script;
	}

	@Override public @Nullable WidgetListConfigOptions getListWidget() {return super.getListWidget();}
	
	private @NotNull ScriptWithSubScriptDisplayWidget getRootDisplayWidget(){
		return script.getDisplayWidget();
	}
	
	public void cursorInfo(String text, int sustainMillis){
		GuiUtils.cursorInfo(infoWidgets, text, sustainMillis, getScreenWidth());
	}
	public void cursorInfo(Component text, int sustainMillis){
		cursorInfo(text.getString(), sustainMillis);
	}
	
	public void setScriptFocused(@Nullable GuiEventListener element){
		if(scriptFocused != null) scriptFocused.setFocused(false);
		scriptFocused = element;
		if (element != null) element.setFocused(true);
	}

	public @Nullable GuiEventListener getScriptFocused(){return scriptFocused;}
	
	@Override public boolean mouseClicked(@NonNull MouseButtonEvent click, boolean doubleClick) {
		if(activeKeybindButton != null){
			double listeningX = calcFixedX(click.x());
			double listeningY = calcFixedY(click.y());
			if(activeKeybindButton.onMouseClicked(new MouseButtonEvent(listeningX, listeningY, click.buttonInfo()), doubleClick))
				return true;
		}
		if(super.mouseClicked(click, doubleClick)) {
			setScriptFocused(null);
			return true;
		}
		double fixedMouseX = calcFixedX(click.x());
		double fixedMouseY = calcFixedY(click.y());
		var widget = getRootDisplayWidget().getByLine((int)Math.floor(fixedMouseY / 22));
		if(widget != null){
			if(widget.mouseClicked(new MouseButtonEvent(fixedMouseX, fixedMouseY, click.buttonInfo()), doubleClick))
				return true;
		}
		setScriptFocused(null);
		if (click.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			if(widget != null){
				int mx = (int)Math.floor(fixedMouseX), my = (int)Math.floor(fixedMouseY);
				MouseButtonEvent mclick = new MouseButtonEvent(mx, my, click.buttonInfo());
				if(isCopyPastDisplayKeyPressed() && copyButton.onMouseClicked(mclick, doubleClick)){
					ScriptData.setClipboard(widget.script.getAsJsonElement(), widget.script.getClass());
					cursorInfo("Copied", 2000);
					return true;
				}
				else if(isCopyPastDisplayKeyPressed() && pasteButton.onMouseClicked(mclick, doubleClick)){
					if(ScriptData.pasteTo(json->{
						widget.script.setValueFromJsonElement(json);
						widget.markUpdateChain();
					}, widget.script.getClass()))
						cursorInfo("Pasted", 2000);
					else cursorInfo("Failed to paste", 3000);
					return true;
				}
				else if(widget.parent instanceof ScriptWithSubScriptMutableDisplayWidget<?> parent) {
					if(isDragDisplayKeyPressed() && dragButton.onMouseClicked(mclick, doubleClick)){
						scriptHoldingData = new ScriptHoldingData(
							new Vec2d(fixedMouseX - widget.getX(), fixedMouseY - widget.getY()),
							widget
						);
						return true;
					}
					else if(isInsertRemoveDisplayKeyPressed() && insertButton.onMouseClicked(mclick, doubleClick)){
						insertionButtonClicked(widget, parent);
						return true;
					}
					else if(isInsertRemoveDisplayKeyPressed() && removeButton.onMouseClicked(mclick, doubleClick)){
						int i = parent.indexOf(widget);
						if(i >= 0) {
							var v = parent.getIScript().getSubScripts().remove(i);
							if(v instanceof AutoCloseable closeable) {
								try {
									closeable.close();
								} catch (Exception e) {
									throw new RuntimeException(e);
								}
							}
							parent.markUpdateChain();
						}
						else cursorInfo("???为什么会这样？。。出现了一个index为-1的问题，本来不该这样的", 3000);
						return true;
					}
				}
			}
			holdingScreenBackground = new Vec2d(click.x() - x, click.y() - y);
			return true;
		}
		return false;
	}
	
	@Override public void mouseMoved(double mouseX, double mouseY) {
		double fixedMouseX = mouseX - x;
		double fixedMouseY = mouseY - y;
		if(scriptFocused != null) scriptFocused.mouseMoved(fixedMouseX, fixedMouseY);
		//移动显示区域
		if (holdingScreenBackground != null) {
			x = mouseX - holdingScreenBackground.x;
			y = mouseY - holdingScreenBackground.y;
			adjustPosition();
		}
		//移动配置
		else if(scriptHoldingData != null){
			var widget = scriptHoldingData.widget;
			var parent = scriptHoldingData.parent;
			double heldLine = (fixedMouseY - scriptHoldingData.holdingPos.y) / 22 - parent.getLine() - 1;
			int currIndex = parent.indexOf(widget);
			int currLine = parent.lineOf(widget);
			int targetIndex;
			if(heldLine < currLine){
				if(currIndex > 0 && currLine - heldLine > parent.getSub(currIndex - 1).getSize() * 0.5)
					targetIndex = currIndex - 1;
				else targetIndex = -1;
			}
			else {
				if(currIndex + 1 < parent.subCount() && heldLine - currLine > parent.getSub(currIndex + 1).getSize() * 0.5)
					targetIndex = currIndex + 1;
				else targetIndex = -1;
			}
			if(targetIndex >= 0){
				Collections.swap(parent.getIScript().getSubScripts(), currIndex, targetIndex);
				widget.markUpdateChain();
			}
		}
		else {
			var widget = getRootDisplayWidget().getByLine((int)Math.floor(fixedMouseY / 22));
			if(widget != null) widget.mouseMoved(fixedMouseX, fixedMouseY);
		}
	}
	
	@Override public boolean mouseReleased(MouseButtonEvent click) {
		double fixedMouseX = calcFixedX(click.x());
		double fixedMouseY = calcFixedY(click.y());
		if (holdingScreenBackground != null && click.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			holdingScreenBackground = null;
			return true;
		}
		if(scriptHoldingData != null && click.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			scriptHoldingData = null;
			return true;
		}
		MouseButtonEvent fixedClick = new MouseButtonEvent(fixedMouseX, fixedMouseY, click.buttonInfo());
		if(scriptFocused != null && scriptFocused.mouseReleased(fixedClick)) return true;
		var widget = getRootDisplayWidget().getByLine((int)Math.floor(fixedMouseY / 22));
		if(widget != null && widget.mouseReleased(fixedClick)) return true;
		return super.mouseReleased(click);
	}
	
	@Override public boolean mouseDragged(MouseButtonEvent click, double offsetX, double offsetY) {
		double fixedMouseX = calcFixedX(click.x());
		double fixedMouseY = calcFixedY(click.y());
		MouseButtonEvent fixedClick = new MouseButtonEvent(fixedMouseX, fixedMouseY, click.buttonInfo());
		if(scriptFocused != null && scriptFocused.mouseDragged(fixedClick, offsetX, offsetY)) return true;
		var widget = getRootDisplayWidget().getByLine((int)Math.floor(fixedMouseY / 22));
		if(widget != null && widget.mouseDragged(fixedClick, offsetX, offsetY)) return true;
		return super.mouseDragged(click, offsetX, offsetY);
	}
	
	@Override public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		double fixedMouseX = calcFixedX(mouseX);
		double fixedMouseY = calcFixedY(mouseY);
		if(scriptFocused != null && scriptFocused.mouseScrolled(fixedMouseX, fixedMouseY, horizontalAmount, verticalAmount)) return true;
		stretch *= Math.exp(verticalAmount * stretchSensitivity.getAsDouble());
		x = mouseX - fixedMouseX * stretch;
		y = mouseY - fixedMouseY * stretch;
		return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
	}
	
	@Override public boolean keyPressed(@NonNull KeyEvent key) {
		if(scriptFocused != null && scriptFocused.keyPressed(key)) return true;
		return super.keyPressed(key);
	}
	
	@Override public boolean keyReleased(@NonNull KeyEvent key) {
		if(scriptFocused != null && scriptFocused.keyReleased(key)) return true;
		return super.keyReleased(key);
	}
	
	@Override public boolean charTyped(@NonNull CharacterEvent input) {
		if(scriptFocused != null && scriptFocused.charTyped(input)) return true;
		return super.charTyped(input);
	}
	
	//以父screen为背景
	@Override public void extractRenderState(@NonNull GuiGraphicsExtractor drawContext) {
		hoveredRenderer.clear();
		if(getParent() != null) drawContext.extractWithoutMouse(()->getParent().extractRenderState(drawContext));
		super.extractRenderState(drawContext);
	}
	//渲染内容，选择重载drawTitle只是因为渲染顺序
	@Override public void drawTitle(GuiContext context) {
		adjustPosition();
		//渲染内容
		var root = getRootDisplayWidget();
		var matrices = context.pose();
		root.tryUpdate();
		//位置修正
		matrices.pushMatrix().translate((float)x, (float)y).scale((float)stretch);
		int fixedMouseX = (int)Math.round(calcFixedX(context.mouseX())), fixedMouseY = (int)Math.round(calcFixedY(context.mouseY()));
		if(holdingScreenBackground != null)
			context.fill(-reservedDistance.left.getIntegerValue(), -reservedDistance.top.getIntegerValue(),
				root.getRight() + reservedDistance.right.getIntegerValue(), root.getSize() * 22 + reservedDistance.bottom.getIntegerValue(),
				moveHighlightColor.getIntegerValue());
		int minLineIndex = Math.max((int)Math.floor(-y / stretch / 22), 0);
		int maxLineIndex = Math.min((int)Math.floor((getScreenHeight() - y - 1) / stretch / 22), root.getSize() - 1);
		int line = minLineIndex;
		//移动中的配置仅在目标位置绘制高亮框
		int hideMinLineIndex, hideMaxLineIndex;
		if(scriptHoldingData != null){
			var widget = scriptHoldingData.widget;
			hideMinLineIndex = widget.getLine();
			hideMaxLineIndex = hideMinLineIndex + widget.getSize();
		}
		else hideMinLineIndex = hideMaxLineIndex = 0;
		for(int i = minLineIndex; i <= maxLineIndex; ++i){
			var w = root.getByLine(i);
			if(w == null) break;
			if(line >= hideMinLineIndex && line < hideMaxLineIndex)
				context.fill(w.getX() + 1, w.getY() + 1, w.getX() + w.getWidth() - 1, w.getY() + w.getHeight() - 1, moveHighlightColor.getIntegerValue());
			else try(var _ = RenderUtils.setMousePos(context, fixedMouseX, fixedMouseY)) {
				w.extractRenderState(context);
			}
			++line;
		}
		//绘制左侧引导线
		if(root.getByLine(minLineIndex) instanceof ScriptDisplayWidget w){
			var widget = w.parent;
			while (widget != null) {
				widget.renderExpandGuidelines(context);
				widget = widget.parent;
			}
		}
		
		//光标处在的widget，用于后续移动和绘制拓展功能按钮
		ScriptDisplayWidget hoverWidget;
		//绘制移动中的配置的目标位置高亮框及其抓在手上的样子
		if(scriptHoldingData != null){
			//修正移动
			var holdingPos = scriptHoldingData.holdingPos;
			hoverWidget = scriptHoldingData.widget;
			var client = Minecraft.getInstance();
			var window = client.getWindow();
			var mouse = client.mouseHandler;
			var method = dragVisualMode.get();
			double dx = method.moveX ? mouse.getScaledXPos(window) - holdingPos.x - x - hoverWidget.getX() : 0;
			double dy = method.moveY ? mouse.getScaledYPos(window) - holdingPos.y - y - hoverWidget.getY() : 0;
			if(dragBoundaryConstraint.getAsBoolean() && hoverWidget.parent instanceof ScriptWithSubScriptDisplayWidget parent){
				int l = parent.indexOf(hoverWidget);
				if(l == parent.subCount() - 1 && dy > 0) dy = 0;
				if(l == 0 && dy < 0) dy = 0;
			}
			matrices.translate((float)dx, (float)dy);
			fixedMouseX = (int)Math.round(holdingPos.x + hoverWidget.getX());
			fixedMouseY = (int)Math.round(holdingPos.y + hoverWidget.getY());
			//绘制
			double startY = context.mouseY() - holdingPos.y;
			for(int i = 0; startY < getScreenHeight(); ++i){
				var w = hoverWidget.getByLine(i);
				if(w == null) break;
				try(var _ = RenderUtils.setMousePos(context, fixedMouseX, fixedMouseY)) {
					w.extractRenderState(context);
				}
				startY += 22;
			}
		}
		else hoverWidget = root.getByLine(Math.floorDiv(fixedMouseY, 22));
		//绘制拖动按钮
		if(hoverWidget != null){
			int x = hoverWidget.getX() + hoverWidget.getWidth() + 1, y = hoverWidget.getY() + 1;
			int shift = 0;
			if(isCopyPastDisplayKeyPressed()){
				copyButton.setPosition(x + shift, y);
				pasteButton.setPosition(x + shift + 22, y);
				renderAndTryHover(context, copyButton, fixedMouseX, fixedMouseY);
				renderAndTryHover(context, pasteButton, fixedMouseX, fixedMouseY);
				shift += 44;
			}
			var parentScript = hoverWidget.script.getParent();
			if(parentScript instanceof IScriptWithSubScriptMutable<?>){
				if(isDragDisplayKeyPressed()) {
					dragButton.setPosition(x + shift, y);
					renderAndTryHover(context, dragButton, fixedMouseX, fixedMouseY);
					shift += 22;
				}
				if(isInsertRemoveDisplayKeyPressed()){
					insertButton.setPosition(x + shift, y);
					removeButton.setPosition(x + shift + 22, y);
					renderAndTryHover(context, insertButton, fixedMouseX, fixedMouseY);
					renderAndTryHover(context, removeButton, fixedMouseX, fixedMouseY);
					//shift += 44;
				}
			}
		}
		matrices.popMatrix();
		
		GuiUtils.renderInfoWidgets(infoWidgets, context);
		
		super.drawTitle(context);
	}
	
	public void setHover(WidgetBase widget, int mouseX, int mouseY, Matrix3x2f matrix){
		hoveredRenderer.setHover(widget, mouseX, mouseY, matrix);
	}
	
	public void setHover(HoveredClickableWidget widget, int mouseX, int mouseY, Matrix3x2f matrix){
		hoveredRenderer.setHover(widget, mouseX, mouseY, matrix);
	}
	
	public void renderAndTryHover(GuiContext context, ButtonGeneric buttonGeneric, int fixedMouseX, int fixedMouseY){
		boolean isOver = buttonGeneric.isMouseOver(fixedMouseX, fixedMouseY);
		try(var _ = RenderUtils.setMousePos(context, fixedMouseX, fixedMouseY)) {
			buttonGeneric.render(context, isOver);
		}
		if(isOver) setHover(buttonGeneric, fixedMouseX, fixedMouseY, context.pose());
	}
	
	@Override protected void drawHoveredWidget(GuiContext context) {
		super.drawHoveredWidget(context);
		if(!isHoverTextDisplayKeyPressed()) return;
		hoveredRenderer.tryRender(context);
	}

	@Override public List<ConfigOptionWrapper> getConfigs() {return List.of();}
	@Override public boolean isPauseScreen() {
		var parent = getParent();
		if(parent != null) return parent.isPauseScreen();
		else return super.isPauseScreen();
	}
	
	private static ButtonGeneric createGenericSquareButton(String text, String hoverKey){
		return new ButtonGeneric(0, 0, 20, 20, text, Component.translatable(hoverKey).getString());
	}
	
	@Override public void removed() {
		super.removed();
		script.markNeedRecompile();
		ScriptsConfig.saveScript(script.config);
		if(script.isEnabled()) {
			script.enable(false);
			script.enable(true);
		}
	}
	@Override protected void buildConfigSwitcher() {}
	
	private <T extends IScript> void insertionButtonClicked(ScriptDisplayWidget widget, ScriptWithSubScriptMutableDisplayWidget<T> parent){
		parent.getIScript().notifyInsertion(sub->{
			int i = parent.indexOf(widget);
			if (i >= 0) {
				parent.getIScript().getSubScripts().add(i + 1, sub);
				parent.markUpdateChain();
			} else cursorInfo("???为什么会这样？。。出现了一个index为-1的问题，本来不该这样的", 3000);
		});
	}
	
	//抓住按钮拖动ScriptDisplayWidget时的记录数据
	private static class ScriptHoldingData{
		final @NotNull Vec2d holdingPos;// 鼠标抓住的位置，相对于ScriptDisplayWidget左上坐标
		final @NotNull ScriptDisplayWidget widget;
		final @NotNull ScriptWithSubScriptDisplayWidget parent;
		ScriptHoldingData(@NotNull Vec2d holdingPos, @NotNull ScriptDisplayWidget widget){
			this.holdingPos = holdingPos;
			this.widget = widget;
			if(widget.parent != null) parent = widget.parent;
			else throw new IllegalArgumentException();
		}
	}
	
	private static class HoveredRenderer{
		private @Nullable HoveredClickableWidget hoveredWidget;
		private final WidgetWrapper tempWidgetWrapper;
		private int storedMouseX, storedMouseY;
		private final Matrix3x2f renderMatrix = new Matrix3x2f();
		
		HoveredRenderer(ScriptEditScreen screen){
			tempWidgetWrapper = new WidgetWrapper(null, screen);
		}
		
		public void tryRender(GuiGraphicsExtractor context){
			if(hoveredWidget != null){
				context.pose().pushMatrix().set(renderMatrix);
				try(var _ = RenderUtils.setMousePos(context, storedMouseX, storedMouseY)) {
					hoveredWidget.postRenderHovered(context, false);
				}
				context.pose().popMatrix();
			}
		}
		public void clear(){hoveredWidget = null;}
		public void setHover(WidgetBase widget, int mouseX, int mouseY, Matrix3x2f matrix){
			tempWidgetWrapper.setWrappedWidget(widget);
			hoveredWidget = tempWidgetWrapper;
			storedMouseX = mouseX;
			storedMouseY = mouseY;
			this.renderMatrix.set(matrix);
		}
		public void setHover(HoveredClickableWidget widget, int mouseX, int mouseY, Matrix3x2f matrix){
			hoveredWidget = widget;
			storedMouseX = mouseX;
			storedMouseY = mouseY;
			this.renderMatrix.set(matrix);
		}
	}
}
