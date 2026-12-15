package com.samplecraft.secureclientadditions.net;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * The random numbers that the server uses to ask the client for a report.
 *
 * <p>The server sends a random number when the player joins. The client answers with its
 * report and with the proof that belongs to this number - see {@link ModReportProof}.</p>
 *
 * <p>Two rules make the exchange resistant to a replay:</p>
 *
 * <ul>
 *   <li>The number is used <em>once</em>. A report that was accepted cannot be sent a
 *       second time: the number is spent and a report with it is rejected.</li>
 *   <li>The number is <em>rotated</em>. After a report was accepted the server asks again
 *       with a new number, so that the client has to prove again that it is there now.
 *       A report that was recorded weeks ago is worthless.</li>
 * </ul>
 *
 * <p>The class is pure: it needs neither Minecraft nor a network. It can therefore be
 * tested on its own - and the tests are deterministic, because the source of the random
 * numbers can be given.</p>
 */
public final class ChallengeLedger {
	/** How many spent numbers are remembered. */
	private static final int MAX_SPENT = 64;

	private final SecureRandom random;
	private final Set<String> spent = new LinkedHashSet<>();
	private String current = "";

	/**
	 * Creates a ledger with the usual source of random numbers.
	 */
	public ChallengeLedger() {
		this(new SecureRandom());
	}

	/**
	 * Creates a ledger with a given source of random numbers.
	 *
	 * @param random the source of the random numbers
	 */
	public ChallengeLedger(SecureRandom random) {
		this.random = random == null ? new SecureRandom() : random;
	}

	/**
	 * Asks for a report: a new random number is created and becomes the one that the
	 * next report has to answer.
	 *
	 * <p>A number that was spent stays spent - the ledger remembers it. The old number
	 * is therefore worthless even after the new one was issued.</p>
	 *
	 * @return the new random number
	 */
	public synchronized String issue() {
		this.current = newToken();
		return this.current;
	}

	/**
	 * The number that the next report has to answer.
	 *
	 * @return the number, or an empty string if none was issued
	 */
	public synchronized String current() {
		return this.current;
	}

	/**
	 * Whether the number is the one that is expected right now.
	 *
	 * <p>This does not spend the number - {@link #consume(String)} does that.</p>
	 *
	 * @param nonce the number of the report
	 * @return whether the number fits
	 */
	public synchronized boolean accepts(String nonce) {
		if (nonce == null || nonce.isBlank() || this.current.isBlank()) {
			return false;
		}

		return this.current.equals(nonce);
	}

	/**
	 * Spends the number of a report that was accepted.
	 *
	 * <p>A number can only be spent once. A report that carries a number that was spent
	 * before is a replay and is rejected.</p>
	 *
	 * @param nonce the number of the report
	 * @return whether the number was accepted and is now spent
	 */
	public synchronized boolean consume(String nonce) {
		if (!accepts(nonce)) {
			return false;
		}

		if (!this.spent.add(nonce)) {
			return false;
		}

		while (this.spent.size() > MAX_SPENT) {
			java.util.Iterator<String> iterator = this.spent.iterator();

			if (!iterator.hasNext()) {
				break;
			}

			iterator.next();
			iterator.remove();
		}

		// The number is spent: the next report needs a new one.
		this.current = "";
		return true;
	}

	/**
	 * Whether the number was already spent.
	 *
	 * @param nonce the number
	 * @return whether the number is worthless
	 */
	public synchronized boolean isSpent(String nonce) {
		return nonce != null && this.spent.contains(nonce);
	}

	/**
	 * Throws the current number away.
	 *
	 * <p>The client does not answer any more - for example because it left the server.
	 * The number is not spent by that: a report that arrives late is still rejected,
	 * because the number is not the current one any more.</p>
	 */
	public synchronized void invalidate() {
		this.current = "";
	}

	/** The number of spent numbers that are remembered. */
	public synchronized int spentCount() {
		return this.spent.size();
	}

	/**
	 * A new random number.
	 *
	 * <p>The number is 128 bits of the source of random numbers of the ledger, written
	 * as hexadecimal text. It is not a UUID: the source of the random numbers is the
	 * one of the ledger, so that the tests can decide what comes out.</p>
	 *
	 * @return the number
	 */
	private String newToken() {
		byte[] bytes = new byte[16];

		this.random.nextBytes(bytes);

		return HexFormat.of().formatHex(bytes);
	}
}
