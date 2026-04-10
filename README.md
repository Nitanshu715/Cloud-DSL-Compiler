# CloudDSL Compiler

**A Domain-Specific Language Compiler for Automated Cloud Infrastructure Deployment**

Nitanshu Tak · SAP ID: 500121943 · B.Tech CSE 3rd Year · CCVT Batch 2 · UPES Dehradun
Patent Pending — UPES Research & Development Division

---

## Overview

CloudDSL Compiler is a six-phase compiler system that translates a formally defined, minimalist Domain-Specific Language into production-ready cloud infrastructure deployment artefacts. A developer writes a concise declarative `.dsl` file describing their application's cloud requirements. The compiler reads it, validates it through three tiers of error detection, builds a typed Abstract Syntax Tree, applies an optimisation pass, and simultaneously generates a Dockerfile, a Kubernetes YAML manifest, and an AWS ECS Fargate deployment script — three platform-ready outputs from a single source, in a single compilation invocation.

The project implements every canonical phase of compiler design theory: lexical analysis via a Deterministic Finite Automaton, syntax analysis via a recursive descent parser over an EBNF grammar, semantic analysis with symbol table construction, intermediate representation through a typed AST, an IR-level optimisation pass, and a modular multi-target code generation backend. It is accompanied by a command-line interface and a Visual Studio Code Language Extension.

---

## The Problem

Deploying a modern cloud application requires authoring multiple complex configuration files across different platforms, each with its own syntax, schema, and toolchain:

- A Dockerfile for container image specification (15-30 lines)
- A Kubernetes Deployment YAML for workload orchestration (60-100 lines)
- A Kubernetes Service YAML for network exposure (20-30 lines)
- An HPA manifest for horizontal pod autoscaling (20+ lines)
- An AWS ECS task definition and service configuration (100+ lines)

Writing these manually is error-prone. A single misindented YAML key or wrong API version causes a deployment failure. Existing tools like Terraform, Helm, Pulumi, and AWS CDK reduce some of this burden but introduce substantial complexity of their own — proprietary configuration languages, general-purpose programming language requirements, and steep learning curves. More critically, none of them are architecturally built as formal compilers, so they lack structured multi-phase error detection and the ability to produce multiple semantically consistent output formats from a single validated intermediate representation.

---

## The Solution

Write this:

```dsl
app blogApp
  cloud aws
  container node
  replicas 2
  expose 3000
  env NODE_ENV "production"
  env DB_URL "mongodb://db:27017/blog"
  health "/api/health"
  scale 2 8
```

The compiler produces all of this simultaneously:

| Output File | Contents | Size |
|---|---|---|
| `blogApp/Dockerfile` | Multi-stage container build with layer cache optimisation, health check, and correct Node.js entrypoint | ~900 bytes |
| `blogApp/k8s.yaml` | Kubernetes Deployment + ClusterIP Service + HorizontalPodAutoscaler | ~2.4 KB |
| `blogApp/deploy_aws.sh` | 7-step ECS Fargate deployment script covering ECR, task definition, cluster, service, and stability wait | ~4.2 KB |

Eight lines of DSL. Three production-valid deployment artefacts. One compilation pass.

---

## Architecture

The compiler implements the full six-phase pipeline defined in compiler design theory:

```
CloudDSL Source (.dsl file)
         |
         v
+------------------+
|  Phase 1         |   Lexer.java
|  Lexical         |   DFA-based tokenizer
|  Analysis        |   Produces: Token stream
+--------+---------+
         |
         v
+------------------+
|  Phase 2         |   Parser.java
|  Syntax          |   Recursive descent parser over EBNF grammar
|  Analysis        |   Produces: Parse tree -> ProgramNode
+--------+---------+
         |
         v
+------------------+
|  Phase 3         |   SemanticAnalyser.java
|  Semantic        |   Symbol table construction + 10 validation checks
|  Analysis        |   Produces: SymbolTable, errors, warnings
+--------+---------+
         |
         v
+------------------+
|  Phase 4         |   ASTNodes.java
|  IR / AST        |   Typed, target-independent node hierarchy
|  Construction    |   Produces: Validated ProgramNode tree
+--------+---------+
         |
         v
+------------------+
|  Phase 5         |   Optimizer.java
|  Optimisation    |   Defaults injection + autoscale inference
|  Pass            |   Produces: Optimised AST
+--------+---------+
         |
    +----+----+----------+
    |         |          |
    v         v          v
Dockerfile  k8s.yaml  deploy_aws.sh
Generator   Generator  Generator
(Phase 6)  (Phase 6)  (Phase 6)
```

