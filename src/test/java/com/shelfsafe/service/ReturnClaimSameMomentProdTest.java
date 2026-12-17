package com.shelfsafe.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.shelfsafe.dto.ClaimForm;
import com.shelfsafe.support.ProdProfile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.TestPropertySource;

/** The same tests again with the prod settings, which lock rows and isolate transactions in a different way. */
@ProdProfile
@TestPropertySource(properties = "logging.level.org.hibernate.SQL=debug")
@ExtendWith(OutputCaptureExtension.class)
class ReturnClaimSameMomentProdTest extends ReturnClaimSameMomentTest {

	/** TiDB Cloud Starter does not understand "for update of sb1_0". */
	@Test
	void locksWithSqlThatTidbUnderstands(CapturedOutput output) {
		claimService.create(asha.getShopId(), batch, new ClaimForm(1, null));
		long claim = jdbc.queryForObject("SELECT id FROM return_claims", Long.class);
		claimService.reject(asha.getShopId(), claim);

		assertThat(output).containsPattern("from stock_batches .* for update")
				.containsPattern("from return_claims .* for update")
				.doesNotContain("for update of");
	}

}
