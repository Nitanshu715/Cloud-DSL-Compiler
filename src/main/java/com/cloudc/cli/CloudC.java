package com.cloudc.cli;

import com.cloudc.compiler.Compiler;
import com.cloudc.compiler.CompileResult;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/**
 * CloudDSL Compiler — CLI Entry Point
 * =====================================
 * Usage:
 *   java -jar cloudc.jar <file.dsl>                   compile all targets
 *   java -jar cloudc.jar <file.dsl> --target dockerfile
 *   java -jar cloudc.jar <file.dsl> --target k8s
 *   java -jar cloudc.jar <file.dsl> --target aws
 *   java -jar cloudc.jar <file.dsl> --out ./output    write to directory
 *   java -jar cloudc.jar <file.dsl> --debug            show token stream + AST
 *   java -jar cloudc.jar <file.dsl> --no-optimize      skip optimization pass
 */
public class CloudC {

    // ── ANSI colours ─────────────────────────────────────────────────────────
    private static final String RESET  = "\033[0m";
    private static final String BOLD   = "\033[1m";
    private static final String DIM    = "\033[2m";
    private static final String RED    = "\033[91m";
    private static final String GREEN  = "\033[92m";
    private static final String YELLOW = "\033[93m";
    private static final String BLUE   = "\033[94m";
    private static final String CYAN   = "\033[96m";
    private static final String WHITE  = "\033[97m";

    // ── File name mapping ─────────────────────────────────────────────────────
    private static final Map<String, String> FILENAMES = Map.of(
        "dockerfile", "Dockerfile",
        "k8s",        "k8s.yaml",
        "aws",        "deploy_aws.sh"
    );

