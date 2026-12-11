package lpctools.lpcfymasaapi.configButtons.uniqueConfigs;

import fi.dy.masa.malilib.gui.button.ButtonBase;
import fi.dy.masa.malilib.gui.button.IButtonActionHandler;

public interface IButtonActionListenHandler extends IButtonActionHandler {
	default boolean handleAction(ButtonBase button, int mouseButton) {
		listenAction(button, mouseButton);
		return true;
	}

	void listenAction(ButtonBase button, int mouseButton);
}
