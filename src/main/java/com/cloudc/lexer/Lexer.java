package com.cloudc.lexer;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Phase 1: Lexical Analyser — Deterministic Finite Automaton (DFA) Tokenizer
 * ============================================================================
 * Reads the CloudDSL source character-by-character and produces a classified
 * stream of Token objects.
 *
 * DFA States (implicit):
 *   START → on alpha  → WORD  state → classify as KEYWORD / CLOUD_ID / CONTAINER_ID / IDENTIFIER
 *   START → on digit  → NUM   state → produce INTEGER
 *   START → on quote  → STR   state → produce STRING
 *   START → on '#'   → COMMENT state → consume until newline, discard
 *   START → on space  → skip
 *
 * Token classes produced:
 *   KEYWORD      app, cloud, container, replicas, expose, env, volume, health, scale
 *   CLOUD_ID     aws | azure | gcp
 *   CONTAINER_ID node | python | java | go | ruby | php | nginx | alpine
 *   IDENTIFIER   user-defined names
 *   INTEGER      positive integer literals
 *   STRING       double- or single-quoted string literals
 *   EOF          end-of-input sentinel
 */
public class Lexer {

    // ── Reserved word sets ────────────────────────────────────────────────────
    private static final Set<String> KEYWORDS = Set.of(
        "app", "cloud", "container", "replicas",
        "expose", "env", "volume", "health", "scale"
    );

    private static final Set<String> CLOUD_IDS = Set.of("aws", "azure", "gcp");

    private static final Set<String> CONTAINER_IDS = Set.of(
        "node", "python", "java", "go",
        "ruby", "php", "nginx", "alpine"
    );

    // ── State ─────────────────────────────────────────────────────────────────
    private final char[] src;
    private int pos    = 0;
    private int line   = 1;
    private int column = 1;

    public Lexer(String source) {
        this.src = source.toCharArray();
    }

    // ── Navigation ────────────────────────────────────────────────────────────

    private char peek() {
        return pos < src.length ? src[pos] : '\0';
    }

    private char advance() {
        char ch = src[pos++];
        if (ch == '\n') { line++; column = 1; }
        else            { column++; }
        return ch;
    }

    private boolean atEnd() { return pos >= src.length; }

    // ── Whitespace + comment skipper ──────────────────────────────────────────

    private void skipWhitespaceAndComments() {
        while (!atEnd()) {
            char ch = peek();
            if (ch == ' ' || ch == '\t' || ch == '\r' || ch == '\n') {
                advance();
            } else if (ch == '#') {                // single-line comment
                while (!atEnd() && peek() != '\n') advance();
            } else {
                break;
            }
        }
    }

    // ── Word reader (DFA WORD state) ──────────────────────────────────────────

    private Token readWord() {
        int startCol = column;
        StringBuilder sb = new StringBuilder();
        while (!atEnd() && (Character.isLetterOrDigit(peek()) || peek() == '-' || peek() == '_')) {
            sb.append(advance());
        }
        String word = sb.toString();

        if (KEYWORDS.contains(word))      return new Token(TokenType.KEYWORD,      word, line, startCol);
        if (CLOUD_IDS.contains(word))     return new Token(TokenType.CLOUD_ID,     word, line, startCol);
        if (CONTAINER_IDS.contains(word)) return new Token(TokenType.CONTAINER_ID, word, line, startCol);
        return new Token(TokenType.IDENTIFIER, word, line, startCol);
    }

    // ── Number reader (DFA NUM state) ─────────────────────────────────────────

    private Token readNumber() {
        int startCol = column;
        StringBuilder sb = new StringBuilder();
        while (!atEnd() && Character.isDigit(peek())) {
            sb.append(advance());
        }
        String num = sb.toString();
        if (num.length() > 1 && num.charAt(0) == '0') {
            throw new LexicalError("Leading zeros not permitted in integer literals: " + num, line, startCol);
        }
        return new Token(TokenType.INTEGER, num, line, startCol);
    }

    // ── String reader (DFA STR state) ─────────────────────────────────────────

    private Token readString() {
        int startCol = column;
        char quote = advance();              // consume opening quote
        StringBuilder sb = new StringBuilder();
        while (!atEnd()) {
            char ch = peek();
            if (ch == '\n') throw new LexicalError("Unterminated string — newline inside string literal", line, startCol);
            if (ch == quote) { advance(); break; }  // closing quote
            sb.append(advance());
        }
        if (atEnd() && (sb.length() == 0 || src[pos - 1] != quote)) {
            // only throw if we really hit EOF without closing
        }
        return new Token(TokenType.STRING, sb.toString(), line, startCol);
    }

    // ── Public API ────────────────────────────────────────────────────────────

    /**
     * Run the complete DFA and return the full classified token stream.
     * The last token is always EOF.
     */
    public List<Token> tokenize() {
        List<Token> tokens = new ArrayList<>();

        while (true) {
            skipWhitespaceAndComments();
            if (atEnd()) {
                tokens.add(new Token(TokenType.EOF, "<EOF>", line, column));
                break;
            }

            char ch = peek();

            if (Character.isLetter(ch)) {
                tokens.add(readWord());
            } else if (Character.isDigit(ch)) {
                tokens.add(readNumber());
            } else if (ch == '"' || ch == '\'') {
                tokens.add(readString());
            } else {
                throw new LexicalError(
                    String.format("Unexpected character '%c' (ASCII %d) — not a valid CloudDSL token", ch, (int) ch),
                    line, column
                );
            }
        }
        return tokens;
    }
}
