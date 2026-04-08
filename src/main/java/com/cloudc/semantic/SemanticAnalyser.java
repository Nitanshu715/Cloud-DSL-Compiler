package com.cloudc.semantic;

import com.cloudc.ast.ASTNodes.*;

import java.util.*;

/**
 * Phase 3: Semantic Analyser
 * ===========================
 * Traverses the AST and validates logical correctness beyond syntax.
 *
 * Checks:
 *   ✓ Mandatory directives: cloud + container required per app
 *   ✓ Port range: 1 – 65535
 *   ✓ Replica count: >= 1
 *   ✓ Scale: min >= 1, max >= min
 *   ✓ App name uniqueness across program
 *   ✓ Env key uniqueness within app
 *   ✓ Health endpoint must start with '/'
 *   ✓ Single-replica fault-tolerance warning
 *   ✓ Privileged port warning (22, 80, 443, 3306, 5432)
 *
 * Produces:
 *   - SymbolTable  (Map<String, AppRecord>)
 *   - List<String> errors
 *   - List<String> warnings
 */
public class SemanticAnalyser {

    private static final Set<Integer> PRIVILEGED_PORTS = Set.of(22, 80, 443, 3306, 5432, 27017, 6379);

    private final ProgramNode           program;
    private final List<String>          errors   = new ArrayList<>();
    private final List<String>          warnings = new ArrayList<>();
    private final Map<String, AppRecord> symbolTable = new LinkedHashMap<>();

    public SemanticAnalyser(ProgramNode program) {
        this.program = program;
    }

    // ── Public API ────────────────────────────────────────────────────────────

    public Map<String, AppRecord> analyse() {
        Map<String, Integer> seenNames = new LinkedHashMap<>();

        for (AppNode app : program.apps) {
            // Uniqueness check
            if (seenNames.containsKey(app.name)) {
                error(String.format(
                    "Duplicate app name '%s' — already declared at line %d",
                    app.name, seenNames.get(app.name)), app.line, app.column);
            } else {
                seenNames.put(app.name, app.line);
            }
            checkApp(app);
        }

        if (!errors.isEmpty()) {
            throw new SemanticError(errors, warnings);
        }
        return symbolTable;
    }

    public List<String> getWarnings() { return warnings; }

    // ── App validation ────────────────────────────────────────────────────────

    private void checkApp(AppNode app) {
        AppRecord rec = new AppRecord(app.name);

        // Mandatory: cloud
        if (app.cloud == null) {
            error(String.format("App '%s' is missing mandatory 'cloud' directive", app.name), app.line, app.column);
        } else {
            rec.cloud = app.cloud.provider;
        }

        // Mandatory: container
        if (app.container == null) {
            error(String.format("App '%s' is missing mandatory 'container' directive", app.name), app.line, app.column);
        } else {
            rec.container = app.container.runtime;
        }

        // replicas
        if (app.replicas != null) {
            int r = app.replicas.count;
            if (r < 1) {
                error(String.format("'replicas' must be >= 1, got %d", r), app.replicas.line, app.replicas.column);
            } else if (r == 1) {
                warn(String.format(
                    "App '%s' has replicas=1 — single-replica deployments have no fault tolerance. Consider replicas >= 2.",
                    app.name), app.replicas.line, app.replicas.column);
            }
            rec.replicas = r;
        }

        // expose / port
        if (app.expose != null) {
            int p = app.expose.port;
            if (p < 1 || p > 65535) {
                error(String.format("Port %d is out of valid range (1–65535)", p), app.expose.line, app.expose.column);
            } else if (PRIVILEGED_PORTS.contains(p)) {
                warn(String.format(
                    "Port %d is a privileged/well-known port. Ensure the container process has permission to bind it.", p),
                    app.expose.line, app.expose.column);
            }
            rec.port = p;
        }

        // scale
        if (app.scale != null) {
            int mn = app.scale.minReplicas;
            int mx = app.scale.maxReplicas;
            if (mn < 1) error(String.format("'scale' minimum (%d) must be >= 1", mn), app.scale.line, app.scale.column);
            if (mx < mn) error(String.format("'scale' max (%d) must be >= min (%d)", mx, mn), app.scale.line, app.scale.column);
            rec.scaleMin = mn;
            rec.scaleMax = mx;
        }

        // health
        if (app.health != null) {
            String ep = app.health.endpoint;
            if (!ep.startsWith("/")) {
                error(String.format("Health endpoint must start with '/', got '%s'", ep), app.health.line, app.health.column);
            }
            rec.health = ep;
        }

        // env keys
        Map<String, Integer> seenKeys = new LinkedHashMap<>();
        for (EnvNode env : app.envs) {
            if (seenKeys.containsKey(env.key)) {
                error(String.format("Duplicate env key '%s' in app '%s'", env.key, app.name), env.line, env.column);
            } else {
                seenKeys.put(env.key, env.line);
            }
            if (!env.key.equals(env.key.toUpperCase())) {
                warn(String.format("Env key '%s' should use UPPER_SNAKE_CASE convention", env.key), env.line, env.column);
            }
            rec.envs.put(env.key, env.value);
        }

        // volumes
        for (VolumeNode vol : app.volumes) rec.volumes.add(vol.path);

        symbolTable.put(app.name, rec);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private void error(String msg, int line, int col) {
        errors.add(String.format("[SEMANTIC ERROR] Line %d, Col %d: %s", line, col, msg));
    }

    private void warn(String msg, int line, int col) {
        warnings.add(String.format("[WARNING] Line %d, Col %d: %s", line, col, msg));
    }

    // ── Symbol Table Record ───────────────────────────────────────────────────

    public static class AppRecord {
        public String              name;
        public String              cloud     = "";
        public String              container = "";
        public int                 replicas  = 2;
        public int                 port      = 8080;
        public String              health    = "/health";
        public int                 scaleMin  = 0;
        public int                 scaleMax  = 0;
        public Map<String, String> envs      = new LinkedHashMap<>();
        public List<String>        volumes   = new ArrayList<>();

        public AppRecord(String name) { this.name = name; }
    }
}
