package lpctools.script.suppliers.Task;

import lpctools.script.suppliers.IScriptSupplierNotNull;

import java.util.concurrent.CompletableFuture;

@SuppressWarnings("rawtypes")
public interface ITaskSupplier extends IScriptSupplierNotNull<CompletableFuture> {
	@Override default Class<? extends CompletableFuture> getSuppliedClass(){return CompletableFuture.class;}
}
