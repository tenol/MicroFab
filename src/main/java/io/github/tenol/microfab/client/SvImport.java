package io.github.tenol.microfab.client;

import io.github.tenol.microfab.sv.SvCompiler;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Locale;

public final class SvImport {
    private SvImport(){}
    public record Source(String name,String source){}
    public static final class Failure extends Exception{
        private final String key;private final Object detail;
        Failure(String key,Object detail){this.key="gui.microfab.sv."+key;this.detail=detail;}
        public String key(){return key;}
        public Object detail(){return detail;}
    }
    public static Source read(Path gameDir,String filename)throws Failure{
        String name=filename.strip();
        if(name.isBlank()||name.length()>64||name.matches(".*[\\\\/:*?\"<>|].*")||
                name.codePoints().anyMatch(Character::isISOControl)||name.equals(".")||name.equals(".."))
            throw new Failure("import_filename",name);
        String project=name.toLowerCase(Locale.ROOT).endsWith(".sv")?name.substring(0,name.length()-3):name;
        if(project.isBlank()||project.equals(".")||project.equals("..")||!project.equals(project.strip()))
            throw new Failure("import_filename",name);
        String actual=project.equals(name)?name+".sv":name;
        try{
            Path directory=gameDir.resolve("microfab").resolve("imports").toAbsolutePath().normalize();
            Files.createDirectories(directory);
            Path file=directory.resolve(actual).normalize();
            if(!directory.equals(file.getParent())||!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS))
                throw new Failure("import_missing",actual);
            byte[] data;
            try(var in=Files.newInputStream(file,LinkOption.NOFOLLOW_LINKS)){
                data=in.readNBytes(SvCompiler.MAX_SOURCE*4+1);
            }
            if(data.length>SvCompiler.MAX_SOURCE*4)throw new Failure("import_size",SvCompiler.MAX_SOURCE);
            String source=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(data)).toString();
            if(source.length()>SvCompiler.MAX_SOURCE)throw new Failure("import_size",SvCompiler.MAX_SOURCE);
            return new Source(project,source);
        }catch(CharacterCodingException e){throw new Failure("import_utf8",actual);}
        catch(IOException|RuntimeException e){throw new Failure("import_read",actual);}
    }
}
