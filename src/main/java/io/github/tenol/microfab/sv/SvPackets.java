package io.github.tenol.microfab.sv;

import io.github.tenol.microfab.MicroFab;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import java.util.List;

public final class SvPackets {
    public record Request(int menu,String name) implements CustomPacketPayload{
        public static final Type<Request> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(MicroFab.MOD_ID,"sv_compile"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Request> CODEC=StreamCodec.composite(
                ByteBufCodecs.VAR_INT,Request::menu,ByteBufCodecs.stringUtf8(64),Request::name,Request::new);
        @Override public Type<Request> type(){return TYPE;}
    }
    public record ImportRequest(int menu,String name,String source) implements CustomPacketPayload{
        public static final Type<ImportRequest> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(MicroFab.MOD_ID,"sv_import"));
        public static final StreamCodec<RegistryFriendlyByteBuf,ImportRequest> CODEC=StreamCodec.composite(
                ByteBufCodecs.VAR_INT,ImportRequest::menu,ByteBufCodecs.stringUtf8(64),ImportRequest::name,
                ByteBufCodecs.stringUtf8(SvCompiler.MAX_SOURCE),ImportRequest::source,ImportRequest::new);
        @Override public Type<ImportRequest> type(){return TYPE;}
    }
    public record Reply(int menu,boolean success,List<Component> lines) implements CustomPacketPayload{
        public static final Type<Reply> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(MicroFab.MOD_ID,"sv_reply"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Reply> CODEC=StreamCodec.composite(
                ByteBufCodecs.VAR_INT,Reply::menu,ByteBufCodecs.BOOL,Reply::success,
                ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list(64)),Reply::lines,Reply::new);
        @Override public Type<Reply> type(){return TYPE;}
    }
    public static void register(RegisterPayloadHandlersEvent event){
        var registrar=event.registrar("1");
        registrar.playToServer(Request.TYPE,Request.CODEC,(p,ctx)->{
            if(ctx.player() instanceof ServerPlayer player&&player.containerMenu instanceof GeneratorMenu menu&&menu.containerId==p.menu())
                menu.compile(player,p.name());
        });
        registrar.playToServer(ImportRequest.TYPE,ImportRequest.CODEC,(p,ctx)->{
            if(ctx.player() instanceof ServerPlayer player&&player.containerMenu instanceof GeneratorMenu menu&&menu.containerId==p.menu())
                menu.importSource(player,p.name(),p.source());
        });
        registrar.playToClient(Reply.TYPE,Reply.CODEC,(p,ctx)->{
            if(ctx.player().containerMenu instanceof GeneratorMenu menu&&menu.containerId==p.menu())menu.receive(p.success(),p.lines());
        });
    }
}
