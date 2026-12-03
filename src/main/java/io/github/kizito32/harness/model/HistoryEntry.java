package io.github.kizito32.harness.model;

import java.time.Instant;

public record HistoryEntry(DocumentStatus status, String message, Instant timestamp) {
}
