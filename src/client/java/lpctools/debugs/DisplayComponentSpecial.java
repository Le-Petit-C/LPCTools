package lpctools.debugs;

import com.mojang.authlib.GameProfile;
import lpctools.lpcfymasaapi.Registries;
import lpctools.tools.ToolUtils;
import lpctools.util.DataUtils;
import lpctools.util.inGame.InGameManager;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.network.chat.*;
import net.minecraft.util.Unit;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.util.Optional;

public class DisplayComponentSpecial implements ToolUtils.ToolRunner, ClientReceiveMessageEvents.Game, ClientReceiveMessageEvents.Chat {
	@Override public void registerAll(boolean b) {
		Registries.CLIENT_GAME_MESSAGE.register(this, b);
		Registries.CLIENT_CHAT_MESSAGE.register(this, b);
	}

	@Override public void onReceiveGameMessage(@NonNull Component message, boolean overlay) {
		processComponent(message);
	}

	@Override public void onReceiveChatMessage(
		@NonNull Component message, @Nullable PlayerChatMessage playerChatMessage,
		@Nullable GameProfile sender, ChatType.@NonNull Bound boundChatType, @NonNull Instant timeStamp
	) { processComponent(message); }

	private boolean componentFromSelf = false;

	private void processComponent(Component component) {
		if(componentFromSelf) return;
		componentFromSelf = true;
		try {
			InGameManager manager = InGameManager.get();
			if(manager == null) return;
			component.visitWithoutResult(this::processSingleComponent, Style.EMPTY);
		} finally {
			componentFromSelf = false;
		}
	}

	private Optional<Unit> processSingleComponent(Style style, String contents) {
		if(style.getClickEvent() instanceof ClickEvent event) {
			DataUtils.clientMessage(
				Component.literal("Component \"")
					.append(Component.literal(contents).setStyle(style))
					.append("\" has click event: ")
					.append(event.toString())
				, false);
		}
		if(style.getHoverEvent() instanceof HoverEvent event) {
			DataUtils.clientMessage(
				Component.literal("Component \"")
					.append(Component.literal(contents).setStyle(style))
					.append("\" has hover event: ")
					.append(event.toString())
				, false);
		}
		return Optional.empty();
	}
}
