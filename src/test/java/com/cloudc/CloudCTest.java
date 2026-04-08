package com.cloudc;

import com.cloudc.lexer.*;
import com.cloudc.parser.*;
import com.cloudc.ast.ASTNodes.*;
import com.cloudc.semantic.*;
import com.cloudc.compiler.*;

import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * CloudDSL Compiler — JUnit 5 Test Suite
 * ========================================
 * Run with Maven: mvn test
 * Run with Gradle: gradle test
 *
 * Covers all 6 compiler phases with 45+ test cases.
 */
@DisplayName("CloudDSL Compiler Test Suite")
public class CloudCTest {

    // ── Helpers ───────────────────────────────────────────────────────────────

    private List<Token> lex(String src)     { return new Lexer(src).tokenize(); }
    private ProgramNode parse(String src)   { return new Parser(lex(src)).parse(); }
    private AppNode     app(String src)     { return parse(src).apps.get(0); }
    private CompileResult compile(String s) { return new Compiler().compile(s, null, true, false); }

    private static final String SIMPLE = """
        app blogApp
          cloud aws
          container node
          replicas 2
          expose 3000
          env NODE_ENV "production"
          env DB_URL "mongodb://db:27017/blog"
          health "/api/health"
          scale 2 8
        """;

    private static final String MULTI = """
        app frontend cloud aws container nginx replicas 2 expose 80 health "/index.html"
        app backend  cloud aws container node  replicas 3 expose 5000 health "/api/health"
        """;

    // ════════════════════════════════════════════════════════════════════════
    // Phase 1: Lexer
    // ════════════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("Phase 1 — Lexical Analysis")
    class LexerTests {

        @Test @DisplayName("Recognises all 9 keywords")
        void allKeywords() {
            var tokens = lex("app cloud container replicas expose env volume health scale");
            assertEquals(9, tokens.stream().filter(t -> t.type == TokenType.KEYWORD).count());
        }

        @ParameterizedTest(name = "CLOUD_ID: {0}")
        @ValueSource(strings = {"aws", "azure", "gcp"})
        void cloudIds(String provider) {
            assertEquals(TokenType.CLOUD_ID, lex(provider).get(0).type);
        }

        @ParameterizedTest(name = "CONTAINER_ID: {0}")
        @ValueSource(strings = {"node","python","java","go","ruby","php","nginx","alpine"})
        void containerIds(String rt) {
            assertEquals(TokenType.CONTAINER_ID, lex(rt).get(0).type);
        }

        @Test @DisplayName("Parses integer tokens")
        void integer() {
            var t = lex("42").get(0);
            assertEquals(TokenType.INTEGER, t.type);
            assertEquals("42", t.value);
        }

        @Test @DisplayName("Parses double-quoted string")
        void stringDoubleQuote() {
            var t = lex("\"hello world\"").get(0);
            assertEquals(TokenType.STRING, t.type);
            assertEquals("hello world", t.value);
        }

        @Test @DisplayName("Parses single-quoted string")
        void stringSingleQuote() {
            var t = lex("'production'").get(0);
            assertEquals(TokenType.STRING, t.type);
            assertEquals("production", t.value);
        }

        @Test @DisplayName("Comments are discarded")
        void commentIgnored() {
            var tokens = lex("app # this comment should vanish\ncloud");
            assertTrue(tokens.stream().noneMatch(t -> t.value.contains("#")));
            assertTrue(tokens.stream().anyMatch(t -> t.value.equals("cloud")));
        }

        @Test @DisplayName("Identifier recognised")
        void identifier() {
            assertEquals(TokenType.IDENTIFIER, lex("myApp").get(0).type);
        }

        @Test @DisplayName("Hyphenated identifier recognised")
        void hyphenatedIdentifier() {
            var t = lex("my-app-name").get(0);
            assertEquals(TokenType.IDENTIFIER, t.type);
            assertEquals("my-app-name", t.value);
        }

        @Test @DisplayName("EOF sentinel always present")
        void eofPresent() {
            var tokens = lex("app myApp");
            assertEquals(TokenType.EOF, tokens.get(tokens.size()-1).type);
        }

        @Test @DisplayName("Tracks line numbers across newlines")
        void lineTracking() {
            var tokens = lex("app myApp\ncloud aws");
            int cloudLine = tokens.stream()
                .filter(t -> t.value.equals("cloud")).findFirst().get().line;
            assertEquals(2, cloudLine);
        }

