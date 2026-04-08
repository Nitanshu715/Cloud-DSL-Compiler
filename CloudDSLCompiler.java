///usr/bin/env java --source 21 "$0" "$@"; exit $?
/**
 * CloudDSL Compiler — Single-File Runnable Edition
 * ==================================================
 * This file contains the ENTIRE compiler in one place so you can
 * run it with ONLY a Java 21 JRE — no javac, no Maven, no build tools.
 *
 * RUN:  java CloudDSLCompiler.java examples/simple.dsl
 *       java CloudDSLCompiler.java examples/fullstack.dsl --debug
 *       java CloudDSLCompiler.java examples/simple.dsl --target k8s --out ./out
 *
 * Author  : Nitanshu Tak
 * SAP ID  : 500121943
 * College : UPES, Dehradun — B.Tech CSE, 3rd Year, CCVT Batch 2
 * Patent  : Pending (UPES R&D)
 */

import java.util.*;
import java.util.stream.*;
import java.io.*;
import java.nio.file.*;

// ════════════════════════════════════════════════════════════════════════════
// SECTION 12 — CLI ENTRY POINT
// ════════════════════════════════════════════════════════════════════════════

class CloudDSLCompiler {

    static final String R="\033[0m",BOLD="\033[1m",DIM="\033[2m",
        RED="\033[91m",GRN="\033[92m",YLW="\033[93m",BLU="\033[94m",CYN="\033[96m";

    static final Map<String,String> FILENAMES=Map.of(
        "dockerfile","Dockerfile","k8s","k8s.yaml","aws","deploy_aws.sh");

    public static void main(String[] args) throws Exception {
        banner();

        if(args.length==0){ usage(); System.exit(1); }

        String file=null, target="all", outDir=null;
        boolean debug=false, noOpt=false;

        for(int i=0;i<args.length;i++){
            switch(args[i]){
                case "--target"      -> { if(i+1<args.length) target=args[++i]; }
                case "--out"         -> { if(i+1<args.length) outDir=args[++i]; }
                case "--debug"       -> debug=true;
                case "--no-optimize" -> noOpt=true;
                case "--help","-h"   -> { usage(); return; }
                default              -> { if(!args[i].startsWith("--")) file=args[i]; }
            }
        }

        if(file==null){ System.err.println(RED+"  ✗ No input file."+R); usage(); System.exit(1); }
        var srcPath=Path.of(file);
        if(!Files.exists(srcPath)){ System.err.println(RED+"  ✗ File not found: "+file+R); System.exit(1); }

        String source=Files.readString(srcPath);
        Path   out   =Path.of(outDir!=null?outDir:srcPath.getParent()!=null?srcPath.getParent().toString():".");
        Set<String> targets=target.equals("all")?Set.of("dockerfile","k8s","aws"):Set.of(target);

        System.out.println(DIM+"  Source  : "+srcPath.toAbsolutePath()+R);
        System.out.println(DIM+"  Targets : "+String.join(", ",targets)+R);
        System.out.println(DIM+"  Output  : "+out.toAbsolutePath()+R+"\n");
        phases();

        var result=new Compiler().compile(source,targets,!noOpt,debug);

        if(!result.success){
            System.out.println("\n"+RED+BOLD+"  COMPILATION FAILED"+R+"\n");
            result.errors.forEach(e->System.out.println("  "+RED+e+R));
            System.out.println(); System.exit(1);
        }

        if(debug){
            System.out.println("\n"+CYN+BOLD+"── Token Stream "+("─".repeat(38))+R);
            result.tokens.forEach(t->System.out.println("  "+DIM+t+R));
            System.out.println("\n"+CYN+BOLD+"── Abstract Syntax Tree "+("─".repeat(30))+R);
            System.out.println("  "+result.astRepr.replace("\n","\n  ").stripTrailing());
            System.out.println();
        }
        if(!result.warnings.isEmpty()){
            System.out.println(YLW+BOLD+"Warnings:"+R);
            result.warnings.forEach(w->System.out.println("  "+YLW+w+R));
            System.out.println();
        }
        if(!result.optNotes.isEmpty()){
            System.out.println(BLU+BOLD+"Optimizer Notes:"+R);
            result.optNotes.forEach(n->System.out.println("  "+BLU+n+R));
            System.out.println();
        }

        System.out.println(GRN+BOLD+"Output Files:"+R);
        for(var ae:result.outputs.entrySet()){
            var appDir=out.resolve(ae.getKey());
            Files.createDirectories(appDir);
            for(var oe:ae.getValue().entrySet()){
                String fn=FILENAMES.getOrDefault(oe.getKey(),oe.getKey()+".txt");
                var fp=appDir.resolve(fn);
                Files.writeString(fp,oe.getValue());
                if(oe.getKey().equals("aws")) fp.toFile().setExecutable(true);
                System.out.printf("  %s✓%s  %s/%s  %s(%d bytes)%s%n",
                    GRN,R,ae.getKey(),fn,DIM,oe.getValue().getBytes().length,R);
            }
        }
        System.out.printf("%n  %s%s✅  Compilation successful — %d app(s)%s%n%n",GRN,BOLD,result.appCount,R);
    }

