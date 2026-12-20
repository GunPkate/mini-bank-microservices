package com.minibank.transfer.api.dto;

import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.Digits;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Pattern;
import java.math.BigDecimal;

/** Java 11: a plain class with a no-arg constructor for Jackson (records come with the migration). */
public class CreateTransferRequest {

    @NotBlank
    @Pattern(regexp = "\\d{10}", message = "must be 10 digits")
    private String fromAccountNo;

    @NotBlank
    @Pattern(regexp = "\\d{10}", message = "must be 10 digits")
    private String toAccountNo;

    @NotNull
    @DecimalMin(value = "0.01", message = "must be at least 0.01")
    @Digits(integer = 17, fraction = 2, message = "max 2 decimal places")
    private BigDecimal amount;

    public CreateTransferRequest() {
    }

    public CreateTransferRequest(String fromAccountNo, String toAccountNo, BigDecimal amount) {
        this.fromAccountNo = fromAccountNo;
        this.toAccountNo = toAccountNo;
        this.amount = amount;
    }

    public String getFromAccountNo() { return fromAccountNo; }
    public void setFromAccountNo(String fromAccountNo) { this.fromAccountNo = fromAccountNo; }

    public String getToAccountNo() { return toAccountNo; }
    public void setToAccountNo(String toAccountNo) { this.toAccountNo = toAccountNo; }

    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
}
