package io.github.solanachetis.codama.gradle;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.inject.Inject;
import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.FileSystemOperations;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.CacheableTask;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputFile;
import org.gradle.api.tasks.InputFiles;
import org.gradle.api.tasks.Internal;
import org.gradle.api.tasks.OutputDirectory;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;
import org.gradle.process.ExecOperations;
import org.gradle.process.ExecResult;

/** Runs the codama-kotlin command on one IDL. */
@CacheableTask
public abstract class GenerateCodamaKotlin extends DefaultTask {

    static final String INSTALL_COMMAND =
            "npm install --save-dev --allow-git=root codama@rc github:solanachetis/codama-kotlin#codama-v2";

    private static final Pattern NODE_VERSION = Pattern.compile("v(\\d+)\\.(\\d+)\\..*");
    private static final Pattern PACKAGE_VERSION = Pattern.compile("\"version\"\\s*:\\s*\"([^\"]+)\"");

    @InputFile
    @PathSensitive(PathSensitivity.NONE)
    public abstract RegularFileProperty getIdl();

    @Input
    public abstract Property<String> getPackageName();

    /** What decides the generated code besides the IDL: the generator and the npm packages it uses. */
    @InputFiles
    @PathSensitive(PathSensitivity.RELATIVE)
    public abstract ConfigurableFileCollection getGeneratorFiles();

    /** Where to run the generator from. Its content is followed through {@link #getGeneratorFiles()}. */
    @Internal
    public abstract DirectoryProperty getNodeModules();

    /** Which Node.js runs the generator does not change the generated code. */
    @Internal
    public abstract Property<String> getNodeExecutable();

    /** Emptied before each generation, so it has to be in the {@code generated} folder of the build. */
    @OutputDirectory
    public abstract DirectoryProperty getOutputDirectory();

    @Internal
    public abstract DirectoryProperty getBuildDirectory();

    @Inject
    protected abstract ExecOperations getExec();

    @Inject
    protected abstract FileSystemOperations getFiles();

    @TaskAction
    void generate() {
        Path cli = findGenerator();
        checkNode();

        File output = getOutputDirectory().get().getAsFile();
        Path parent = getBuildDirectory().get().getAsFile().toPath().resolve("generated").normalize();
        Path outputPath = output.toPath().normalize();
        if (!outputPath.startsWith(parent) || outputPath.equals(parent)) {
            throw new GradleException("The output folder of " + getPath() + " is emptied before each generation, so it "
                    + "must be inside " + parent + ", not " + output);
        }
        // Without this, the classes of a package that was renamed would stay.
        getFiles().delete(spec -> spec.delete(output));

        String idl = getIdl().get().getAsFile().getPath();
        Output result = run(List.of(
                cli.toString(), "generate", idl, "--out", output.getPath(), "--package", getPackageName().get()));
        if (result.exitCode != 0) {
            throw new GradleException("codama-kotlin could not generate the client of " + idl + ":\n" + result.text);
        }
        getLogger().info(result.text);
    }

    private Path findGenerator() {
        if (!getNodeModules().isPresent()) {
            throw new GradleException("codama-kotlin is not installed. In the root folder of the project, run:\n  "
                    + INSTALL_COMMAND);
        }
        Path generator = getNodeModules().get().getAsFile().toPath().resolve("codama-kotlin");
        Path cli = generator.resolve("dist").resolve("cli.js");
        Path manifest = generator.resolve("package.json");
        if (!Files.isRegularFile(cli) || !Files.isRegularFile(manifest)) {
            throw new GradleException("codama-kotlin is not installed in " + getNodeModules().get()
                    + ". Next to that folder, run:\n  " + INSTALL_COMMAND);
        }
        String version;
        try {
            Matcher matcher = PACKAGE_VERSION.matcher(Files.readString(manifest));
            version = matcher.find() ? matcher.group(1) : "unknown";
        } catch (IOException e) {
            throw new GradleException("Cannot read " + manifest, e);
        }
        if (version.startsWith("0.1.")) {
            throw new GradleException("codama-kotlin " + version + " reads Codama 1 IDLs. This plugin needs version 0.2 "
                    + "or later:\n  " + INSTALL_COMMAND);
        }
        return cli;
    }

    private void checkNode() {
        // Launchers such as version managers may write warnings on the other stream.
        Output answer = run(List.of("--version"));
        String text = answer.standardOutput;
        Matcher version = NODE_VERSION.matcher(text);
        if (!version.matches()) {
            throw new GradleException("'" + getNodeExecutable().get() + "' does not answer like Node.js: " + answer.text);
        }
        int major = Integer.parseInt(version.group(1));
        int minor = Integer.parseInt(version.group(2));
        if (major < 22 || (major == 22 && minor < 12)) {
            throw new GradleException("codama-kotlin needs Node.js 22.12 or later, not " + text);
        }
    }

    private Output run(List<String> arguments) {
        String node = getNodeExecutable().get();
        ByteArrayOutputStream standardOutput = new ByteArrayOutputStream();
        ByteArrayOutputStream errorOutput = new ByteArrayOutputStream();
        ExecResult result;
        try {
            result = getExec().exec(spec -> {
                spec.setExecutable(node);
                spec.args(arguments);
                spec.setStandardOutput(standardOutput);
                spec.setErrorOutput(errorOutput);
                spec.setIgnoreExitValue(true);
            });
        } catch (RuntimeException e) {
            throw new GradleException("Cannot start Node.js ('" + node + "'). Install version 22.12 or later from "
                    + "https://nodejs.org, then restart Android Studio and run './gradlew --stop'. If it is installed, "
                    + "give its full path: codama { nodeExecutable = \"...\" }", e);
        }
        String out = standardOutput.toString(StandardCharsets.UTF_8).strip();
        String err = errorOutput.toString(StandardCharsets.UTF_8).strip();
        return new Output(result.getExitValue(), out, (out + "\n" + err).strip());
    }

    private record Output(int exitCode, String standardOutput, String text) {}
}