    static void banner(){
        System.out.println(CYN+BOLD);
        System.out.println("  ██████╗██╗      ██████╗ ██╗   ██╗██████╗  ██████╗");
        System.out.println(" ██╔════╝██║     ██╔═══██╗██║   ██║██╔══██╗██╔════╝");
        System.out.println(" ██║     ██║     ██║   ██║██║   ██║██║  ██║██║     ");
        System.out.println(" ██║     ██║     ██║   ██║██║   ██║██║  ██║██║     ");
        System.out.println(" ╚██████╗███████╗╚██████╔╝╚██████╔╝██████╔╝╚██████╗");
        System.out.println("  ╚═════╝╚══════╝ ╚═════╝  ╚═════╝ ╚═════╝  ╚═════╝");
        System.out.println(R+DIM+"  CloudDSL Compiler v1.0  |  Java 21  |  Nitanshu Tak  |  UPES"+R+"\n");
    }

    static void phases(){
        String[] ph={
            "① Lexical Analysis   (DFA Tokenizer)",
            "② Syntax Analysis    (Recursive Descent Parser)",
            "③ Semantic Analysis  (Symbol Table + Validation)",
            "④ IR / AST           (Abstract Syntax Tree)",
            "⑤ Optimisation       (Defaults + Auto-scale Inference)",
            "⑥ Code Generation    (Dockerfile  |  Kubernetes  |  AWS)"
        };
        for(var p:ph) System.out.println("  "+YLW+"◉"+R+" "+p);
    }

    static void usage(){
        System.out.println(BOLD+"Usage:"+R+" java CloudDSLCompiler.java <file.dsl> [options]\n");
        System.out.println(BOLD+"Options:"+R);
        System.out.println("  --target <dockerfile|k8s|aws>   Output target (default: all)");
        System.out.println("  --out <directory>                Output directory");
        System.out.println("  --debug                          Show token stream + AST");
        System.out.println("  --no-optimize                    Skip optimisation pass");
        System.out.println("  --help                           Show this message\n");
        System.out.println(BOLD+"Examples:"+R);
        System.out.println("  java CloudDSLCompiler.java examples/simple.dsl");
        System.out.println("  java CloudDSLCompiler.java examples/fullstack.dsl --debug");
        System.out.println("  java CloudDSLCompiler.java examples/simple.dsl --target k8s --out ./output\n");
    }
}

// SECTION 1 — TOKEN TYPES
// ════════════════════════════════════════════════════════════════════════════

enum TokenType {
    KEYWORD, CLOUD_ID, CONTAINER_ID, IDENTIFIER, INTEGER, STRING, EOF
}

// ════════════════════════════════════════════════════════════════════════════
// SECTION 2 — TOKEN
// ════════════════════════════════════════════════════════════════════════════

class Token {
    final TokenType type;
    final String    value;
    final int       line;
    final int       column;

    Token(TokenType type, String value, int line, int column) {
        this.type = type; this.value = value; this.line = line; this.column = column;
    }

    @Override public String toString() {
        return String.format("Token(%-14s %-22s L%d:C%d)", type.name(), "\""+value+"\"", line, column);
    }
}

// ════════════════════════════════════════════════════════════════════════════
// SECTION 3 — ERRORS
// ════════════════════════════════════════════════════════════════════════════

class LexicalError extends RuntimeException {
    final int line, column;
    LexicalError(String msg, int l, int c) {
        super("[LEXICAL ERROR] Line "+l+", Col "+c+": "+msg); line=l; column=c;
    }
}

class SyntaxError extends RuntimeException {
    final int line, column;
    SyntaxError(String msg, int l, int c) {
        super("[SYNTAX ERROR] Line "+l+", Col "+c+": "+msg); line=l; column=c;
    }
}

class SemanticException extends RuntimeException {
    final List<String> errors;
    final List<String> warnings;
    SemanticException(List<String> e, List<String> w) {
        super("Semantic analysis failed:\n"+String.join("\n",e)); errors=e; warnings=w;
    }
}

// ════════════════════════════════════════════════════════════════════════════
// SECTION 4 — AST NODES
// ════════════════════════════════════════════════════════════════════════════

class CloudNode    { String provider; int line,col; CloudNode(String p,int l,int c){provider=p;line=l;col=c;} }
class ContainerNode{ String runtime;  int line,col; ContainerNode(String r,int l,int c){runtime=r;line=l;col=c;} }
class ReplicaNode  { int count;       int line,col; ReplicaNode(int n,int l,int c){count=n;line=l;col=c;} }
class ExposeNode   { int port;        int line,col; ExposeNode(int p,int l,int c){port=p;line=l;col=c;} }
class HealthNode   { String endpoint; int line,col; HealthNode(String e,int l,int c){endpoint=e;line=l;col=c;} }
class ScaleNode    { int min,max;     int line,col; ScaleNode(int mn,int mx,int l,int c){min=mn;max=mx;line=l;col=c;} }
class EnvNode      { String key,val;  int line,col; EnvNode(String k,String v,int l,int c){key=k;val=v;line=l;col=c;} }
class VolumeNode   { String path;     int line,col; VolumeNode(String p,int l,int c){path=p;line=l;col=c;} }

class AppNode {
    String      name;
    int         line, col;
    CloudNode     cloud;
    ContainerNode container;
    ReplicaNode   replicas;
    ExposeNode    expose;
    HealthNode    health;
    ScaleNode     scale;
    List<EnvNode>    envs    = new ArrayList<>();
    List<VolumeNode> volumes = new ArrayList<>();
    AppNode(String n, int l, int c){ name=n; line=l; col=c; }
}

class ProgramNode { List<AppNode> apps = new ArrayList<>(); }

// ════════════════════════════════════════════════════════════════════════════
// SECTION 5 — LEXER (Phase 1)
// ════════════════════════════════════════════════════════════════════════════

