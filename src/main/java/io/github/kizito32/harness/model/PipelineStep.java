package io.github.kizito32.harness.model;

/** Steps where a failure can be injected to exercise the harness's negative paths. */
public enum PipelineStep {
    VALIDATE,
    CONVERT,
    ARCHIVE
}
