package lpctools.script.suppliers.ControlFlowIssue;

import lpctools.script.CompileEnvironment;
import lpctools.script.IScriptWithSubScript;
import lpctools.script.exceptions.ScriptCompileException;
import lpctools.script.runtimeInterfaces.ScriptNotNullSupplier;
import lpctools.script.suppliers.AbstractSupplierWithTypeDeterminedSubSuppliers;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;

import java.util.concurrent.CompletableFuture;

@SuppressWarnings("rawtypes")
public class CancelTask extends AbstractSupplierWithTypeDeterminedSubSuppliers implements IControlFlowIssueSupplier {
	protected final SupplierStorage<CompletableFuture> task = ofStorage(CompletableFuture.class,
		Component.translatable("lpctools.script.suppliers.controlFlowIssue.cancelTask.subSuppliers.task.name"), "task");
	protected final SupplierStorage<?>[] subSuppliers = ofStorages(task);

	public CancelTask(IScriptWithSubScript parent) {super(parent);}
	
	@Override protected SupplierStorage<?>[] getSubSuppliers() {return subSuppliers;}
	
	@Override public @NotNull ScriptNotNullSupplier<ControlFlowIssue>
	compileNotNull(CompileEnvironment environment) throws ScriptCompileException {
		var compiledTaskSupplier = task.get().compileCheckedNotNull(environment);
		return map->{
			compiledTaskSupplier.scriptApply(map).cancel(false);
			return ControlFlowIssue.NO_ISSUE;
		};
	}
}