    public static void main(String[] args) throws IOException {
        printBanner();

        if (args.length == 0) {
            printUsage();
            System.exit(1);
        }

        // ── Parse CLI arguments ───────────────────────────────────────────────
        String  filePath   = null;
        String  targetArg  = "all";
        String  outDir     = null;
        boolean debug      = false;
        boolean noOptimize = false;

        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--target"      -> { if (i + 1 < args.length) targetArg  = args[++i]; }
                case "--out"         -> { if (i + 1 < args.length) outDir     = args[++i]; }
                case "--debug"       -> debug      = true;
                case "--no-optimize" -> noOptimize = true;
                case "--help", "-h"  -> { printUsage(); return; }
                default              -> { if (!args[i].startsWith("--")) filePath = args[i]; }
            }
        }

        if (filePath == null) {
            System.err.println(RED + "  ✗ No input file specified." + RESET);
            printUsage();
            System.exit(1);
        }

        Path srcPath = Path.of(filePath);
        if (!Files.exists(srcPath)) {
            System.err.println(RED + "  ✗ File not found: " + filePath + RESET);
            System.exit(1);
        }

        String source  = Files.readString(srcPath);
        Path   outPath = outDir != null ? Path.of(outDir) : srcPath.getParent();
        if (outPath == null) outPath = Path.of(".");

        Set<String> targets = targetArg.equals("all")
            ? Set.of("dockerfile", "k8s", "aws")
            : Set.of(targetArg);

        // ── Print pipeline header ─────────────────────────────────────────────
        System.out.println(DIM + "  Source  : " + srcPath.toAbsolutePath() + RESET);
        System.out.println(DIM + "  Targets : " + String.join(", ", targets) + RESET);
        System.out.println(DIM + "  Output  : " + outPath.toAbsolutePath() + RESET);
        System.out.println();

        printPhases();
        System.out.println();

        // ── Run compiler ──────────────────────────────────────────────────────
        CompileResult result = new Compiler().compile(source, targets, !noOptimize, debug);

        // ── Print errors ──────────────────────────────────────────────────────
        if (!result.success) {
            System.out.println(RED + BOLD + "  COMPILATION FAILED" + RESET + "\n");
            result.errors.forEach(e -> System.out.println("  " + RED + e + RESET));
            System.out.println();
            System.exit(1);
        }

        // ── Debug output ──────────────────────────────────────────────────────
        if (debug) {
            System.out.println(CYAN + BOLD + "── Token Stream " + "─".repeat(40) + RESET);
            result.tokens.forEach(t -> System.out.println("  " + DIM + t + RESET));
            System.out.println();
            System.out.println(CYAN + BOLD + "── Abstract Syntax Tree " + "─".repeat(32) + RESET);
            System.out.println("  " + result.astRepr.replace("\n", "\n  "));
            System.out.println();
        }

        // ── Warnings ──────────────────────────────────────────────────────────
        if (result.hasWarnings()) {
            System.out.println(YELLOW + BOLD + "Warnings:" + RESET);
            result.warnings.forEach(w -> System.out.println("  " + YELLOW + w + RESET));
            System.out.println();
        }

        // ── Optimizer notes ───────────────────────────────────────────────────
        if (!result.optNotes.isEmpty()) {
            System.out.println(BLUE + BOLD + "Optimizer Notes:" + RESET);
            result.optNotes.forEach(n -> System.out.println("  " + BLUE + n + RESET));
            System.out.println();
        }

        // ── Write output files ────────────────────────────────────────────────
        System.out.println(GREEN + BOLD + "Output Files:" + RESET);

        for (Map.Entry<String, Map<String, String>> appEntry : result.outputs.entrySet()) {
            String appName    = appEntry.getKey();
            Path   appOutDir  = outPath.resolve(appName);
            Files.createDirectories(appOutDir);

            for (Map.Entry<String, String> outEntry : appEntry.getValue().entrySet()) {
                String target   = outEntry.getKey();
                String content  = outEntry.getValue();
                String filename = FILENAMES.getOrDefault(target, target + ".txt");
                Path   outFile  = appOutDir.resolve(filename);

                Files.writeString(outFile, content);

                // Make shell scripts executable
                if (target.equals("aws")) {
                    outFile.toFile().setExecutable(true);
                }

                long bytes = content.getBytes().length;
                System.out.printf("  %s✓%s  %s/%s  %s(%d bytes)%s%n",
                    GREEN, RESET, appName, filename, DIM, bytes, RESET);
            }
        }

        System.out.println();
        System.out.printf("  %s%s✅  Compilation successful — %d app(s) compiled%s%n%n",
            GREEN, BOLD, result.appCount, RESET);
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private static void printBanner() {
        System.out.println(CYAN + BOLD);
        System.out.println("  ██████╗██╗      ██████╗ ██╗   ██╗██████╗  ██████╗");
        System.out.println(" ██╔════╝██║     ██╔═══██╗██║   ██║██╔══██╗██╔════╝");
        System.out.println(" ██║     ██║     ██║   ██║██║   ██║██║  ██║██║     ");
        System.out.println(" ██║     ██║     ██║   ██║██║   ██║██║  ██║██║     ");
        System.out.println(" ╚██████╗███████╗╚██████╔╝╚██████╔╝██████╔╝╚██████╗");
        System.out.println("  ╚═════╝╚══════╝ ╚═════╝  ╚═════╝ ╚═════╝  ╚═════╝");
        System.out.println(RESET + DIM + "  Cloud Deployment DSL Compiler  |  v1.0.0  |  Java 21");
        System.out.println("  Nitanshu Tak  •  UPES  •  Patent Pending" + RESET);
        System.out.println();
    }

    private static void printPhases() {
        String[] phases = {
            "① Lexical Analysis   (DFA Tokenizer)",
            "② Syntax Analysis    (Recursive Descent Parser)",
            "③ Semantic Analysis  (Symbol Table + Validation)",
            "④ IR / AST           (Abstract Syntax Tree)",
            "⑤ Optimisation       (Defaults + Auto-scale Inference)",
            "⑥ Code Generation    (Multi-target Backend)"
        };
        for (String p : phases) {
            System.out.println("  " + YELLOW + "◉" + RESET + " " + p);
        }
    }

    private static void printUsage() {
        System.out.println(BOLD + "Usage:" + RESET);
        System.out.println("  java -jar cloudc.jar <file.dsl> [options]");
        System.out.println();
        System.out.println(BOLD + "Options:" + RESET);
        System.out.println("  --target <dockerfile|k8s|aws>   Output target  (default: all)");
        System.out.println("  --out    <directory>             Output directory (default: alongside input)");
        System.out.println("  --debug                          Show token stream and AST");
        System.out.println("  --no-optimize                    Skip optimisation pass");
        System.out.println("  --help                           Show this message");
        System.out.println();
        System.out.println(BOLD + "Examples:" + RESET);
        System.out.println("  java -jar cloudc.jar app.dsl");
        System.out.println("  java -jar cloudc.jar app.dsl --target k8s --out ./output");
        System.out.println("  java -jar cloudc.jar app.dsl --debug");
        System.out.println();
    }
}
