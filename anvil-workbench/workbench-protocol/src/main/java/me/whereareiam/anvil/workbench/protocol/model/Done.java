package me.whereareiam.anvil.workbench.protocol.model;

import lombok.Value;

/**
 * The answer to a request that has no result besides having been carried out.
 */
@Value
public class Done implements WorkbenchAnswer {
}
