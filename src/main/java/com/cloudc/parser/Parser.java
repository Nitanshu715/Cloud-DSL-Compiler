package com.cloudc.parser;

import com.cloudc.lexer.Token;
import com.cloudc.lexer.TokenType;
import com.cloudc.ast.ASTNodes.*;

import java.util.List;
import java.util.Set;

/**
 * Phase 2: Syntax Analyser — Recursive Descent Parser
 * =====================================================
 * Validates the token stream against the CloudDSL EBNF grammar
 * and constructs the Abstract Syntax Tree.
 *
 * EBNF Grammar:
 *   <program>        ::= <app-decl>+  EOF
 *   <app-decl>       ::= 'app' IDENTIFIER <config-stmt>*
 *   <config-stmt>    ::= <cloud-stmt>     | <container-stmt>
 *                      | <replicas-stmt>  | <expose-stmt>
 *                      | <env-stmt>       | <volume-stmt>
 *                      | <health-stmt>    | <scale-stmt>
 *   <cloud-stmt>     ::= 'cloud'     CLOUD_ID
 *   <container-stmt> ::= 'container' CONTAINER_ID
 *   <replicas-stmt>  ::= 'replicas'  INTEGER
 *   <expose-stmt>    ::= 'expose'    INTEGER
 *   <env-stmt>       ::= 'env'       IDENTIFIER  STRING
 *   <volume-stmt>    ::= 'volume'    STRING
 *   <health-stmt>    ::= 'health'    STRING
 *   <scale-stmt>     ::= 'scale'     INTEGER  INTEGER
 */
public class Parser {

    private static final Set<String> CONFIG_KEYWORDS = Set.of(
        "cloud","container","replicas","expose","env","volume","health","scale"
    );

    private final List<Token> tokens;
    private int pos = 0;

