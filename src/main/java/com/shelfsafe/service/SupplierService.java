package com.shelfsafe.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import com.shelfsafe.dto.SupplierForm;
import com.shelfsafe.dto.SupplierView;
import com.shelfsafe.entity.Supplier;
import com.shelfsafe.repository.StockBatchRepository;
import com.shelfsafe.repository.SupplierRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Every method takes the shop ID of the logged-in user. */
@Service
public class SupplierService {

	private final SupplierRepository suppliers;

	private final StockBatchRepository batches;

	private final Clock clock;

	public SupplierService(SupplierRepository suppliers, StockBatchRepository batches, Clock clock) {
		this.suppliers = suppliers;
		this.batches = batches;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public List<SupplierView> list(Long shopId) {
		return suppliers.findByShopIdOrderByActiveDescNameAsc(shopId).stream().map(SupplierView::of).toList();
	}

	@Transactional(readOnly = true)
	public SupplierView get(Long shopId, Long supplierId) {
		return SupplierView.of(find(shopId, supplierId));
	}

	@Transactional
	public void create(Long shopId, SupplierForm form) {
		suppliers.save(new Supplier(shopId, form.name().strip(), emptyToNull(form.phone()), form.returnWindowDays()));
	}

	/** A new return window moves the return deadlines, so this supplier's batches get fresh flags too. */
	@Transactional
	public void update(Long shopId, Long supplierId, SupplierForm form) {
		find(shopId, supplierId).update(form.name().strip(), emptyToNull(form.phone()), form.returnWindowDays());
		LocalDate today = LocalDate.now(clock);
		batches.findByShopIdAndSupplierIdAndDisposedOnIsNull(shopId, supplierId)
				.forEach(batch -> batch.refreshFlags(today));
	}

	@Transactional
	public void deactivate(Long shopId, Long supplierId) {
		find(shopId, supplierId).deactivate();
	}

	@Transactional
	public void reactivate(Long shopId, Long supplierId) {
		find(shopId, supplierId).reactivate();
	}

	/** The only way this class loads one supplier: the ID and the shop must both match. */
	private Supplier find(Long shopId, Long supplierId) {
		return suppliers.findByIdAndShopId(supplierId, shopId).orElseThrow(NotFoundException::new);
	}

	private static String emptyToNull(String value) {
		return value == null || value.isBlank() ? null : value.strip();
	}

}
