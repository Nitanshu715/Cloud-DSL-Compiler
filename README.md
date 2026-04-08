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

```bash
cd vscode-extension
npm install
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