### Phase 1 — Lexical Analysis

`Lexer.java` implements a Deterministic Finite Automaton that reads the source character-by-character and emits a classified `Token` stream. Each token carries its `TokenType`, raw value, and precise line/column position.

Token types recognised:

| TokenType | Pattern | Example |
|---|---|---|
| KEYWORD | Reserved directives | `app`, `cloud`, `container`, `replicas`, `expose`, `env`, `volume`, `health`, `scale` |
| CLOUD_ID | Cloud provider identifiers | `aws`, `azure`, `gcp` |
| CONTAINER_ID | Container runtime identifiers | `node`, `python`, `java`, `go`, `ruby`, `php`, `nginx`, `alpine` |
| IDENTIFIER | User-defined names | `blogApp`, `myService` |
| INTEGER | Positive integer literals | `2`, `3000`, `8080` |
| STRING | Quoted string literals | `"production"`, `"/health"` |
| EOF | End-of-input sentinel | `<EOF>` |

The lexer silently discards whitespace and `#`-prefixed single-line comments. Illegal characters raise a `LexicalError` with exact source position.

### Phase 2 — Syntax Analysis

`Parser.java` implements a top-down recursive descent parser. Each production rule in the EBNF grammar corresponds to a dedicated `parseX()` method.

CloudDSL EBNF Grammar:

```ebnf
<program>        ::= <app-decl>+  EOF
<app-decl>       ::= 'app' IDENTIFIER <config-stmt>*
<config-stmt>    ::= <cloud-stmt>
                   | <container-stmt>
                   | <replicas-stmt>
                   | <expose-stmt>
                   | <env-stmt>
                   | <volume-stmt>
                   | <health-stmt>
                   | <scale-stmt>
<cloud-stmt>     ::= 'cloud'     CLOUD_ID
<container-stmt> ::= 'container' CONTAINER_ID
<replicas-stmt>  ::= 'replicas'  INTEGER
<expose-stmt>    ::= 'expose'    INTEGER
<env-stmt>       ::= 'env'       IDENTIFIER STRING
<volume-stmt>    ::= 'volume'    STRING
<health-stmt>    ::= 'health'    STRING
<scale-stmt>     ::= 'scale'     INTEGER INTEGER
```

On a valid token stream the parser returns a `ProgramNode`. On violation it raises a `SyntaxError` with position context.

### Phase 3 — Semantic Analysis

`SemanticAnalyser.java` traverses the AST and enforces logical correctness beyond syntactic validity. It constructs a `SymbolTable` mapping app names to `AppRecord` objects, and collects all violations before raising a single `SemanticError` aggregate.

Validation checks performed:

| Check | Error Type |
|---|---|
| `cloud` directive present | Semantic Error |
| `container` directive present | Semantic Error |
| Port number in range [1, 65535] | Semantic Error |
| `replicas` count >= 1 | Semantic Error |
| `scale` max >= min >= 1 | Semantic Error |
| Health endpoint starts with `/` | Semantic Error |
| App name unique across program | Semantic Error |
| Env key unique within app | Semantic Error |
| `replicas` == 1 (no fault tolerance) | Warning |
| Port in {22, 80, 443, 3306, 5432, 27017, 6379} | Warning |

### Phase 4 — Intermediate Representation (AST)

The AST is defined in `ASTNodes.java` as a hierarchy of typed node classes. It is the central data structure of the compiler: the single source of truth from which all code generators derive their output.

