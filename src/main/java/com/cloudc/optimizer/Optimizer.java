package com.cloudc.optimizer;

import com.cloudc.ast.ASTNodes.*;

import java.util.ArrayList;
import java.util.List;

/**
 * Phase 5: IR Optimisation Pass
 * ==============================
 * Traverses the AST before code generation and applies
 * target-independent improvements.
 *
 * Optimisations:
 *   1. Defaults injection  — replicas=2, expose=8080, health="/health" if absent
 *   2. Auto-scale inference — if replicas >= 2 and scale not set, infer HPA range
 */
public class Optimizer {

    private static final int    DEFAULT_REPLICAS = 2;
    private static final int    DEFAULT_PORT     = 8080;
    private static final String DEFAULT_HEALTH   = "/health";

    private final List<String> notes = new ArrayList<>();

    public ProgramNode optimize(ProgramNode program) {
        for (AppNode app : program.apps) {
            injectDefaults(app);
            inferAutoscale(app);
        }
        return program;
    }

    public List<String> getNotes() { return notes; }

    private void injectDefaults(AppNode app) {
        if (app.replicas == null) {
            app.replicas = new ReplicaNode(DEFAULT_REPLICAS, 0, 0);
            note(app.name, "Injected default replicas=" + DEFAULT_REPLICAS);
        }
        if (app.expose == null) {
            app.expose = new ExposeNode(DEFAULT_PORT, 0, 0);
            note(app.name, "Injected default expose=" + DEFAULT_PORT);
        }
        if (app.health == null) {
            app.health = new HealthNode(DEFAULT_HEALTH, 0, 0);
            note(app.name, "Injected default health='" + DEFAULT_HEALTH + "'");
        }
    }

    private void inferAutoscale(AppNode app) {
        if (app.scale == null && app.replicas != null && app.replicas.count >= 2) {
            int min = app.replicas.count;
            int max = app.replicas.count * 3;
            app.scale = new ScaleNode(min, max, 0, 0);
            note(app.name, String.format(
                "Inferred auto-scale range: min=%d max=%d (3× replica count — tune for your traffic)", min, max));
        }
    }

    private void note(String appName, String msg) {
        notes.add(String.format("[OPTIMIZER] App '%s': %s", appName, msg));
    }
}
