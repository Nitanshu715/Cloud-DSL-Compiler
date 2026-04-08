package com.cloudc.lexer;

/**
 * A single classified token produced by the Lexer.
 * Carries its type, raw value, and source position for error messages.
 */
public class Token {
    public final TokenType type;
    public final String    value;
    public final int       line;
    public final int       column;

    public Token(TokenType type, String value, int line, int column) {
        this.type   = type;
        this.value  = value;
        this.line   = line;
        this.column = column;
    }

    @Override
    public String toString() {
        return String.format("Token(%-14s %-20s L%d:C%d)",
            type.name(), "\"" + value + "\"", line, column);
    }
}
