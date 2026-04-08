package com.cloudc.ast;

import java.util.ArrayList;
import java.util.List;

/**
 * Abstract Syntax Tree (AST) — Intermediate Representation
 * ==========================================================
 * Typed node hierarchy built by the Parser and consumed by the
 * Semantic Analyser and all Code Generation backends.
 *
 * Tree shape:
 *   ProgramNode
 *     └── AppNode  (1..n)
 *           ├── CloudNode
 *           ├── ContainerNode
 *           ├── ReplicaNode
 *           ├── ExposeNode
 *           ├── HealthNode       (optional)
 *           ├── ScaleNode        (optional)
 *           ├── EnvNode          (0..n)
 *           └── VolumeNode       (0..n)
 */
public class ASTNodes {

    // ── Base node ──────────────────────────────────────────────────────────────
    public abstract static class ASTNode {
        public final int line;
        public final int column;
        protected ASTNode(int line, int column) {
            this.line   = line;
            this.column = column;
        }
    }

    // ── Program (root) ────────────────────────────────────────────────────────
    public static class ProgramNode extends ASTNode {
        public final List<AppNode> apps = new ArrayList<>();
        public ProgramNode() { super(0, 0); }
    }

    // ── App declaration ───────────────────────────────────────────────────────
    public static class AppNode extends ASTNode {
        public final String          name;
        public CloudNode             cloud;
        public ContainerNode         container;
        public ReplicaNode           replicas;
        public ExposeNode            expose;
        public HealthNode            health;
        public ScaleNode             scale;
        public final List<EnvNode>    envs    = new ArrayList<>();
        public final List<VolumeNode> volumes = new ArrayList<>();

        public AppNode(String name, int line, int column) {
            super(line, column);
            this.name = name;
        }
    }

    // ── cloud directive ───────────────────────────────────────────────────────
    public static class CloudNode extends ASTNode {
        public final String provider;   // aws | azure | gcp
        public CloudNode(String provider, int line, int column) {
            super(line, column);
            this.provider = provider;
        }
    }

    // ── container directive ───────────────────────────────────────────────────
    public static class ContainerNode extends ASTNode {
        public final String runtime;    // node | python | java | go | ...
        public ContainerNode(String runtime, int line, int column) {
            super(line, column);
            this.runtime = runtime;
        }
    }

    // ── replicas directive ────────────────────────────────────────────────────
    public static class ReplicaNode extends ASTNode {
        public final int count;
        public ReplicaNode(int count, int line, int column) {
            super(line, column);
            this.count = count;
        }
    }

    // ── expose directive ──────────────────────────────────────────────────────
    public static class ExposeNode extends ASTNode {
        public final int port;
        public ExposeNode(int port, int line, int column) {
            super(line, column);
            this.port = port;
        }
    }

    // ── health directive ──────────────────────────────────────────────────────
    public static class HealthNode extends ASTNode {
        public final String endpoint;
        public HealthNode(String endpoint, int line, int column) {
            super(line, column);
            this.endpoint = endpoint;
        }
    }

    // ── scale directive ───────────────────────────────────────────────────────
    public static class ScaleNode extends ASTNode {
        public final int minReplicas;
        public final int maxReplicas;
        public ScaleNode(int min, int max, int line, int column) {
            super(line, column);
            this.minReplicas = min;
            this.maxReplicas = max;
        }
    }

    // ── env directive ─────────────────────────────────────────────────────────
    public static class EnvNode extends ASTNode {
        public final String key;
        public final String value;
        public EnvNode(String key, String value, int line, int column) {
            super(line, column);
            this.key   = key;
            this.value = value;
        }
    }

    // ── volume directive ──────────────────────────────────────────────────────
    public static class VolumeNode extends ASTNode {
        public final String path;
        public VolumeNode(String path, int line, int column) {
            super(line, column);
            this.path = path;
        }
    }
}