        @Test @DisplayName("Tracks column numbers")
        void columnTracking() {
            var tokens = lex("app myApp");
            assertEquals(1, tokens.get(0).column);   // 'app'   at col 1
            assertEquals(5, tokens.get(1).column);   // 'myApp' at col 5
        }

        @Test @DisplayName("Illegal character raises LexicalError")
        void illegalChar() {
            assertThrows(LexicalError.class, () -> lex("app @bad"));
        }

        @Test @DisplayName("Unterminated string raises LexicalError")
        void unterminatedString() {
            assertThrows(LexicalError.class, () -> lex("\"not closed"));
        }

        @Test @DisplayName("Newline inside string raises LexicalError")
        void newlineInString() {
            assertThrows(LexicalError.class, () -> lex("\"bad\nstring\""));
        }
    }

    // ════════════════════════════════════════════════════════════════════════
    // Phase 2: Parser
    // ════════════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("Phase 2 — Syntax Analysis")
    class ParserTests {

        @Test @DisplayName("Minimal valid app parses")
        void minimalApp() {
            var a = app("app x cloud aws container node");
            assertEquals("x", a.name);
            assertNotNull(a.cloud);
            assertNotNull(a.container);
        }

        @Test @DisplayName("All directives parsed correctly")
        void allDirectives() {
            var a = app("app x cloud gcp container python replicas 3 expose 8000 health \"/h\" scale 3 9");
            assertEquals("gcp",     a.cloud.provider);
            assertEquals("python",  a.container.runtime);
            assertEquals(3,         a.replicas.count);
            assertEquals(8000,      a.expose.port);
            assertEquals("/h",      a.health.endpoint);
            assertEquals(3,         a.scale.minReplicas);
            assertEquals(9,         a.scale.maxReplicas);
        }

        @Test @DisplayName("Multiple apps parsed")
        void multipleApps() {
            var prog = parse("app a cloud aws container node\napp b cloud gcp container python");
            assertEquals(2, prog.apps.size());
            assertEquals("a", prog.apps.get(0).name);
            assertEquals("b", prog.apps.get(1).name);
        }

        @Test @DisplayName("Multiple env directives accumulated")
        void multipleEnvs() {
            var a = app("app x cloud aws container node env K1 \"v1\" env K2 \"v2\" env K3 \"v3\"");
            assertEquals(3, a.envs.size());
            assertEquals("K1", a.envs.get(0).key);
            assertEquals("v1", a.envs.get(0).value);
        }

        @Test @DisplayName("Multiple volume directives accumulated")
        void multipleVolumes() {
            var a = app("app x cloud aws container node volume \"/data\" volume \"/logs\"");
            assertEquals(2, a.volumes.size());
        }

        @Test @DisplayName("Empty program raises SyntaxError")
        void emptyProgram() {
            assertThrows(SyntaxError.class, () -> parse(""));
        }

        @Test @DisplayName("Missing app name raises SyntaxError")
        void missingAppName() {
            assertThrows(SyntaxError.class, () -> parse("app cloud aws"));
        }

        @Test @DisplayName("Wrong cloud value raises SyntaxError")
        void wrongCloudValue() {
            assertThrows(SyntaxError.class, () -> parse("app x cloud heroku container node"));
        }

        @Test @DisplayName("Wrong container value raises SyntaxError")
        void wrongContainerValue() {
            assertThrows(SyntaxError.class, () -> parse("app x cloud aws container rust"));
        }

        @Test @DisplayName("scale requires two integers")
        void scaleTwoIntegers() {
            assertThrows(SyntaxError.class, () -> parse("app x cloud aws container node scale 2"));
        }

        @Test @DisplayName("env requires identifier + string")
        void envRequiresKeyAndValue() {
            assertThrows(SyntaxError.class, () -> parse("app x cloud aws container node env"));
        }

        @Test @DisplayName("Unknown directive raises SyntaxError")
        void unknownDirective() {
            assertThrows(SyntaxError.class, () -> parse("app x cloud aws container node memory 512"));
        }
    }

    // ════════════════════════════════════════════════════════════════════════
    // Phase 3: Semantic Analyser
    // ════════════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("Phase 3 — Semantic Analysis")
    class SemanticTests {

