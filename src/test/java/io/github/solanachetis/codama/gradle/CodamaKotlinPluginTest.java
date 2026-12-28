package io.github.solanachetis.codama.gradle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.gradle.testkit.runner.BuildResult;
import org.gradle.testkit.runner.GradleRunner;
import org.gradle.testkit.runner.TaskOutcome;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Runs real Gradle builds, with the real generator. */
class CodamaKotlinPluginTest {

    private static final String NODE_MODULES = System.getProperty("codama.nodeModules").replace('\\', '/');
    private static final String TASK = ":generateMemoCodamaKotlin";
    private static final String MEMO = """
            create("memo") {
                idl = file("idl/memo.json")
                packageName = "com.example.memo"
            }
            """;

    @TempDir
    Path temp;

    private Path project;

    @BeforeEach
    void createProject() throws IOException {
        project = Files.createDirectories(temp.resolve("my app"));
        write("settings.gradle.kts", """
                dependencyResolutionManagement { repositories { google(); mavenCentral() } }
                buildCache { local { directory = file("build-cache") } }
                """);
        copy("memo.json");
        build(MEMO);
    }

    @Test
    void compilesGeneratedClientsWithTheAppAndReusesTheConfigurationCache() throws IOException {
        copy("token.json");
        build(MEMO + """
                create("token") {
                    idl = file("idl/token.json")
                    packageName = "com.example.token"
                }
                """);
        write("src/main/kotlin/App.kt", """
                import com.example.memo.instructions.*
                import com.example.token.accounts.Mint
                import com.example.token.instructions.*

                val memo = ::addMemoInstruction
                val mintSize = Mint.SIZE
                val transfer = ::transferCheckedInstruction
                """);

        BuildResult first = run("compileKotlin", "--configuration-cache");
        assertEquals(TaskOutcome.SUCCESS, first.task(TASK).getOutcome());
        assertEquals(TaskOutcome.SUCCESS, first.task(":generateTokenCodamaKotlin").getOutcome());
        assertEquals(TaskOutcome.SUCCESS, first.task(":compileKotlin").getOutcome());

        BuildResult second = run("compileKotlin", "--configuration-cache");
        assertTrue(second.getOutput().contains("Reusing configuration cache."), second.getOutput());
        assertEquals(TaskOutcome.UP_TO_DATE, second.task(TASK).getOutcome());
        assertEquals(TaskOutcome.UP_TO_DATE, second.task(":compileKotlin").getOutcome());
    }

    @Test
    void compilesTheClientOfAnAnchorIdlWithoutConvertingItFirst() throws IOException {
        copy("counter.anchor.json");
        build(MEMO.replace("memo.json", "counter.anchor.json").replace("com.example.memo", "com.example.counter"));
        write("src/main/kotlin/App.kt", """
                import com.example.counter.accounts.Counter
                import com.example.counter.instructions.*
                import com.example.counter.pdas.findCounterPda
                import com.solana.publickey.SolanaPublicKey

                fun setCount(authority: SolanaPublicKey, counter: SolanaPublicKey) =
                    setCountInstruction(counter = counter, authority = authority, count = 1uL)
                val find = ::findCounterPda
                fun count(counter: Counter): ULong = counter.count
                """);
        assertEquals(TaskOutcome.SUCCESS, run("compileKotlin").task(":compileKotlin").getOutcome());

        String code = Files.readString(generated("com/example/counter/instructions/SetCount.kt"));
        assertTrue(code.contains("AccountMeta(authority, isSigner = true, isWritable = false)"), code);
        assertTrue(code.contains("AccountMeta(counter, isSigner = false, isWritable = true)"), code);
    }

    @Test
    void generatesAgainWhenNpmChangesAPackageOfTheGenerator() throws IOException {
        writeBuild(MEMO, "");
        fakeGenerator("0.2.0");
        String lock = "{\"packages\": {\"node_modules/@codama/nodes-from-anchor\": {\"version\": \"%s\"}}}";
        write("node_modules/.package-lock.json", lock.formatted("2.0.0"));
        run(TASK);
        assertEquals(TaskOutcome.UP_TO_DATE, run(TASK).task(TASK).getOutcome());

        write("node_modules/.package-lock.json", lock.formatted("2.0.1"));
        assertEquals(TaskOutcome.SUCCESS, run(TASK).task(TASK).getOutcome());
    }