class Lexer {
    private static final Set<String> KEYWORDS      = Set.of("app","cloud","container","replicas","expose","env","volume","health","scale");
    private static final Set<String> CLOUD_IDS     = Set.of("aws","azure","gcp");
    private static final Set<String> CONTAINER_IDS = Set.of("node","python","java","go","ruby","php","nginx","alpine");

    private final char[] src;
    private int pos=0, line=1, col=1;

    Lexer(String source){ src=source.toCharArray(); }

    private char peek(){ return pos<src.length ? src[pos] : '\0'; }
    private char advance(){
        char ch=src[pos++];
        if(ch=='\n'){line++;col=1;} else col++;
        return ch;
    }
    private boolean atEnd(){ return pos>=src.length; }

    private void skipWS(){
        while(!atEnd()){
            char ch=peek();
            if(ch==' '||ch=='\t'||ch=='\r'||ch=='\n') advance();
            else if(ch=='#'){ while(!atEnd()&&peek()!='\n') advance(); }
            else break;
        }
    }

    private Token readWord(){
        int sc=col; var sb=new StringBuilder();
        while(!atEnd()&&(Character.isLetterOrDigit(peek())||peek()=='-'||peek()=='_')) sb.append(advance());
        String w=sb.toString();
        if(KEYWORDS.contains(w))      return new Token(TokenType.KEYWORD,      w, line, sc);
        if(CLOUD_IDS.contains(w))     return new Token(TokenType.CLOUD_ID,     w, line, sc);
        if(CONTAINER_IDS.contains(w)) return new Token(TokenType.CONTAINER_ID, w, line, sc);
        return new Token(TokenType.IDENTIFIER, w, line, sc);
    }

    private Token readNumber(){
        int sc=col; var sb=new StringBuilder();
        while(!atEnd()&&Character.isDigit(peek())) sb.append(advance());
        return new Token(TokenType.INTEGER, sb.toString(), line, sc);
    }

    private Token readString(){
        int sc=col;
        char q=advance();
        var sb=new StringBuilder();
        while(!atEnd()){
            char ch=peek();
            if(ch=='\n') throw new LexicalError("Unterminated string literal",line,sc);
            if(ch==q){ advance(); break; }
            sb.append(advance());
        }
        return new Token(TokenType.STRING, sb.toString(), line, sc);
    }

    List<Token> tokenize(){
        var tokens=new ArrayList<Token>();
        while(true){
            skipWS();
            if(atEnd()){ tokens.add(new Token(TokenType.EOF,"<EOF>",line,col)); break; }
            char ch=peek();
            if(Character.isLetter(ch))      tokens.add(readWord());
            else if(Character.isDigit(ch))  tokens.add(readNumber());
            else if(ch=='"'||ch=='\'')      tokens.add(readString());
            else throw new LexicalError("Unexpected character '"+ch+"' (ASCII "+(int)ch+")", line, col);
        }
        return tokens;
    }
}

// ════════════════════════════════════════════════════════════════════════════
// SECTION 6 — PARSER (Phase 2)
// ════════════════════════════════════════════════════════════════════════════

class Parser {
    private static final Set<String> CONFIG_KW = Set.of("cloud","container","replicas","expose","env","volume","health","scale");
    private final List<Token> tokens;
    private int pos=0;

    Parser(List<Token> tokens){ this.tokens=tokens; }

    private Token cur(){ return tokens.get(pos); }
    private boolean isKw(String w){ Token t=cur(); return t.type==TokenType.KEYWORD&&t.value.equals(w); }

    private Token expectKw(String w){
        Token t=cur();
        if(!(t.type==TokenType.KEYWORD&&t.value.equals(w)))
            throw new SyntaxError("Expected '"+w+"', got '"+t.value+"'", t.line, t.column);
        return tokens.get(pos++);
    }

    private Token expectType(TokenType tp, String label){
        Token t=cur();
        if(t.type!=tp) throw new SyntaxError("Expected "+label+", got "+t.type.name()+" ('"+t.value+"')", t.line, t.column);
        return tokens.get(pos++);
    }

    private boolean atEOF(){ return cur().type==TokenType.EOF; }

    ProgramNode parse(){
        var prog=new ProgramNode();
        if(atEOF()) throw new SyntaxError("Empty program — at least one 'app' block required", 1, 1);
        while(!atEOF()){
            if(!isKw("app")){ Token t=cur(); throw new SyntaxError("Expected 'app', got '"+t.value+"'", t.line, t.column); }
            prog.apps.add(parseApp());
        }
        return prog;
    }

    private AppNode parseApp(){
        Token kw=expectKw("app");
        Token nm=expectType(TokenType.IDENTIFIER,"application name");
        var app=new AppNode(nm.value, kw.line, kw.column);
        while(!atEOF()){
            Token t=cur();
            if(t.type==TokenType.KEYWORD&&t.value.equals("app")) break;
            if(t.type==TokenType.KEYWORD&&CONFIG_KW.contains(t.value)) parseConfig(app);
            else throw new SyntaxError("Unexpected '"+t.value+"' in app '"+app.name+"'. Expected: "+String.join(", ",CONFIG_KW), t.line, t.column);
        }
        return app;
    }

