package com.cloudc.lexer;

/**
 * Token types produced by the CloudDSL Lexical Analyser.
 * Used by the DFA tokenizer and consumed by the recursive-descent Parser.
 */
public enum TokenType {
    // ── Keywords (reserved directives) ────────────────────────────────────────
    KEYWORD,        // app, cloud, container, replicas, expose, env, volume, health, scale

    // ── Classified value tokens ───────────────────────────────────────────────
    CLOUD_ID,       // aws | azure | gcp
    CONTAINER_ID,   // node | python | java | go | ruby | php | nginx | alpine

    // ── Primitive types ───────────────────────────────────────────────────────
    IDENTIFIER,     // [a-zA-Z][a-zA-Z0-9_\-]*
    INTEGER,        // [1-9][0-9]*  (no leading zeros)
    STRING,         // "..." or '...'

    // ── Sentinel ──────────────────────────────────────────────────────────────
    EOF
}
