package io.github.kizito32.harness.service;

import io.github.kizito32.harness.model.PipelineStep;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

@Component
public class FaultRegistry {

    private final Set<PipelineStep> active = ConcurrentHashMap.newKeySet();

    public void enable(PipelineStep step) {
        active.add(step);
    }

    public void disable(PipelineStep step) {
        active.remove(step);
    }

    public boolean isActive(PipelineStep step) {
        return active.contains(step);
    }

    public Set<PipelineStep> activeFaults() {
        return Set.copyOf(active);
    }

    public void clear() {
        active.clear();
    }
}
