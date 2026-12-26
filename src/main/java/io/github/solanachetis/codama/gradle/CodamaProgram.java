package io.github.solanachetis.codama.gradle;

import org.gradle.api.Named;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.Property;

/** One Solana program to generate a Kotlin client for. */
public interface CodamaProgram extends Named {

    /** The Codama 2 IDL of the program. */
    RegularFileProperty getIdl();

    /** The Kotlin package of the generated client. Two programs cannot share one. */
    Property<String> getPackageName();
}
