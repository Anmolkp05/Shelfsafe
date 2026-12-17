package com.shelfsafe.dto;

import java.math.BigDecimal;
import java.util.List;

/** The dashboard's parts. The totals are added up here, so each card always matches the parts shown under it. */
public record DashboardView(boolean hasStock, BigDecimal stockAtRisk, long pendingClaimCount,
		BigDecimal pendingClaims, BigDecimal recovered, BigDecimal expiredStock, BigDecimal unpaidClaims, List<ActionItemView> needsAction,
		List<TimelinePart> timeline) {

	public BigDecimal atRisk() {
		return stockAtRisk.add(pendingClaims);
	}

	public BigDecimal lost() {
		return expiredStock.add(unpaidClaims);
	}

	public BigDecimal timelineTotal() {
		return timeline.stream().map(TimelinePart::value).reduce(BigDecimal.ZERO, BigDecimal::add);
	}

	public String rupees(BigDecimal amount) {
		return Rupees.format(amount);
	}

	public String countText() {
		return batches(needsAction.size());
	}

	public String atRiskCountText() {
		return batches(needsAction.size() - count(ActionItemView.Kind.EXPIRED));
	}

	public String pendingClaimCountText() {
		return pendingClaimCount == 1 ? "1 pending claim" : pendingClaimCount + " pending claims";
	}

	public boolean hasStockToDispose() {
		return count(ActionItemView.Kind.EXPIRED) > 0;
	}

	public String toDisposeText() {
		long expired = count(ActionItemView.Kind.EXPIRED);
		return expired == 0 ? "Nothing to dispose" : expired + " to dispose";
	}

	/** The filter buttons above the list: only the kinds that are in it. */
	public List<ActionItemView.Kind> kinds() {
		return needsAction.stream().map(ActionItemView::kind).distinct().sorted().toList();
	}

	public long count(ActionItemView.Kind kind) {
		return needsAction.stream().filter(item -> item.kind() == kind).count();
	}

	static String batches(long count) {
		return count == 1 ? "1 batch" : count + " batches";
	}

}
