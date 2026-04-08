package com.cloudc;

import com.cloudc.lexer.*;
import com.cloudc.parser.*;
import com.cloudc.ast.ASTNodes.*;
import com.cloudc.semantic.*;
import com.cloudc.compiler.*;

import java.util.*;

/**
 * CloudDSL Compiler — Test Suite
 * ================================
 * Self-contained test runner (no JUnit dependency needed).
 * Run:  java -cp out com.cloudc.CompilerTests
 *
 * Tests all 6 compiler phases + end-to-end integration.
 */
public class CompilerTests {

    private static int passed = 0;
    private static int failed = 0;
    private static int total  = 0;

    // ── Simple assertion helpers ──────────────────────────────────────────────

    static void assertTrue(String name, boolean condition) {
        total++;
        if (condition) { passed++; ok(name); }
        else           { failed++; fail(name, "expected true"); }
    }

    static void assertFalse(String name, boolean condition) {
        assertTrue(name, !condition);
    }

    static void assertEqual(String name, Object expected, Object actual) {
        total++;
        if (Objects.equals(expected, actual)) { passed++; ok(name); }
        else { failed++; fail(name, "expected=" + expected + " actual=" + actual); }
    }

    static void assertContains(String name, String haystack, String needle) {
        assertTrue(name + " contains '" + needle + "'", haystack.contains(needle));
    }

    static void assertThrows(String name, Class<? extends Throwable> cls, Runnable r) {
        total++;
        try {
            r.run();
            failed++;
            fail(name, "expected " + cls.getSimpleName() + " but no exception thrown");
        } catch (Throwable t) {
            if (cls.isInstance(t)) { passed++; ok(name); }
            else { failed++; fail(name, "expected " + cls.getSimpleName() + " but got " + t.getClass().getSimpleName()); }
        }
    }

    static void ok(String name)                    { System.out.printf("  \033[92m✓\033[0m  %s%n", name); }
    static void fail(String name, String reason)   { System.out.printf("  \033[91m✗\033[0m  %s  (%s)%n", name, reason); }
    static void section(String title)              { System.out.printf("%n\033[96m\033[1m── %s %s%n\033[0m", title, "─".repeat(40 - title.length())); }

    // ── Helpers ───────────────────────────────────────────────────────────────

    static List<Token> lex(String src)          { return new Lexer(src).tokenize(); }
    static ProgramNode parse(String src)        { return new Parser(lex(src)).parse(); }
    static AppNode     firstApp(String src)     { return parse(src).apps.get(0); }

    // ────────────────────────────────────────────────────────────────────────
    // Phase 1: Lexer Tests
    // ────────────────────────────────────────────────────────────────────────

    static void testLexer() {
        section("Phase 1 — Lexical Analysis (Lexer)");

        // Keywords
        List<Token> t1 = lex("app cloud container replicas expose env volume health scale");
        assertTrue("All 9 keywords recognised",
            t1.stream().filter(t -> t.type == TokenType.KEYWORD).count() == 9);

        // Cloud IDs
        List<Token> t2 = lex("aws azure gcp");
        assertTrue("3 CLOUD_IDs recognised",
            t2.stream().filter(t -> t.type == TokenType.CLOUD_ID).count() == 3);

        // Container IDs
        List<Token> t3 = lex("node python java go ruby php nginx alpine");
        assertTrue("8 CONTAINER_IDs recognised",
            t3.stream().filter(t -> t.type == TokenType.CONTAINER_ID).count() == 8);

        // Integer
        Token intTok = lex("42").get(0);
        assertEqual("INTEGER value=42", "42", intTok.value);
        assertEqual("INTEGER type", TokenType.INTEGER, intTok.type);

        // String double-quote
        Token strTok = lex("\"hello world\"").get(0);
        assertEqual("STRING double-quote value", "hello world", strTok.value);
        assertEqual("STRING type", TokenType.STRING, strTok.type);

        // String single-quote
        Token sqTok = lex("'production'").get(0);
        assertEqual("STRING single-quote value", "production", sqTok.value);

        // Comment ignored
        List<Token> noComment = lex("app # this is ignored\ncloud");
        assertTrue("Comment discarded", noComment.stream().noneMatch(t -> t.value.contains("#")));

        // Identifier
        assertEqual("IDENTIFIER type", TokenType.IDENTIFIER, lex("myApp").get(0).type);

        // EOF always present
        List<Token> withEof = lex("app myApp");
        assertEqual("EOF sentinel present", TokenType.EOF, withEof.get(withEof.size()-1).type);

        // Line tracking
        List<Token> multiLine = lex("app myApp\ncloud aws");
        assertEqual("Line 2 tracked", 2, multiLine.stream()
            .filter(t -> t.value.equals("cloud")).findFirst().get().line);

        // Illegal character
        assertThrows("Illegal '@' raises LexicalError", LexicalError.class,
            () -> lex("app @bad"));

        // Unterminated string
        assertThrows("Unterminated string raises LexicalError", LexicalError.class,
            () -> lex("\"not closed"));
    }