        private void assertSemanticFails(String src) {
            assertThrows(SemanticError.class,
                () -> new SemanticAnalyser(parse(src)).analyse());
        }

        private boolean semanticPasses(String src) {
            try { new SemanticAnalyser(parse(src)).analyse(); return true; }
            catch (SemanticError e) { return false; }
        }

        @Test @DisplayName("Valid app passes all checks")
        void validApp() {
            assertTrue(semanticPasses("app x cloud aws container node replicas 2 expose 3000"));
        }

        @Test @DisplayName("Missing cloud fails")
        void missingCloud() {
            assertSemanticFails("app x container node");
        }

        @Test @DisplayName("Missing container fails")
        void missingContainer() {
            assertSemanticFails("app x cloud aws");
        }

        @Test @DisplayName("Port 0 fails range check")
        void portZero() {
            assertSemanticFails("app x cloud aws container node expose 0");
        }

        @Test @DisplayName("Port 99999 fails range check")
        void portTooHigh() {
            assertSemanticFails("app x cloud aws container node expose 99999");
        }

        @Test @DisplayName("Port 65535 is valid maximum")
        void portMaxValid() {
            assertTrue(semanticPasses("app x cloud aws container node expose 65535"));
        }

        @Test @DisplayName("replicas 0 fails")
        void replicasZero() {
            assertSemanticFails("app x cloud aws container node replicas 0");
        }

        @Test @DisplayName("scale max < min fails")
        void scaleMaxLessThanMin() {
            assertSemanticFails("app x cloud aws container node scale 10 2");
        }

        @Test @DisplayName("scale min == max is valid")
        void scaleMinEqualsMax() {
            assertTrue(semanticPasses("app x cloud aws container node scale 3 3"));
        }

        @Test @DisplayName("Duplicate app name fails")
        void duplicateAppName() {
            assertSemanticFails("app x cloud aws container node\napp x cloud gcp container python");
        }

        @Test @DisplayName("Health endpoint without leading slash fails")
        void healthBadPath() {
            assertSemanticFails("app x cloud aws container node health \"health\"");
        }

        @Test @DisplayName("Health endpoint starting with slash is valid")
        void healthGoodPath() {
            assertTrue(semanticPasses("app x cloud aws container node health \"/health\""));
        }

        @Test @DisplayName("Duplicate env key fails")
        void duplicateEnvKey() {
            assertSemanticFails("app x cloud aws container node env K \"a\" env K \"b\"");
        }

        @Test @DisplayName("Single replica generates warning")
        void singleReplicaWarning() {
            var prog = parse("app x cloud aws container node replicas 1");
            var sa   = new SemanticAnalyser(prog);
            try { sa.analyse(); } catch (SemanticError ignored) {}
            assertTrue(sa.getWarnings().stream().anyMatch(w -> w.contains("fault tolerance")));
        }

        @Test @DisplayName("Privileged port 80 generates warning")
        void privilegedPortWarning() {
            var prog = parse("app x cloud aws container nginx expose 80");
            var sa   = new SemanticAnalyser(prog);
            try { sa.analyse(); } catch (SemanticError ignored) {}
            assertTrue(sa.getWarnings().stream().anyMatch(w -> w.contains("privileged")));
        }

        @Test @DisplayName("Symbol table populated for valid app")
        void symbolTablePopulated() {
            var st = new SemanticAnalyser(parse("app x cloud aws container node replicas 3 expose 8080")).analyse();
            assertTrue(st.containsKey("x"));
            assertEquals("aws",  st.get("x").cloud);
            assertEquals("node", st.get("x").container);
        }
    }

    // ════════════════════════════════════════════════════════════════════════
    // Phase 6: Code Generation (via end-to-end compile)
    // ════════════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("Phase 6 — Code Generation (End-to-End)")
    class CodeGenTests {

        @Test @DisplayName("Compile succeeds on valid DSL")
        void compileSuccess() {
            assertTrue(compile(SIMPLE).success);
        }

        @Test @DisplayName("Dockerfile: correct base image for node")
        void dockerfileNodeBase() {
            var df = compile(SIMPLE).outputs.get("blogApp").get("dockerfile");
            assertTrue(df.contains("FROM node:20-alpine"));
        }

        @Test @DisplayName("Dockerfile: EXPOSE port is correct")
        void dockerfileExposePort() {
            var df = compile(SIMPLE).outputs.get("blogApp").get("dockerfile");
            assertTrue(df.contains("EXPOSE 3000"));
        }

