package io.github.solanachetis.codama.gradle;

import com.android.build.api.variant.AndroidComponentsExtension;
import com.android.build.api.variant.SourceDirectories;
import java.util.Collection;
import org.gradle.api.GradleException;
import org.gradle.api.Project;
import org.gradle.api.tasks.TaskProvider;

/** Kept apart: this class can only be loaded when the Android Gradle plugin is there. */
final class AndroidSources {

    private AndroidSources() {}

    static void connect(
            Project project, Collection<TaskProvider<GenerateCodamaKotlin>> tasks, Runnable onConnected) {
        AndroidComponentsExtension<?, ?, ?> android =
                project.getExtensions().getByType(AndroidComponentsExtension.class);
        // Android calls this after the build script: every program is known.
        android.onVariants(android.selector().all(), variant -> {
            onConnected.run();
            // Before version 9, Android needs the separate Kotlin plugin, which only looks for generated code in the
            // Java folders.
            boolean separateKotlin = project.getPluginManager().hasPlugin("org.jetbrains.kotlin.android");
            // Version 9 has its own Kotlin, unless it is turned off. Before, another plugin may have added this extension
            // without reading our folders: Kotlin Multiplatform does.
            boolean hasKotlin = separateKotlin
                    || (android.getPluginVersion().getMajor() >= 9 && project.getExtensions().findByName("kotlin") != null);
            SourceDirectories.Flat sources =
                    separateKotlin ? variant.getSources().getJava() : variant.getSources().getKotlin();
            if (sources == null || !hasKotlin) {
                throw new GradleException("The codama-kotlin plugin needs Kotlin in " + project.getDisplayName()
                        + ": add the org.jetbrains.kotlin.android plugin, or use the Kotlin of the Android Gradle plugin 9.");
            }
            for (TaskProvider<GenerateCodamaKotlin> task : tasks) {
                sources.addGeneratedSourceDirectory(task, GenerateCodamaKotlin::getOutputDirectory);
            }
        });
    }
}
