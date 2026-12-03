package io.github.kizito32.harness.web;

import io.github.kizito32.harness.model.ArchivedDocument;
import io.github.kizito32.harness.service.DownstreamArchive;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Read access to the simulated downstream filing system, so tests can confirm data arrived. */
@RestController
@RequestMapping("/downstream/archive")
public class DownstreamController {

    private final DownstreamArchive archive;

    public DownstreamController(DownstreamArchive archive) {
        this.archive = archive;
    }

    @GetMapping
    public List<ArchivedDocument> list() {
        return archive.findAll();
    }

    @GetMapping("/{documentId}")
    public ArchivedDocument get(@PathVariable String documentId) {
        return archive.find(documentId).orElseThrow(() -> new DocumentNotFoundException(documentId));
    }
}
