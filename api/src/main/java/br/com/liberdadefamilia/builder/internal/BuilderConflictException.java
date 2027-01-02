package br.com.liberdadefamilia.builder.internal;

import br.com.liberdadefamilia.shared.DomainException;

/** Optimistic locking mismatch on {@code PUT /v1/workspaces/{ws}/builder/boards/{id}} (D8). */
final class BuilderConflictException extends DomainException {

    BuilderConflictException() {
        super(
                409,
                "builder.version-conflict",
                "Este quadro mudou em outro aparelho. Recarregue para ver a versão atual.");
    }
}
