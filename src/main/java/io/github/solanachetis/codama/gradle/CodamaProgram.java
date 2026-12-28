package io.github.solanachetis.codama.gradle;

import org.gradle.api.Named;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.Property;

/** One Solana program to generate a Kotlin client for. */
public interface CodamaProgram extends Named {

    /** The IDL of the program: Codama 2, or the one that Anchor made. */
    RegularFileProperty getIdl();

    /** The Kotlin package of the generated client. Two programs cannot share one. */
    Property<String> getPackageName();
}
