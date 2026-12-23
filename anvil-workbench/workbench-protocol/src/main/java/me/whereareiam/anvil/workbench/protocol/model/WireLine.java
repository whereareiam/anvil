package me.whereareiam.anvil.workbench.protocol.model;

/**
 * One line a workbench connection carries: a {@code ConnectionHeader} that opens it, the workbench's
 * {@code ConnectionAnswer} to that header, and on a control connection the engine's {@code EngineMessage}s and the
 * workbench's {@code ServerMessage}s. These four are every line there is; each is a sealed type or a value of its
 * own subject's package, which is why this root, spanning those packages, cannot itself be sealed.
 */
public interface WireLine {
}