    private void parseConfig(AppNode a){
        switch(cur().value){
            case "cloud"     -> a.cloud     = parseCloud();
            case "container" -> a.container = parseContainer();
            case "replicas"  -> a.replicas  = parseReplicas();
            case "expose"    -> a.expose    = parseExpose();
            case "env"       -> a.envs.add(parseEnv());
            case "volume"    -> a.volumes.add(parseVolume());
            case "health"    -> a.health    = parseHealth();
            case "scale"     -> a.scale     = parseScale();
        }
    }

    private CloudNode parseCloud(){
        Token kw=expectKw("cloud"); Token t=cur();
        if(t.type!=TokenType.CLOUD_ID) throw new SyntaxError("Expected cloud provider (aws|azure|gcp), got '"+t.value+"'", t.line, t.column);
        pos++; return new CloudNode(t.value, kw.line, kw.column);
    }
    private ContainerNode parseContainer(){
        Token kw=expectKw("container"); Token t=cur();
        if(t.type!=TokenType.CONTAINER_ID) throw new SyntaxError("Expected container runtime (node|python|java|go|ruby|php|nginx|alpine), got '"+t.value+"'", t.line, t.column);
        pos++; return new ContainerNode(t.value, kw.line, kw.column);
    }
    private ReplicaNode parseReplicas(){
        Token kw=expectKw("replicas"); Token t=expectType(TokenType.INTEGER,"integer");
        return new ReplicaNode(Integer.parseInt(t.value), kw.line, kw.column);
    }
    private ExposeNode parseExpose(){
        Token kw=expectKw("expose"); Token t=expectType(TokenType.INTEGER,"port number");
        return new ExposeNode(Integer.parseInt(t.value), kw.line, kw.column);
    }
    private EnvNode parseEnv(){
        Token kw=expectKw("env");
        Token k=expectType(TokenType.IDENTIFIER,"env key");
        Token v=expectType(TokenType.STRING,"quoted string");
        return new EnvNode(k.value, v.value, kw.line, kw.column);
    }
    private VolumeNode parseVolume(){
        Token kw=expectKw("volume"); Token p=expectType(TokenType.STRING,"quoted path");
        return new VolumeNode(p.value, kw.line, kw.column);
    }
    private HealthNode parseHealth(){
        Token kw=expectKw("health"); Token e=expectType(TokenType.STRING,"quoted endpoint");
        return new HealthNode(e.value, kw.line, kw.column);
    }
    private ScaleNode parseScale(){
        Token kw=expectKw("scale");
        Token mn=expectType(TokenType.INTEGER,"min replicas");
        Token mx=expectType(TokenType.INTEGER,"max replicas");
        return new ScaleNode(Integer.parseInt(mn.value), Integer.parseInt(mx.value), kw.line, kw.column);
    }
}

// ════════════════════════════════════════════════════════════════════════════
// SECTION 7 — SEMANTIC ANALYSER (Phase 3)
// ════════════════════════════════════════════════════════════════════════════

class SemanticAnalyser {
    private static final Set<Integer> PRIV_PORTS = Set.of(22,80,443,3306,5432,27017,6379);
    private final ProgramNode prog;
    private final List<String> errors=new ArrayList<>(), warnings=new ArrayList<>();

    SemanticAnalyser(ProgramNode prog){ this.prog=prog; }
    List<String> getWarnings(){ return warnings; }

    void analyse(){
        var seen=new HashMap<String,Integer>();
        for(var app:prog.apps){
            if(seen.containsKey(app.name))
                err("Duplicate app name '"+app.name+"' — already declared at line "+seen.get(app.name), app.line, app.col);
            else seen.put(app.name, app.line);
            checkApp(app);
        }
        if(!errors.isEmpty()) throw new SemanticException(errors, warnings);
    }

    private void checkApp(AppNode a){
        if(a.cloud==null)     err("App '"+a.name+"' missing mandatory 'cloud' directive",    a.line, a.col);
        if(a.container==null) err("App '"+a.name+"' missing mandatory 'container' directive", a.line, a.col);

        if(a.replicas!=null){
            if(a.replicas.count<1)     err("'replicas' must be >= 1, got "+a.replicas.count, a.replicas.line, a.replicas.col);
            else if(a.replicas.count==1) warn("App '"+a.name+"' has replicas=1 — no fault tolerance. Consider >= 2.", a.replicas.line, a.replicas.col);
        }
        if(a.expose!=null){
            int p=a.expose.port;
            if(p<1||p>65535)           err("Port "+p+" is out of range (1–65535)",            a.expose.line, a.expose.col);
            else if(PRIV_PORTS.contains(p)) warn("Port "+p+" is privileged — ensure container has permission to bind it.", a.expose.line, a.expose.col);
        }
        if(a.scale!=null){
            if(a.scale.min<1)          err("scale min ("+a.scale.min+") must be >= 1",        a.scale.line, a.scale.col);
            if(a.scale.max<a.scale.min) err("scale max ("+a.scale.max+") must be >= min ("+a.scale.min+")", a.scale.line, a.scale.col);
        }
        if(a.health!=null&&!a.health.endpoint.startsWith("/"))
            err("Health endpoint must start with '/', got '"+a.health.endpoint+"'",            a.health.line, a.health.col);

        var seenKeys=new HashMap<String,Integer>();
        for(var env:a.envs){
            if(seenKeys.containsKey(env.key)) err("Duplicate env key '"+env.key+"' in app '"+a.name+"'", env.line, env.col);
            else seenKeys.put(env.key, env.line);
            if(!env.key.equals(env.key.toUpperCase())) warn("Env key '"+env.key+"' should be UPPER_SNAKE_CASE", env.line, env.col);
        }
    }

