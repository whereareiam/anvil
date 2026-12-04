package me.whereareiam.anvil.buildlogic.library

import org.gradle.api.provider.SetProperty

/**
 * The `releaseIsolation { }` block of a library's common project: the packages every release of the library carries
 * in its own locked closure, which the common project's classes must not reference (`checkReleaseIsolation`).
 *
 * ```kotlin
 * releaseIsolation {
 *     packages.addAll("io.netty", "org.geysermc.mcprotocollib")
 * }
 * ```
 */
abstract class ReleaseIsolationExtension {
	/**
	 * The packages the releases bring, such as `io.netty`; a package covers its subpackages.
	 */
	abstract val packages: SetProperty<String>
}
