package io.github.kizito32.harness.web;

import io.github.kizito32.harness.model.DocumentRecord;
import io.github.kizito32.harness.model.HistoryEntry;
import io.github.kizito32.harness.model.SubmitRequest;
import io.github.kizito32.harness.service.DocumentRepository;
import io.github.kizito32.harness.service.PipelineService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/documents")
public class DocumentController {

    private final PipelineService pipeline;
    private final DocumentRepository repository;

    public DocumentController(PipelineService pipeline, DocumentRepository repository) {
        this.pipeline = pipeline;
        this.repository = repository;
    }

    /** Accepts the document and processes it asynchronously, hence 202 rather than 201. */
    @PostMapping
    public ResponseEntity<DocumentRecord> submit(@Valid @RequestBody SubmitRequest request) {
        DocumentRecord record = pipeline.submit(request);
        return ResponseEntity.accepted()
                .location(URI.create("/api/documents/" + record.getId()))
                .body(record);
    }

    @GetMapping
    public List<DocumentRecord> list() {
        return repository.findAll();
    }

    @GetMapping("/{id}")
    public DocumentRecord get(@PathVariable String id) {
        return repository.find(id).orElseThrow(() -> new DocumentNotFoundException(id));
    }

    @GetMapping("/{id}/history")
    public List<HistoryEntry> history(@PathVariable String id) {
        return get(id).getHistory();
    }
}
