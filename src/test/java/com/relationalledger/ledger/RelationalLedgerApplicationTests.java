package com.relationalledger.ledger;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Smoke test: proves the full Spring context starts and the schema builds
 * against a real PostgreSQL (via {@link AbstractIntegrationTest}). If wiring,
 * entities, or config are broken, this fails fast.
 */
@SpringBootTest
class RelationalLedgerApplicationTests extends AbstractIntegrationTest {

	@Test
	void contextLoads() {
	}

}