    private void err(String m,int l,int c){ errors.add("[SEMANTIC ERROR] Line "+l+", Col "+c+": "+m); }
    private void warn(String m,int l,int c){ warnings.add("[WARNING] Line "+l+", Col "+c+": "+m); }
}

// ════════════════════════════════════════════════════════════════════════════
// SECTION 8 — OPTIMIZER (Phase 5)
// ════════════════════════════════════════════════════════════════════════════

class Optimizer {
    private final List<String> notes=new ArrayList<>();
    List<String> getNotes(){ return notes; }

    ProgramNode optimize(ProgramNode prog){
        for(var app:prog.apps){
            if(app.replicas==null){ app.replicas=new ReplicaNode(2,0,0); note(app.name,"Injected default replicas=2"); }
            if(app.expose  ==null){ app.expose  =new ExposeNode(8080,0,0); note(app.name,"Injected default expose=8080"); }
            if(app.health  ==null){ app.health  =new HealthNode("/health",0,0); note(app.name,"Injected default health='/health'"); }
            if(app.scale==null&&app.replicas!=null&&app.replicas.count>=2){
                int mn=app.replicas.count, mx=mn*3;
                app.scale=new ScaleNode(mn,mx,0,0);
                note(app.name,"Inferred auto-scale: min="+mn+" max="+mx+" (3× replica count)");
            }
        }
        return prog;
    }
    private void note(String n,String m){ notes.add("[OPTIMIZER] App '"+n+"': "+m); }
}

// ════════════════════════════════════════════════════════════════════════════
// SECTION 9 — CODE GENERATORS (Phase 6)
// ════════════════════════════════════════════════════════════════════════════

class DockerfileGenerator {
    private static final Map<String,String> BASE = Map.of(
        "node","node:20-alpine","python","python:3.12-slim","java","eclipse-temurin:21-jre-alpine",
        "go","golang:1.22-alpine","ruby","ruby:3.3-alpine","php","php:8.3-fpm-alpine",
        "nginx","nginx:1.25-alpine","alpine","alpine:3.19");
    private static final Map<String,String> INSTALL = Map.of(
        "node","RUN npm ci --only=production","python","RUN pip install --no-cache-dir -r requirements.txt",
        "java","","go","RUN go mod download && go build -o app .","ruby","RUN bundle install --without development test",
        "php","RUN composer install --no-dev","nginx","","alpine","");
    private static final Map<String,String> DEP_FILE = Map.of(
        "node","package*.json ./","python","requirements.txt ./","java",". .","go","go.mod go.sum ./",
        "ruby","Gemfile* ./","php","composer.json composer.lock ./","nginx",". .","alpine",". .");
    private static final Map<String,String> CMD = Map.of(
        "node","[\"node\", \"index.js\"]","python","[\"python\", \"app.py\"]","java","[\"java\", \"-jar\", \"app.jar\"]",
        "go","[\"./app\"]","ruby","[\"ruby\", \"app.rb\"]","php","[\"php-fpm\"]",
        "nginx","[\"nginx\", \"-g\", \"daemon off;\"]","alpine","[\"/bin/sh\"]");

    String generate(AppNode app){
        String rt     = app.container!=null ? app.container.runtime : "alpine";
        String base   = BASE.getOrDefault(rt,"alpine:latest");
        int    port   = app.expose  !=null ? app.expose.port         : 8080;
        String health = app.health  !=null ? app.health.endpoint      : "/health";
        String cmd    = CMD.getOrDefault(rt,"[\"/bin/sh\"]");
        String inst   = INSTALL.getOrDefault(rt,"");
        String dep    = DEP_FILE.getOrDefault(rt,". .");
        boolean hasDeps = !rt.equals("java")&&!rt.equals("nginx")&&!rt.equals("alpine");

        var sb=new StringBuilder();
        sb.append("# ─────────────────────────────────────────────────────────────\n");
        sb.append("# Dockerfile — generated by CloudDSL Compiler v1.0\n");
        sb.append("# App: ").append(app.name).append("  |  Runtime: ").append(rt).append("  |  Port: ").append(port).append("\n");
        sb.append("# ─────────────────────────────────────────────────────────────\n\n");
        sb.append("FROM ").append(base).append("\n\n");
        sb.append("WORKDIR /app\n\n");

        if(!app.envs.isEmpty()){
            sb.append("# Environment variables\n");
            for(var e:app.envs) sb.append("ENV ").append(e.key).append("=\"").append(e.val).append("\"\n");
            sb.append("\n");
        }

        if(hasDeps){
            sb.append("# Copy dependency manifest first (layer cache optimisation)\n");
            sb.append("COPY ").append(dep).append("\n");
            if(!inst.isEmpty()){ sb.append(inst).append("\n\n").append("# Copy application source\nCOPY . .\n"); }
        } else {
            sb.append("COPY . .\n");
        }
        sb.append("\n");

        if(!app.volumes.isEmpty()){
            sb.append("# Volume mount points\n");
            for(var v:app.volumes) sb.append("VOLUME [\"").append(v.path).append("\"]\n");
            sb.append("\n");
        }

        sb.append("EXPOSE ").append(port).append("\n\n");
        sb.append("HEALTHCHECK --interval=30s --timeout=10s --start-period=15s --retries=3 \\\n");
        sb.append("  CMD wget -qO- http://localhost:").append(port).append(health).append(" || exit 1\n\n");
        sb.append("CMD ").append(cmd).append("\n");
        return sb.toString();
    }
}

