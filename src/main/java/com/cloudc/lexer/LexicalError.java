package com.cloudc.lexer;

/**
 * Thrown by the Lexer when an unrecognised character sequence is encountered.
 * Carries precise line/column information for developer-grade error messages.
 */
public class LexicalError extends RuntimeException {
    public final int line;
    public final int column;

    public LexicalError(String message, int line, int column) {
        super(String.format("[LEXICAL ERROR] Line %d, Col %d: %s", line, column, message));
        this.line   = line;
        this.column = column;
    }
}
