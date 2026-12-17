package com.shelfsafe.repository;

import java.util.List;
import java.util.Optional;

import com.shelfsafe.entity.StockBatch;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/** Like SupplierRepository, every search needs a shop ID, and there is no findById or findAll. */
public interface StockBatchRepository extends Repository<StockBatch, Long> {

	/** An empty product matches everything, and so does a null supplier. */
	@Query("""
			select b from StockBatch b join fetch b.supplier s
			where b.shopId = :shopId
			and ((:disposed = true and b.disposedOn is not null) or (:disposed = false and b.disposedOn is null))
			and (:supplierId is null or s.id = :supplierId)
			and locate(:product, b.productName) > 0
			order by b.expiryDate, b.id
			""")
	List<StockBatch> search(Long shopId, boolean disposed, Long supplierId, String product);

	@EntityGraph(attributePaths = "supplier")
	Optional<StockBatch> findByIdAndShopId(Long id, Long shopId);

	List<StockBatch> findByShopIdAndSupplierIdAndDisposedOnIsNull(Long shopId, Long supplierId);

	StockBatch save(StockBatch batch);

}
