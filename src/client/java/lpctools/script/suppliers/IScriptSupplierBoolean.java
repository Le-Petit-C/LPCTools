package lpctools.script.suppliers;

import lpctools.script.CompileEnvironment;
import lpctools.script.exceptions.ScriptCompileException;
import lpctools.script.runtimeInterfaces.ScriptNotNullSupplier;
import lpctools.script.runtimeInterfaces.ScriptBooleanSupplier;
import org.jetbrains.annotations.NotNull;

public interface IScriptSupplierBoolean extends IScriptSupplierNotNull<Boolean>{
	default @NotNull ScriptNotNullSupplier<Boolean>
	compileNotNull(CompileEnvironment environment) throws ScriptCompileException {return compileBoolean(environment);}
	
	@NotNull ScriptBooleanSupplier compileBoolean(CompileEnvironment environment) throws ScriptCompileException;
}