class K8sGenerator {
    private static final Map<String,String> IMAGES = Map.of(
        "node","node:20-alpine","python","python:3.12-slim","java","eclipse-temurin:21-jre-alpine",
        "go","golang:1.22-alpine","ruby","ruby:3.3-alpine","php","php:8.3-fpm-alpine",
        "nginx","nginx:1.25-alpine","alpine","alpine:3.19");

    String generate(AppNode app){
        String name    = app.name.toLowerCase().replace("_","-");
        String rt      = app.container!=null ? app.container.runtime : "alpine";
        String image   = IMAGES.getOrDefault(rt,"alpine:latest");
        int    port    = app.expose  !=null ? app.expose.port     : 8080;
        int    reps    = app.replicas!=null ? app.replicas.count  : 2;
        String health  = app.health  !=null ? app.health.endpoint : "/health";

        var sb=new StringBuilder();
        sb.append("# ─────────────────────────────────────────────────────────────\n");
        sb.append("# Kubernetes Manifest — generated by CloudDSL Compiler v1.0\n");
        sb.append("# App: ").append(name).append("  |  Runtime: ").append(rt).append("  |  Replicas: ").append(reps).append("\n");
        sb.append("# ─────────────────────────────────────────────────────────────\n\n");
        sb.append("apiVersion: apps/v1\nkind: Deployment\nmetadata:\n  name: ").append(name)
          .append("\n  labels:\n    app: ").append(name).append("\n    managed-by: cloudc-compiler\n");
        sb.append("spec:\n  replicas: ").append(reps)
          .append("\n  selector:\n    matchLabels:\n      app: ").append(name).append("\n");
        sb.append("  strategy:\n    type: RollingUpdate\n    rollingUpdate:\n      maxSurge: 1\n      maxUnavailable: 0\n");
        sb.append("  template:\n    metadata:\n      labels:\n        app: ").append(name).append("\n");
        sb.append("    spec:\n      containers:\n        - name: ").append(name).append("\n");
        sb.append("          image: ").append(image).append("\n          imagePullPolicy: Always\n");
        sb.append("          ports:\n            - containerPort: ").append(port).append("\n              protocol: TCP\n");

        if(!app.envs.isEmpty()){
            sb.append("          env:\n");
            for(var e:app.envs) sb.append("            - name: ").append(e.key).append("\n              value: \"").append(e.val).append("\"\n");
        }
        if(!app.volumes.isEmpty()){
            sb.append("          volumeMounts:\n");
            for(int i=0;i<app.volumes.size();i++)
                sb.append("            - name: vol-").append(i).append("\n              mountPath: ").append(app.volumes.get(i).path).append("\n");
        }
        sb.append("          resources:\n            requests:\n              memory: \"128Mi\"\n              cpu: \"100m\"\n");
        sb.append("            limits:\n              memory: \"512Mi\"\n              cpu: \"500m\"\n");
        sb.append("          livenessProbe:\n            httpGet:\n              path: ").append(health)
          .append("\n              port: ").append(port).append("\n            initialDelaySeconds: 15\n            periodSeconds: 20\n            failureThreshold: 3\n");
        sb.append("          readinessProbe:\n            httpGet:\n              path: ").append(health)
          .append("\n              port: ").append(port).append("\n            initialDelaySeconds: 5\n            periodSeconds: 10\n");
        if(!app.volumes.isEmpty()){
            sb.append("      volumes:\n");
            for(int i=0;i<app.volumes.size();i++) sb.append("        - name: vol-").append(i).append("\n          emptyDir: {}\n");
        }
        sb.append("\n---\napiVersion: v1\nkind: Service\nmetadata:\n  name: ").append(name).append("-svc\n");
        sb.append("  labels:\n    app: ").append(name).append("\nspec:\n  type: ClusterIP\n  selector:\n    app: ").append(name).append("\n");
        sb.append("  ports:\n    - protocol: TCP\n      port: 80\n      targetPort: ").append(port).append("\n");

        if(app.scale!=null){
            sb.append("\n---\napiVersion: autoscaling/v2\nkind: HorizontalPodAutoscaler\nmetadata:\n  name: ").append(name).append("-hpa\n");
            sb.append("spec:\n  scaleTargetRef:\n    apiVersion: apps/v1\n    kind: Deployment\n    name: ").append(name).append("\n");
            sb.append("  minReplicas: ").append(app.scale.min).append("\n  maxReplicas: ").append(app.scale.max).append("\n");
            sb.append("  metrics:\n    - type: Resource\n      resource:\n        name: cpu\n        target:\n          type: Utilization\n          averageUtilization: 70\n");
            sb.append("    - type: Resource\n      resource:\n        name: memory\n        target:\n          type: Utilization\n          averageUtilization: 80\n");
        }
        return sb.toString();
    }
}

class AwsGenerator {
    private static final Map<String,String> CPU = Map.of("java","1024","go","512","node","256","python","256","ruby","512","php","512","nginx","256","alpine","256");
    private static final Map<String,String> MEM = Map.of("java","2048","go","1024","node","512","python","512","ruby","1024","php","1024","nginx","512","alpine","512");

