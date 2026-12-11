package lpctools.script.editScreen;

import com.google.common.collect.Iterables;
import fi.dy.masa.malilib.gui.GuiTextFieldGeneric;
import fi.dy.masa.malilib.gui.button.ButtonGeneric;
import fi.dy.masa.malilib.gui.widgets.WidgetBase;
import fi.dy.masa.malilib.gui.wrappers.TextFieldWrapper;
import fi.dy.masa.malilib.render.GuiContext;
import lpctools.script.IScript;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jspecify.annotations.NonNull;

import java.util.ArrayList;
import java.util.List;

import static lpctools.lpcfymasaapi.LPCConfigUtils.calculateTextButtonWidth;

public class ScriptDisplayWidget extends AbstractWidget{
	public final @Nullable ScriptWithSubScriptDisplayWidget parent;
	public final ScriptEditScreen editScreen;
	public final int depth;
	protected final @NotNull IScript script;
	protected final @Nullable ButtonGeneric nameButton;
	protected final @NotNull ArrayList<AbstractWidget> widgets = new ArrayList<>();
	private int right; //此widget及其子widget的最大right
	private boolean needUpdate = true;
	private boolean updating = false;
	
	/* 构造函数 */
	
	public ScriptDisplayWidget(IScript script) {
		super(0, 0, 22, 22, Component.nullToEmpty(""));
		this.script = script;
		var parentScript = script.getParent();
		this.parent = parentScript != null ? parentScript.getDisplayWidget() : null;
		this.editScreen = script.getScript().getEditScreen();
		if(parent != null) depth = parent.depth + 1;
		else depth = 0;
		Component name = script.getName();
		Component comment = script.getComment();
		Component prefix = parentScript != null ? parentScript.getSubScriptNamePrefix(script) : null;
		String nameStr = (prefix == null ? "" : prefix.getString() + ": ") + (name == null ? "" : name.getString());
		if(!nameStr.isEmpty())
			nameButton = new ButtonGeneric(0, 0, calculateTextButtonWidth(nameStr, editScreen.getFont(), 20),
				20, nameStr, comment == null ? null : comment.getString())
				.setRenderDefaultBackground(false);
		else nameButton = null;
	}
	
	/* 成员方法 */
	@Override public boolean mouseClicked(@NonNull MouseButtonEvent click, boolean doubleClick) {
		for(var widget : getAllWidgets()){
			if(widget.isMouseOver(click.x(), click.y())){
				var res = widget.mouseClicked(click, doubleClick);
				if(res) return true;
			}
		}
		return false;
	}
	
	@Override public boolean mouseReleased(@NonNull MouseButtonEvent click) {
		for(var widget : getAllWidgets()){
			if(widget.isMouseOver(click.x(), click.y())){
				var res = widget.mouseReleased(click);
				if(res) return true;
			}
		}
		return false;
	}
	
	@Override public boolean mouseDragged(@NonNull MouseButtonEvent click, double offsetX, double offsetY) {
		for(var widget : getAllWidgets()){
			if(widget.isMouseOver(click.x(), click.y())){
				var res = widget.mouseDragged(click, offsetX, offsetY);
				if(res) return true;
			}
		}
		return false;
	}
	