        @Test @DisplayName("Dockerfile: ENV vars injected")
        void dockerfileEnvVars() {
            var df = compile(SIMPLE).outputs.get("blogApp").get("dockerfile");
            assertTrue(df.contains("ENV NODE_ENV=\"production\""));
            assertTrue(df.contains("ENV DB_URL="));
        }

        @Test @DisplayName("Dockerfile: HEALTHCHECK present")
        void dockerfileHealthcheck() {
            var df = compile(SIMPLE).outputs.get("blogApp").get("dockerfile");
            assertTrue(df.contains("HEALTHCHECK"));
            assertTrue(df.contains("/api/health"));
        }

        @Test @DisplayName("Dockerfile: layer cache optimisation (deps first)")
        void dockerfileLayerCache() {
            var df = compile(SIMPLE).outputs.get("blogApp").get("dockerfile");
            int copyDepsIdx = df.indexOf("package*.json");
            int copyAppIdx  = df.indexOf("COPY . .");
            assertTrue(copyDepsIdx < copyAppIdx, "Deps must be copied before full source");
        }

        @Test @DisplayName("Kubernetes: Deployment manifest generated")
        void k8sDeployment() {
            var k8s = compile(SIMPLE).outputs.get("blogApp").get("k8s");
            assertTrue(k8s.contains("kind: Deployment"));
            assertTrue(k8s.contains("replicas: 2"));
        }

        @Test @DisplayName("Kubernetes: Service manifest generated")
        void k8sService() {
            var k8s = compile(SIMPLE).outputs.get("blogApp").get("k8s");
            assertTrue(k8s.contains("kind: Service"));
            assertTrue(k8s.contains("kind: ClusterIP") || k8s.contains("type: ClusterIP"));
        }

        @Test @DisplayName("Kubernetes: liveness and readiness probes present")
        void k8sProbes() {
            var k8s = compile(SIMPLE).outputs.get("blogApp").get("k8s");
            assertTrue(k8s.contains("livenessProbe"));
            assertTrue(k8s.contains("readinessProbe"));
        }

        @Test @DisplayName("Kubernetes: HPA generated when scale directive present")
        void k8sHpaGenerated() {
            var k8s = compile(SIMPLE).outputs.get("blogApp").get("k8s");
            assertTrue(k8s.contains("HorizontalPodAutoscaler"));
            assertTrue(k8s.contains("minReplicas: 2"));
            assertTrue(k8s.contains("maxReplicas: 8"));
        }

        @Test @DisplayName("Kubernetes: rolling update strategy set")
        void k8sRollingUpdate() {
            var k8s = compile(SIMPLE).outputs.get("blogApp").get("k8s");
            assertTrue(k8s.contains("RollingUpdate"));
        }

        @Test @DisplayName("AWS script: ECR authentication step present")
        void awsEcrAuth() {
            var aws = compile(SIMPLE).outputs.get("blogApp").get("aws");
            assertTrue(aws.contains("ecr get-login-password"));
        }

        @Test @DisplayName("AWS script: ECS service deployment step present")
        void awsEcsService() {
            var aws = compile(SIMPLE).outputs.get("blogApp").get("aws");
            assertTrue(aws.contains("ecs"));
            assertTrue(aws.contains("create-service") || aws.contains("update-service"));
        }

        @Test @DisplayName("AWS script: correct app name")
        void awsAppName() {
            var aws = compile(SIMPLE).outputs.get("blogApp").get("aws");
            assertTrue(aws.contains("APP_NAME=\"blogapp\""));
        }

        @Test @DisplayName("AWS script: health check endpoint embedded")
        void awsHealthCheck() {
            var aws = compile(SIMPLE).outputs.get("blogApp").get("aws");
            assertTrue(aws.contains("/api/health"));
        }

        @Test @DisplayName("All three targets generated simultaneously")
        void allThreeTargets() {
            var outs = compile(SIMPLE).outputs.get("blogApp");
            assertEquals(3, outs.size());
            assertTrue(outs.containsKey("dockerfile"));
            assertTrue(outs.containsKey("k8s"));
            assertTrue(outs.containsKey("aws"));
        }

