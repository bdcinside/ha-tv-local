import java.nio.file.*;
import java.util.*;
import javax.tools.*;
import com.sun.source.util.JavacTask;
/** Syntax-only validation when an Android SDK is not installed. */
class ParseJava {
    public static void main(String[] args) throws Exception {
        var compiler=ToolProvider.getSystemJavaCompiler();
        var diags=new DiagnosticCollector<JavaFileObject>();
        try(var manager=compiler.getStandardFileManager(diags,null,null)){
            var paths=Files.walk(Path.of("app/src/main/java")).filter(p->p.toString().endsWith(".java")).toList();
            var task=(JavacTask)compiler.getTask(null,manager,diags,List.of("-proc:none","-source","17","-target","17"),null,manager.getJavaFileObjectsFromPaths(paths));
            for(var ignored:task.parse()){}
            for(var diagnostic:diags.getDiagnostics()){
                System.out.println(diagnostic);
                if(diagnostic.getKind()==Diagnostic.Kind.ERROR)System.exit(1);
            }
            System.out.println("PASS: Java 17 syntax for "+paths.size()+" application files.");
        }
    }
}
