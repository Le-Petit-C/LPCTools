package lpctools.script.suppliers.ControlFlowIssue;

import lpctools.script.CompileEnvironment;
import lpctools.script.IScriptWithSubScript;
import lpctools.script.exceptions.ScriptCompileException;
import lpctools.script.runtimeInterfaces.ScriptNotNullSupplier;
import lpctools.script.suppliers.AbstractSupplierWithTypeDeterminedSubSuppliers;
import lpctools.util.inGame.InGameManager;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;

public class SendChat extends AbstractSupplierWithTypeDeterminedSubSuppliers implements IControlFlowIssueSupplier {
	protected final SupplierStorage<String> message = ofStorage(String.class,
		Component.translatable("lpctools.script.suppliers.controlFlowIssue.sendChat.subSuppliers.message.name"), "message");
	protected final SupplierStorage<?>[] subSuppliers = ofStorages(message);

	public SendChat(IScriptWithSubScript parent) {super(parent);}
	
	@Override protected SupplierStorage<?>[] getSubSuppliers() {return subSuppliers;}
	
	@Override public @NotNull ScriptNotNullSupplier<ControlFlowIssue>
	compileNotNull(CompileEnvironment environment) throws ScriptCompileException {
		var compiledStringSupplier = message.get().compileCheckedNotNull(environment);
		return map->{
			InGameManager manager = InGameManager.get();
			if (manager != null) manager.sendChat(compiledStringSupplier.scriptApply(map));
			return ControlFlowIssue.NO_ISSUE;
		};
	}
}
