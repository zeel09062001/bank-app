package com.novabank;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/**
 * Request and response bodies. Field names become snake_case in JSON
 * (e.g. holderName -> holder_name) because of spring.jackson.property-naming-strategy.
 */
public final class Dto {

    private Dto() {
    }

    // ----- Requests -----

    public record CreateAccountRequest(String holderName, String accountType, BigDecimal initialDeposit) {
    }

    public record MoneyRequest(BigDecimal amount, String description) {
    }

    public record TransferRequest(Integer fromAccountId, String toAccountNumber, BigDecimal amount,
                                  String description) {
    }

    // ----- Responses -----

    public record AccountResponse(int id, String accountNumber, String holderName, String accountType,
                                  BigDecimal balance, OffsetDateTime createdAt) {
    }

    public record TransactionResponse(long id, String type, BigDecimal amount, BigDecimal balanceAfter,
                                      String counterparty, String description, OffsetDateTime createdAt) {
    }

    public record TransferResponse(AccountResponse from, AccountResponse to) {
    }

    public record SummaryResponse(long accounts, BigDecimal totalBalance, long transactions) {
    }

    public record InfoResponse(String pod, String db) {
    }
}