```
ProgramNode
  └── AppNode(name, line, column)
        ├── CloudNode(provider)
        ├── ContainerNode(runtime)
        ├── ReplicaNode(count)
        ├── ExposeNode(port)
        ├── HealthNode(endpoint)
        ├── ScaleNode(minReplicas, maxReplicas)
        ├── EnvNode(key, value)  [0..n]
        └── VolumeNode(path)    [0..n]
```

The AST is target-independent: it carries the validated semantic content of the program without encoding any output-format-specific decisions. This allows all three generators to share one validated IR.

### Phase 5 — Optimisation Pass

`Optimizer.java` traverses the AST before code generation and applies:

- **Defaults injection**: if `replicas` absent, injects `ReplicaNode(count=2)`; if `expose` absent, injects `ExposeNode(port=8080)`; if `health` absent, injects `HealthNode(endpoint=/health)`.
- **Auto-scale inference**: if `scale` absent and `replicas >= 2`, injects `ScaleNode(min=replicas, max=replicas*3)`, enabling HPA generation in the Kubernetes backend.
- **Normalisation**: ensures consistent structure across all AppNodes.

All applied optimisations are recorded as human-readable `OptimizationNote` objects surfaced in the CLI output.

### Phase 6 — Code Generation

Three independent generator classes traverse the optimised AST and emit their respective output formats:

**DockerfileGenerator** produces a multi-stage Dockerfile with:
- Correct Alpine-based base image selected per runtime
- Dependency manifest layer copied before full source (Docker cache optimisation)
- `ENV` declarations for all environment variables
- `EXPOSE` for the application port
- `HEALTHCHECK` with wget probe
- Runtime-appropriate `CMD` entrypoint

**K8sGenerator** produces three Kubernetes manifests concatenated in a single YAML file:
- `Deployment` with `RollingUpdate` strategy, resource requests/limits, liveness and readiness probes
- `Service` of type `ClusterIP`
- `HorizontalPodAutoscaler` (autoscaling/v2 API) — only when scale is defined

**AwsGenerator** produces a seven-step Bash script for ECS Fargate deployment:
1. ECR authentication
2. ECR repository creation (idempotent)
3. Docker image build and push
4. ECS task definition registration with CloudWatch log group
5. ECS cluster creation (idempotent)
6. ECS service create or update
7. Wait for service stability

---

## CloudDSL Language Reference

### Directives

| Directive | Required | Values | Default | Description |
|---|---|---|---|---|
| `app NAME` | Yes | Any identifier | — | Declares an application block |
| `cloud PROVIDER` | Yes | `aws` / `azure` / `gcp` | — | Target cloud provider |
| `container RUNTIME` | Yes | `node` / `python` / `java` / `go` / `ruby` / `php` / `nginx` / `alpine` | — | Container runtime |
| `replicas N` | No | Integer >= 1 | `2` | Number of deployment replicas |
| `expose PORT` | No | Integer 1-65535 | `8080` | Port the application listens on |
| `env KEY "VALUE"` | No | IDENTIFIER + STRING | — | Environment variable (repeatable) |
| `volume "/PATH"` | No | Quoted path string | — | Volume mount path (repeatable) |
| `health "/ENDPOINT"` | No | Quoted path string | `"/health"` | Health check HTTP endpoint |
| `scale MIN MAX` | No | Two integers (min <= max) | Inferred | Auto-scale range for Kubernetes HPA |

### Comments

Lines beginning with `#` are treated as comments and discarded by the lexer.

### Example Programs

Minimal valid program:

```dsl
app myApp
  cloud aws
  container node
```

Full single-app program:

```dsl
app blogApp
  cloud aws
  container node
  replicas 2
  expose 3000
  env NODE_ENV "production"
  env DB_URL "mongodb://db:27017/blog"
  health "/api/health"
  volume "/data/uploads"
  scale 2 8
```

Multi-app program (generates 9 output files: 3 apps x 3 targets):

