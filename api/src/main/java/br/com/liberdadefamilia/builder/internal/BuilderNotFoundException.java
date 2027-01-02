package br.com.liberdadefamilia.builder.internal;

import br.com.liberdadefamilia.shared.DomainException;

/** The family has no Construtor board with the requested id. */
final class BuilderNotFoundException extends DomainException {

    BuilderNotFoundException() {
        super(404, "builder.not-found", "Quadro não encontrado.");
    }
}
