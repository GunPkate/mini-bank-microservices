package com.minibank.account.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface PostedTransferRepo extends JpaRepository<PostedTransfer, UUID> {
}