```dsl
# Frontend service
app frontend
  cloud aws
  container nginx
  replicas 2
  expose 80
  health "/index.html"

# Backend API
app backend
  cloud aws
  container node
  replicas 3
  expose 5000
  env NODE_ENV "production"
  env MONGO_URI "mongodb://db:27017/app"
  health "/api/health"
  scale 3 15

# Background worker
app worker
  cloud gcp
  container python
  replicas 2
  expose 8080
  env QUEUE_URL "redis://redis:6379/0"
  health "/status"
```

---

## Error Messages

The compiler reports three tiers of errors, each carrying the source line and column number:

```
[LEXICAL ERROR]  Line 2, Col 5:  Unexpected character '@' (ASCII 64)
[SYNTAX ERROR]   Line 3, Col 9:  Expected cloud provider (aws|azure|gcp), got 'heroku'
[SEMANTIC ERROR] Line 4, Col 3:  Port 99999 is out of valid range (1-65535)
[WARNING]        Line 5, Col 3:  App 'myApp' has replicas=1 -- no fault tolerance
[OPTIMIZER]      App 'myApp':    Inferred auto-scale: min=2 max=6 (3x replica count)
```

Lexical errors stop compilation immediately. Syntax errors stop compilation on first violation. Semantic errors are all collected before being reported together.

---

## Quick Start

### Prerequisites

- Java 21 JRE or JDK
- (Optional) Maven 3.8+ for building from source
- (Optional) Node.js 18+ for the VS Code extension

### Run without building (Java source launcher)

```bash
java CloudDSLCompiler.java examples/simple.dsl
```

This works with a Java 21 JRE alone — no compiler, no build tool.

### Build with Maven

```bash
mvn package -DskipTests
```

Produces `cloudc.jar` in the project root.

### Build without Maven

```bash
mkdir -p out
find src/main/java -name "*.java" | xargs javac -d out
jar cfe cloudc.jar com.cloudc.cli.CloudC -C out .
```

### Run the compiler

```bash
# Compile all targets (Dockerfile + Kubernetes YAML + AWS script)
java -jar cloudc.jar examples/simple.dsl

# Compile a specific target only
java -jar cloudc.jar examples/simple.dsl --target dockerfile
java -jar cloudc.jar examples/simple.dsl --target k8s
java -jar cloudc.jar examples/simple.dsl --target aws

# Write output to a specific directory
java -jar cloudc.jar examples/fullstack.dsl --out ./my-output

# Show token stream and AST (debug mode)
java -jar cloudc.jar examples/simple.dsl --debug

# Skip the optimisation pass
java -jar cloudc.jar examples/simple.dsl --no-optimize

# Run the full feature demonstration
bash demo.sh
```

### Run tests

```bash
# Self-contained test runner (no JUnit required)
javac -d out $(find src -name "*.java") && java -cp out com.cloudc.CompilerTests

# With Maven (uses JUnit 5)
mvn test
```

---

## VS Code Extension

The VS Code extension provides IDE integration for the CloudDSL language.

### Features

- **Syntax highlighting** — keywords, cloud providers, container runtimes, strings, numbers, and comments are coloured distinctly using a TextMate grammar
- **Code snippets** — type `app` and press Tab for a complete app block; `appfull` for all directives; `stack` for a multi-app frontend/backend template
- **Live diagnostics** — errors are underlined in real time as you type, with red for lexical/syntax errors and yellow for semantic warnings
- **Compile commands** — `Ctrl+Shift+B` compiles all targets; right-click menu exposes per-target compilation; status bar button for quick access
- **Auto-compile on save** — enable via the `cloudc.autoCompileOnSave` setting

### Setup

```bash
cd vscode-extension
npm install
npm run compile

# Copy the compiler alongside the extension
cp ../cloudc.jar ./cloudc.jar

# Open in VS Code and press F5 to launch Extension Development Host
code .
```

To install permanently as a `.vsix`:

```bash
npm install -g @vscode/vsce
vsce package --no-dependencies
code --install-extension cloudc-dsl-1.0.0.vsix
```

### Extension Settings

