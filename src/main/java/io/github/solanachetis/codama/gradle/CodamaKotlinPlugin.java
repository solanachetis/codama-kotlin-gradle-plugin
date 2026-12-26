package io.github.solanachetis.codama.gradle;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;
import org.gradle.api.GradleException;
import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.file.Directory;
import org.gradle.api.file.SourceDirectorySet;
import org.gradle.api.tasks.SourceSetContainer;
import org.gradle.api.tasks.TaskProvider;

/** Generates the Kotlin clients of Solana programs before Kotlin is compiled. */
public class CodamaKotlinPlugin implements Plugin<Project> {

    /** The name becomes the name of a task and of a folder. */
    private static final Pattern PROGRAM_NAME = Pattern.compile("[A-Za-z][A-Za-z0-9_-]*");

    @Override
    public void apply(Project project) {
        CodamaExtension codama = project.getExtensions().create("codama", CodamaExtension.class);
        codama.getNodeExecutable().convention("node");
        codama.getNodeModules().convention(project.getLayout().dir(project.provider(() -> findNodeModules(project))));

        // Filled as programs are declared: the build script may do it before or after the other plugins.
        Map<String, TaskProvider<GenerateCodamaKotlin>> tasks = new LinkedHashMap<>();
        boolean[] variantsReady = {false};
        codama.getPrograms().all(program -> {
            checkName(program.getName(), tasks.keySet());
            if (variantsReady[0]) {
                throw new GradleException("The program '" + program.getName() + "' of codama { } is declared too late: "
                        + "Android has already read the list. Declare it outside of afterEvaluate.");
            }
            tasks.put(program.getName(), register(project, codama, program));
        });

        boolean[] connected = {false};
        project.getPluginManager().withPlugin("org.jetbrains.kotlin.jvm", plugin -> {
            connected[0] = true;
            // The Kotlin plugin adds its folders to the source sets of Gradle: no need for its classes here.
            SourceDirectorySet kotlin = (SourceDirectorySet) project.getExtensions()
                    .getByType(SourceSetContainer.class)
                    .getByName("main")
                    .getExtensions()
                    .getByName("kotlin");
            codama.getPrograms().all(program -> kotlin.srcDir(
                    tasks.get(program.getName()).flatMap(GenerateCodamaKotlin::getOutputDirectory)));
        });
        project.getPluginManager().withPlugin("com.android.base", plugin -> {
            connected[0] = true;
            try {
                AndroidSources.connect(project, tasks.values(), () -> variantsReady[0] = true);
            } catch (NoClassDefFoundError e) {
                throw new GradleException("The codama-kotlin plugin cannot see the Android Gradle plugin. Declare both "
                        + "in the same plugins { } block, for example with 'apply false' in the root build script.", e);
            }
        });

        project.afterEvaluate(p -> {
            if (!connected[0] && !codama.getPrograms().isEmpty()) {
                throw new GradleException("The codama-kotlin plugin needs an Android app or library, or the "
                        + "org.jetbrains.kotlin.jvm plugin, in " + project.getDisplayName());
            }
            checkPackages(codama);
        });
    }

    private static TaskProvider<GenerateCodamaKotlin> register(
            Project project, CodamaExtension codama, CodamaProgram program) {
        String name = program.getName();
        String taskName = "generate" + Character.toUpperCase(name.charAt(0)) + name.substring(1) + "CodamaKotlin";
        return project.getTasks().register(taskName, GenerateCodamaKotlin.class, task -> {
            task.setGroup("codama");
            task.setDescription("Generates the Kotlin client of the Solana program '" + name + "'.");
            task.getIdl().set(program.getIdl());
            task.getPackageName().set(program.getPackageName());
            task.getNodeExecutable().set(codama.getNodeExecutable());
            task.getNodeModules().set(codama.getNodeModules());
            task.getGeneratorFiles().from(codama.getNodeModules().map(CodamaKotlinPlugin::generatorFiles).orElse(
                    project.files()));
            task.getBuildDirectory().set(project.getLayout().getBuildDirectory());
            task.getOutputDirectory().convention(
                    project.getLayout().getBuildDirectory().dir("generated/source/codama/" + name));
        });
    }

    private static Object generatorFiles(Directory nodeModules) {
        return nodeModules.files(
                nodeModules.dir("codama-kotlin").dir("dist").getAsFileTree().matching(files -> files.include("**/*.js")),
                "codama-kotlin/package.json",
                // Written by npm: the exact version of every installed package.
                ".package-lock.json");
    }

    /** Null when no folder has the generator: the task then says how to install it. */
    private static File findNodeModules(Project project) {
        File root = project.getRootDir();
        for (File folder = project.getProjectDir(); folder != null; folder = folder.getParentFile()) {
            File nodeModules = new File(folder, "node_modules");
            if (new File(nodeModules, "codama-kotlin/package.json").isFile()) return nodeModules;
            if (folder.equals(root)) return null;
        }
        return null;
    }

    private static void checkName(String name, Iterable<String> others) {
        if (!PROGRAM_NAME.matcher(name).matches()) {
            throw new GradleException("'" + name + "' cannot be the name of a program in codama { }: use letters, "
                    + "digits, '_' and '-', starting with a letter.");
        }
        // Windows and macOS do not tell upper case from lower case: one program would erase the other.
        for (String other : others) {
            if (other.equalsIgnoreCase(name)) {
                throw new GradleException("The programs '" + other + "' and '" + name
                        + "' of codama { } need names that differ by more than upper and lower case.");
            }
        }
    }

    private static void checkPackages(CodamaExtension codama) {
        Map<String, String> owners = new LinkedHashMap<>();
        for (CodamaProgram program : codama.getPrograms()) {
            if (!program.getPackageName().isPresent()) continue;
            String other = owners.put(program.getPackageName().get(), program.getName());
            if (other != null) {
                throw new GradleException("The programs '" + other + "' and '" + program.getName()
                        + "' of codama { } have the same packageName: each one needs its own.");
            }
        }
    }
}
