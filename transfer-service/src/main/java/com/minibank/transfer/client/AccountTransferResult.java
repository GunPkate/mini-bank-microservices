package com.minibank.transfer.client;

/**
 * Outcome of asking account-service to move money.
 * Java 11: a final class with static factories instead of a record.
 */
public final class AccountTransferResult {

    public enum Outcome {
        /** account-service confirmed: money moved. */
        COMPLETED,
        /** Refused or never delivered: money did NOT move. */
        REJECTED,
        /** No reliable answer (read timeout, 5xx): money MAY have moved. Needs reconciliation. */
        UNKNOWN
    }

    private final Outcome outcome;
    private final String code;

    private AccountTransferResult(Outcome outcome, String code) {
        this.outcome = outcome;
        this.code = code;
    }

    public static AccountTransferResult completed() {
        return new AccountTransferResult(Outcome.COMPLETED, null);
    }

    public static AccountTransferResult rejected(String code) {
        return new AccountTransferResult(Outcome.REJECTED, code);
    }

    public static AccountTransferResult unknown(String code) {
        return new AccountTransferResult(Outcome.UNKNOWN, code);
    }

    public Outcome getOutcome() {
        return outcome;
    }

    /** Error code from account-service (e.g. INSUFFICIENT_FUNDS); null when completed. */
    public String getCode() {
        return code;
    }
}
