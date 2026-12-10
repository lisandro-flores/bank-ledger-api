package com.lisandroflores.bankledger.repository;

import java.util.Optional;
import java.util.UUID;

import com.lisandroflores.bankledger.domain.LedgerTransaction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LedgerTransactionRepository extends JpaRepository<LedgerTransaction, UUID> {

	Optional<LedgerTransaction> findByIdempotencyKey(String idempotencyKey);

	@Query("""
			SELECT t FROM LedgerTransaction t
			WHERE t.sourceAccountId = :accountId OR t.targetAccountId = :accountId
			ORDER BY t.createdAt DESC
			""")
	Page<LedgerTransaction> findByAccountId(@Param("accountId") UUID accountId, Pageable pageable);
}
