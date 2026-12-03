package io.github.kizito32.harness.service;

import io.github.kizito32.harness.model.ArchivedDocument;
import io.github.kizito32.harness.model.DocumentRecord;
import io.github.kizito32.harness.model.DocumentStatus;
import io.github.kizito32.harness.model.PipelineStep;
import io.github.kizito32.harness.model.SubmitRequest;
import jakarta.annotation.PreDestroy;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Runs each submitted document through RECEIVED, VALIDATED, CONVERTED and ARCHIVED on a
 * background thread, recording every transition in the document's history.
 */
@Service
public class PipelineService {

    static final int MIN_CONTENT_LENGTH = 10;

    private static final Logger log = LoggerFactory.getLogger(PipelineService.class);

    private final DocumentRepository repository;
    private final DownstreamArchive archive;
    private final FaultRegistry faults;
    private final long stepDelayMs;
    private final ExecutorService executor = Executors.newFixedThreadPool(4, runnable -> {
        Thread thread = new Thread(runnable, "pipeline-worker");
        thread.setDaemon(true);
        return thread;
    });

    public PipelineService(DocumentRepository repository,
                           DownstreamArchive archive,
                           FaultRegistry faults,
                           @Value("${harness.step-delay-ms:150}") long stepDelayMs) {
        this.repository = repository;
        this.archive = archive;
        this.faults = faults;
        this.stepDelayMs = stepDelayMs;
    }

    public DocumentRecord submit(SubmitRequest request) {
        DocumentRecord record = new DocumentRecord(
                UUID.randomUUID().toString(),
                request.title().trim(),
                request.type(),
                request.content(),
                Checksums.sha256(request.content()));
        record.advance(DocumentStatus.RECEIVED, "Document received");
        repository.save(record);
        executor.execute(() -> process(record));
        return record;
    }

    public void reset() {
        repository.clear();
        archive.clear();
        faults.clear();
    }

    private void process(DocumentRecord record) {
        try {
            pause();
            if (faults.isActive(PipelineStep.VALIDATE)) {
                record.advance(DocumentStatus.FAILED, "Fault injected at step VALIDATE");
                return;
            }
            if (record.getContent().trim().length() < MIN_CONTENT_LENGTH) {
                record.advance(DocumentStatus.REJECTED,
                        "Content is shorter than " + MIN_CONTENT_LENGTH + " characters");
                return;
            }
            record.advance(DocumentStatus.VALIDATED, "Validation passed");

            pause();
            if (faults.isActive(PipelineStep.CONVERT)) {
                record.advance(DocumentStatus.FAILED, "Fault injected at step CONVERT");
                return;
            }
            record.setConvertedFormat("PDF/A");
            record.advance(DocumentStatus.CONVERTED, "Converted to PDF/A");

            pause();
            if (faults.isActive(PipelineStep.ARCHIVE)) {
                record.advance(DocumentStatus.FAILED, "Fault injected at step ARCHIVE");
                return;
            }
            ArchivedDocument filed = archive.file(record.getId(), record.getChecksum(), record.getConvertedFormat());
            record.advance(DocumentStatus.ARCHIVED, "Filed as " + filed.filingReference());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException e) {
            log.error("Pipeline failed for document {}", record.getId(), e);
            record.advance(DocumentStatus.FAILED, "Unexpected error: " + e.getMessage());
        }
    }

    private void pause() throws InterruptedException {
        if (stepDelayMs > 0) {
            Thread.sleep(stepDelayMs);
        }
    }

    @PreDestroy
    void shutdown() {
        executor.shutdownNow();
    }
}
