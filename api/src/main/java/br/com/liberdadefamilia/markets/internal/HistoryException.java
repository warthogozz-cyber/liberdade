package br.com.liberdadefamilia.markets.internal;

import br.com.liberdadefamilia.shared.DomainException;

/** Validation errors for price history and basket inflation queries. */
final class HistoryException extends DomainException {

    private HistoryException(int status, String code, String message) {
        super(status, code, message);
    }

    static HistoryException invalidWindow() {
        return new HistoryException(422, "history.window_invalid", "Janela de histórico inválida.");
    }
}
