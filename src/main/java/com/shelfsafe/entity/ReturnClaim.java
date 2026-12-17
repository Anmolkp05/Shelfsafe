package com.shelfsafe.entity;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/** Stock sent back to a supplier. What was claimed never changes; only the result is added later. */
@Entity
@Table(name = "return_claims")
public class ReturnClaim {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(updatable = false)
	private Long shopId;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "batch_id", updatable = false)
	private StockBatch batch;

	@Column(updatable = false)
	private int quantity;

	@Column(updatable = false)
	private BigDecimal claimAmount;

	private BigDecimal receivedAmount;

	@Enumerated(EnumType.STRING)
	private ClaimStatus status;

	@Column(updatable = false)
	private LocalDate claimDate;

	private LocalDate settledDate;

	@Column(updatable = false)
	private String note;

	@Version
	private Long version;

	protected ReturnClaim() {
	}

	/** The amount is worked out and saved now, from the batch's cost today. */
	public ReturnClaim(StockBatch batch, int quantity, String note, LocalDate today) {
		this.shopId = batch.getShopId();
		this.batch = batch;
		this.quantity = quantity;
		this.claimAmount = batch.getUnitCost().multiply(BigDecimal.valueOf(quantity));
		this.note = note;
		this.claimDate = today;
		this.status = ClaimStatus.PENDING;
	}

	public void pay(BigDecimal received, LocalDate today) {
		settle(ClaimStatus.PAID, today);
		this.receivedAmount = received;
	}

	public void reject(LocalDate today) {
		settle(ClaimStatus.REJECTED, today);
	}

	private void settle(ClaimStatus result, LocalDate today) {
		if (!isPending()) {
			throw new IllegalStateException("Claim " + id + " is already settled");
		}
		this.status = result;
		this.settledDate = today;
	}

	public boolean isPending() {
		return status == ClaimStatus.PENDING;
	}

	public Long getId() {
		return id;
	}

	public StockBatch getBatch() {
		return batch;
	}

	public int getQuantity() {
		return quantity;
	}

	public BigDecimal getClaimAmount() {
		return claimAmount;
	}

	public BigDecimal getReceivedAmount() {
		return receivedAmount;
	}

	public ClaimStatus getStatus() {
		return status;
	}

	public LocalDate getClaimDate() {
		return claimDate;
	}

	public LocalDate getSettledDate() {
		return settledDate;
	}

	public String getNote() {
		return note;
	}

}