| Setting | Default | Description |
|---|---|---|
| `cloudc.jarPath` | `""` | Path to `cloudc.jar`; empty = auto-detect in workspace |
| `cloudc.outputDir` | `"./output"` | Directory where compiled files are written |
| `cloudc.defaultTarget` | `"all"` | Default compilation target: `all`, `dockerfile`, `k8s`, `aws` |
| `cloudc.autoCompileOnSave` | `false` | Automatically compile `.dsl` files on save |
| `cloudc.showOptimizerNotes` | `true` | Show optimiser notes in the Problems panel |

---

## Project Structure

```
cloudc-java/
|
|-- CloudDSLCompiler.java          Single-file compiler (run with java only, no build)
|-- run.sh                         Shortcut: ./run.sh examples/simple.dsl
|-- build.sh                       Build cloudc.jar using javac
|-- demo.sh                        Six-demo end-to-end feature showcase
|-- pom.xml                        Maven build configuration
|
|-- src/main/java/com/cloudc/
|   |-- lexer/
|   |   |-- TokenType.java         Token classification enum (Phase 1)
|   |   |-- Token.java             Token dataclass with position info (Phase 1)
|   |   |-- LexicalError.java      Lexical error exception (Phase 1)
|   |   +-- Lexer.java             DFA-based tokenizer (Phase 1)
|   |
|   |-- ast/
|   |   +-- ASTNodes.java          All AST node types: ProgramNode, AppNode, etc. (Phase 4)
|   |
|   |-- parser/
|   |   |-- SyntaxError.java       Syntax error exception (Phase 2)
|   |   +-- Parser.java            Recursive descent parser over EBNF grammar (Phase 2)
|   |
|   |-- semantic/
|   |   |-- SemanticError.java     Aggregate semantic error exception (Phase 3)
|   |   +-- SemanticAnalyser.java  Symbol table construction and validation (Phase 3)
|   |
|   |-- optimizer/
|   |   +-- Optimizer.java         Defaults injection and autoscale inference (Phase 5)
|   |
|   |-- codegen/
|   |   |-- dockerfile/
|   |   |   +-- DockerfileGenerator.java   Dockerfile emitter (Phase 6)
|   |   |-- k8s/
|   |   |   +-- K8sGenerator.java          Kubernetes YAML emitter (Phase 6)
|   |   +-- aws/
|   |       +-- AwsGenerator.java          AWS ECS Fargate script emitter (Phase 6)
|   |
|   |-- compiler/
|   |   |-- CompileResult.java     Result object carrying all phase outputs
|   |   +-- Compiler.java          Main 6-phase orchestrator
|   |
|   +-- cli/
|       +-- CloudC.java            CLI entry point with coloured terminal output
|
|-- src/test/java/com/cloudc/
|   |-- CompilerTests.java         Self-contained test runner (no JUnit dependency)
|   +-- CloudCTest.java            JUnit 5 test suite (50 test cases)
|
|-- vscode-extension/
|   |-- src/extension.ts           Extension main (TypeScript)
|   |-- syntaxes/
|   |   +-- clouddsl.tmLanguage.json   TextMate grammar for syntax highlighting
|   |-- snippets/
|   |   +-- clouddsl.json          Code snippet definitions
|   |-- language-configuration.json   Comment configuration and word patterns
|   |-- package.json               Extension manifest with commands and keybindings
|   |-- tsconfig.json              TypeScript compiler configuration
|   +-- setup.sh                   Extension setup and packaging script
|
|-- examples/
|   |-- simple.dsl                 Single Node.js app
|   |-- fullstack.dsl              Three-app frontend/backend/worker system
|   |-- python_api.dsl             Python Django API on GCP
|   |-- java_microservice.dsl      Java Spring Boot microservices on Azure
|   +-- error_examples.dsl         DSL samples demonstrating all error categories
|
+-- architecture/                  Architecture diagrams (14 diagrams)
```

---

## Compilation Targets

### Dockerfile

Generated for Node.js runtime example:

```dockerfile
FROM node:20-alpine

WORKDIR /app

ENV NODE_ENV="production"
ENV DB_URL="mongodb://db:27017/blog"

COPY package*.json ./
RUN npm ci --only=production

COPY . .

EXPOSE 3000

HEALTHCHECK --interval=30s --timeout=10s --start-period=15s --retries=3 \
  CMD wget -qO- http://localhost:3000/api/health || exit 1

CMD ["node", "index.js"]
```

