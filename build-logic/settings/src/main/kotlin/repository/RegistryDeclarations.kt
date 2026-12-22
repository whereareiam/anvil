package me.whereareiam.anvil.buildlogic.repository

/**
 * How a build script, or a documentation page showing one, declares the registry that serves Anvil and the toolkit.
 *
 * The registry must be exclusive for their group. Gradle asks repositories in order and stops at the first one that
 * fails, so a repository asked before the registry, such as the Plugin Portal, which passes what it lacks on to Maven
 * Central, makes Gradle report a published plugin as not found whenever it limits or fails a request.
 */
object RegistryDeclarations {
	/**
	 * Address of the registry's Maven repository.
	 */
	const val REGISTRY = "https://registry.whereareiam.me/maven/packages"

	/**
	 * Group the registry must be exclusive for, with its subgroups.
	 */
	const val GROUP = "me.whereareiam"

	private val exclusiveBlock = Regex("""\bexclusiveContent\s*\{""")
	private val groupFilter = Regex("""\bincludeGroupAndSubgroups\(\s*"${Regex.escape(GROUP)}"\s*\)""")

	/**
	 * Finds the declarations of the registry outside an `exclusiveContent` block for [GROUP].
	 *
	 * @param text the script or page
	 * @return the line number of each, counted from one
	 */
	fun breaches(text: String): List<Int> {
		val exclusive = exclusiveBlock.findAll(text)
			.map { it.range.first..blockEnd(text, it.range.last) }
			.filter { groupFilter.containsMatchIn(text.substring(it)) }
			.toList()

		return Regex.fromLiteral(REGISTRY).findAll(text)
			.map { it.range.first }
			.filter { position -> exclusive.none { position in it } }
			.map { position -> text.substring(0, position).count { it == '\n' } + 1 }
			.toList()
	}

	private fun blockEnd(text: String, opening: Int): Int {
		var depth = 0
		for (index in opening until text.length) {
			if (text[index] == '{') depth++
			if (text[index] == '}') depth--
			if (depth == 0) return index
		}

		return text.length - 1
	}
}
