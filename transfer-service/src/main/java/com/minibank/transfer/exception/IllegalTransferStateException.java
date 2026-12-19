package com.minibank.transfer.exception;

import com.minibank.transfer.domain.TransferStatus;

public class IllegalTransferStateException extends RuntimeException{
    public IllegalTransferStateException(TransferStatus from, TransferStatus to){
        super("Cannot change transfer status from " + from + " to " + to);
    }
}
