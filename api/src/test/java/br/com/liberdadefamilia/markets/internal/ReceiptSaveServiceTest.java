package br.com.liberdadefamilia.markets.internal;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.liberdadefamilia.shared.DomainException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;

class ReceiptSaveServiceTest {

    @Test
    void conflictMapsKnownConstraintsAndSanitizesUnknownOnes() {
        RuntimeException receipt = ReceiptSaveService.conflict(new DuplicateKeyException(
                "duplicate",
                new RuntimeException(
                        "violates unique constraint \"receipts_workspace_id_key_hash_key\" Key=(secret-hash)")));
        assertThat(receipt)
                .isInstanceOfSatisfying(DomainException.class, ex -> {
                    assertThat(ex.status()).isEqualTo(409);
                    assertThat(ex.code()).isEqualTo("receipt.duplicate");
                })
                .hasNoCause();

        RuntimeException cnpj = ReceiptSaveService.conflict(new DuplicateKeyException(
                "duplicate",
                new RuntimeException("violates unique constraint \"markets_cnpj_once\" Key=(12345678000199)")));
        assertThat(cnpj)
                .isInstanceOfSatisfying(DomainException.class, ex -> {
                    assertThat(ex.status()).isEqualTo(409);
                    assertThat(ex.code()).isEqualTo("market.cnpj_taken");
                })
                .hasNoCause();

        RuntimeException unknown = ReceiptSaveService.conflict(new DuplicateKeyException(
                "duplicate", new RuntimeException("violates unique constraint \"some_other\" Key=(sensitive-value)")));
        assertThat(unknown).isInstanceOf(IllegalStateException.class).hasNoCause();
        assertThat(unknown.getMessage()).doesNotContain("sensitive-value").doesNotContain("some_other");
    }
}
