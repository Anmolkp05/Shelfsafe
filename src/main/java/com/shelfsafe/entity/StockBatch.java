package com.shelfsafe.entity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "stock_batches")
public class StockBatch {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	/** Set once when the batch is created. A batch can never move to another shop. */
	@Column(updatable = false)
	private Long shopId;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "supplier_id")
	private Supplier supplier;

	private String productName;

	private int quantity;

	private BigDecimal unitCost;

	private LocalDate expiryDate;

	private boolean nearExpiry;

	private boolean returnDue;

	private boolean returnMissed;

	private LocalDate disposedOn;

	/** Goes up by one on every change, so an old browser tab cannot overwrite newer data. */
	@Version
	private Long version;

	protected StockBatch() {
	}

	public StockBatch(Long shopId) {
		this.shopId = shopId;
	}

	public void update(Supplier supplier, String productName, int quantity, BigDecimal unitCost,
			LocalDate expiryDate, LocalDate today) {
		this.supplier = supplier;
		this.productName = productName;
		this.quantity = quantity;
		this.unitCost = unitCost;
		this.expiryDate = expiryDate;
		refreshFlags(today);
	}

	/**
	 * Works out the three flags again. A batch with nothing left on the shelf needs no warning.
	 * Returns true if any flag changed.
	 */
	public boolean refreshFlags(LocalDate today) {
		boolean inStock = quantity > 0 && !isDisposed();
		Integer window = supplier.getReturnWindowDays();
		boolean near = inStock && BatchDateRules.isNearExpiry(expiryDate, today);
		boolean due = inStock && BatchDateRules.isReturnDue(expiryDate, window, today);
		boolean missed = inStock && BatchDateRules.isReturnMissed(expiryDate, window, today);
		boolean changed = near != nearExpiry || due != returnDue || missed != returnMissed;
		nearExpiry = near;
		returnDue = due;
		returnMissed = missed;
		return changed;
	}

	/** For a new return claim. The caller has already checked that enough is left. */
	public void takeFromShelf(int claimed, LocalDate today) {
		if (claimed > quantity) {
			throw new IllegalArgumentException("Batch " + id + " does not have enough stock");
		}
		quantity -= claimed;
		refreshFlags(today);
	}

	/** For a rejected claim. A disposed batch stays disposed, because disposedOn does not change. */
	public void putBackOnShelf(int rejected, LocalDate today) {
		quantity += rejected;
		refreshFlags(today);
	}

	/** True while stock is left and the return deadline has not passed. */
	public boolean isClaimable(LocalDate today) {
		LocalDate deadline = returnDeadline();
		return !isDisposed() && quantity > 0 && deadline != null && !today.isAfter(deadline);
	}

	/** The next date that matters: the return deadline while a claim is possible, otherwise the expiry date. */
	public LocalDate nextDeadline(LocalDate today) {
		return isClaimable(today) ? returnDeadline() : expiryDate;
	}

	/** Quantity and cost stay as they are, because the loss must still be counted. */
	public void dispose(LocalDate today) {
		this.disposedOn = today;
		refreshFlags(today);
	}

	/** A batch can need two warnings at once, for example "Return due" and "Near expiry". */
	public List<BatchStatus> statuses(LocalDate today) {
		if (isDisposed()) {
			return List.of(BatchStatus.DISPOSED);
		}
		if (quantity == 0) {
			return List.of(BatchStatus.NONE_LEFT);
		}
		if (isExpired(today)) {
			return List.of(BatchStatus.EXPIRED);
		}
		List<BatchStatus> statuses = new ArrayList<>();
		if (returnDue) {
			statuses.add(BatchStatus.RETURN_DUE);
		}
		if (returnMissed) {
			statuses.add(BatchStatus.RETURN_MISSED);
		}
		if (nearExpiry) {
			statuses.add(BatchStatus.NEAR_EXPIRY);
		}
		return statuses.isEmpty() ? List.of(BatchStatus.OK) : statuses;
	}

	/**
	 * Stock on the shelf that has expired or has a warning. Expiry is checked by date, so it is right even
	 * before the daily job has run.
	 */
	public boolean needsAction(LocalDate today) {
		return !isDisposed() && quantity > 0 && (isExpired(today) || nearExpiry || returnDue || returnMissed);
	}

	public boolean isExpired(LocalDate today) {
		return BatchDateRules.isExpired(expiryDate, today);
	}

	public boolean isDisposed() {
		return disposedOn != null;
	}

	public LocalDate returnDeadline() {
		return BatchDateRules.returnDeadline(expiryDate, supplier.getReturnWindowDays());
	}

	public BigDecimal totalCost() {
		return unitCost.multiply(BigDecimal.valueOf(quantity));
	}

	public Long getId() {
		return id;
	}

	public Long getShopId() {
		return shopId;
	}

	public Supplier getSupplier() {
		return supplier;
	}

	public String getProductName() {
		return productName;
	}

	public int getQuantity() {
		return quantity;
	}

	public BigDecimal getUnitCost() {
		return unitCost;
	}

	public LocalDate getExpiryDate() {
		return expiryDate;
	}

	public Long getVersion() {
		return version;
	}

}