    public Parser(List<Token> tokens) {
        this.tokens = tokens;
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private Token current() { return tokens.get(pos); }

    private boolean isKeyword(String word) {
        Token t = current();
        return t.type == TokenType.KEYWORD && t.value.equals(word);
    }

    private Token expectKeyword(String word) {
        Token t = current();
        if (!(t.type == TokenType.KEYWORD && t.value.equals(word))) {
            throw new SyntaxError(
                String.format("Expected keyword '%s', got '%s'", word, t.value),
                t.line, t.column
            );
        }
        pos++;
        return t;
    }

    private Token expectType(TokenType type, String label) {
        Token t = current();
        if (t.type != type) {
            throw new SyntaxError(
                String.format("Expected %s, got %s ('%s')", label, t.type.name(), t.value),
                t.line, t.column
            );
        }
        pos++;
        return t;
    }

    private boolean atEOF() { return current().type == TokenType.EOF; }

    // ── Grammar rules ─────────────────────────────────────────────────────────

    /** <program> ::= <app-decl>+ EOF */
    public ProgramNode parse() {
        ProgramNode program = new ProgramNode();
        if (atEOF()) {
            Token t = current();
            throw new SyntaxError("Empty program — at least one 'app' declaration required", t.line, t.column);
        }
        while (!atEOF()) {
            if (!isKeyword("app")) {
                Token t = current();
                throw new SyntaxError(
                    String.format("Expected 'app' declaration, got '%s'. Each top-level block must start with 'app <name>'", t.value),
                    t.line, t.column
                );
            }
            program.apps.add(parseApp());
        }
        return program;
    }

    /** <app-decl> ::= 'app' IDENTIFIER <config-stmt>* */
    private AppNode parseApp() {
        Token kw   = expectKeyword("app");
        Token name = expectType(TokenType.IDENTIFIER, "application name (IDENTIFIER)");
        AppNode node = new AppNode(name.value, kw.line, kw.column);

        while (!atEOF()) {
            Token t = current();
            if (t.type == TokenType.KEYWORD && t.value.equals("app")) break;
            if (t.type == TokenType.KEYWORD && CONFIG_KEYWORDS.contains(t.value)) {
                parseConfigStmt(node);
            } else {
                throw new SyntaxError(
                    String.format("Unexpected token '%s' inside app '%s'. Expected: %s",
                        t.value, node.name, String.join(", ", CONFIG_KEYWORDS)),
                    t.line, t.column
                );
            }
        }
        return node;
    }

    private void parseConfigStmt(AppNode app) {
        switch (current().value) {
            case "cloud"     -> app.cloud     = parseCloud();
            case "container" -> app.container = parseContainer();
            case "replicas"  -> app.replicas  = parseReplicas();
            case "expose"    -> app.expose    = parseExpose();
            case "env"       -> app.envs.add(parseEnv());
            case "volume"    -> app.volumes.add(parseVolume());
            case "health"    -> app.health    = parseHealth();
            case "scale"     -> app.scale     = parseScale();
        }
    }

    /** <cloud-stmt> ::= 'cloud' CLOUD_ID */
    private CloudNode parseCloud() {
        Token kw = expectKeyword("cloud");
        Token t  = current();
        if (t.type != TokenType.CLOUD_ID) {
            throw new SyntaxError(
                String.format("Expected cloud provider (aws|azure|gcp) after 'cloud', got '%s'", t.value),
                t.line, t.column
            );
        }
        pos++;
        return new CloudNode(t.value, kw.line, kw.column);
    }

    /** <container-stmt> ::= 'container' CONTAINER_ID */
    private ContainerNode parseContainer() {
        Token kw = expectKeyword("container");
        Token t  = current();
        if (t.type != TokenType.CONTAINER_ID) {
            throw new SyntaxError(
                String.format("Expected container runtime (node|python|java|go|ruby|php|nginx|alpine) after 'container', got '%s'", t.value),
                t.line, t.column
            );
        }
        pos++;
        return new ContainerNode(t.value, kw.line, kw.column);
    }

    /** <replicas-stmt> ::= 'replicas' INTEGER */
    private ReplicaNode parseReplicas() {
        Token kw = expectKeyword("replicas");
        Token t  = expectType(TokenType.INTEGER, "integer replica count");
        return new ReplicaNode(Integer.parseInt(t.value), kw.line, kw.column);
    }

    /** <expose-stmt> ::= 'expose' INTEGER */
    private ExposeNode parseExpose() {
        Token kw = expectKeyword("expose");
        Token t  = expectType(TokenType.INTEGER, "integer port number");
        return new ExposeNode(Integer.parseInt(t.value), kw.line, kw.column);
    }

    /** <env-stmt> ::= 'env' IDENTIFIER STRING */
    private EnvNode parseEnv() {
        Token kw  = expectKeyword("env");
        Token key = expectType(TokenType.IDENTIFIER, "environment variable name (IDENTIFIER)");
        Token val = expectType(TokenType.STRING, "environment variable value (quoted STRING)");
        return new EnvNode(key.value, val.value, kw.line, kw.column);
    }

    /** <volume-stmt> ::= 'volume' STRING */
    private VolumeNode parseVolume() {
        Token kw   = expectKeyword("volume");
        Token path = expectType(TokenType.STRING, "volume mount path (quoted STRING)");
        return new VolumeNode(path.value, kw.line, kw.column);
    }

    /** <health-stmt> ::= 'health' STRING */
    private HealthNode parseHealth() {
        Token kw       = expectKeyword("health");
        Token endpoint = expectType(TokenType.STRING, "health check endpoint (quoted STRING)");
        return new HealthNode(endpoint.value, kw.line, kw.column);
    }

    /** <scale-stmt> ::= 'scale' INTEGER INTEGER */
    private ScaleNode parseScale() {
        Token kw  = expectKeyword("scale");
        Token min = expectType(TokenType.INTEGER, "minimum replica count (INTEGER)");
        Token max = expectType(TokenType.INTEGER, "maximum replica count (INTEGER)");
        return new ScaleNode(Integer.parseInt(min.value), Integer.parseInt(max.value), kw.line, kw.column);
    }
}