    // ────────────────────────────────────────────────────────────────────────
    // Phase 2: Parser Tests
    // ────────────────────────────────────────────────────────────────────────

    static void testParser() {
        section("Phase 2 — Syntax Analysis (Parser)");

        // Minimal valid app
        AppNode a1 = firstApp("app myApp cloud aws container node");
        assertEqual("Minimal app name", "myApp", a1.name);

        // All directives
        String full = "app x cloud gcp container python replicas 3 expose 8000 health \"/h\" scale 3 9";
        AppNode a2 = firstApp(full);
        assertEqual("cloud.provider",        "gcp",   a2.cloud.provider);
        assertEqual("container.runtime",     "python",a2.container.runtime);
        assertEqual("replicas.count",        3,       a2.replicas.count);
        assertEqual("expose.port",           8000,    a2.expose.port);
        assertEqual("health.endpoint",       "/h",    a2.health.endpoint);
        assertEqual("scale.minReplicas",     3,       a2.scale.minReplicas);
        assertEqual("scale.maxReplicas",     9,       a2.scale.maxReplicas);

        // Multiple apps
        ProgramNode p1 = parse("app a cloud aws container node\napp b cloud gcp container python");
        assertEqual("Two apps parsed", 2, p1.apps.size());

        // Multiple env + volume
        AppNode a3 = firstApp("app x cloud aws container node env K1 \"v1\" env K2 \"v2\" volume \"/data\"");
        assertEqual("Two envs parsed",    2, a3.envs.size());
        assertEqual("One volume parsed",  1, a3.volumes.size());

        // Env key and value
        assertEqual("env key",   "K1",  a3.envs.get(0).key);
        assertEqual("env value", "v1",  a3.envs.get(0).value);

        // Empty program
        assertThrows("Empty program raises SyntaxError", SyntaxError.class, () -> parse(""));

        // Missing app name
        assertThrows("'app cloud aws' raises SyntaxError", SyntaxError.class,
            () -> parse("app cloud aws"));

        // Wrong cloud value
        assertThrows("'cloud digitalocean' raises SyntaxError", SyntaxError.class,
            () -> parse("app x cloud digitalocean container node"));

        // Unsupported container
        assertThrows("'container rust' raises SyntaxError", SyntaxError.class,
            () -> parse("app x cloud aws container rust"));

        // Scale needs two integers
        assertThrows("'scale 2' (missing max) raises SyntaxError", SyntaxError.class,
            () -> parse("app x cloud aws container node scale 2"));
    }

    // ────────────────────────────────────────────────────────────────────────
    // Phase 3: Semantic Analyser Tests
    // ────────────────────────────────────────────────────────────────────────

    static void testSemantic() {
        section("Phase 3 — Semantic Analysis");

        // Valid app passes
        assertTrue("Valid app passes semantic check", runSemantic("app x cloud aws container node replicas 2 expose 3000"));

        // Missing cloud
        assertSemanticFails("Missing 'cloud' fails",
            "app x container node");

        // Missing container
        assertSemanticFails("Missing 'container' fails",
            "app x cloud aws");

        // Port out of range
        assertSemanticFails("Port 99999 fails range check",
            "app x cloud aws container node expose 99999");

        // Replicas = 0
        assertSemanticFails("replicas=0 fails",
            "app x cloud aws container node replicas 0");

        // Scale max < min
        assertSemanticFails("scale max < min fails",
            "app x cloud aws container node scale 10 2");

        // Duplicate app name
        assertSemanticFails("Duplicate app name fails",
            "app x cloud aws container node\napp x cloud gcp container python");

        // Bad health endpoint (no leading /)
        assertSemanticFails("Health endpoint without '/' fails",
            "app x cloud aws container node health \"health\"");

        // Duplicate env key
        assertSemanticFails("Duplicate env key fails",
            "app x cloud aws container node env KEY \"a\" env KEY \"b\"");

        // Single replica warning
        {
            ProgramNode prog = parse("app x cloud aws container node replicas 1");
            SemanticAnalyser sa = new SemanticAnalyser(prog);
            try { sa.analyse(); } catch (SemanticError ignored) {}
            assertTrue("Single replica generates fault-tolerance warning",
                sa.getWarnings().stream().anyMatch(w -> w.contains("fault tolerance")));
        }
    }

    static boolean runSemantic(String src) {
        try {
            new SemanticAnalyser(parse(src)).analyse();
            return true;
        } catch (SemanticError e) {
            return false;
        }
    }

    static void assertSemanticFails(String name, String src) {
        assertThrows(name, SemanticError.class, () -> new SemanticAnalyser(parse(src)).analyse());
    }

    // ────────────────────────────────────────────────────────────────────────
    // Phase 6: Code Generator Tests (via end-to-end compile)
    // ────────────────────────────────────────────────────────────────────────

    static final String SIMPLE = """
        app blogApp
          cloud aws
          container node
          replicas 2
          expose 3000
          env NODE_ENV "production"
          health "/health"
        """;

