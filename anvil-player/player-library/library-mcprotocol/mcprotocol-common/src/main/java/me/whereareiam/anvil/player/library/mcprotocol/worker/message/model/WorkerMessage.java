package me.whereareiam.anvil.player.library.mcprotocol.worker.message.model;

import com.fasterxml.jackson.annotation.JsonTypeInfo;

/**
 * A correlated response, readiness announcement, or player event from the child process. Their fields tell them apart,
 * so none names its kind.
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NONE)
public sealed interface WorkerMessage permits WorkerResponse, WorkerReady, WorkerEvent {
}
