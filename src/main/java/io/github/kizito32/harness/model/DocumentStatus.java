package io.github.kizito32.harness.model;

/** Pipeline steps in order: RECEIVED, VALIDATED, CONVERTED, ARCHIVED. REJECTED and FAILED are terminal. */
public enum DocumentStatus {
    RECEIVED,
    VALIDATED,
    CONVERTED,
    ARCHIVED,
    REJECTED,
    FAILED
}
