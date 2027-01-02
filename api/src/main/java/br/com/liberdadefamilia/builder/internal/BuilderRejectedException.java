package br.com.liberdadefamilia.builder.internal;

import br.com.liberdadefamilia.shared.DomainException;

/** The board payload or action is invalid under Construtor domain rules (D6, §5.3). */
final class BuilderRejectedException extends DomainException {

    private BuilderRejectedException(String code, String detail) {
        super(422, code, detail);
    }

    static BuilderRejectedException invalid(String detail) {
        return new BuilderRejectedException("builder.invalid", detail);
    }

    static BuilderRejectedException tooManyBoards() {
        return new BuilderRejectedException(
                "builder.too-many-boards", "A família atingiu o limite técnico de 50 quadros no Construtor.");
    }

    static BuilderRejectedException bindingNotSupported() {
        return new BuilderRejectedException(
                "builder.binding-not-supported",
                "Variáveis conectadas ainda não estão habilitadas nesta versão.");
    }
}
