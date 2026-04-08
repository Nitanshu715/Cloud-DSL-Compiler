package com.cloudc.compiler;

import com.cloudc.lexer.*;
import com.cloudc.parser.*;
import com.cloudc.ast.ASTNodes.*;
import com.cloudc.semantic.*;
import com.cloudc.optimizer.Optimizer;
import com.cloudc.codegen.dockerfile.DockerfileGenerator;
import com.cloudc.codegen.k8s.K8sGenerator;
import com.cloudc.codegen.aws.AwsGenerator;

import java.util.List;
import java.util.Set;

/**
 * CloudDSL Compiler — Main Orchestrator
 * =======================================
 * Executes all 6 compilation phases in sequence:
 *
 *   Phase 1 — Lexical Analysis   (Lexer)
 *   Phase 2 — Syntax Analysis    (Parser)
 *   Phase 3 — Semantic Analysis  (SemanticAnalyser)
 *   Phase 4 — IR / AST           (built by Parser, validated by Semantic)
 *   Phase 5 — Optimisation       (Optimizer)
 *   Phase 6 — Code Generation    (DockerfileGenerator, K8sGenerator, AwsGenerator)
 *
 * Usage:
 *   CompileResult result = new Compiler().compile(source, Set.of("dockerfile","k8s","aws"), true, false);
 */
public class Compiler {

    private static final Set<String> ALL_TARGETS = Set.of("dockerfile", "k8s", "aws");

    public CompileResult compile(String source, Set<String> targets, boolean optimise, boolean debug) {
        CompileResult result = new CompileResult();
        if (targets == null || targets.isEmpty()) targets = ALL_TARGETS;

        // ── Phase 1: Lexical Analysis ─────────────────────────────────────────
        List<Token> tokens;
        try {
            tokens = new Lexer(source).tokenize();
        } catch (LexicalError e) {
            result.errors.add(e.getMessage());
            return result;
        }

        if (debug) {
            tokens.forEach(t -> result.tokens.add(t.toString()));
        }

        // ── Phase 2: Syntax Analysis ──────────────────────────────────────────
        ProgramNode program;
        try {
            program = new Parser(tokens).parse();
        } catch (SyntaxError e) {
            result.errors.add(e.getMessage());
            return result;
        }

        if (debug) {
            result.astRepr = buildAstRepr(program);
        }

        // ── Phase 3: Semantic Analysis ────────────────────────────────────────
        SemanticAnalyser analyser = new SemanticAnalyser(program);
        try {
            analyser.analyse();
            analyser.getWarnings().forEach(result.warnings::add);
        } catch (SemanticError e) {
            result.errors.addAll(e.errors);
            result.warnings.addAll(e.warnings);
            return result;
        }

        // ── Phase 4: AST / IR (already built above) ───────────────────────────
        // The ProgramNode IS the IR — no separate step needed.

        // ── Phase 5: Optimisation ─────────────────────────────────────────────
        if (optimise) {
            Optimizer opt = new Optimizer();
            program = opt.optimize(program);
            opt.getNotes().forEach(result.optNotes::add);
        }

        // ── Phase 6: Code Generation ──────────────────────────────────────────
        DockerfileGenerator dfGen  = new DockerfileGenerator();
        K8sGenerator        k8sGen = new K8sGenerator();
        AwsGenerator        awsGen = new AwsGenerator();

        result.appCount = program.apps.size();

        for (AppNode app : program.apps) {
            if (targets.contains("dockerfile")) {
                result.addOutput(app.name, "dockerfile", dfGen.generate(app));
            }
            if (targets.contains("k8s")) {
                result.addOutput(app.name, "k8s", k8sGen.generate(app));
            }
            if (targets.contains("aws")) {
                result.addOutput(app.name, "aws", awsGen.generate(app));
            }
        }

        result.success = true;
        return result;
    }

    // ── AST pretty-printer (for --debug output) ───────────────────────────────

    private String buildAstRepr(ProgramNode program) {
        StringBuilder sb = new StringBuilder("ProgramNode\n");
        for (AppNode app : program.apps) {
            sb.append("  └── AppNode(name=\"").append(app.name).append("\")\n");
            if (app.cloud     != null) sb.append("        ├── CloudNode(provider=\"").append(app.cloud.provider).append("\")\n");
            if (app.container != null) sb.append("        ├── ContainerNode(runtime=\"").append(app.container.runtime).append("\")\n");
            if (app.replicas  != null) sb.append("        ├── ReplicaNode(count=").append(app.replicas.count).append(")\n");
            if (app.expose    != null) sb.append("        ├── ExposeNode(port=").append(app.expose.port).append(")\n");
            if (app.health    != null) sb.append("        ├── HealthNode(endpoint=\"").append(app.health.endpoint).append("\")\n");
            if (app.scale     != null) sb.append("        ├── ScaleNode(min=").append(app.scale.minReplicas).append(", max=").append(app.scale.maxReplicas).append(")\n");
            for (var env : app.envs)    sb.append("        ├── EnvNode(key=\"").append(env.key).append("\", value=\"").append(env.value).append("\")\n");
            for (var vol : app.volumes) sb.append("        └── VolumeNode(path=\"").append(vol.path).append("\")\n");
        }
        return sb.toString();
    }
}
