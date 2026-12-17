package com.shelfsafe.job;

import java.time.Clock;
import java.time.LocalDate;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** Works out the flags of every shop's stock again. Running it twice on one day changes nothing the second time. */
@Component
class DailyFlagJob {

	private static final Logger log = LoggerFactory.getLogger(DailyFlagJob.class);

	private final AllShopsBatchRepository batches;

	private final TransactionTemplate transaction;

	private final Clock clock;

	DailyFlagJob(AllShopsBatchRepository batches, TransactionTemplate transaction, Clock clock) {
		this.batches = batches;
		this.transaction = transaction;
		this.clock = clock;
	}

	Result run() {
		LocalDate today = LocalDate.now(clock);
		int updated = 0;
		int unchanged = 0;
		int failed = 0;
		for (Long id : batches.findIdsNotDisposed()) {
			try {
				// Each batch gets its own transaction, so one failure cannot undo the others.
				if (transaction.execute(status -> refresh(id, today))) {
					updated++;
				}
				else {
					unchanged++;
				}
			}
			catch (RuntimeException ex) {
				failed++;
				log.error("Daily job could not update batch {}", id, ex);
			}
		}
		Result result = new Result(updated, unchanged, failed);
		log.info("Daily job finished for {}: {} updated, {} unchanged, {} failed", today, updated, unchanged, failed);
		return result;
	}

	/** Empty when someone disposed the batch after the job started. Then there is nothing to do. */
	private boolean refresh(Long id, LocalDate today) {
		return batches.findByIdAndDisposedOnIsNull(id).map(batch -> batch.refreshFlags(today)).orElse(false);
	}

	record Result(int updated, int unchanged, int failed) {
	}

}
