package com.shelfsafe.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

import com.shelfsafe.dto.BatchForm;
import com.shelfsafe.dto.BatchView;
import com.shelfsafe.dto.StockFilter;
import com.shelfsafe.entity.StockBatch;
import com.shelfsafe.entity.Supplier;
import com.shelfsafe.repository.ReturnClaimRepository;
import com.shelfsafe.repository.StockBatchRepository;
import com.shelfsafe.repository.SupplierRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Every method takes the shop ID of the logged-in user. */
@Service
public class StockBatchService {

	private final StockBatchRepository batches;

	private final SupplierRepository suppliers;

	private final ReturnClaimRepository claims;

	private final Clock clock;

	public StockBatchService(StockBatchRepository batches, SupplierRepository suppliers,
			ReturnClaimRepository claims, Clock clock) {
		this.batches = batches;
		this.suppliers = suppliers;
		this.claims = claims;
		this.clock = clock;
	}

	/**
	 * Stock on the shelf comes first, with the nearest next deadline at the top. Batches with nothing left come last.
	 * Disposed batches appear only when that filter is chosen. Null filters match everything.
	 */
	@Transactional(readOnly = true)
	public List<BatchView> list(Long shopId, StockFilter filter, Long supplierId, String product) {
		LocalDate today = LocalDate.now(clock);
		return batches.search(shopId, filter == StockFilter.DISPOSED, supplierId, product.strip()).stream()
				.sorted(Comparator.comparing((StockBatch batch) -> batch.getQuantity() == 0)
						.thenComparing(batch -> batch.nextDeadline(today))
						.thenComparing(StockBatch::getId))
				.map(batch -> BatchView.of(batch, today))
				.filter(batch -> filter == null || filter.matches(batch))
				.toList();
	}

	/** For the edit page. A disposed batch can no longer be edited, so it counts as not found. */
	@Transactional(readOnly = true)
	public BatchView getForEdit(Long shopId, Long batchId) {
		StockBatch batch = batches.findByIdAndShopId(batchId, shopId)
				.filter(found -> !found.isDisposed())
				.orElseThrow(NotFoundException::new);
		return BatchView.of(batch, LocalDate.now(clock));
	}

	/**
	 * The values for a new batch of the same product. Quantity and expiry date are for the shop to fill in.
	 * An inactive supplier is left out, because a new batch cannot use it.
	 */
	@Transactional(readOnly = true)
	public BatchForm restockForm(Long shopId, Long oldBatchId) {
		StockBatch old = batches.findByIdAndShopId(oldBatchId, shopId).orElseThrow(NotFoundException::new);
		Supplier supplier = old.getSupplier();
		return new BatchForm(old.getProductName(), supplier.isActive() ? supplier.getId() : null, null,
				old.getUnitCost(), null, null);
	}

	/** Once a batch has a claim, even a settled one, its supplier, expiry date and cost are locked. */
	@Transactional(readOnly = true)
	public boolean hasClaim(Long shopId, Long batchId) {
		return claims.existsByBatchIdAndShopId(batchId, shopId);
	}

	@Transactional
	public void create(Long shopId, BatchForm form) {
		if (form.quantity() < 1) {
			throw new RuleBrokenException("quantity", "A new batch needs a quantity of at least 1");
		}
		StockBatch batch = new StockBatch(shopId);
		apply(form, batch, findActiveSupplier(shopId, form.supplierId()));
		batches.save(batch);
	}

	@Transactional
	public void update(Long shopId, Long batchId, BatchForm form) {
		StockBatch batch = findForUpdate(shopId, batchId);
		if (batch.isDisposed()) {
			throw new NotFoundException();
		}
		if (!Objects.equals(form.version(), batch.getVersion())) {
			throw new RuleBrokenException(null,
					"This batch changed after you opened it. Open it again from the stock list and redo your change.");
		}
		if (batch.isExpired(LocalDate.now(clock)) && form.quantity() != batch.getQuantity()) {
			throw new RuleBrokenException("quantity", "Quantity is locked after the expiry date");
		}
		if (hasClaim(shopId, batchId)) {
			checkClaimedDetailsUnchanged(form, batch);
		}
		// A batch may keep its supplier even if that supplier is now inactive.
		boolean sameSupplier = batch.getSupplier().getId().equals(form.supplierId());
		apply(form, batch, sameSupplier ? batch.getSupplier() : findActiveSupplier(shopId, form.supplierId()));
	}

	@Transactional
	public void dispose(Long shopId, Long batchId) {
		LocalDate today = LocalDate.now(clock);
		StockBatch batch = findForUpdate(shopId, batchId);
		if (batch.isDisposed()) {
			throw new RuleBrokenException(null, "This batch is already marked as disposed.");
		}
		if (!batch.isExpired(today)) {
			throw new RuleBrokenException(null, "Only expired stock can be marked as disposed.");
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
				.orElseThrow(() -> new RuleBrokenException("supplierId", "Choose an active supplier from the list"));
	}

	private static void checkClaimedDetailsUnchanged(BatchForm form, StockBatch batch) {
		String message = "Locked, because this batch has a return claim";
		if (!batch.getSupplier().getId().equals(form.supplierId())) {
			throw new RuleBrokenException("supplierId", message);
		}
		if (!batch.getExpiryDate().equals(form.expiryDate())) {
			throw new RuleBrokenException("expiryDate", message);
		}
		if (batch.getUnitCost().compareTo(form.unitCost()) != 0) {
			throw new RuleBrokenException("unitCost", message);
		}
	}

	/** Loads a batch to change it: the ID and the shop must both match, and the row is locked. */
	private StockBatch findForUpdate(Long shopId, Long batchId) {
		return batches.findForUpdate(batchId, shopId).orElseThrow(NotFoundException::new);
	}

}
