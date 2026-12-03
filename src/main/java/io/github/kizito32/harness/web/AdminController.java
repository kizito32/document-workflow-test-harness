package io.github.kizito32.harness.web;

import io.github.kizito32.harness.model.PipelineStep;
import io.github.kizito32.harness.service.FaultRegistry;
import io.github.kizito32.harness.service.PipelineService;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Test-support controls: inject a failure at a pipeline step, or reset all state. */
@RestController
@RequestMapping("/admin")
public class AdminController {

    private final FaultRegistry faults;
    private final PipelineService pipeline;

    public AdminController(FaultRegistry faults, PipelineService pipeline) {
        this.faults = faults;
        this.pipeline = pipeline;
    }

    @GetMapping("/faults")
    public Set<PipelineStep> activeFaults() {
        return faults.activeFaults();
    }

    @PostMapping("/faults/{step}")
    public Set<PipelineStep> enableFault(@PathVariable PipelineStep step) {
        faults.enable(step);
        return faults.activeFaults();
    }

    @DeleteMapping("/faults/{step}")
    public Set<PipelineStep> disableFault(@PathVariable PipelineStep step) {
        faults.disable(step);
        return faults.activeFaults();
    }

    @DeleteMapping("/faults")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void clearFaults() {
        faults.clear();
    }

    /** Clears documents, the downstream archive and all injected faults. */
    @PostMapping("/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reset() {
        pipeline.reset();
    }
}
