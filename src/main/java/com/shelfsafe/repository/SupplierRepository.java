package com.shelfsafe.repository;

import java.util.List;
import java.util.Optional;

import com.shelfsafe.entity.Supplier;
import org.springframework.data.repository.Repository;

/**
 * Every search needs a shop ID. This extends Repository, not JpaRepository, on purpose:
 * findById and findAll don't exist here, so nobody can forget the shop check.
 */
public interface SupplierRepository extends Repository<Supplier, Long> {

	List<Supplier> findByShopIdOrderByActiveDescNameAsc(Long shopId);

	Optional<Supplier> findByIdAndShopId(Long id, Long shopId);

	Supplier save(Supplier supplier);

}
