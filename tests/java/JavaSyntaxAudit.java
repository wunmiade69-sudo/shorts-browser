import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaFileObject;
import javax.tools.ToolProvider;
import com.sun.source.util.JavacTask;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Syntax check that does not require the Android SDK. Full semantic checks run in Gradle. */
public final class JavaSyntaxAudit {
    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("Usage: JavaSyntaxAudit <java-source-folder>");
        var compiler = ToolProvider.getSystemJavaCompiler();
        var errors = new DiagnosticCollector<JavaFileObject>();
        try (var manager = compiler.getStandardFileManager(errors, null, null)) {
            var paths = new ArrayList<Path>();
            try (var walk = Files.walk(Path.of(args[0]))) {
                walk.filter(file -> file.toString().endsWith(".java")).forEach(paths::add);
            }
            var task = (JavacTask) compiler.getTask(null, manager, errors,
                    List.of("-proc:none"), null, manager.getJavaFileObjectsFromPaths(paths));
            task.parse();
            long failures = 0;
            for (var diagnostic : errors.getDiagnostics()) {
                if (diagnostic.getKind() == Diagnostic.Kind.ERROR) {
                    System.err.println(diagnostic);
                    failures++;
                }
            }
            System.out.println("Java syntax checked: " + paths.size() + " files; errors: " + failures);
            if (failures > 0) System.exit(1);
        }
    }
}
