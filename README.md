# CloudDSL Compiler

**A Domain-Specific Language Compiler for Automated Cloud Infrastructure Deployment**

> Nitanshu Tak · SAP ID: 500121943 · B.Tech CSE 3rd Year · CCVT Batch 2 · UPES  
> *Patent Pending — UPES R&D*

---

## What It Does

You write this (5 lines):

```dsl
app blogApp
  cloud aws
  container node
  replicas 2
  expose 3000
  env NODE_ENV "production"
  health "/api/health"
  scale 2 8
```

The compiler produces **three production-ready outputs** simultaneously:

| Output | File |
|--------|------|
| Dockerfile | `blogApp/Dockerfile` |
| Kubernetes YAML | `blogApp/k8s.yaml` (Deployment + Service + HPA) |
| AWS Deployment Script | `blogApp/deploy_aws.sh` (ECR + ECS Fargate) |

---

## Quick Start

### 1. Build

```bash
# Requires JDK 21+
chmod +x build.sh
./build.sh
```

### 2. Run

```bash
# Compile all targets
java -jar cloudc.jar examples/simple.dsl

# Specific target
java -jar cloudc.jar examples/simple.dsl --target dockerfile
java -jar cloudc.jar examples/simple.dsl --target k8s
java -jar cloudc.jar examples/simple.dsl --target aws

# Custom output directory
java -jar cloudc.jar examples/simple.dsl --out ./output

# Debug mode (shows token stream + AST)
java -jar cloudc.jar examples/simple.dsl --debug
```

### 3. Run Tests

```bash
javac -d out $(find src -name "*.java") && java -cp out com.cloudc.CompilerTests
```

---

## VS Code Extension

### Install
=======
# CloudDSL Compiler — VS Code Extension

Syntax highlighting, intelligent snippets, live error diagnostics, and one-click
compilation for the CloudDSL language.

## Features

### Syntax Highlighting
Full colour support for `.dsl` files:
- **Keywords** (`app`, `cloud`, `container`, ...) — highlighted as control flow
- **Cloud providers** (`aws`, `azure`, `gcp`) — highlighted as constants
- **Container runtimes** (`node`, `python`, `java`, ...) — highlighted as types
- **Strings, numbers, comments** — standard theme colours

### Code Snippets
Type these prefixes and press `Tab`:

| Prefix | Inserts |
|--------|---------|
| `app` | Basic app block with required directives |
| `appfull` | Full app block with all directives |
| `stack` | Multi-app frontend + backend template |
| `env` | Single env directive |
| `scale` | Autoscale directive |
| `header` | Comment header block |

### Live Diagnostics
As you type, errors are underlined in real time:
- 🔴 **Red** — Lexical and syntax errors (line and column precise)
- 🟡 **Yellow** — Semantic warnings (single replica, privileged ports)
- 🔵 **Blue** — Semantic errors (missing directives, port out of range)

### Compile Commands
| Action | How |
|--------|-----|
| Compile all targets | `Ctrl+Shift+B` or `▶ CloudDSL` status bar button |
| Right-click → Compile → Dockerfile | Context menu |
| Right-click → Compile → Kubernetes YAML | Context menu |
| Right-click → Compile → AWS Script | Context menu |
| Right-click → Show AST / Debug | Context menu |

## Requirements

- **Java 21 JRE** must be installed and on your `PATH`
- **`cloudc.jar`** must be present (see setup below)

## Setup

### Option 1 — Build from source (recommended)
```bash
# In the cloudc-java project root:
./build.sh
# This creates cloudc.jar — copy it alongside this extension or set the path in settings
```

### Option 2 — Point to existing JAR
Open VS Code settings (`Ctrl+,`) and set:
```json
"cloudc.jarPath": "/absolute/path/to/cloudc.jar"
```

## Extension Settings

| Setting | Default | Description |
|---------|---------|-------------|
| `cloudc.jarPath` | `""` | Path to `cloudc.jar`. Empty = auto-detect in workspace. |
| `cloudc.outputDir` | `"./output"` | Directory for generated files |
| `cloudc.defaultTarget` | `"all"` | Default compile target: `all`, `dockerfile`, `k8s`, `aws` |
| `cloudc.autoCompileOnSave` | `false` | Auto-compile `.dsl` files when saved |
| `cloudc.showOptimizerNotes` | `true` | Show optimizer notes in Problems panel |

## Building the Extension
>>>>>>> 97bf768c4264dc1634ab5b3ec6da9b467728fac0

```bash
cd vscode-extension
npm install
npm run compile
```

Then install the extension:
- Copy `cloudc.jar` into `vscode-extension/`
- Press `F5` in VS Code to launch the Extension Development Host

### Features

| Feature | Description |
|---------|-------------|
| Syntax Highlighting | Keywords, cloud IDs, strings, numbers all coloured |
| Code Snippets | `app`, `appfull`, `stack`, `env`, `scale` snippet triggers |
| Live Diagnostics | Red underlines for lexical/syntax/semantic errors as you type |
| Compile Button | `▶ CloudDSL` button in status bar |
| Right-click Menu | Compile → Dockerfile / K8s / AWS from context menu |
| Keyboard Shortcut | `Ctrl+Shift+B` compiles the current file |
| Auto-compile on Save | Enable in settings: `cloudc.autoCompileOnSave` |

---

## CloudDSL Language Reference

```dsl
# All supported directives:

app <name>                        # Required. App name (IDENTIFIER)
  cloud  aws | azure | gcp        # Required. Cloud provider
  container node | python | java  # Required. Container runtime
             | go | ruby | php
             | nginx | alpine
  replicas <integer>              # Optional. Default: 2
  expose   <port>                 # Optional. Default: 8080
  env      <KEY> "<value>"        # Optional. Repeatable
  volume   "<path>"               # Optional. Repeatable
  health   "<endpoint>"           # Optional. Default: /health
  scale    <min> <max>            # Optional. Generates HPA
```

