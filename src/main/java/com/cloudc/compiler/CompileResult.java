package com.cloudc.compiler;

import java.util.*;

/**
 * Returned by Compiler.compile() — carries all phase outputs.
 */
public class CompileResult {

    public boolean                          success    = false;
    public int                              appCount   = 0;

    /** app name → (target → generated content) */
    public Map<String, Map<String, String>> outputs    = new LinkedHashMap<>();

    public List<String>                     errors     = new ArrayList<>();
    public List<String>                     warnings   = new ArrayList<>();
    public List<String>                     optNotes   = new ArrayList<>();

    /** Token stream — populated when debug=true */
    public List<String>                     tokens     = new ArrayList<>();

    /** AST text representation — populated when debug=true */
    public String                           astRepr    = "";

    // ── Helpers ───────────────────────────────────────────────────────────────

    public void addOutput(String appName, String target, String content) {
        outputs.computeIfAbsent(appName, k -> new LinkedHashMap<>()).put(target, content);
    }

    public boolean hasWarnings() { return !warnings.isEmpty(); }
}
