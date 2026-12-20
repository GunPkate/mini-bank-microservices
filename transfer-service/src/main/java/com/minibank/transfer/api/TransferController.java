package com.minibank.transfer.api;

import com.minibank.transfer.api.dto.CreateTransferRequest;
import com.minibank.transfer.api.dto.TransferResponse;
import com.minibank.transfer.domain.Transfer;
import com.minibank.transfer.domain.TransferStatus;
import com.minibank.transfer.service.TransferService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import java.net.URI;
import java.util.UUID;

@RestController
@RequestMapping("/v1/transfers")
@Validated   // enables the @NotBlank / @Size checks on the Idempotency-Key header
public class TransferController {

    public static final String IDEMPOTENCY_KEY = "Idempotency-Key";

    private final TransferService transferService;

    public TransferController(TransferService transferService) {
        this.transferService = transferService;
    }

    /**
     * 201 when the outcome is final (COMPLETED or FAILED), 202 when it is UNKNOWN and will be reconciled.
     * A retry with the same key returns the same transfer, so the same status code: same request, same answer.
     */
    @PostMapping
    public ResponseEntity<TransferResponse> create(
            @RequestHeader(IDEMPOTENCY_KEY) @NotBlank @Size(max = 64) String idempotencyKey,
            @Valid @RequestBody CreateTransferRequest request) {

        Transfer transfer = transferService.createTransfer(
                idempotencyKey, request.getFromAccountNo(), request.getToAccountNo(), request.getAmount());

        HttpStatus status = transfer.getStatus() == TransferStatus.UNKNOWN ? HttpStatus.ACCEPTED : HttpStatus.CREATED;
        return ResponseEntity.status(status)
                .location(URI.create("/v1/transfers/" + transfer.getId()))
                .body(TransferResponse.from(transfer));
    }

    @GetMapping("/{id}")
    public TransferResponse get(@PathVariable UUID id) {
        return TransferResponse.from(transferService.getTransfer(id));
    }
}
