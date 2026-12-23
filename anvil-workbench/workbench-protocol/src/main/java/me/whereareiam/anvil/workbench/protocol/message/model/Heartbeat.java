package me.whereareiam.anvil.workbench.protocol.message.model;

import lombok.Value;

/**
 * Tells the other end of a control connection that this one is still there. Each end sends its own, so neither depends
 * on the other's answers.
 */
@Value
public class Heartbeat implements EngineMessage, ServerMessage {
}