    String generate(AppNode app){
        String name   = app.name.toLowerCase().replace("_","-");
        String rt     = app.container!=null ? app.container.runtime : "alpine";
        int    port   = app.expose  !=null ? app.expose.port     : 8080;
        int    reps   = app.replicas!=null ? app.replicas.count  : 2;
        String health = app.health  !=null ? app.health.endpoint : "/health";
        String cpu    = CPU.getOrDefault(rt,"256");
        String mem    = MEM.getOrDefault(rt,"512");

        String envJson="[]";
        if(!app.envs.isEmpty()){
            var pairs=app.envs.stream().map(e->"{\"name\":\""+e.key+"\",\"value\":\""+e.val+"\"}").collect(Collectors.joining(","));
            envJson="["+pairs+"]";
        }

        return "#!/usr/bin/env bash\n"+
            "# ─────────────────────────────────────────────────────────────\n"+
            "# AWS Deployment Script — generated by CloudDSL Compiler v1.0\n"+
            "# App: "+app.name+"  |  Runtime: "+rt+"  |  Port: "+port+"  |  Replicas: "+reps+"\n"+
            "# Target: AWS ECS Fargate  |  Region: ap-south-1\n"+
            "# ─────────────────────────────────────────────────────────────\n"+
            "set -euo pipefail\n\n"+
            "APP_NAME=\""+name+"\"\n"+
            "AWS_REGION=\"ap-south-1\"\n"+
            "AWS_ACCOUNT_ID=$(aws sts get-caller-identity --query Account --output text)\n"+
            "ECR_REPO=\"${AWS_ACCOUNT_ID}.dkr.ecr.${AWS_REGION}.amazonaws.com/${APP_NAME}\"\n"+
            "IMAGE_TAG=\"$(git rev-parse --short HEAD 2>/dev/null || echo latest)\"\n"+
            "CLUSTER_NAME=\"${APP_NAME}-cluster\"\n"+
            "SERVICE_NAME=\"${APP_NAME}-service\"\n"+
            "TASK_FAMILY=\"${APP_NAME}-task\"\n"+
            "PORT="+port+"\nREPLICAS="+reps+"\nCPU=\""+cpu+"\"\nMEMORY=\""+mem+"\"\n\n"+
            "echo \"==> [1/7] Authenticating with Amazon ECR...\"\n"+
            "aws ecr get-login-password --region \"${AWS_REGION}\" | docker login --username AWS --password-stdin \"${AWS_ACCOUNT_ID}.dkr.ecr.${AWS_REGION}.amazonaws.com\"\n\n"+
            "echo \"==> [2/7] Ensuring ECR repository exists...\"\n"+
            "aws ecr describe-repositories --repository-names \"${APP_NAME}\" --region \"${AWS_REGION}\" > /dev/null 2>&1 || \\\n"+
            "  aws ecr create-repository --repository-name \"${APP_NAME}\" --region \"${AWS_REGION}\" --image-scanning-configuration scanOnPush=true\n\n"+
            "echo \"==> [3/7] Building and pushing Docker image...\"\n"+
            "docker build -t \"${APP_NAME}:${IMAGE_TAG}\" .\n"+
            "docker tag \"${APP_NAME}:${IMAGE_TAG}\" \"${ECR_REPO}:latest\"\n"+
            "docker push \"${ECR_REPO}:latest\"\n\n"+
            "echo \"==> [4/7] Registering ECS Task Definition...\"\n"+
            "aws logs create-log-group --log-group-name \"/ecs/${APP_NAME}\" --region \"${AWS_REGION}\" 2>/dev/null || true\n"+
            "TASK_ARN=$(aws ecs register-task-definition \\\n"+
            "  --family \"${TASK_FAMILY}\" --network-mode awsvpc --requires-compatibilities FARGATE \\\n"+
            "  --cpu \"${CPU}\" --memory \"${MEMORY}\" \\\n"+
            "  --execution-role-arn \"arn:aws:iam::${AWS_ACCOUNT_ID}:role/ecsTaskExecutionRole\" \\\n"+
            "  --container-definitions \"[{\\\"name\\\":\\\"${APP_NAME}\\\",\\\"image\\\":\\\"${ECR_REPO}:latest\\\",\\\"essential\\\":true,\\\"portMappings\\\":[{\\\"containerPort\\\":${PORT}}],\\\"environment\\\":"+envJson+",\\\"healthCheck\\\":{\\\"command\\\":[\\\"CMD-SHELL\\\",\\\"curl -f http://localhost:${PORT}"+health+" || exit 1\\\"],\\\"interval\\\":30,\\\"timeout\\\":10,\\\"retries\\\":3},\\\"logConfiguration\\\":{\\\"logDriver\\\":\\\"awslogs\\\",\\\"options\\\":{\\\"awslogs-group\\\":\\\"/ecs/${APP_NAME}\\\",\\\"awslogs-region\\\":\\\"${AWS_REGION}\\\",\\\"awslogs-stream-prefix\\\":\\\"ecs\\\"}}}]\" \\\n"+
            "  --query 'taskDefinition.taskDefinitionArn' --output text)\n\n"+
            "echo \"==> [5/7] Ensuring ECS cluster exists...\"\n"+
            "aws ecs describe-clusters --clusters \"${CLUSTER_NAME}\" --region \"${AWS_REGION}\" --query 'clusters[0].status' --output text 2>/dev/null | grep -q ACTIVE || \\\n"+
            "  aws ecs create-cluster --cluster-name \"${CLUSTER_NAME}\" --region \"${AWS_REGION}\" --capacity-providers FARGATE\n\n"+
            "echo \"==> [6/7] Deploying ECS Fargate service (${REPLICAS} replica(s))...\"\n"+
            "SERVICE_STATUS=$(aws ecs describe-services --cluster \"${CLUSTER_NAME}\" --services \"${SERVICE_NAME}\" --region \"${AWS_REGION}\" --query 'services[0].status' --output text 2>/dev/null || echo MISSING)\n"+
            "if [ \"${SERVICE_STATUS}\" == \"ACTIVE\" ]; then\n"+
            "  aws ecs update-service --cluster \"${CLUSTER_NAME}\" --service \"${SERVICE_NAME}\" --task-definition \"${TASK_ARN}\" --desired-count \"${REPLICAS}\" --region \"${AWS_REGION}\"\n"+
            "else\n"+
            "  aws ecs create-service --cluster \"${CLUSTER_NAME}\" --service-name \"${SERVICE_NAME}\" --task-definition \"${TASK_ARN}\" --desired-count \"${REPLICAS}\" --launch-type FARGATE \\\n"+
            "    --network-configuration \"awsvpcConfiguration={subnets=[subnet-XXXX],securityGroups=[sg-XXXX],assignPublicIp=ENABLED}\" --region \"${AWS_REGION}\"\n"+
            "fi\n\n"+
            "echo \"==> [7/7] Waiting for service to stabilise...\"\n"+
            "aws ecs wait services-stable --cluster \"${CLUSTER_NAME}\" --services \"${SERVICE_NAME}\" --region \"${AWS_REGION}\"\n"+
            "echo \"\\n✅  Deployment complete! App: ${APP_NAME}  Cluster: ${CLUSTER_NAME}  Replicas: ${REPLICAS}\"\n";
    }
}

