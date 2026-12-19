package me.whereareiam.anvil.testkit.fixtures.process.failing;

/**
 * Prints one diagnostic line and exits with status 1, as a vendor tool that fails does.
 */
public final class FailingProcess {

	public static void main(String[] args) {
		System.out.println("FAILED: the fixture process stopped on purpose");
		System.exit(1);
	}
}
