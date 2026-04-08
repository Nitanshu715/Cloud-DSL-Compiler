import * as vscode from 'vscode';
import * as cp     from 'child_process';
import * as path   from 'path';
import * as fs     from 'fs';

/**
 * CloudDSL VS Code Extension — extension.ts
 * ==========================================
 * Provides:
 *   - Syntax highlighting  (via grammar)
 *   - Snippets             (via snippets file)
 *   - Inline diagnostics   (real-time error underlining)
 *   - Compile commands     (run cloudc.jar on current file)
 *   - Status bar button    (▶ CloudDSL Compile)
 *   - Output channel       (compiler output)
 *   - Auto-compile on save (configurable)
 */

// ── Output channel (shared across commands) ───────────────────────────────────
let outputChannel: vscode.OutputChannel;

// ── Diagnostics collection ────────────────────────────────────────────────────
let diagnosticCollection: vscode.DiagnosticCollection;

// ── Status bar item ───────────────────────────────────────────────────────────
let statusBar: vscode.StatusBarItem;

// ── Extension activate ────────────────────────────────────────────────────────
export function activate(context: vscode.ExtensionContext) {

    outputChannel       = vscode.window.createOutputChannel('CloudDSL Compiler');
    diagnosticCollection = vscode.languages.createDiagnosticCollection('clouddsl');

    // Status bar button
    statusBar = vscode.window.createStatusBarItem(vscode.StatusBarAlignment.Left, 100);
    statusBar.command = 'cloudc.compile';
    statusBar.text    = '$(play) CloudDSL';
    statusBar.tooltip = 'Compile current .dsl file (Ctrl+Shift+B)';
    context.subscriptions.push(statusBar);

    // Show status bar only when a .dsl file is open
    context.subscriptions.push(
        vscode.window.onDidChangeActiveTextEditor(editor => {
            if (editor?.document.languageId === 'clouddsl') {
                statusBar.show();
                // Live validation on file open
                validateDocument(editor.document, context);
            } else {
                statusBar.hide();
            }
        })
    );

    // Live validation on every keystroke (debounced)
    let debounceTimer: NodeJS.Timeout;
    context.subscriptions.push(
        vscode.workspace.onDidChangeTextDocument(event => {
            if (event.document.languageId !== 'clouddsl') return;
            clearTimeout(debounceTimer);
            debounceTimer = setTimeout(() => {
                validateDocument(event.document, context);
            }, 600);   // 600ms debounce
        })
    );

    // Auto-compile on save
    context.subscriptions.push(
        vscode.workspace.onDidSaveTextDocument(doc => {
            if (doc.languageId !== 'clouddsl') return;
            const cfg = vscode.workspace.getConfiguration('cloudc');
            if (cfg.get<boolean>('autoCompileOnSave')) {
                runCompiler(doc.uri, 'all', context);
            }
        })
    );

    // Register commands
    context.subscriptions.push(
        vscode.commands.registerCommand('cloudc.compile',           () => compileActive('all',        context)),
        vscode.commands.registerCommand('cloudc.compileDockerfile', () => compileActive('dockerfile', context)),
        vscode.commands.registerCommand('cloudc.compileK8s',        () => compileActive('k8s',        context)),
        vscode.commands.registerCommand('cloudc.compileAws',        () => compileActive('aws',        context)),
        vscode.commands.registerCommand('cloudc.showAst',           () => compileActive('all',        context, true)),
    );

    // Show status bar if a .dsl file is already open on activation
    if (vscode.window.activeTextEditor?.document.languageId === 'clouddsl') {
        statusBar.show();
    }

    outputChannel.appendLine('CloudDSL Compiler extension activated. v1.0.0');
}

// ── Compile the active editor's file ─────────────────────────────────────────
async function compileActive(target: string, context: vscode.ExtensionContext, debug = false) {
    const editor = vscode.window.activeTextEditor;
    if (!editor) {
        vscode.window.showWarningMessage('CloudDSL: No active editor found.');
        return;
    }
    if (editor.document.languageId !== 'clouddsl') {
        vscode.window.showWarningMessage('CloudDSL: Active file is not a .dsl file.');
        return;
    }
    // Save before compiling
    await editor.document.save();
    runCompiler(editor.document.uri, target, context, debug);
}

