package io.github.kizito32.harness.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record SubmitRequest(
        @NotBlank(message = "title must not be blank") @Size(max = 120, message = "title must be at most 120 characters") String title,
        @NotNull(message = "type is required (INVOICE, CONTRACT or RECEIPT)") DocumentType type,
        @NotBlank(message = "content must not be blank") String content) {
}
