package com.shelfsafe.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

import com.shelfsafe.dto.BatchForm;
import com.shelfsafe.dto.BatchView;
import com.shelfsafe.entity.BatchStatus;
import com.shelfsafe.entity.StockBatch;
import com.shelfsafe.entity.Supplier;
import com.shelfsafe.repository.StockBatchRepository;
import com.shelfsafe.repository.SupplierRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Every method takes the shop ID of the logged-in user. */
@Service
public class StockBatchService {

	private final StockBatchRepository batches;

	private final SupplierRepository suppliers;

	private final Clock clock;

	public StockBatchService(StockBatchRepository batches, SupplierRepository suppliers, Clock clock) {
		this.batches = batches;
		this.suppliers = suppliers;
		this.clock = clock;
	}

	/** Disposed batches appear only when that status is chosen. Null filters match everything. */
	@Transactional(readOnly = true)
	public List<BatchView> list(Long shopId, BatchStatus status, Long supplierId, String product) {
		LocalDate today = LocalDate.now(clock);
		return batches.search(shopId, status == BatchStatus.DISPOSED, supplierId, product.strip()).stream()
				.map(batch -> BatchView.of(batch, today))
				.filter(batch -> status == null || batch.statuses().contains(status))
				.toList();
	}

	/** For the edit page. A disposed batch can no longer be edited, so it counts as not found. */
	@Transactional(readOnly = true)
	public BatchView getForEdit(Long shopId, Long batchId) {
		return BatchView.of(findForEdit(shopId, batchId), LocalDate.now(clock));
	}

	@Transactional
	public void create(Long shopId, BatchForm form) {
		if (form.quantity() < 1) {
			throw new InvalidBatchException("quantity", "A new batch needs a quantity of at least 1");
		}
		StockBatch batch = new StockBatch(shopId);
		apply(form, batch, findActiveSupplier(shopId, form.supplierId()));
		batches.save(batch);
	}

	@Transactional
	public void update(Long shopId, Long batchId, BatchForm form) {
		StockBatch batch = findForEdit(shopId, batchId);
		if (!Objects.equals(form.version(), batch.getVersion())) {
			throw new InvalidBatchException(null,
					"This batch changed after you opened it. Open it again from the stock list and redo your change.");
		}
		if (batch.isExpired(LocalDate.now(clock)) && form.quantity() != batch.getQuantity()) {
			throw new InvalidBatchException("quantity", "Quantity is locked after the expiry date");
		}
		// A batch may keep its supplier even if that supplier is now inactive.
		boolean sameSupplier = batch.getSupplier().getId().equals(form.supplierId());
		apply(form, batch, sameSupplier ? batch.getSupplier() : findActiveSupplier(shopId, form.supplierId()));
	}

	@Transactional
	public void dispose(Long shopId, Long batchId) {
		LocalDate today = LocalDate.now(clock);
		StockBatch batch = find(shopId, batchId);
		if (batch.isDisposed()) {
			throw new InvalidBatchException(null, "This batch is already marked as disposed.");
		}
		if (!batch.isExpired(today)) {
			throw new InvalidBatchException(null, "Only expired stock can be marked as disposed.");
		}
		batch.dispose(today);
	}

	private void apply(BatchForm form, StockBatch batch, Supplier supplier) {
		batch.update(supplier, form.productName().strip(), form.quantity(), form.unitCost(), form.expiryDate(),
				LocalDate.now(clock));
	}

	/** The same message for a missing, inactive or other shop's supplier, so it gives nothing away. */
	private Supplier findActiveSupplier(Long shopId, Long supplierId) {
		return suppliers.findByIdAndShopId(supplierId, shopId)
				.filter(Supplier::isActive)
				.orElseThrow(() -> new InvalidBatchException("supplierId", "Choose an active supplier from the list"));
	}

	private StockBatch findForEdit(Long shopId, Long batchId) {
		StockBatch batch = find(shopId, batchId);
		if (batch.isDisposed()) {
			throw new NotFoundException();
		}
		return batch;
	}

	/** The only way this class loads one batch: the ID and the shop must both match. */
	private StockBatch find(Long shopId, Long batchId) {
		return batches.findByIdAndShopId(batchId, shopId).orElseThrow(NotFoundException::new);
	}

}
