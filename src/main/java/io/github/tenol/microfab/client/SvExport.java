package io.github.tenol.microfab.client;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Locale;

/** Local-only export, using a safe filename and atomic exclusive creation. */
public final class SvExport {
    private SvExport(){}
    static String safeName(String project){
        String name=project.strip().replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]","_")
                .replaceAll("[. ]+$","");
        if(name.toLowerCase(Locale.ROOT).endsWith(".sv"))name=name.substring(0,name.length()-3);
        name=name.strip().replaceAll("[. ]+$","");
        if(name.isEmpty()||name.equals(".")||name.equals(".."))name="main";
        if(name.codePointCount(0,name.length())>80)name=name.substring(0,name.offsetByCodePoints(0,80));
        name=name.replaceAll("[. ]+$","");
        // Reserved DOS device names are invalid even with extensions.
        if(name.matches("(?i)^(CON|PRN|AUX|NUL|COM[1-9]|LPT[1-9])(?:\\..*)?$"))name="_"+name;
        return name.isBlank()?"main":name;
    }
    public static Path write(Path gameDir,String project,String source)throws IOException{
        Path directory=gameDir.resolve("microfab").resolve("exports").toAbsolutePath().normalize();
        Files.createDirectories(directory);
        String base=safeName(project);
        for(int i=0;i<100_000;i++){
            Path file=directory.resolve(base+(i==0?"":"_"+i)+".sv").normalize();
            if(!directory.equals(file.getParent()))throw new IOException("Invalid export path");
            try{
                return Files.writeString(file,source,StandardCharsets.UTF_8,StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE);
            }catch(FileAlreadyExistsException exists){/* keep every existing project intact */}
        }
        throw new IOException("Too many files with the same project name");
    }
}
