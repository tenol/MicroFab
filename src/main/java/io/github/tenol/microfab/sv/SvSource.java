package io.github.tenol.microfab.sv;

import com.mojang.serialization.Codec;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;

/** Only source text. Chunked for NBT's per-string length limit; no external file or compiled netlist. */
public record SvSource(String code) {
    public static final Codec<SvSource> CODEC=Codec.STRING.listOf().xmap(parts->new SvSource(String.join("",parts)),SvSource::chunks);
    public static final StreamCodec<ByteBuf,SvSource> STREAM=ByteBufCodecs.stringUtf8(SvCompiler.MAX_SOURCE)
            .map(SvSource::new,SvSource::code);
    private List<String> chunks(){
        List<String> result=new ArrayList<>();
        for(int i=0;i<code.length();i+=8192)result.add(code.substring(i,Math.min(code.length(),i+8192)));
        return result;
    }
}