    @Test
    void generatesAgainWhenTheIdlChanges() throws IOException {
        run(TASK);
        Path idl = project.resolve("idl/memo.json");
        String text = Files.readString(idl);
        assertTrue(text.contains("\"addMemo\""));
        Files.writeString(idl, text.replace("\"addMemo\"", "\"writeMemo\""));

        assertEquals(TaskOutcome.SUCCESS, run(TASK).task(TASK).getOutcome());
        assertEquals(List.of("WriteMemo.kt"), names("com/example/memo/instructions"));
    }

    @Test
    void removesTheClassesOfAPackageThatWasRenamed() throws IOException {
        run(TASK);
        build(MEMO.replace("com.example.memo", "com.example.renamed"));
        run(TASK);
        assertFalse(Files.exists(generated("com/example/memo")));
        assertTrue(Files.isDirectory(generated("com/example/renamed")));
    }

    @Test
    void comesBackFromTheBuildCache() throws IOException {
        run(TASK, "--build-cache");
        List<String> files = names("com/example/memo/instructions");
        run("clean");
        assertEquals(TaskOutcome.FROM_CACHE, run(TASK, "--build-cache").task(TASK).getOutcome());
        assertEquals(files, names("com/example/memo/instructions"));
    }

    @Test
    void showsWhyTheGeneratorRefusesAnIdl() throws IOException {
        write("idl/memo.json", """
                {"kind": "rootNode", "standard": "codama", "version": "1.0.0"}
                """);
        String output = fail(TASK);
        assertTrue(output.contains("codama-kotlin reads Codama 2 IDLs, not Codama 1.0.0"), output);
        assertTrue(output.contains("memo.json"), output);
    }

    @Test
    void saysWhenNodeIsMissing() throws IOException {
        build(MEMO, "nodeExecutable = \"no-such-node\"");
        String output = fail(TASK);
        assertTrue(output.contains("Cannot start Node.js ('no-such-node')"), output);
    }

    @Test
    void refusesACommandThatIsNotNode() throws IOException {
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString().replace('\\', '/');
        build(MEMO, "nodeExecutable = \"" + java + "\"");
        String output = fail(TASK);
        assertTrue(output.contains("does not answer like Node.js"), output);
    }

    @Test
    void showsWhyNodeDoesNotStart() throws IOException {
        build(MEMO, launcher("@echo bad option 1>&2\r\n@exit /b 9\r\n", "#!/bin/sh\necho bad option >&2\nexit 9\n"));
        String output = fail(TASK);
        assertTrue(output.contains("does not answer like Node.js: bad option"), output);
    }

    @Test
    void refusesAnOldNode() throws IOException {
        build(MEMO, launcher("@echo v22.11.0\r\n", "#!/bin/sh\necho v22.11.0\n"));
        String output = fail(TASK);
        assertTrue(output.contains("needs Node.js 22.12 or later, not v22.11.0"), output);
    }

    @Test
    void seesAGeneratorInstalledAfterAFailure() throws IOException {
        writeBuild(MEMO, "");
        String output = fail(TASK, "--configuration-cache");
        assertTrue(output.contains("codama-kotlin is not installed"), output);
        assertTrue(output.contains(GenerateCodamaKotlin.INSTALL_COMMAND), output);

        // A stand-in, found without any setting: it writes one file, as the real one would.
        fakeGenerator("0.2.0");
        run(TASK, "--configuration-cache");
        assertEquals(List.of("Fake.kt"), names(""));
    }

    @Test
    void refusesTheGeneratorForCodama1() throws IOException {
        writeBuild(MEMO, "");
        fakeGenerator("0.1.0");
        String output = fail(TASK);
        assertTrue(output.contains("codama-kotlin 0.1.0 reads Codama 1 IDLs"), output);
    }

    @Test
    void neverEmptiesAFolderOutsideTheBuildFolder() throws IOException {
        write("src/main/kotlin/Mine.kt", "val mine = 1\n");
        build(MEMO);
        Files.writeString(project.resolve("build.gradle.kts"), """

                tasks.named<io.github.solanachetis.codama.gradle.GenerateCodamaKotlin>("generateMemoCodamaKotlin") {
                    outputDirectory = file("src/main/kotlin")
                }
                """, java.nio.file.StandardOpenOption.APPEND);
        String output = fail(TASK);
        assertTrue(output.contains("must be inside"), output);
        assertTrue(Files.exists(project.resolve("src/main/kotlin/Mine.kt")));
    }

