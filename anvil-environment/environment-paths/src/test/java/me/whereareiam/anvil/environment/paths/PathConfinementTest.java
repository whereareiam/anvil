package me.whereareiam.anvil.environment.paths;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PathConfinementTest {
	private static final Path ROOT = Path.of("/runs/lobby").toAbsolutePath();

	@Test
	void confinesRelativePathsThatNeverStepUp() {
		assertTrue(PathConfinement.confines(ROOT, Path.of("plugins/config.yml")));
		assertTrue(PathConfinement.confines(ROOT, Path.of("./plugins/./config.yml")));
		assertTrue(PathConfinement.confines(ROOT, Path.of("")));
	}

	@Test
	void refusesAbsolutePathsAndEveryStepUp() {
		assertFalse(PathConfinement.confines(ROOT, ROOT.resolve("plugins")));
		assertFalse(PathConfinement.confines(ROOT, Path.of("..")));
		assertFalse(PathConfinement.confines(ROOT, Path.of("../lobby/plugins")));
		assertFalse(PathConfinement.confines(ROOT, Path.of("plugins/../config.yml")));
	}

	@Test
	void placesAPathBelowARootOnlyWhenItIsNotTheRoot() {
		assertTrue(PathConfinement.below(ROOT, ROOT.resolve("plugins")));
		assertTrue(PathConfinement.below(ROOT, ROOT.resolve("plugins/../config.yml")));
		assertFalse(PathConfinement.below(ROOT, ROOT));
		assertFalse(PathConfinement.below(ROOT, ROOT.resolve(".")));
		assertFalse(PathConfinement.below(ROOT, ROOT.resolve("..")));
		assertFalse(PathConfinement.below(ROOT, ROOT.resolveSibling("lobby-other")));
	}

	@Test
	void enclosesTheRootAndWhatLiesBelowIt() {
		assertTrue(PathConfinement.encloses(ROOT, ROOT));
		assertTrue(PathConfinement.encloses(ROOT, ROOT.resolve("bin/java")));
		assertFalse(PathConfinement.encloses(ROOT, ROOT.resolve("../other")));
		assertFalse(PathConfinement.encloses(ROOT, ROOT.resolveSibling("lobby-other")));
	}
}
