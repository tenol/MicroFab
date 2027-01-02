package io.github.tenol.microfab.sv;

import net.minecraft.core.Direction;
import net.minecraft.world.item.DyeColor;
import java.util.*;

/** Immutable scalar circuit; every placement owns its own register and edge state. */
public final class SvChipProgram {
    @FunctionalInterface public interface Value { boolean get(Map<String,Boolean> values); }
    public record Pin(String name,Direction side,int channel,boolean output) {
        static Pin of(String name,boolean output){
            String[] parts=name.split("_",2);
            int channel=0;
            if(parts.length==2)for(DyeColor c:DyeColor.values())if(c.getName().equals(parts[1]))channel=c.getId()+1;
            return new Pin(name,Direction.byName(parts[0]),channel,output);
        }
    }
    public record FlipFlop(List<String> events,Map<String,Value> values){}
    private final List<Pin> pins;
    private final Map<String,Value> comb;
    private final List<FlipFlop> ffs;
    private final List<String> order=new ArrayList<>();
    public static SvChipProgram compile(String source){return SvImportValidator.program(source);}
    SvChipProgram(List<Pin> pins,Map<String,Value> comb,List<FlipFlop> ffs,Map<String,Set<String>> deps){
        this.pins=List.copyOf(pins);this.comb=Map.copyOf(comb);this.ffs=List.copyOf(ffs);
        Map<String,Integer> degree=new HashMap<>();Map<String,List<String>> uses=new HashMap<>();ArrayDeque<String> ready=new ArrayDeque<>();
        for(String name:comb.keySet()){
            int count=0;for(String dep:deps.get(name))if(comb.containsKey(dep)){count++;uses.computeIfAbsent(dep,k->new ArrayList<>()).add(name);}
            degree.put(name,count);if(count==0)ready.add(name);
        }
        while(!ready.isEmpty()){
            String n=ready.removeFirst();order.add(n);
            for(String next:uses.getOrDefault(n,List.of()))if(degree.merge(next,-1,Integer::sum)==0)ready.add(next);
        }
        if(order.size()!=comb.size())throw new IllegalArgumentException("Cycle");
    }
    public List<Pin> pins(){return pins;}
    private void settle(Map<String,Boolean> data){for(String n:order)data.put(n,comb.get(n).get(data));}
    public Map<String,Boolean> step(Map<String,Boolean> inputs,Map<String,Boolean> registers,Map<String,Boolean> edges){
        Map<String,Boolean> data=new HashMap<>(registers);data.putAll(inputs);settle(data);
        Map<String,Boolean> changes=new HashMap<>();
        for(int i=0;i<ffs.size();i++){
            FlipFlop ff=ffs.get(i);boolean trigger=false;
            for(String event:ff.events){
                boolean now=data.getOrDefault(event,false);
                boolean before=edges.getOrDefault(i+":"+event,false);
                if(now&&!before)trigger=true;
                edges.put(i+":"+event,now);
            }
            // All flip-flops capture the same pre-update snapshot.
            if(trigger)ff.values.forEach((name,expr)->changes.put(name,expr.get(data)));
        }
        registers.putAll(changes);data.putAll(changes);settle(data);
        Map<String,Boolean> out=new HashMap<>();
        for(Pin pin:pins)if(pin.output)out.put(pin.name,data.getOrDefault(pin.name,false));
        return out;
    }
}
