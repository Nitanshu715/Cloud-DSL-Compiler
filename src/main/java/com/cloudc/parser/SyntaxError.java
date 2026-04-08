package com.cloudc.parser;

public class SyntaxError extends RuntimeException {
    public final int line;
    public final int column;

    public SyntaxError(String message, int line, int column) {
        super(String.format("[SYNTAX ERROR] Line %d, Col %d: %s", line, column, message));
        this.line   = line;
        this.column = column;
    }
}
