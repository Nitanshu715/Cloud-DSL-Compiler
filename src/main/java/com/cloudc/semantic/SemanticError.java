package com.cloudc.semantic;

import java.util.List;

public class SemanticError extends RuntimeException {
    public final List<String> errors;
    public final List<String> warnings;

    public SemanticError(List<String> errors, List<String> warnings) {
        super("Semantic analysis failed with " + errors.size() + " error(s):\n" + String.join("\n", errors));
        this.errors   = errors;
        this.warnings = warnings;
    }
}