    @Test
    void acceptsALauncherThatWritesWarnings() throws IOException {
        build(MEMO, launcher(
                "@echo old config 1>&2\r\n@node %*\r\n",
                "#!/bin/sh\necho old config >&2\nexec node \"$@\"\n"));
        assertEquals(TaskOutcome.SUCCESS, run(TASK).task(TASK).getOutcome());
    }

    @Test
    void refusesNamesThatShareAFolder() throws IOException {
        build(MEMO + MEMO.replace("create(\"memo\")", "create(\"mEMO\")").replace("com.example.memo", "com.example.b"));
        String output = fail("help");
        assertTrue(output.contains("differ by more than upper and lower case"), output);
    }

    @Test
    void refusesANameThatIsAPath() throws IOException {
        build(MEMO.replace("create(\"memo\")", "create(\"..\")"));
        String output = fail("help");
        assertTrue(output.contains("'..' cannot be the name of a program"), output);
    }

    @Test
    void refusesTwoProgramsInOnePackage() throws IOException {
        build(MEMO + MEMO.replace("create(\"memo\")", "create(\"other\")"));
        String output = fail("help");
        assertTrue(output.contains("have the same packageName"), output);
    }

    @Test
    void saysWhenThereIsNoKotlin() throws IOException {
        write("build.gradle.kts", """
                plugins { id("io.github.solanachetis.codama-kotlin") }
                codama { programs { %s } }
                """.formatted(MEMO));
        String output = fail("help");
        assertTrue(output.contains("needs an Android app or library"), output);
    }

    // --- helpers

    private void build(String programs, String... settings) throws IOException {
        writeBuild(programs, "nodeModules = file(\"" + NODE_MODULES + "\")\n" + String.join("\n", settings));
    }

    private void writeBuild(String programs, String settings) throws IOException {
        write("build.gradle.kts", """
                plugins {
                    id("org.jetbrains.kotlin.jvm") version "2.4.21"
                    id("io.github.solanachetis.codama-kotlin")
                }
                dependencies { "implementation"("com.solanamobile:web3-solana:0.3.1") }
                codama {
                %s
                    programs {
                %s
                    }
                }
                """.formatted(settings, programs));
    }

    /** A stand-in for the Node.js command, and the setting that uses it. */
    private String launcher(String windowsScript, String unixScript) throws IOException {
        boolean windows = System.getProperty("os.name").startsWith("Windows");
        Path node = project.resolve(windows ? "my-node.cmd" : "my-node");
        Files.writeString(node, windows ? windowsScript : unixScript);
        assertTrue(windows || node.toFile().setExecutable(true));
        return "nodeExecutable = \"" + node.toString().replace('\\', '/') + "\"";
    }

    private void fakeGenerator(String version) throws IOException {
        write("node_modules/codama-kotlin/package.json", "{\"type\": \"module\", \"version\": \"" + version + "\"}");
        write("node_modules/codama-kotlin/dist/cli.js", """
                import { mkdirSync, writeFileSync } from 'node:fs';
                const out = process.argv[process.argv.indexOf('--out') + 1];
                mkdirSync(out, { recursive: true });
                writeFileSync(out + '/Fake.kt', '');
                """);
    }

    private void write(String path, String text) throws IOException {
        Path file = project.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }

    private void copy(String idl) throws IOException {
        Files.createDirectories(project.resolve("idl"));
        try (InputStream in = getClass().getResourceAsStream("/idl/" + idl)) {
            Files.copy(in, project.resolve("idl").resolve(idl));
        }
    }

    private Path generated(String path) {
        return project.resolve("build/generated/source/codama/memo").resolve(path);
    }

    private List<String> names(String path) throws IOException {
        try (var files = Files.list(generated(path))) {
            return files.map(file -> file.getFileName().toString()).sorted().toList();
        }
    }

    private BuildResult run(String... arguments) {
        return runner(arguments).build();
    }

    private String fail(String... arguments) {
        return runner(arguments).buildAndFail().getOutput();
    }

    private GradleRunner runner(String... arguments) {
        List<String> all = new ArrayList<>(List.of(arguments));
        all.add("--stacktrace");
        GradleRunner runner = GradleRunner.create()
                .withProjectDir(project.toFile())
                .withPluginClasspath()
                .withArguments(all);
        String version = System.getProperty("codama.gradleVersion");
        return version == null ? runner : runner.withGradleVersion(version);
    }
}
