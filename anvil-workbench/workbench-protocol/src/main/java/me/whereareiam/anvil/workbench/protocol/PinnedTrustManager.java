package me.whereareiam.anvil.workbench.protocol;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import javax.net.ssl.X509TrustManager;

/**
 * Trusts exactly one workbench certificate, the one an engine pinned when pairing, as SSH trusts a known host. A
 * manager without a pin trusts the first certificate it sees and remembers it, which only pairing does.
 */
@RequiredArgsConstructor
public final class PinnedTrustManager implements X509TrustManager {
	/**
	 * Fingerprint the engine pinned, or null while pairing.
	 */
	private final @Nullable String pinned;
	/**
	 * The fingerprint of the certificate the workbench presented.
	 *
	 * @return fingerprint, or null before a handshake
	 */
	@Getter
	private volatile @Nullable String seen;

	@Override
	public void checkServerTrusted(@NotNull X509Certificate[] chain, @NotNull String authType) throws CertificateException {
		if (chain.length == 0) throw new CertificateException("The workbench presented no certificate");

		String fingerprint = CertificateFingerprint.of(chain[0]);
		if (pinned != null && !pinned.equalsIgnoreCase(fingerprint))
			throw new CertificateException("The workbench presented certificate " + fingerprint + ", but " + pinned
					+ " was paired; pair it again if it was reinstalled");
		seen = fingerprint;
	}

	@Override
	public void checkClientTrusted(@NotNull X509Certificate[] chain, @NotNull String authType) throws CertificateException {
		throw new CertificateException("An engine presents no certificate");
	}

	@Override
	public @NotNull X509Certificate[] getAcceptedIssuers() {
		return new X509Certificate[0];
	}
}