// ════════════════════════════════════════════════════════════════════════════
// SECTION 10 — COMPILE RESULT
// ════════════════════════════════════════════════════════════════════════════

class CompileResult {
    boolean success=false;
    int     appCount=0;
    Map<String,Map<String,String>> outputs=new LinkedHashMap<>();
    List<String> errors=new ArrayList<>(), warnings=new ArrayList<>(), optNotes=new ArrayList<>(), tokens=new ArrayList<>();
    String astRepr="";
    void addOut(String app, String target, String content){
        outputs.computeIfAbsent(app, k->new LinkedHashMap<>()).put(target,content);
    }
}

// ════════════════════════════════════════════════════════════════════════════
// SECTION 11 — COMPILER ORCHESTRATOR
// ════════════════════════════════════════════════════════════════════════════

class Compiler {
    CompileResult compile(String source, Set<String> targets, boolean optimise, boolean debug){
        var result=new CompileResult();
        if(targets==null||targets.isEmpty()) targets=Set.of("dockerfile","k8s","aws");

        // Phase 1
        List<Token> tokens;
        try{ tokens=new Lexer(source).tokenize(); }
        catch(LexicalError e){ result.errors.add(e.getMessage()); return result; }
        if(debug) tokens.forEach(t->result.tokens.add(t.toString()));

        // Phase 2
        ProgramNode prog;
        try{ prog=new Parser(tokens).parse(); }
        catch(SyntaxError e){ result.errors.add(e.getMessage()); return result; }
        if(debug) result.astRepr=astRepr(prog);

        // Phase 3
        var sa=new SemanticAnalyser(prog);
        try{ sa.analyse(); result.warnings.addAll(sa.getWarnings()); }
        catch(SemanticException e){ result.errors.addAll(e.errors); result.warnings.addAll(e.warnings); return result; }

        // Phase 5
        if(optimise){
            var opt=new Optimizer();
            prog=opt.optimize(prog);
            result.optNotes.addAll(opt.getNotes());
        }

        // Phase 6
        var dfGen=new DockerfileGenerator();
        var k8Gen=new K8sGenerator();
        var awGen=new AwsGenerator();
        result.appCount=prog.apps.size();
        for(var app:prog.apps){
            if(targets.contains("dockerfile")) result.addOut(app.name,"dockerfile",dfGen.generate(app));
            if(targets.contains("k8s"))        result.addOut(app.name,"k8s",       k8Gen.generate(app));
            if(targets.contains("aws"))        result.addOut(app.name,"aws",       awGen.generate(app));
        }
        result.success=true;
        return result;
    }

    private String astRepr(ProgramNode prog){
        var sb=new StringBuilder("ProgramNode\n");
        for(var a:prog.apps){
            sb.append("  └── AppNode(name=\"").append(a.name).append("\")\n");
            if(a.cloud    !=null) sb.append("        ├── CloudNode(provider=\"").append(a.cloud.provider).append("\")\n");
            if(a.container!=null) sb.append("        ├── ContainerNode(runtime=\"").append(a.container.runtime).append("\")\n");
            if(a.replicas !=null) sb.append("        ├── ReplicaNode(count=").append(a.replicas.count).append(")\n");
            if(a.expose   !=null) sb.append("        ├── ExposeNode(port=").append(a.expose.port).append(")\n");
            if(a.health   !=null) sb.append("        ├── HealthNode(endpoint=\"").append(a.health.endpoint).append("\")\n");
            if(a.scale    !=null) sb.append("        ├── ScaleNode(min=").append(a.scale.min).append(", max=").append(a.scale.max).append(")\n");
            for(var e:a.envs)    sb.append("        ├── EnvNode(\"").append(e.key).append("\"=\"").append(e.val).append("\")\n");
            for(var v:a.volumes) sb.append("        └── VolumeNode(\"").append(v.path).append("\")\n");
        }
        return sb.toString();
    }
}

// ════════════════════════════════════════════════════════════════════════════