### Kubernetes YAML

Includes Deployment, Service, and HPA:

```yaml
apiVersion: apps/v1
kind: Deployment
metadata:
  name: blogapp
  labels:
    app: blogapp
    managed-by: cloudc-compiler
spec:
  replicas: 2
  strategy:
    type: RollingUpdate
    rollingUpdate:
      maxSurge: 1
      maxUnavailable: 0
  template:
    spec:
      containers:
        - name: blogapp
          image: node:20-alpine
          ports:
            - containerPort: 3000
          resources:
            requests:
              memory: "128Mi"
              cpu: "100m"
            limits:
              memory: "512Mi"
              cpu: "500m"
          livenessProbe:
            httpGet:
              path: /api/health
              port: 3000
          readinessProbe:
            httpGet:
              path: /api/health
              port: 3000
---
apiVersion: v1
kind: Service
metadata:
  name: blogapp-svc
spec:
  type: ClusterIP
  ports:
    - port: 80
      targetPort: 3000
---
apiVersion: autoscaling/v2
kind: HorizontalPodAutoscaler
metadata:
  name: blogapp-hpa
spec:
  minReplicas: 2
  maxReplicas: 8
  metrics:
    - type: Resource
      resource:
        name: cpu
        target:
          type: Utilization
          averageUtilization: 70
```

---

## Tech Stack

| Component | Technology |
|---|---|
| Compiler core | Java 21 |
| Build system | Maven 3.8 / javac |
| Test framework | JUnit 5 (Maven) + self-contained runner |
| VS Code extension | TypeScript 5.3 |
| Syntax highlighting | TextMate Grammar (tmLanguage) |
| Extension packaging | @vscode/vsce |
| CI/CD integration | CLI-compatible, pipeline-ready |

---

## Supported Runtimes and Their Base Images

| Container Runtime | Base Image |
|---|---|
| `node` | `node:20-alpine` |
| `python` | `python:3.12-slim` |
| `java` | `eclipse-temurin:21-jre-alpine` |
| `go` | `golang:1.22-alpine` |
| `ruby` | `ruby:3.3-alpine` |
| `php` | `php:8.3-fpm-alpine` |
| `nginx` | `nginx:1.25-alpine` |
| `alpine` | `alpine:3.19` |

---

## Frequently Asked Questions

**Is this only a VS Code tool?**
No. The compiler is a standalone Java CLI tool. VS Code is an optional interface layer that invokes the CLI. The compiler works identically in any terminal, shell script, or CI/CD pipeline. The VS Code extension simply calls `java -jar cloudc.jar` behind the scenes.

**Can I add a new cloud provider or container runtime?**
Adding a new container runtime requires updating the `CONTAINER_IDS` set in `Lexer.java` and the image/command maps in the three generators. Adding a new cloud provider (e.g. Azure ARM templates as a fourth target) requires adding a new generator class that implements an AST visitor — the lexer, parser, and semantic analyser require no changes.

**What is the difference between the single-file and multi-file versions?**
`CloudDSLCompiler.java` contains the entire compiler in one file and can be executed with `java CloudDSLCompiler.java` using the Java 21 source-file launcher — no build tools required. The `src/` directory contains the same logic split into properly packaged classes for Maven builds, IDE navigation, and unit testing.

**Why Java 21?**
Java 21 provides pattern matching for switch expressions, records, sealed classes, and text blocks — features that simplify AST node definitions and code generation logic. The source-file launcher feature of Java 11+ allows single-file execution for easy demonstration without a build step.

---

## Author

**Nitanshu Tak**
B.Tech Computer Science and Engineering, 3rd Year, CCVT Batch 2
University of Petroleum and Energy Studies (UPES), Dehradun
SAP ID: 500121943
Patent Pending — UPES R&D

---

## License

This project is submitted as a patent application to UPES Research and Development (ipr@ddn.upes.ac.in). The repository is currently private. All rights reserved pending patent grant.
