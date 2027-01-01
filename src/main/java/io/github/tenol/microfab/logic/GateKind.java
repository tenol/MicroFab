package io.github.tenol.microfab.logic;

/** Truth table for the fourteen digital gates. Nonzero redstone is logical one. */
public enum GateKind {
    AND("and",2,Op.AND,false), NAND("nand",2,Op.AND,true),
    OR("or",2,Op.OR,false), NOR("nor",2,Op.OR,true),
    XOR("xor",2,Op.XOR,false), XNOR("xnor",2,Op.XOR,true),
    AND3("and3",3,Op.AND,false), NAND3("nand3",3,Op.AND,true),
    OR3("or3",3,Op.OR,false), NOR3("nor3",3,Op.OR,true),
    XOR3("xor3",3,Op.XOR,false), XNOR3("xnor3",3,Op.XOR,true),
    NOT("not",1,Op.OR,true), BUF("buf",1,Op.OR,false);

    private enum Op { AND, OR, XOR }
    private final String id;
    private final int inputs;
    private final Op op;
    private final boolean inverted;
    GateKind(String id,int inputs,Op op,boolean inverted){
        this.id=id;this.inputs=inputs;this.op=op;this.inverted=inverted;
    }
    public String id(){return id+"_gate";}
    public int inputs(){return inputs;}
    public boolean evaluate(int high){
        boolean result=switch(op){
            case AND -> high==inputs;
            case OR -> high>0;
            case XOR -> (high&1)!=0;
        };
        return result!=inverted;
    }
}
