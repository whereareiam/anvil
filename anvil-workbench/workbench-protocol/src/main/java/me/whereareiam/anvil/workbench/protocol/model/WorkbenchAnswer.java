package me.whereareiam.anvil.workbench.protocol.model;

/**
 * A workbench's answer to one {@link WorkbenchRequest}, which names the answer's class. Every answer is a value of
 * the protocol in the package of its request's subject, which is why this root, spanning those packages, cannot
 * itself be sealed; a request whose answer is another family's value answers with a protocol value that carries it.
 */
public interface WorkbenchAnswer {
}