### Supported Values

| Directive | Valid Values |
|-----------|-------------|
| `cloud` | `aws`, `azure`, `gcp` |
| `container` | `node`, `python`, `java`, `go`, `ruby`, `php`, `nginx`, `alpine` |
| `replicas` | Any integer ≥ 1 |
| `expose` | 1 – 65535 |
| `scale` | Two integers: min max (min ≤ max) |

---

## Compiler Architecture

```
CloudDSL Source
      │
      ▼
┌─────────────────┐
│  Phase 1        │  Lexer.java
│  Lexical Anal.  │  DFA tokenizer → Token stream
└────────┬────────┘
         │
         ▼
┌─────────────────┐
│  Phase 2        │  Parser.java
│  Syntax Anal.   │  Recursive descent → Parse Tree
└────────┬────────┘
         │
         ▼
┌─────────────────┐
│  Phase 3        │  SemanticAnalyser.java
│  Semantic Anal. │  Symbol Table + Validation
└────────┬────────┘
         │
         ▼
┌─────────────────┐
│  Phase 4        │  ASTNodes.java
│  IR / AST       │  Typed node hierarchy
└────────┬────────┘
         │
         ▼
┌─────────────────┐
│  Phase 5        │  Optimizer.java
│  Optimisation   │  Defaults injection + Autoscale inference
└────────┬────────┘
         │
    ┌────┴────┬────────────┐
    ▼         ▼            ▼
Dockerfile  K8s YAML   AWS Script
Generator   Generator  Generator
```

---

## Project Structure

```
cloudc-java/
├── src/
│   ├── main/java/com/cloudc/
│   │   ├── lexer/
│   │   │   ├── TokenType.java        Phase 1 — token classification enum
│   │   │   ├── Token.java            Phase 1 — token dataclass
│   │   │   ├── LexicalError.java     Phase 1 — error type
│   │   │   └── Lexer.java            Phase 1 — DFA tokenizer
│   │   ├── ast/
│   │   │   └── ASTNodes.java         Phase 4 — all AST node types
│   │   ├── parser/
│   │   │   ├── SyntaxError.java      Phase 2 — error type
│   │   │   └── Parser.java           Phase 2 — recursive descent parser
│   │   ├── semantic/
│   │   │   ├── SemanticError.java    Phase 3 — error type
│   │   │   └── SemanticAnalyser.java Phase 3 — symbol table + checks
│   │   ├── optimizer/
│   │   │   └── Optimizer.java        Phase 5 — IR optimisation pass
│   │   ├── codegen/
│   │   │   ├── dockerfile/
│   │   │   │   └── DockerfileGenerator.java   Phase 6 — Dockerfile output
│   │   │   ├── k8s/
│   │   │   │   └── K8sGenerator.java          Phase 6 — Kubernetes YAML
│   │   │   └── aws/
│   │   │       └── AwsGenerator.java          Phase 6 — AWS ECS script
│   │   ├── compiler/
│   │   │   ├── CompileResult.java    Result object
│   │   │   └── Compiler.java         Main 6-phase orchestrator
│   │   └── cli/
│   │       └── CloudC.java           CLI entry point
│   └── test/java/com/cloudc/
│       └── CompilerTests.java        38 unit + integration tests
├── vscode-extension/
│   ├── src/extension.ts              Extension main (TypeScript)
│   ├── syntaxes/clouddsl.tmLanguage.json   Syntax highlighting
│   ├── snippets/clouddsl.json        Code snippets
│   ├── language-configuration.json  Comment/bracket config
│   ├── package.json                  Extension manifest
│   └── tsconfig.json
├── examples/
│   ├── simple.dsl                   Single Node.js app example
│   └── fullstack.dsl                3-app full-stack example
├── build.sh                          Build + JAR script
└── README.md
```

---

## Error Messages

The compiler reports **three tiers of errors** with precise line/column info:

```
[LEXICAL ERROR]  Line 3, Col 7:  Unexpected character '@'
[SYNTAX ERROR]   Line 5, Col 1:  Expected 'app' declaration, got 'replicas'
[SEMANTIC ERROR] Line 8, Col 3:  Port 99999 is out of valid range (1–65535)
[WARNING]        Line 4, Col 5:  replicas=1 has no fault tolerance
```

---

## Tech Stack

| Component | Technology |
|-----------|-----------|
| Compiler  | Java 21 |
| Build     | Bash + javac + jar |
| VS Code Extension | TypeScript |
| Syntax Highlighting | TextMate Grammar |
| Tests     | Self-contained (no JUnit needed) |
=======
npm run compile       # Compile TypeScript → JavaScript
npm run package       # Package into .vsix (requires @vscode/vsce)
```

To install the `.vsix`:
```
code --install-extension cloudc-dsl-1.0.0.vsix
```

Or in VS Code: Extensions panel → `...` → Install from VSIX

## CloudDSL Language Quick Reference

```dsl
# Required directives
app <name>
  cloud  aws | azure | gcp
  container node | python | java | go | ruby | php | nginx | alpine

# Optional directives
  replicas <n>           # Default: 2
  expose   <port>        # Default: 8080
  env      KEY "value"   # Repeatable
  volume   "/path"       # Repeatable
  health   "/endpoint"   # Default: /health
  scale    <min> <max>   # Generates HPA in Kubernetes
```

---
*CloudDSL Compiler — Nitanshu Tak · UPES · Patent Pending*
