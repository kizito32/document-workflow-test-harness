package io.github.kizito32.harness.service;

import io.github.kizito32.harness.model.ArchivedDocument;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Component;

/** Stand-in for a separate downstream filing system that the pipeline hands documents to. */
@Component
public class DownstreamArchive {

    private final Map<String, ArchivedDocument> store = new ConcurrentHashMap<>();
    private final AtomicLong sequence = new AtomicLong();

    public ArchivedDocument file(String documentId, String checksum, String format) {
        String reference = String.format("FIL-%06d", sequence.incrementAndGet());
        ArchivedDocument archived = new ArchivedDocument(documentId, checksum, format, reference, Instant.now());
        store.put(documentId, archived);
        return archived;
    }

    public Optional<ArchivedDocument> find(String documentId) {
        return Optional.ofNullable(store.get(documentId));
    }

    public List<ArchivedDocument> findAll() {
        return new ArrayList<>(store.values());
    }

    public void clear() {
        store.clear();
    }
}
