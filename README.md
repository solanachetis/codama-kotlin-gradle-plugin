# codama-kotlin Gradle plugin

Generates the Kotlin client of a Solana program from its **Codama 2** IDL, each time the app is built. It runs
[`codama-kotlin`](https://github.com/solanachetis/codama-kotlin/tree/codama-v2) (branch `codama-v2`), so there is no command
to type and no generated code to commit.

**Unofficial.** A personal project, not made or endorsed by Codama or Solana Mobile. **Trial version:** Codama 2 is still a
release candidate, and names may still change.

**Not released yet:** the steps below will work once version `0.1.0-rc.1` is on JitPack.

## Install

1. Install the generator once, with Node.js 22.12 or later. In the root folder of the project, create `package.json` if there
   is none (without it, npm may install in a folder above):

```json
{ "private": true }
```

Next to it, create `.npmrc`. npm 12 needs it, because the generator comes from GitHub:

```ini
allow-git=root
```

Then run:

```bash
npm install --save-dev --allow-git=root codama@rc github:solanachetis/codama-kotlin#codama-v2
```

Commit `.npmrc`, `package.json` and `package-lock.json`, and add `node_modules/` to `.gitignore`.

2. In `settings.gradle.kts`, tell Gradle where the plugin is. If the file already has a `pluginManagement` block, add the
   `maven` and `resolutionStrategy` parts to it: there can be only one, at the top of the file.

```kotlin
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
        maven("https://jitpack.io") {
            content { includeGroup("com.github.solanachetis") }
        }
    }
    resolutionStrategy {
        eachPlugin {
            if (requested.id.id == "io.github.solanachetis.codama-kotlin") {
                useModule("com.github.solanachetis:codama-kotlin-gradle-plugin:${requested.version}")
            }
        }
    }
}
```

3. In the `build.gradle.kts` of the root folder, next to the Android plugin:

```kotlin
plugins {
    // ... the plugins that are already there
    id("io.github.solanachetis.codama-kotlin") version "0.1.0-rc.1" apply false
}
```

If the project has a single `build.gradle.kts`, without modules, remove `apply false`, and skip the `plugins` block of the next section.

## Use

In the `build.gradle.kts` of the module:

```kotlin
plugins {
    // ... the plugins that are already there
    id("io.github.solanachetis.codama-kotlin")
}

codama {
    programs {
        create("memo") {
            idl = file("idl/memo.json")
            packageName = "com.example.generated.memo"
        }
    }
}

dependencies {
    // The generated code uses it.
    implementation("com.solanamobile:web3-solana:0.3.1")
}
```

Build the app, or run `./gradlew generateMemoCodamaKotlin`. The code goes in the `build` folder; Android Studio finds it after
the first build.

Several programs can be declared, each with its own `packageName`. A complete app is in [`example-android`](example-android).

An IDL made for Codama 1 has to be converted once: see
[codama-kotlin](https://github.com/solanachetis/codama-kotlin/tree/codama-v2#quickstart).

## Settings

| Setting | Default |
| :--- | :--- |
| `nodeModules` | The first `node_modules` that has `codama-kotlin`, from the folder of the module up to the root of the build |
| `nodeExecutable` | `node`. Give the full path if Android Studio does not find Node.js |

## What it does

- Runs again only when the IDL, the package, the generator or the packages installed by npm change.
- Works with the configuration cache and the build cache of Gradle.
- Stops the build with the message of the generator when an IDL is not supported.
- Never installs or downloads anything.

## Limits

- Codama 2 IDLs only, and Codama 2 is still a release candidate. See also the
  [limits of the generator](https://github.com/solanachetis/codama-kotlin/tree/codama-v2#current-limits-honest-list).
- Each program has its own copy of `DataIo.kt`: the `--runtime-package` option of the generator is not available yet.
- Android apps, Android libraries and Kotlin/JVM modules. Not Kotlin Multiplatform.
- An Android module gets the client in all its variants.
- With `android { enableKotlin = false }`, the Android plugin ignores the generated code without a word.
- Install the generator with npm. With pnpm or yarn, an update of the `codama` package alone may not be noticed.
- The generator does not write the visibility of its functions, so a module with `kotlin { explicitApi() }` does not compile.
- Two modules must not share one `build` folder.

Tried on Windows with Gradle 8.14.3 (Kotlin/JVM), 9.0 and 9.7.1, the Android Gradle plugin 8.12 (with Kotlin 2.2.21) and 9.3,
and in an app on a Solana Seeker. On Linux, the tests pass and the example app builds.

**macOS is not supported for now:** on GitHub's machines, 4 of the 17 tests failed in each of two runs, not always the same
ones. The cause is not known yet.

## Tests

```bash
npm ci
./gradlew test
```

They run real Gradle builds with the real generator. `-PtestGradleVersion=8.14.3` tries another version of Gradle.

## License

MIT, except the IDLs used by the tests and the example. They come from [solana-program](https://github.com/solana-program),
under the [Apache License 2.0](licenses/Apache-2.0.txt), and were converted to Codama 2. They are not in the published plugin.
