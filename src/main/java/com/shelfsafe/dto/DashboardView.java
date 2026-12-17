package com.shelfsafe.dto;

import java.math.BigDecimal;
import java.util.List;

/** The dashboard's parts. The totals are added up here, so each tile always matches the parts shown under it. */
public record DashboardView(boolean hasStock, BigDecimal stockAtRisk, BigDecimal pendingClaims,
		BigDecimal recovered, BigDecimal expiredStock, BigDecimal unpaidClaims, List<UrgentBatchView> urgent) {

	public BigDecimal atRisk() {
		return stockAtRisk.add(pendingClaims);
	}

	public BigDecimal lost() {
		return expiredStock.add(unpaidClaims);
	}

	public String rupees(BigDecimal amount) {
		return Rupees.format(amount);
	}

}