        @Test @DisplayName("Multi-app compile produces outputs for each app")
        void multiApp() {
            var result = compile(MULTI);
            assertEquals(2, result.appCount);
            assertTrue(result.outputs.containsKey("frontend"));
            assertTrue(result.outputs.containsKey("backend"));
        }

        @Test @DisplayName("Python container: correct base image")
        void pythonBaseImage() {
            var src = "app x cloud gcp container python replicas 2 expose 8000 health \"/health\"";
            var df  = compile(src).outputs.get("x").get("dockerfile");
            assertTrue(df.contains("FROM python:3.12-slim"));
        }

        @Test @DisplayName("Java container: correct base image and CMD")
        void javaBaseImage() {
            var src = "app x cloud azure container java replicas 2 expose 8080 health \"/actuator/health\"";
            var df  = compile(src).outputs.get("x").get("dockerfile");
            assertTrue(df.contains("FROM eclipse-temurin:21-jre-alpine"));
            assertTrue(df.contains("java"));
        }
    }

    // ════════════════════════════════════════════════════════════════════════
    // Optimizer Tests
    // ════════════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("Phase 5 — Optimizer")
    class OptimizerTests {

        @Test @DisplayName("Default replicas injected when absent")
        void defaultReplicas() {
            var r = compile("app x cloud aws container node");
            assertTrue(r.optNotes.stream().anyMatch(n -> n.contains("replicas")));
            assertTrue(r.success);
        }

        @Test @DisplayName("Default expose injected when absent")
        void defaultExpose() {
            var r = compile("app x cloud aws container node");
            assertTrue(r.optNotes.stream().anyMatch(n -> n.contains("expose")));
        }

        @Test @DisplayName("Default health injected when absent")
        void defaultHealth() {
            var r = compile("app x cloud aws container node");
            assertTrue(r.optNotes.stream().anyMatch(n -> n.contains("health")));
        }

        @Test @DisplayName("Auto-scale inferred when replicas >= 2 and no scale set")
        void autoscaleInferred() {
            var r = compile("app x cloud aws container node replicas 3");
            assertTrue(r.optNotes.stream().anyMatch(n -> n.contains("auto-scale")));
            var k8s = r.outputs.get("x").get("k8s");
            assertTrue(k8s.contains("HorizontalPodAutoscaler"));
        }

        @Test @DisplayName("No optimizer notes when all directives explicitly set")
        void noOptimizerNotesWhenFull() {
            var r = compile(SIMPLE);  // has replicas, expose, health, scale all set
            assertTrue(r.optNotes.isEmpty());
        }
    }

    // ════════════════════════════════════════════════════════════════════════
    // Error Handling Tests
    // ════════════════════════════════════════════════════════════════════════

    @Nested
    @DisplayName("Error Handling — All Three Tiers")
    class ErrorHandlingTests {

        @Test @DisplayName("Lexical error causes failure with LEXICAL tag")
        void lexicalErrorCaptured() {
            var r = compile("app @bad cloud aws");
            assertFalse(r.success);
            assertTrue(r.errors.stream().anyMatch(e -> e.contains("LEXICAL")));
        }

        @Test @DisplayName("Syntax error causes failure with SYNTAX tag")
        void syntaxErrorCaptured() {
            var r = compile("app cloud aws");
            assertFalse(r.success);
            assertTrue(r.errors.stream().anyMatch(e -> e.contains("SYNTAX")));
        }

        @Test @DisplayName("Semantic error causes failure with SEMANTIC tag")
        void semanticErrorCaptured() {
            var r = compile("app x cloud aws");
            assertFalse(r.success);
            assertTrue(r.errors.stream().anyMatch(e -> e.contains("SEMANTIC")));
        }

        @Test @DisplayName("Multiple semantic errors all reported")
        void multipleSemanticErrors() {
            var r = compile("app x");  // missing both cloud and container
            assertFalse(r.success);
            assertEquals(2, r.errors.size());
        }

        @Test @DisplayName("Error stops pipeline early — no output on failure")
        void noOutputOnFailure() {
            var r = compile("app @bad cloud aws");
            assertTrue(r.outputs.isEmpty());
        }

        @Test @DisplayName("Warnings do not stop compilation")
        void warningsDontFailCompile() {
            var r = compile("app x cloud aws container node replicas 1 expose 3000 health \"/h\"");
            assertTrue(r.success);
            assertFalse(r.warnings.isEmpty());
        }
    }
}
