package io.github.kizito32.harness.service;

import io.github.kizito32.harness.model.DocumentRecord;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.stereotype.Repository;

@Repository
public class DocumentRepository {

    private final Map<String, DocumentRecord> documents = new ConcurrentHashMap<>();
    private final List<String> order = new CopyOnWriteArrayList<>();

    public void save(DocumentRecord record) {
        documents.put(record.getId(), record);
        order.add(record.getId());
    }

    public Optional<DocumentRecord> find(String id) {
        return Optional.ofNullable(documents.get(id));
    }

    /** Newest first. */
    public List<DocumentRecord> findAll() {
        List<DocumentRecord> result = new ArrayList<>();
        for (String id : order) {
            DocumentRecord record = documents.get(id);
            if (record != null) {
                result.add(record);
            }
        }
        Collections.reverse(result);
        return result;
    }

    public void clear() {
        documents.clear();
        order.clear();
    }
}