    static void testCodegen() {
        section("Phase 6 — Code Generation (End-to-End)");

        Compiler c = new Compiler();

        // Dockerfile
        CompileResult r1 = c.compile(SIMPLE, Set.of("dockerfile"), true, false);
        assertTrue("Compile succeeds",               r1.success);
        String df = r1.outputs.get("blogApp").get("dockerfile");
        assertContains("Dockerfile has FROM node",   df, "FROM node");
        assertContains("Dockerfile has EXPOSE 3000", df, "EXPOSE 3000");
        assertContains("Dockerfile has NODE_ENV env",df, "NODE_ENV");
        assertContains("Dockerfile has HEALTHCHECK", df, "HEALTHCHECK");

        // Kubernetes
        CompileResult r2 = c.compile(SIMPLE, Set.of("k8s"), true, false);
        String k8s = r2.outputs.get("blogApp").get("k8s");
        assertContains("K8s has Deployment",         k8s, "kind: Deployment");
        assertContains("K8s has Service",             k8s, "kind: Service");
        assertContains("K8s has replicas: 2",         k8s, "replicas: 2");
        assertContains("K8s has livenessProbe",       k8s, "livenessProbe");
        assertContains("K8s has readinessProbe",      k8s, "readinessProbe");

        // With scale → HPA
        String withScale = SIMPLE + "  scale 2 8\n";
        CompileResult r3 = c.compile(withScale, Set.of("k8s"), true, false);
        String k8sHpa = r3.outputs.get("blogApp").get("k8s");
        assertContains("K8s HPA generated",          k8sHpa, "HorizontalPodAutoscaler");
        assertContains("K8s HPA minReplicas",        k8sHpa, "minReplicas: 2");
        assertContains("K8s HPA maxReplicas",        k8sHpa, "maxReplicas: 8");

        // AWS script
        CompileResult r4 = c.compile(SIMPLE, Set.of("aws"), true, false);
        String aws = r4.outputs.get("blogApp").get("aws");
        assertContains("AWS has ECR login",          aws, "ecr get-login-password");
        assertContains("AWS has ecs create-service", aws, "ecs");
        assertContains("AWS has app name",           aws, "blogapp");

        // All three targets
        CompileResult r5 = c.compile(SIMPLE, Set.of("dockerfile","k8s","aws"), true, false);
        assertTrue("All 3 targets in output", r5.outputs.get("blogApp").size() == 3);

        // Multi-app
        String multi = """
            app frontend cloud aws container nginx replicas 2 expose 80
            app backend  cloud aws container node  replicas 3 expose 5000
            """;
        CompileResult r6 = c.compile(multi, null, true, false);
        assertEqual("Multi-app count", 2, r6.appCount);
        assertTrue("frontend in outputs", r6.outputs.containsKey("frontend"));
        assertTrue("backend in outputs",  r6.outputs.containsKey("backend"));

        // Optimizer injects defaults
        CompileResult r7 = c.compile("app x cloud aws container node", Set.of("dockerfile"), true, false);
        assertTrue("Optimizer runs on minimal app", r7.success && !r7.optNotes.isEmpty());

        // Lexical error caught
        CompileResult e1 = c.compile("app @bad cloud aws", Set.of("dockerfile"), true, false);
        assertFalse("Lexical error → failure",       e1.success);
        assertTrue("Lexical error in errors",        e1.errors.stream().anyMatch(e -> e.contains("LEXICAL")));

        // Syntax error caught
        CompileResult e2 = c.compile("app cloud aws", Set.of("dockerfile"), true, false);
        assertFalse("Syntax error → failure",        e2.success);
        assertTrue("Syntax error in errors",         e2.errors.stream().anyMatch(e -> e.contains("SYNTAX")));

        // Semantic error caught
        CompileResult e3 = c.compile("app x cloud aws", Set.of("dockerfile"), true, false);
        assertFalse("Semantic error → failure",      e3.success);
        assertTrue("Semantic error in errors",       e3.errors.stream().anyMatch(e -> e.contains("SEMANTIC")));
    }

    // ── Main ──────────────────────────────────────────────────────────────────

    public static void main(String[] args) {
        System.out.println("\033[96m\033[1m");
        System.out.println("CloudDSL Compiler — Test Suite");
        System.out.println("═".repeat(55));
        System.out.println("\033[0m");

        testLexer();
        testParser();
        testSemantic();
        testCodegen();

        System.out.println();
        System.out.println("─".repeat(55));
        System.out.printf("\033[1mTotal: %d   ", total);
        System.out.printf("\033[92mPassed: %d\033[0m   ", passed);
        if (failed > 0) System.out.printf("\033[91mFailed: %d\033[0m%n", failed);
        else            System.out.printf("\033[92mFailed: 0\033[0m%n");
        System.out.println();

        if (failed == 0) {
            System.out.println("\033[92m\033[1m✅  All tests passed!\033[0m");
        } else {
            System.out.println("\033[91m\033[1m✗  " + failed + " test(s) failed.\033[0m");
            System.exit(1);
        }
    }
}
