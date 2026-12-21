package com.minibank.account.domain.exception.subexception;

import com.minibank.account.domain.exception.DomainException;

import java.util.UUID;

/** The reference was already used for a different transfer: refuse instead of guessing. */
public class TransferReferenceConflictException extends DomainException {

    public static final String CODE = "TRANSFER_REFERENCE_CONFLICT";

    public TransferReferenceConflictException(UUID reference) {
        super(CODE, "Reference already used for a different transfer: " + reference);
    }
}
