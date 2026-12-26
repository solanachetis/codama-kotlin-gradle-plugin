package io.github.solanachetis.codama.gradle;

import org.gradle.api.Action;
import org.gradle.api.NamedDomainObjectContainer;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.provider.Property;

/** The {@code codama { }} block of a build script. */
public interface CodamaExtension {

    /** The programs to generate a client for. */
    NamedDomainObjectContainer<CodamaProgram> getPrograms();

    default void programs(Action<? super NamedDomainObjectContainer<CodamaProgram>> action) {
        action.execute(getPrograms());
    }

    /** The Node.js command: {@code node} by default, or the full path of the program. */
    Property<String> getNodeExecutable();

    /**
     * The {@code node_modules} folder that holds codama-kotlin. By default, the first one that has it, from the folder
     * of the module up to the root of the build.
     */
    DirectoryProperty getNodeModules();
}
