package lpctools.script.suppliers.ControlFlowIssue;

import lpctools.script.CompileEnvironment;
import lpctools.script.IScriptWithSubScript;
import lpctools.script.exceptions.ScriptCompileException;
import lpctools.script.runtimeInterfaces.ScriptNotNullSupplier;
import lpctools.script.suppliers.AbstractSupplierWithTypeDeterminedSubSuppliers;
import lpctools.util.inGame.InGameManager;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;

public class SendCommand extends AbstractSupplierWithTypeDeterminedSubSuppliers implements IControlFlowIssueSupplier {
	protected final SupplierStorage<String> command = ofStorage(String.class,
		Component.translatable("lpctools.script.suppliers.controlFlowIssue.sendCommand.subSuppliers.command.name"), "command");
	protected final SupplierStorage<?>[] subSuppliers = ofStorages(command);

	public SendCommand(IScriptWithSubScript parent) {super(parent);}
	
	@Override protected SupplierStorage<?>[] getSubSuppliers() {return subSuppliers;}
	
	@Override public @NotNull ScriptNotNullSupplier<ControlFlowIssue>
	compileNotNull(CompileEnvironment environment) throws ScriptCompileException {
		var compiledCommandSupplier = command.get().compileCheckedNotNull(environment);
		return map->{
			InGameManager manager = InGameManager.get();
			if (manager != null) manager.sendCommand(compiledCommandSupplier.scriptApply(map));
			return ControlFlowIssue.NO_ISSUE;
		};
	}
}
