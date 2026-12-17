package com.shelfsafe.job;

import java.util.List;
import java.util.Optional;

import com.shelfsafe.entity.StockBatch;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/**
 * The only place that reads stock from every shop. It is not public on purpose:
 * controllers and services are in other packages, so code there that uses it won't compile.
 */
interface AllShopsBatchRepository extends Repository<StockBatch, Long> {

	@Query("select b.id from StockBatch b where b.disposedOn is null order by b.id")
	List<Long> findIdsNotDisposed();

	@EntityGraph(attributePaths = "supplier")
	Optional<StockBatch> findByIdAndDisposedOnIsNull(Long id);

}
