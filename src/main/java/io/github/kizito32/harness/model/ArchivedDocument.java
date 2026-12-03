package io.github.kizito32.harness.model;

import java.time.Instant;

/** What the downstream filing system holds for a document once it has been archived. */
public record ArchivedDocument(
        String documentId,
        String checksum,
        String format,
        String filingReference,
        Instant archivedAt) {
}
