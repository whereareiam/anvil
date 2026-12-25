package me.whereareiam.anvil.launcher.adapter.execution.platform;

import me.whereareiam.anvil.api.network.type.ForwardingMode;
import me.whereareiam.anvil.api.process.model.ProcessAddresses;
import me.whereareiam.anvil.platform.api.model.ForwardingConfiguration;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ProcessPlaceholdersTest {
	private final ProcessAddresses addresses = ProcessAddresses.of(
			Map.of("proxy", InetSocketAddress.createUnresolved("127.0.0.1", 25570)), Map.of());

	@Test
	void fillsTheRunsForwardingSecretBesideTheAddresses() {
		var placeholders = new ProcessPlaceholders(addresses, ForwardingConfiguration.builder()
				.mode(ForwardingMode.MODERN).secret("a$1b").build());

		assertEquals("secret = \"a$1b\" # 127.0.0.1:25570", placeholders.apply(
				"secret = \"${anvil.forwarding.secret}\" # ${anvil.process.proxy.host}:${anvil.process.proxy.port}"));
	}

	@Test
	void refusesTheSecretOfAServerWithoutAProxy() {
		var placeholders = new ProcessPlaceholders(addresses, ForwardingConfiguration.builder().build());

		assertEquals("no placeholder", placeholders.apply("no placeholder"));
		assertThrows(IllegalArgumentException.class, () -> placeholders.apply("${anvil.forwarding.secret}"));
	}
}
