package com.shelfsafe.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

import com.shelfsafe.dto.ActionItemView;
import com.shelfsafe.dto.DashboardView;
import com.shelfsafe.dto.TimelinePart;
import com.shelfsafe.entity.ClaimStatus;
import com.shelfsafe.entity.StockBatch;
import com.shelfsafe.repository.ReturnClaimRepository;
import com.shelfsafe.repository.StockBatchRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DashboardService {

	private final StockBatchRepository batches;

	private final ReturnClaimRepository claims;

	private final Clock clock;

	public DashboardService(StockBatchRepository batches, ReturnClaimRepository claims, Clock clock) {
		this.batches = batches;
		this.claims = claims;
		this.clock = clock;
	}

	/** One transaction that sees the same data throughout, so every number comes from the same moment. */
	@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
	public DashboardView get(Long shopId) {
		LocalDate today = LocalDate.now(clock);
		List<StockBatch> onShelf = batches.findOnShelf(shopId);
		List<StockBatch> needingAction = onShelf.stream().filter(batch -> batch.needsAction(today)).toList();
		// Expired stock also needs action, but its money is already lost, not at risk.
		BigDecimal stockAtRisk = needingAction.stream()
				.filter(batch -> !batch.isExpired(today))
				.map(StockBatch::totalCost)
				.reduce(BigDecimal.ZERO, BigDecimal::add);
		BigDecimal recovered = claims.sumReceived(shopId).orElse(BigDecimal.ZERO);
		BigDecimal claimedOnPaid = claims.sumClaimed(shopId, ClaimStatus.PAID).orElse(BigDecimal.ZERO);
		return new DashboardView(batches.existsByShopId(shopId), stockAtRisk,
				claims.countByShopIdAndStatus(shopId, ClaimStatus.PENDING),
				claims.sumClaimed(shopId, ClaimStatus.PENDING).orElse(BigDecimal.ZERO), recovered,
				batches.sumExpiredOrDisposed(shopId, today).orElse(BigDecimal.ZERO),
				claimedOnPaid.subtract(recovered), inDateOrder(needingAction, today),
				TimelinePart.split(inDateOrder(onShelf, today), today));
	}

	private static List<ActionItemView> inDateOrder(List<StockBatch> stock, LocalDate today) {
		return stock.stream()
				.map(batch -> ActionItemView.of(batch, today))
				.sorted(Comparator.comparing(ActionItemView::deadline).thenComparing(item -> item.batch().id()))
				.toList();
	}

}
