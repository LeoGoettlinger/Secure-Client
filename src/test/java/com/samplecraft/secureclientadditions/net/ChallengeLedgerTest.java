package com.samplecraft.secureclientadditions.net;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Tests the ledger with the random numbers of the challenges.
 *
 * <p>The server uses every number once and rotates it after every report. A report
 * that was recorded therefore cannot be sent a second time.</p>
 */
class ChallengeLedgerTest {
	@Test
	void anIssuedNumberIsTheCurrentOne() {
		ChallengeLedger ledger = new ChallengeLedger();

		String nonce = ledger.issue();

		assertFalse(nonce.isBlank());
		assertEquals(nonce, ledger.current());
		assertTrue(ledger.accepts(nonce));
	}

	@Test
	void anotherNumberIsNotAccepted() {
		ChallengeLedger ledger = new ChallengeLedger();

		ledger.issue();

		assertFalse(ledger.accepts("something else"));
		assertFalse(ledger.accepts(""));
		assertFalse(ledger.accepts(null));
	}

	@Test
	void aNumberIsUsedOnlyOnce() {
		ChallengeLedger ledger = new ChallengeLedger();

		String nonce = ledger.issue();

		assertTrue(ledger.consume(nonce));

		// The same number a second time is a replay.
		assertFalse(ledger.consume(nonce));
		assertTrue(ledger.isSpent(nonce));
	}

	@Test
	void aSpentNumberIsNotTheCurrentOneAnymore() {
		ChallengeLedger ledger = new ChallengeLedger();

		String nonce = ledger.issue();

		ledger.consume(nonce);

		assertEquals("", ledger.current());
		assertFalse(ledger.accepts(nonce));
	}

	@Test
	void everyNumberIsDifferent() {
		ChallengeLedger ledger = new ChallengeLedger();

		assertNotEquals(ledger.issue(), ledger.issue());
	}

	@Test
	void theNumberIsRotatedAfterEveryReport() {
		ChallengeLedger ledger = new ChallengeLedger();

		String first = ledger.issue();
		ledger.consume(first);

		String second = ledger.issue();

		assertNotEquals(first, second);
		assertTrue(ledger.accepts(second));

		// The old number stays worthless, even though a new one was issued.
		assertFalse(ledger.consume(first));
		assertTrue(ledger.isSpent(first));
	}

	@Test
	void anInvalidatedNumberIsNotAccepted() {
		ChallengeLedger ledger = new ChallengeLedger();

		String nonce = ledger.issue();
		ledger.invalidate();

		assertFalse(ledger.accepts(nonce));
		assertFalse(ledger.consume(nonce));
	}

	@Test
	void theSpentNumbersAreRemembered() {
		ChallengeLedger ledger = new ChallengeLedger();

		String nonce = ledger.issue();
		ledger.consume(nonce);

		assertEquals(1, ledger.spentCount());
	}
}
