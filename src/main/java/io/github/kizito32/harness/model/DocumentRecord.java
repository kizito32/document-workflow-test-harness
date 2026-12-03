package io.github.kizito32.harness.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A document moving through the pipeline. State changes go through {@link #advance}. */
public class DocumentRecord {

    private final String id;
    private final String title;
    private final DocumentType type;
    private final String checksum;
    private final Instant createdAt = Instant.now();
    private final List<HistoryEntry> history = new ArrayList<>();
    private DocumentStatus status;
    private String convertedFormat;

    @JsonIgnore
    private final String content;

    public DocumentRecord(String id, String title, DocumentType type, String content, String checksum) {
        this.id = id;
        this.title = title;
        this.type = type;
        this.content = content;
        this.checksum = checksum;
    }

    public synchronized void advance(DocumentStatus newStatus, String message) {
        this.status = newStatus;
        this.history.add(new HistoryEntry(newStatus, message, Instant.now()));
    }

    public String getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public DocumentType getType() {
        return type;
    }

    public String getChecksum() {
        return checksum;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    @JsonIgnore
    public String getContent() {
        return content;
    }

    public synchronized DocumentStatus getStatus() {
        return status;
    }

    public synchronized String getConvertedFormat() {
        return convertedFormat;
    }

    public synchronized void setConvertedFormat(String convertedFormat) {
        this.convertedFormat = convertedFormat;
    }

    public synchronized List<HistoryEntry> getHistory() {
        return Collections.unmodifiableList(new ArrayList<>(history));
    }
}