// ── Run cloudc.jar and handle output ──────────────────────────────────────────
function runCompiler(
    uri:     vscode.Uri,
    target:  string,
    context: vscode.ExtensionContext,
    debug  = false
) {
    const cfg      = vscode.workspace.getConfiguration('cloudc');
    const filePath = uri.fsPath;
    const outDir   = cfg.get<string>('outputDir') || './output';
    const jarPath  = resolveJar(cfg, context);

    if (!jarPath) {
        vscode.window.showErrorMessage(
            'CloudDSL: cloudc.jar not found. ' +
            'Set "cloudc.jarPath" in settings or run build.sh first.'
        );
        return;
    }

    const args: string[] = [
        '-jar', jarPath,
        filePath,
        '--target', target,
        '--out', outDir,
    ];
    if (debug) args.push('--debug');

    outputChannel.clear();
    outputChannel.show(true);
    outputChannel.appendLine(`CloudDSL Compiler v1.0.0`);
    outputChannel.appendLine('═'.repeat(50));
    outputChannel.appendLine(`  File   : ${filePath}`);
    outputChannel.appendLine(`  Target : ${target}`);
    outputChannel.appendLine(`  Output : ${outDir}`);
    outputChannel.appendLine('');

    statusBar.text = '$(loading~spin) Compiling...';

    const proc = cp.spawn('java', args, { cwd: path.dirname(filePath) });

    proc.stdout.on('data', (data: Buffer) => {
        outputChannel.append(data.toString());
    });
    proc.stderr.on('data', (data: Buffer) => {
        outputChannel.append(data.toString());
    });

    proc.on('close', (code: number) => {
        statusBar.text = '$(play) CloudDSL';

        if (code === 0) {
            vscode.window.showInformationMessage(
                `✅ CloudDSL compiled successfully → ${outDir}`,
                'Open Output'
            ).then(selection => {
                if (selection === 'Open Output') {
                    vscode.commands.executeCommand(
                        'revealFileInOS',
                        vscode.Uri.file(path.resolve(path.dirname(filePath), outDir))
                    );
                }
            });
            diagnosticCollection.set(uri, []);   // clear errors
        } else {
            vscode.window.showErrorMessage('CloudDSL: Compilation failed — see Output panel for details.');
        }
    });
}

// ── Live validation (inline diagnostics) ──────────────────────────────────────
function validateDocument(doc: vscode.TextDocument, context: vscode.ExtensionContext) {
    const cfg     = vscode.workspace.getConfiguration('cloudc');
    const jarPath = resolveJar(cfg, context);
    if (!jarPath) return;    // no jar = no live diagnostics, that's fine

    const tmp = require('os').tmpdir() + '/cloudc_validate.dsl';
    fs.writeFileSync(tmp, doc.getText(), 'utf8');

    const proc = cp.spawnSync('java', ['-jar', jarPath, tmp, '--target', 'dockerfile'], {
        timeout: 5000
    });

    const output = (proc.stdout?.toString() || '') + (proc.stderr?.toString() || '');
    const diags  = parseErrors(output, doc);
    diagnosticCollection.set(doc.uri, diags);
}

// ── Parse compiler error output into VS Code Diagnostics ─────────────────────
function parseErrors(output: string, doc: vscode.TextDocument): vscode.Diagnostic[] {
    const diags: vscode.Diagnostic[] = [];

    // Pattern: [LEXICAL ERROR] Line 4, Col 7: ...
    //          [SYNTAX ERROR]  Line 2, Col 1: ...
    //          [SEMANTIC ERROR] Line 5, Col 3: ...
    const pattern = /\[(LEXICAL|SYNTAX|SEMANTIC) ERROR\] Line (\d+), Col (\d+): (.+)/g;
    let match: RegExpExecArray | null;

    while ((match = pattern.exec(output)) !== null) {
        const [, errType, lineStr, colStr, message] = match;
        const line = Math.max(0, parseInt(lineStr, 10) - 1);
        const col  = Math.max(0, parseInt(colStr,  10) - 1);

        const lineText = doc.lineAt(Math.min(line, doc.lineCount - 1)).text;
        const range    = new vscode.Range(line, col, line, lineText.length);

        const severity = errType === 'SEMANTIC'
            ? vscode.DiagnosticSeverity.Warning
            : vscode.DiagnosticSeverity.Error;

        const diag        = new vscode.Diagnostic(range, `CloudDSL: ${message}`, severity);
        diag.source       = 'CloudDSL Compiler';
        diag.code         = errType;
        diags.push(diag);
    }

    // Warnings
    const warnPattern = /\[WARNING\] Line (\d+), Col (\d+): (.+)/g;
    while ((match = warnPattern.exec(output)) !== null) {
        const [, lineStr, colStr, message] = match;
        const line  = Math.max(0, parseInt(lineStr, 10) - 1);
        const col   = Math.max(0, parseInt(colStr,  10) - 1);
        const range = new vscode.Range(line, col, line, col + 10);
        const diag  = new vscode.Diagnostic(range, `CloudDSL: ${message}`, vscode.DiagnosticSeverity.Warning);
        diag.source = 'CloudDSL Compiler';
        diags.push(diag);
    }

    return diags;
}

// ── Resolve path to cloudc.jar ────────────────────────────────────────────────
function resolveJar(cfg: vscode.WorkspaceConfiguration, context: vscode.ExtensionContext): string | null {
    // 1. User-configured path
    const configured = cfg.get<string>('jarPath');
    if (configured && fs.existsSync(configured)) return configured;

    // 2. Bundled inside extension (for packaged .vsix)
    const bundled = path.join(context.extensionPath, 'cloudc.jar');
    if (fs.existsSync(bundled)) return bundled;

    // 3. Workspace root
    const wsRoot = vscode.workspace.workspaceFolders?.[0]?.uri.fsPath;
    if (wsRoot) {
        const wsJar = path.join(wsRoot, 'cloudc.jar');
        if (fs.existsSync(wsJar)) return wsJar;
    }

    return null;
}

// ── Deactivate ────────────────────────────────────────────────────────────────
export function deactivate() {
    diagnosticCollection.dispose();
    outputChannel.dispose();
    statusBar.dispose();
}
