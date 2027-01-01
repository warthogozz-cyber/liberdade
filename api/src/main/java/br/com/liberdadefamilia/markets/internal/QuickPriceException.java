package br.com.liberdadefamilia.markets.internal;

import br.com.liberdadefamilia.shared.DomainException;

/** A rule of quick price recording that the request broke. The message never carries the value that broke it. */
final class QuickPriceException extends DomainException {

    private QuickPriceException(int status, String code, String detail) {
        super(status, code, detail);
    }

    static QuickPriceException productRequired() {
        return new QuickPriceException(
                422, "price.product_required", "Informe um produto existente ou o nome de um novo produto.");
    }

    static QuickPriceException dateInvalid() {
        return new QuickPriceException(422, "price.date_invalid", "A data não pode ser depois de hoje.");
    }

    static QuickPriceException priceInvalid() {
        return new QuickPriceException(
                422, "price.price_invalid", "Confira o preço: maior que zero e com até 4 casas decimais.");
    }

    static QuickPriceException quantityInvalid() {
        return new QuickPriceException(
                422, "price.quantity_invalid", "Confira a quantidade: maior que zero e com até 4 casas decimais.");
    }
}