	@Override public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		for(var widget : getAllWidgets()){
			if(widget.isMouseOver(mouseX, mouseY)){
				var res = widget.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
				if(res) return true;
			}
		}
		return false;
	}
	
	@Override public void mouseMoved(double mouseX, double mouseY) {
		for(var widget : getAllWidgets()){
			if(widget.isMouseOver(mouseX, mouseY))
				widget.mouseMoved(mouseX, mouseY);
		}
	}
	
	public IScript getIScript(){return script;}
	public int getRight(){return right;}
	//此Widget及子行占多少行，未展开或无subScript时始终为1
	public int getSize(){return 1;}
	public void markNeedUpdate(){needUpdate = true;}
	public void markParentUpdateChain(){
		var widget = parent;
		while(widget != null){
			if(widget.needUpdate()) break;
			widget.markNeedUpdate();
			widget = widget.parent;
		}
	}
	public void markUpdateChain(){
		var widget = this;
		do {
			if(widget.needUpdate()) break;
			widget.markNeedUpdate();
			widget = widget.parent;
		} while(widget != null);
	}
	public boolean needUpdate(){return needUpdate;}
	public int getLine(){
		int res = 0;
		var widget = this;
		while(widget.parent != null){
			++res;
			res += widget.parent.lineOf(widget);
			widget = widget.parent;
		}
		return res;
	}
	
	public void tryUpdate(){
		if(needUpdate && !updating) {
			updating = true;
			update();
			updating = false;
			needUpdate = false;
		}
	}
	
	//更新widgets位置
	public void updateDisplayWidgets(){
		int midY = 11 + getLine() * 22;
		int x = depth * 22;
		int newRight = x + 22;
		if (nameButton != null) newRight += buildWidget(newRight, midY, WidgetWrapper.wrap(nameButton, editScreen));
		widgets.clear();
		if(script.getWidgets() instanceof Iterable<?> _widgets){
			for(Object o : _widgets){
				switch (o){
					case TextFieldWrapper<?> w -> {
						var textField = w.textField();
						widgets.add(textField);
						newRight += buildWidget(newRight, midY, textField);
					}
					case WidgetBase w -> {
						var widget = WidgetWrapper.wrap(w, editScreen);
						widgets.add(widget);
						newRight += buildWidget(newRight, midY, widget);
					}
					case GuiTextFieldGeneric t -> {
						widgets.add(t);
						newRight += buildWidget(newRight, midY, t);
					}
					default -> throw new IllegalArgumentException("Unexpected button type: " + o);
				}
			}
		}
		setPosition(x, getLine() * 22);
		setWidth(newRight - x);
	}
	
	protected void update(){
		updateDisplayWidgets();
		int newRight = getX() + getWidth() + 44;
		if(parent instanceof ScriptWithSubScriptMutableDisplayWidget<?>) newRight += 66;
		
		//更新right
		if (right != newRight) {
			markParentUpdateChain();
			right = newRight;
		}
	}
	
	//渲染时并不渲染所有而是只渲染自己这一行，应当由ScriptEditScreen来决定具体渲染哪些行
	@Override public void extractWidgetRenderState(@NonNull GuiGraphicsExtractor context) {
		updateDisplayWidgets();
		if (nameButton != null) {
			boolean isOver = nameButton.isMouseOver(context.mouseX(), context.mouseY());
			nameButton.render(GuiContext.fromGuiGraphics(context), isOver);
			if(nameButton.hasHoverText(context.mouseX(), context.mouseY()) && nameButton.isMouseOver(context.mouseX(), context.mouseY()))
				editScreen.setHover(nameButton, context.mouseX(), context.mouseY(), context.pose());
		}
		for (var widget : widgets) {
			widget.extractRenderState(context);
			if(widget.isMouseOver(context.mouseX(), context.mouseY()) && widget instanceof HoveredClickableWidget hoveredClickableWidget)
				editScreen.setHover(hoveredClickableWidget, context.mouseX(), context.mouseY(), context.pose());
		}
	}
	
	protected Iterable<AbstractWidget> getAllWidgets(){
		if (nameButton != null) return Iterables.concat(List.of(WidgetWrapper.wrap(nameButton, editScreen)), widgets);
		else return widgets;
	}
	
	//根据line获取其下第line行的ScriptDisplayWidget，自身line为0
	@Nullable ScriptDisplayWidget getByLine(int line){
		return line == 0 ? this : null;
	}
	
	@Override protected void updateWidgetNarration(@NonNull NarrationElementOutput builder) {}
	
	/* 静态函数 */
	
	protected static int buildWidget(int left, int midY, LayoutElement widget){
		widget.setPosition(left + 1, midY - (widget.getHeight() >> 1));
		return widget.getWidth() + 2;
	}
}
