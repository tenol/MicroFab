package io.github.tenol.microfab.sv;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.DyeColor;

import java.util.*;
import java.util.regex.Pattern;

/**
 * Conservative, bounded parser of the synthesizable MicroFab HDL subset.
 * Never interprets directives, executes HDL, guesses unsupported grammar or uses regex
 * to infer feedback. Dependencies are extracted from parsed expressions and assignments.
 */
public final class SvImportValidator {
    private static final int MAX_BITS=16_384,MAX_DEPTH=64,MAX_EDGES=2_000_000;
    private static final Set<String> SIDES=Set.of("north","east","south","west");
    private static final Set<String> COLORS=new HashSet<>();
    static{for(DyeColor c:DyeColor.values())COLORS.add(c.getName());}
    private static final Pattern IDENT=Pattern.compile("[A-Za-z_][A-Za-z0-9_$]*");
    private static final Pattern NUMBER=Pattern.compile("(?:[0-9][0-9_]*|[0-9][0-9_]*'[bBoOdDhH][0-9a-fA-F_]+)");
    private static final Set<String> KEYWORDS=Set.of("module","endmodule","input","output","inout","wire","logic","reg","assign","always","always_ff","always_comb","always_latch","posedge","negedge","or","begin","end","if","else","case","endcase","initial","final","generate","endgenerate","parameter","localparam","signed","unsigned","integer","int","bit","byte","shortint","longint","time","real","shortreal","realtime","string","struct","union","enum","typedef","function","endfunction","task","endtask","for","foreach","while","repeat","forever","do","return","break","continue","default","unique","priority","and","nand","nor","xor","xnor","not","buf","tran","tri","tri0","tri1","wand","wor","supply0","supply1","interface","package","class","program","assert","assume","cover","property","sequence","wait","fork","join","automatic","static","const","var","local","protected","genvar","event","void","ref","import","export","inside","matches","dist");
    private record Token(String text,int line,int col){}
    private static final class Bad extends RuntimeException {
        final Token token;final String key,detail;
        Bad(Token t,String key,String detail){super(null,null,false,false);this.token=t;this.key=key;this.detail=detail.length()>120?detail.substring(0,120)+"…":detail;}
    }
    static boolean legalIdentifier(String s){return IDENT.matcher(s).matches()&&!KEYWORDS.contains(s);}
    static List<String> lexTokens(String source){
        return new SvImportValidator(source).tokens.stream().map(Token::text).filter(t->!t.equals("<eof>")).toList();
    }
    public static List<Component> validate(String source){
        if(source.length()<=SvCompiler.MAX_SOURCE){
            try{if(SvHierarchy.hierarchical(source))source=SvHierarchy.flatten(source);}
            catch(RuntimeException e){return List.of(Component.translatable("gui.microfab.chip.invalid_hierarchy"));}
        }
        return validateFlat(source);
    }
    static List<Component> validateFlat(String source){
        if(source.length()>SvCompiler.MAX_SOURCE)
            return List.of(Component.translatable("gui.microfab.sv.import_size",SvCompiler.MAX_SOURCE));
        try{new SvImportValidator(source).parse();return List.of();}
        catch(Bad e){return List.of(Component.translatable("gui.microfab.sv.import_at",e.token.line,e.token.col,
                Component.translatable("gui.microfab.sv.import."+e.key,e.detail)));}
        catch(RuntimeException e){return List.of(Component.translatable("gui.microfab.sv.import.invalid"));}
    }
    private record Signal(Token token,String type,boolean input,boolean output,int high,int low,boolean vector){
        int width(){return high-low+1;}
        String bit(int index){return vector?token.text+"["+index+"]":token.text;}
        List<String> bits(){List<String> b=new ArrayList<>(width());for(int i=low;i<=high;i++)b.add(bit(i));return b;}
    }
    private static final class Expr {
        final List<Set<String>> bits;final String simple;private Set<String> cached;
        SvChipProgram.Value value;
        Expr(List<Set<String>> bits,String simple){this.bits=bits;this.simple=simple;}
        Set<String> deps(){if(cached==null){Set<String> out=new HashSet<>();
            Set<Set<String>> seen=Collections.newSetFromMap(new IdentityHashMap<>());
            for(Set<String> b:bits)if(seen.add(b))out.addAll(b);cached=out;}return cached;}
        boolean constant(){return bits.stream().allMatch(Set::isEmpty);}
    }
    private record Drive(Token token,Set<String> deps){}
    private record Body(Map<String,Set<String>> writes,Set<String> intrinsicallyConstant,String condition,Body yes,Body no,Map<String,SvChipProgram.Value> values){}
    private final String source;
    private final List<Token> tokens=new ArrayList<>();
    private final Map<String,Signal> signals=new LinkedHashMap<>();
    private final Map<String,Drive> drivers=new LinkedHashMap<>();
    private final Map<String,Token> used=new LinkedHashMap<>();
    private final Map<String,Boolean> sideBus=new HashMap<>();
    private int index,bits,edges;
    private long work;
    private boolean fabricating;
    private final Map<String,SvChipProgram.Value> combinational=new LinkedHashMap<>();
    private final List<SvChipProgram.FlipFlop> flipFlops=new ArrayList<>();
    static SvChipProgram program(String source){
        if(source.length()>SvCompiler.MAX_SOURCE)throw new IllegalArgumentException("Source limit");
        SvImportValidator p=new SvImportValidator(SvHierarchy.flatten(source));
        p.fabricating=true;p.parse();
        List<SvChipProgram.Pin> pins=new ArrayList<>();
        for(Signal sig:p.signals.values())if(sig.input||sig.output)pins.add(SvChipProgram.Pin.of(sig.token.text,sig.output));
        return new SvChipProgram(pins,p.combinational,p.flipFlops,p.drivers.entrySet().stream()
            .collect(java.util.stream.Collectors.toMap(Map.Entry::getKey,e->e.getValue().deps)));
    }
    private SvImportValidator(String source){this.source=source;lex();}
    private void bad(Token t,String key,String detail){throw new Bad(t,key,detail);}
    private Token peek(){return tokens.get(index);}
    private boolean at(String s){return peek().text.equals(s);}
    private boolean take(String s){if(at(s)){index++;return true;}return false;}
    private Token next(){Token t=peek();if(!at("<eof>"))index++;return t;}
    private Token expect(String s){Token t=next();if(!t.text.equals(s))bad(t,"expected",s);return t;}
    private Token name(){
        Token t=next();if(!IDENT.matcher(t.text).matches()||KEYWORDS.contains(t.text))bad(t,"identifier",t.text);
        return t;
    }
    private void lex(){
        int p=0,line=1,col=1,len=source.length();
        while(p<len){
            char c=source.charAt(p);
            if(c=='\n'){line++;col=1;p++;continue;}
            if(Character.isWhitespace(c)||p==0&&c=='\uFEFF'){p++;col++;continue;}
            if(c=='/'&&p+1<len&&source.charAt(p+1)=='/'){
                while(p<len&&source.charAt(p)!='\n'){p++;col++;}continue;
            }
            if(c=='/'&&p+1<len&&source.charAt(p+1)=='*'){
                Token start=new Token("/*",line,col);p+=2;col+=2;boolean closed=false;
                while(p<len){
                    if(p+1<len&&source.charAt(p)=='*'&&source.charAt(p+1)=='/'){p+=2;col+=2;closed=true;break;}
                    if(source.charAt(p++)=='\n'){line++;col=1;}else col++;
                }
                if(!closed)bad(start,"expected","*/");continue;
            }
            int start=p,sc=col;
            if(c>='0'&&c<='9'){
                p++;while(p<len&&(Character.isLetterOrDigit(source.charAt(p))||source.charAt(p)=='_'||source.charAt(p)=='\''))p++;
            }else if(c=='_'||c>='a'&&c<='z'||c>='A'&&c<='Z'){
                p++;while(p<len&&(Character.isLetterOrDigit(source.charAt(p))||source.charAt(p)=='_'||source.charAt(p)=='$'))p++;
            }else if(c=='\''&&p+1<len&&(source.charAt(p+1)=='0'||source.charAt(p+1)=='1'))p+=2;
            else{
                String pair=p+1<len?source.substring(p,p+2):"";
                if(Set.of("<=",">=","==","!=","&&","||","~^","^~","<<",">>","~&","~|").contains(pair))p+=2;
                else if("()[]{};,:?=@~!&|^+-*<>.".indexOf(c)>=0)p++;
                else bad(new Token(String.valueOf(c),line,col),"unsupported",String.valueOf(c));
            }
            String text=source.substring(start,p);tokens.add(new Token(text,line,sc));col+=p-start;
        }
        tokens.add(new Token("<eof>",line,col));
    }
    private void parse(){
        expect("module");Token module=name();if(!module.text.equals("main"))bad(module,"main",module.text);
        expect("(");
        String dir=null,type="wire";
        if(!at(")"))while(true){
            if(at("input")||at("output")){
                dir=next().text;type=at("wire")||at("logic")?next().text:"wire";
            }else if(dir==null||at("inout"))bad(peek(),"direction",peek().text);
            if(at("["))bad(peek(),"scalar_port",dir);
            Token port=name();checkPort(port);declare(port,type,dir.equals("input"),dir.equals("output"),0,0,false);
            if(!take(","))break;
        }
        expect(")");expect(";");
        while(!at("endmodule")){
            if(at("wire")||at("logic")||at("reg"))declaration();
            else if(take("assign")){
                Token loc=peek();List<String> dst=target(false);expect("=");Expr value=expression(0,0);expect(";");
                Map<String,Set<String>> writes=writeBits(dst,value);
                addDrivers(loc,writes);
                if(fabricating)combinational.put(dst.getFirst(),value.value);
            }else if(take("always_comb")){
                Token loc=peek();Body body=statement(false,0);addDrivers(loc,body.writes);if(fabricating)combinational.putAll(body.values);
            }else if(take("always_ff"))flipFlop();
            else bad(peek(),"unsupported",peek().text);
        }
        expect("endmodule");expect("<eof>");
        for(Signal s:signals.values())if(s.output)for(String b:s.bits())if(!drivers.containsKey(b))bad(s.token,"undriven",b);
        for(var e:used.entrySet()){
            String signal=e.getKey().split("\\[",2)[0];
            if(!signals.get(signal).input&&!drivers.containsKey(e.getKey()))bad(e.getValue(),"undriven",e.getKey());
        }
        cycles();
    }
    private void checkPort(Token t){
        String[] parts=t.text.split("_",2);
        if(!SIDES.contains(parts[0])||parts.length==2&&!COLORS.contains(parts[1]))bad(t,"port_name",t.text);
        boolean bus=parts.length==2;
        Boolean before=sideBus.putIfAbsent(parts[0],bus);
        if(before!=null&&(!before||!bus))bad(t,"port_conflict",t.text);
    }
    private void declare(Token t,String type,boolean in,boolean out,int high,int low,boolean vector){
        if(fabricating&&vector)bad(t,"unsupported","packed vectors in fabricated chips");
        if(high<low||low<0||high>65535||high-low>=1024)bad(t,"range",t.text);
        bits+=high-low+1;if(bits>MAX_BITS)bad(t,"complexity",Integer.toString(MAX_BITS));
        if(signals.putIfAbsent(t.text,new Signal(t,type,in,out,high,low,vector))!=null)bad(t,"duplicate",t.text);
    }
    private int decimal(Token t){
        try{
            if(!t.text.matches("[0-9][0-9_]*"))throw new NumberFormatException();
            return Integer.parseInt(t.text.replace("_",""));
        }catch(NumberFormatException e){bad(t,"constant",t.text);return 0;}
    }
    private void declaration(){
        String type=next().text;int high=0,low=0;boolean vector=take("[");
        if(vector){high=decimal(next());expect(":");low=decimal(next());expect("]");}
        do{declare(name(),type,false,false,high,low,vector);}while(take(","));
        expect(";");
    }
    private Signal signal(Token t){Signal s=signals.get(t.text);if(s==null)bad(t,"unknown",t.text);return s;}
    private List<String> reference(Token t){
        Signal s=signal(t);
        if(!take("["))return s.bits();
        if(!s.vector)bad(t,"range",t.text);
        int hi=decimal(next()),lo=hi;if(take(":"))lo=decimal(next());expect("]");
        if(hi> s.high||lo<s.low||hi<lo)bad(t,"range",t.text);
        List<String> result=new ArrayList<>(hi-lo+1);for(int i=lo;i<=hi;i++)result.add(s.bit(i));return result;
    }
    private List<String> target(boolean procedural){
        Token t=name();Signal s=signal(t);
        if(s.input)bad(t,"input_driver",t.text);
        if(procedural&&s.type.equals("wire"))bad(t,"variable",t.text);
        return reference(t);
    }
    private Set<String> union(Set<String> a,Set<String> b){
        work+=a.size()+b.size();if(work>8_000_000)bad(peek(),"complexity","expression dependencies");
        if(a.isEmpty())return b;if(b.isEmpty())return a;if(a.equals(b))return a;
        Set<String> out=new HashSet<>(a);out.addAll(b);return out;
    }
    private static Expr fixed(int width,Set<String> deps){return new Expr(Collections.nCopies(width,deps),null);}
    private Expr number(Token t){
        if(fabricating){
            String n=t.text.replace("_","").toLowerCase(Locale.ROOT);
            boolean one=n.equals("'1")||n.equals("1'b1")||n.equals("1'd1")||n.equals("1'h1")||n.equals("1'o1");
            boolean zero=n.equals("'0")||n.equals("1'b0")||n.equals("1'd0")||n.equals("1'h0")||n.equals("1'o0");
            if(!one&&!zero)bad(t,"constant",t.text);
            Expr e=fixed(1,Set.of());e.value=v->one;return e;
        }
        if(t.text.equals("'0")||t.text.equals("'1"))return fixed(1,Set.of());
        if(!NUMBER.matcher(t.text).matches())bad(t,"constant",t.text);
        String raw=t.text.replace("_","");int quote=raw.indexOf('\'');int width=32;
        try{
            if(quote>=0){
                width=Integer.parseInt(raw.substring(0,quote));char radix=Character.toLowerCase(raw.charAt(quote+1));
                int base=switch(radix){case 'b'->2;case 'o'->8;case 'd'->10;case 'h'->16;default->throw new NumberFormatException();};
                if(width<1||width>1024||raw.length()-quote>1100)throw new NumberFormatException();
                new java.math.BigInteger(raw.substring(quote+2),base);
            }else{
                if(raw.length()>310)throw new NumberFormatException();
                new java.math.BigInteger(raw,10);
            }
        }catch(NumberFormatException e){bad(t,"constant",t.text);}
        return fixed(width,Set.of());
    }
    private int precedence(String s){return switch(s){
        case "||"->1;case "&&"->2;case "|"->3;case "^","~^","^~"->4;case "&"->5;
        case "==","!="->6;case "<","<=",">",">="->7;case "<<",">>"->8;
        case "+","-"->9;case "*"->10;default->-1;};}
    private Expr expression(int min,int depth){
        if(depth>MAX_DEPTH)bad(peek(),"complexity","expression");
        Token t=next();Expr left;
        if(t.text.equals("(")){left=expression(0,depth+1);expect(")");}
        else if(t.text.equals("{")){
            if(fabricating)bad(t,"unsupported","concatenation");
            List<Expr> parts=new ArrayList<>();int width=0;
            do{Expr e=expression(0,depth+1);parts.add(e);width+=e.bits.size();if(width>1024)bad(t,"range","concatenation");}while(take(","));
            expect("}");List<Set<String>> b=new ArrayList<>();for(int i=parts.size()-1;i>=0;i--)b.addAll(parts.get(i).bits);left=new Expr(b,null);
        }else if(Set.of("~","!","&","|","^","~&","~|","~^","^~","+","-").contains(t.text)){
            Expr e=expression(11,depth+1);
            left=t.text.equals("~")||t.text.equals("+")?new Expr(e.bits,null):fixed(t.text.equals("-")?e.bits.size():1,e.deps());
            if(fabricating){
                if(t.text.equals("+")||t.text.equals("-"))bad(t,"unsupported",t.text);
                boolean invert=Set.of("~","!","~&","~|","~^","^~").contains(t.text);
                left.value=v->e.value.get(v)^invert;
            }
        }else if(Character.isDigit(t.text.charAt(0))||t.text.startsWith("'"))left=number(t);
        else if(IDENT.matcher(t.text).matches()&&!KEYWORDS.contains(t.text)){
            List<String> refs=reference(t);List<Set<String>> b=new ArrayList<>();
            for(String ref:refs){used.putIfAbsent(ref,t);b.add(Set.of(ref));}
            left=new Expr(b,refs.size()==1&&!signals.get(t.text).vector?t.text:null);
            if(fabricating)left.value=v->v.getOrDefault(t.text,false);
        }else{bad(t,"expression",t.text);return null;}
        int operations=0;
        while(precedence(peek().text)>=min){
            if(fabricating&&++operations>128)bad(peek(),"complexity","expression");
            String op=next().text;Expr right=expression(precedence(op)+1,depth+1);
            SvChipProgram.Value a=left.value,bv=right.value;
            int width=Math.max(left.bits.size(),right.bits.size());
            if(Set.of("&","|","^","~^","^~").contains(op)){
                List<Set<String>> b=new ArrayList<>(width);
                for(int i=0;i<width;i++)b.add(union(bit(left,i),bit(right,i)));left=new Expr(b,null);
            }else{
                boolean compare=Set.of("||","&&","==","!=","<","<=",">",">=").contains(op);
                left=fixed(compare?1:width,union(left.deps(),right.deps()));
            }
            if(fabricating)left.value=switch(op){
                case "&","&&"->v->a.get(v)&bv.get(v);
                case "|","||"->v->a.get(v)|bv.get(v);
                case "^","!="->v->a.get(v)^bv.get(v);
                case "~^","^~","=="->v->a.get(v)==bv.get(v);
                default->{bad(t,"unsupported",op);yield null;}
            };
        }
        if(min==0&&take("?")){
            Expr yes=expression(0,depth+1);expect(":");Expr no=expression(0,depth+1);
            List<Set<String>> b=new ArrayList<>();Set<String> cond=left.deps();
            for(int i=0;i<Math.max(yes.bits.size(),no.bits.size());i++)b.add(union(cond,union(bit(yes,i),bit(no,i))));
            SvChipProgram.Value condition=left.value;
            left=new Expr(b,null);
            if(fabricating)left.value=v->condition.get(v)?yes.value.get(v):no.value.get(v);
        }
        return left;
    }
    private static Set<String> bit(Expr e,int i){return i<e.bits.size()?e.bits.get(i):e.deps();}
    private Map<String,Set<String>> writeBits(List<String> dst,Expr e){
        Map<String,Set<String>> result=new LinkedHashMap<>();for(int i=0;i<dst.size();i++)result.put(dst.get(i),bit(e,i));
        return result;
    }
    private Body statement(boolean ff,int depth){
        if(depth>MAX_DEPTH)bad(peek(),"complexity","statement");
        if(take("begin")){
            Map<String,Set<String>> writes=new LinkedHashMap<>();Set<String> constants=new HashSet<>();List<Body> children=new ArrayList<>();Map<String,SvChipProgram.Value> vals=new LinkedHashMap<>();
            while(!at("end")){
                if(at("<eof>"))bad(peek(),"expected","end");
                Token loc=peek();Body b=statement(ff,depth+1);children.add(b);
                for(var entry:b.writes.entrySet()){
                    if(writes.putIfAbsent(entry.getKey(),entry.getValue())!=null)bad(loc,"multiple",entry.getKey());
                }
                constants.addAll(b.intrinsicallyConstant);vals.putAll(b.values);
            }
            expect("end");
            return children.size()==1?children.getFirst():new Body(writes,constants,null,null,null,vals);
        }
        if(take("if")){
            Token loc=peek();expect("(");Expr cond=expression(0,0);expect(")");
            Body yes=statement(ff,depth+1),no=take("else")?statement(ff,depth+1):new Body(Map.of(),Set.of(),null,null,null,Map.of());
            if(!ff&&!yes.writes.keySet().equals(no.writes.keySet()))bad(loc,"latch","if/else");
            Map<String,Set<String>> writes=new LinkedHashMap<>(yes.writes);
            no.writes.forEach((k,v)->writes.merge(k,v,this::union));
            writes.replaceAll((k,v)->union(v,cond.deps()));
            Set<String> constants=new HashSet<>(yes.intrinsicallyConstant);constants.retainAll(no.intrinsicallyConstant);
            Map<String,SvChipProgram.Value> vals=new LinkedHashMap<>();
            if(fabricating)for(String key:writes.keySet()){
                SvChipProgram.Value y=yes.values.getOrDefault(key,v->v.getOrDefault(key,false));
                SvChipProgram.Value n=no.values.getOrDefault(key,v->v.getOrDefault(key,false));
                vals.put(key,v->cond.value.get(v)?y.get(v):n.get(v));
            }
            return new Body(writes,constants,cond.simple,yes,no,vals);
        }
        Token loc=peek();List<String> dst=target(true);expect(ff?"<=":"=");Expr value=expression(0,0);expect(";");
        return new Body(writeBits(dst,value),value.constant()?new HashSet<>(dst):Set.of(),null,null,null,fabricating?Map.of(dst.getFirst(),value.value):Map.of());
    }
    private void flipFlop(){
        Token loc=peek();expect("@");expect("(");List<String> events=new ArrayList<>();
        do{
            expect("posedge");Token t=name();Signal s=signal(t);
            if(s.width()!=1||s.vector||events.contains(t.text))bad(t,"clock",t.text);
            events.add(t.text);used.putIfAbsent(t.text,t);
            if(events.size()>3)bad(t,"clock","events");
        }while(take("or")||take(","));
        expect(")");
        Body body=statement(true,0),path=body;
        if(body.writes.isEmpty())bad(loc,"unsupported","empty always_ff");
        // Additional edge events must be explicit priority-ordered, constant async controls.
        for(int i=1;i<events.size();i++){
            if(!events.get(i).equals(path.condition)||path.yes==null||path.no==null
                    ||!path.yes.intrinsicallyConstant.containsAll(body.writes.keySet())
                    ||path.yes.writes.values().stream().anyMatch(d->!d.isEmpty()))
                bad(loc,"async",events.get(i));
            path=path.no;
        }
        // Feedback through asynchronous set/reset is not broken by the flip-flop's clock.
        Set<String> asynchronous=Set.copyOf(events.subList(1,events.size()));
        Map<String,Set<String>> immediate=new LinkedHashMap<>();
        for(String bit:body.writes.keySet())immediate.put(bit,asynchronous);
        addDrivers(loc,immediate);
        if(fabricating)flipFlops.add(new SvChipProgram.FlipFlop(List.copyOf(events),Map.copyOf(body.values)));
    }
    private void addDrivers(Token loc,Map<String,Set<String>> writes){
        for(var e:writes.entrySet()){
            edges+=e.getValue().size();if(edges>MAX_EDGES)bad(loc,"complexity","dependencies");
            if(drivers.putIfAbsent(e.getKey(),new Drive(loc,e.getValue()))!=null)bad(loc,"multiple",e.getKey());
        }
    }
    private void cycles(){
        Map<String,Integer> degree=new HashMap<>();Map<String,List<String>> uses=new HashMap<>();ArrayDeque<String> ready=new ArrayDeque<>();
        for(var e:drivers.entrySet()){
            int n=0;for(String dep:e.getValue().deps){
                Drive d=drivers.get(dep);
                if(d!=null){n++;uses.computeIfAbsent(dep,k->new ArrayList<>()).add(e.getKey());}
            }
            degree.put(e.getKey(),n);if(n==0)ready.add(e.getKey());
        }
        while(!ready.isEmpty())for(String next:uses.getOrDefault(ready.removeFirst(),List.of()))
            if(degree.merge(next,-1,Integer::sum)==0)ready.add(next);
        for(String start:degree.keySet())if(degree.get(start)>0){
            Set<String> seen=new HashSet<>();String cur=start;
            while(seen.add(cur))cur=drivers.get(cur).deps.stream().filter(d->degree.getOrDefault(d,0)>0).findFirst().orElseThrow();
            bad(drivers.get(cur).token,"cycle",cur);
        }
    }
}
