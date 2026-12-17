package com.shelfsafe.repository;

import java.util.List;
import java.util.Optional;

import com.shelfsafe.entity.ClaimStatus;
import com.shelfsafe.entity.ReturnClaim;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/** Every search needs a shop ID, and there is no findById or findAll. */
public interface ReturnClaimRepository extends Repository<ReturnClaim, Long> {

	/** A null status matches everything. */
	@Query("""
			select c from ReturnClaim c join fetch c.batch b join fetch b.supplier
			where c.shopId = :shopId and (:status is null or c.status = :status)
			order by c.claimDate desc, c.id desc
			""")
	List<ReturnClaim> search(Long shopId, ClaimStatus status);

	@Query("""
			select c from ReturnClaim c join fetch c.batch b join fetch b.supplier
			where c.id = :id and c.shopId = :shopId
			""")
	Optional<ReturnClaim> findByIdAndShopId(Long id, Long shopId);

	/** Locks the claim's row, so two people cannot settle it at the same moment. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select c from ReturnClaim c where c.id = :id and c.shopId = :shopId")
	Optional<ReturnClaim> findForUpdate(Long id, Long shopId);

	boolean existsByBatchIdAndShopId(Long batchId, Long shopId);

	ReturnClaim save(ReturnClaim claim);

}
