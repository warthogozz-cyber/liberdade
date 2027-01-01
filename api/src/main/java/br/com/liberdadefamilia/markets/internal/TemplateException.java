package br.com.liberdadefamilia.markets.internal;

import br.com.liberdadefamilia.shared.DomainException;

/** A rule of reusable shopping list templates that the request broke. Never includes template names or items. */
final class TemplateException extends DomainException {

    private TemplateException(int status, String code, String detail) {
        super(status, code, detail);
    }

    static TemplateException notFound() {
        return new TemplateException(404, "template.not_found", "Modelo de lista não encontrado.");
    }

    static TemplateException nameInvalid() {
        return new TemplateException(
                422, "template.name_invalid", "O nome do modelo precisa ter de 1 a 60 caracteres.");
    }

    static TemplateException nameTaken() {
        return new TemplateException(409, "template.name_taken", "Já existe um modelo com esse nome.");
    }

    static TemplateException limitReached() {
        return new TemplateException(
                422, "template.limit_reached", "A família já tem o máximo de 20 modelos de lista.");
    }

    static TemplateException tooManyItems() {
        return new TemplateException(422, "template.too_many_items", "Cada modelo pode ter no máximo 100 itens.");
    }

    static TemplateException itemsInvalid() {
        return new TemplateException(
                422,
                "template.items_invalid",
                "Confira os itens do modelo: sem repetição, quantidade maior que zero e lista atual não vazia ao salvar.");
    }
}
