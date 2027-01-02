package io.github.tenol.microfab.sv;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Named scalar port connections, deterministic content-based module names, bounded elaboration. */
public final class SvHierarchy {
    private static final String PREFIX="mf_";
    private static final Set<String> TYPES=Set.of("wire","logic","reg");
    private record Port(String name,String dir,String type){}
    private record Module(String name,List<Port> ports,List<String> body,List<String> tokens){}
    public record Library(String root,Map<String,String> modules){}
    private static void require(boolean good){if(!good)throw new IllegalArgumentException("Invalid module hierarchy");}
    public static boolean hierarchical(String source){
        try{return SvImportValidator.lexTokens(source).stream().filter("module"::equals).count()>1;}
        catch(RuntimeException e){return false;}
    }
    private static boolean ident(String s){return s.matches("[A-Za-z_][A-Za-z0-9_$]*");}
    private static boolean childName(String s){return s.matches("mf_[a-f0-9]{64}");}
    private static final class Cursor {
        final List<String> tokens;int i;
        Cursor(List<String> t){tokens=t;}
        String next(){require(i<tokens.size());return tokens.get(i++);}
        boolean at(String s){return i<tokens.size()&&tokens.get(i).equals(s);}
        boolean take(String s){if(at(s)){i++;return true;}return false;}
        void expect(String s){require(take(s));}
        boolean done(){return i==tokens.size();}
    }
    private static Map<String,Module> modules(String source){
        require(source.length()<=SvCompiler.MAX_SOURCE);
        Cursor c=new Cursor(SvImportValidator.lexTokens(source));Map<String,Module> result=new LinkedHashMap<>();
        while(!c.done()){
            int start=c.i;c.expect("module");String n=c.next();require(result.isEmpty()?n.equals("main"):childName(n));
            c.expect("(");List<Port> ports=new ArrayList<>();String dir=null,type="wire";Set<String> names=new HashSet<>();
            if(!c.at(")"))do{
                if(c.at("input")||c.at("output")){dir=c.next();type=c.at("wire")||c.at("logic")?c.next():"wire";}
                require(dir!=null);String pin=c.next();require(ident(pin)&&names.add(pin)&&validPort(pin,ports));
                ports.add(new Port(pin,dir,type));
            }while(c.take(","));
            c.expect(")");c.expect(";");int body=c.i;
            while(!c.at("endmodule")){require(!c.at("module"));c.next();}
            List<String> contents=List.copyOf(c.tokens.subList(body,c.i));require(contents.stream().noneMatch(t->t.startsWith("_mf_i")));c.expect("endmodule");
            require(result.putIfAbsent(n,new Module(n,List.copyOf(ports),contents,List.copyOf(c.tokens.subList(start,c.i))))==null);
            require(result.size()<=256);
        }
        require(!result.isEmpty());return result;
    }
    private static boolean validPort(String name,List<Port> other){
        String[] parts=name.split("_",2);
        if(!Set.of("north","east","south","west").contains(parts[0]))return false;
        if(parts.length==2&&Arrays.stream(net.minecraft.world.item.DyeColor.values()).noneMatch(c->c.getName().equals(parts[1])))return false;
        for(Port port:other){
            String[] before=port.name.split("_",2);
            if(before[0].equals(parts[0])&&(before.length==1||parts.length==1))return false;
        }
        return true;
    }
    private static String text(List<String> t){return String.join(" ",t).replace(" ;",";\n").replace(" endmodule","\nendmodule\n");}
    public static Library library(String source){
        Map<String,Module> ms=modules(source);
        String root;
        try{root=PREFIX+HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text(SvImportValidator.lexTokens(source)).getBytes(StandardCharsets.UTF_8)));}
        catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}
        Map<String,String> out=new TreeMap<>();
        for(Module m:ms.values()){
            List<String> tokens=new ArrayList<>(m.tokens);
            String n=m.name.equals("main")?root:m.name;
            tokens.set(1,n);require(out.putIfAbsent(n,text(tokens))==null);
        }
        return new Library(root,out);
    }
    public static String flatten(String source){
        if(!hierarchical(source))return source;
        Map<String,Module> ms=modules(source);
        Expansion e=new Expansion(ms);Module root=ms.get("main");
        e.expand(root,"",Map.of(),new HashSet<>(),0);
        require(e.visited.equals(ms.keySet()));
        String header=text(root.tokens.subList(0,root.tokens.indexOf(";")+1));
        String flat=header+e.decls+e.logic+"endmodule\n";
        require(flat.length()<=SvCompiler.MAX_SOURCE);return flat;
    }
    private static final class Expansion {
        final Map<String,Module> modules;final Set<String> visited=new HashSet<>();
        final StringBuilder decls=new StringBuilder(),logic=new StringBuilder();int instances;
        Expansion(Map<String,Module> m){modules=m;}
        void append(StringBuilder b,String s){require(decls.length()+logic.length()+s.length()<=SvCompiler.MAX_SOURCE);b.append(s);}
        void expand(Module m,String prefix,Map<String,String> connected,Set<String> stack,int depth){
            require(depth<=16&&instances++<4096&&stack.add(m.name));visited.add(m.name);
            Map<String,String> local=new HashMap<>();
            for(Port port:m.ports){
                String renamed=prefix+port.name;require(local.putIfAbsent(port.name,renamed)==null);
                if(depth>0){
                    require(connected.containsKey(port.name));
                    append(decls,port.type+" "+renamed+";\n");
                    if(port.dir.equals("input"))append(logic,"assign "+renamed+" = "+connected.get(port.name)+";\n");
                    else append(logic,"assign "+connected.get(port.name)+" = "+renamed+";\n");
                }
            }
            // Declarations can be interspersed with statements. Collect and rename once.
            List<String> body=m.body;List<String> statements=new ArrayList<>();
            for(int i=0;i<body.size();){
                String t=body.get(i);
                if(TYPES.contains(t)){
                    Cursor c=new Cursor(body.subList(i,body.size()));String type=c.next();String range="";
                    if(c.take("[")){range="["+c.next()+":";c.expect(":");range+=c.next()+"]";c.expect("]");}
                    do{String name=c.next();require(SvImportValidator.legalIdentifier(name)&&!name.startsWith("_mf_i")&&local.putIfAbsent(name,prefix+name)==null);
                        append(decls,type+" "+range+" "+prefix+name+";\n");}while(c.take(","));
                    c.expect(";");i+=c.i;
                }else{statements.add(t);i++;}
            }
            Set<String> names=new HashSet<>();
            for(int i=0;i<statements.size();){
                String t=statements.get(i);
                if(childName(t)&&modules.containsKey(t)){
                    Cursor c=new Cursor(statements.subList(i,statements.size()));Module child=modules.get(c.next());
                    String instance=c.next();require(SvImportValidator.legalIdentifier(instance)&&names.add(instance));c.expect("(");Map<String,String> wires=new HashMap<>();
                    if(!c.at(")"))do{
                        c.expect(".");String port=c.next();c.expect("(");String wire=c.next();c.expect(")");
                        require(local.containsKey(wire)&&wires.putIfAbsent(port,local.get(wire))==null);
                    }while(c.take(","));
                    c.expect(")");c.expect(";");require(wires.size()==child.ports.size());
                    expand(child,"_mf_i"+instances+"_",wires,stack,depth+1);i+=c.i;
                }else{
                    require(!SvImportValidator.legalIdentifier(t)||local.containsKey(t));
                    append(logic,local.getOrDefault(t,t)+" ");i++;
                }
            }
            stack.remove(m.name);
        }
    }
}
