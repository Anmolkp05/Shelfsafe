package com.shelfsafe.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import com.shelfsafe.dto.BatchView;
import com.shelfsafe.dto.ClaimForm;
import com.shelfsafe.dto.ClaimView;
import com.shelfsafe.dto.PaymentForm;
import com.shelfsafe.dto.Rupees;
import com.shelfsafe.entity.ClaimStatus;
import com.shelfsafe.entity.ReturnClaim;
import com.shelfsafe.entity.StockBatch;
import com.shelfsafe.repository.ReturnClaimRepository;
import com.shelfsafe.repository.StockBatchRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Every method takes the shop ID of the logged-in user. */
@Service
public class ReturnClaimService {

	private final ReturnClaimRepository claims;

	private final StockBatchRepository batches;

	private final Clock clock;

	public ReturnClaimService(ReturnClaimRepository claims, StockBatchRepository batches, Clock clock) {
		this.claims = claims;
		this.batches = batches;
		this.clock = clock;
	}

	/** A null status lists every claim. */
	@Transactional(readOnly = true)
	public List<ClaimView> list(Long shopId, ClaimStatus status) {
		return claims.search(shopId, status).stream().map(ClaimView::of).toList();
	}

	/** For the new claim page. */
	@Transactional(readOnly = true)
	public BatchView getClaimableBatch(Long shopId, Long batchId) {
		LocalDate today = LocalDate.now(clock);
		StockBatch batch = batches.findByIdAndShopId(batchId, shopId).orElseThrow(NotFoundException::new);
		checkClaimable(batch, today);
		return BatchView.of(batch, today);
	}

	/**
	 * Locks the batch first. If two claims arrive together, the second one waits here
	 * and then sees the quantity that the first one left.
	 */
	@Transactional
	public void create(Long shopId, Long batchId, ClaimForm form) {
		LocalDate today = LocalDate.now(clock);
		StockBatch batch = batches.findForUpdate(batchId, shopId).orElseThrow(NotFoundException::new);
		checkClaimable(batch, today);
		if (form.quantity() > batch.getQuantity()) {
			throw new RuleBrokenException("quantity", "Only " + batch.getQuantity() + " left on the shelf");
		}
		claims.save(new ReturnClaim(batch, form.quantity(), emptyToNull(form.note()), today));
		batch.takeFromShelf(form.quantity(), today);
	}

	/** For the "mark as paid" page. */
	@Transactional(readOnly = true)
	public ClaimView getPending(Long shopId, Long claimId) {
		ReturnClaim claim = claims.findByIdAndShopId(claimId, shopId).orElseThrow(NotFoundException::new);
		checkPending(claim);
		return ClaimView.of(claim);
	}

	@Transactional
	public void pay(Long shopId, Long claimId, PaymentForm form) {
		ReturnClaim claim = findPendingForUpdate(shopId, claimId);
		if (form.receivedAmount().compareTo(claim.getClaimAmount()) > 0) {
			throw new RuleBrokenException("receivedAmount",
					"Amount cannot be more than the claim of " + Rupees.format(claim.getClaimAmount()));
		}
		claim.pay(form.receivedAmount(), LocalDate.now(clock));
	}

	/** The stock goes back to its batch. A disposed batch stays disposed. */
	@Transactional
	public void reject(Long shopId, Long claimId) {
		LocalDate today = LocalDate.now(clock);
		ReturnClaim claim = findPendingForUpdate(shopId, claimId);
		StockBatch batch = batches.findForUpdate(claim.getBatch().getId(), shopId).orElseThrow(NotFoundException::new);
		claim.reject(today);
		batch.putBackOnShelf(claim.getQuantity(), today);
	}

	private ReturnClaim findPendingForUpdate(Long shopId, Long claimId) {
		ReturnClaim claim = claims.findForUpdate(claimId, shopId).orElseThrow(NotFoundException::new);
		checkPending(claim);
		return claim;
	}

	private static void checkPending(ReturnClaim claim) {
		if (!claim.isPending()) {
			throw new RuleBrokenException(null,
					"This claim is already " + claim.getStatus().getLabel().toLowerCase() + " and cannot change.");
		}
	}

	private static void checkClaimable(StockBatch batch, LocalDate today) {
		if (batch.isDisposed()) {
			throw new RuleBrokenException(null, "This batch is already disposed, so it cannot be returned.");
		}
		if (batch.returnDeadline() == null) {
			throw new RuleBrokenException(null, "This supplier takes no returns.");
		}
		if (today.isAfter(batch.returnDeadline())) {
			throw new RuleBrokenException(null, "The return deadline for this batch has passed.");
		}
		if (batch.getQuantity() == 0) {
			throw new RuleBrokenException(null, "Nothing is left on the shelf to return.");
		}
	}

	private static String emptyToNull(String value) {
		return value == null || value.isBlank() ? null : value.strip();
	}

}
