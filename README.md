# codama-kotlin Gradle plugin

Generates the Kotlin client of a Solana program from its **Codama 2** IDL, each time the app is built. It runs
[`codama-kotlin`](https://github.com/solanachetis/codama-kotlin/tree/codama-v2) (branch `codama-v2`), so there is no command
to type and no generated code to commit.

This is a personal project, not an official Codama or Solana Mobile tool. **Not published yet:** for now it can only be used
from its sources, as [`example-android`](example-android) does.

## Use

Install the generator once, in the root folder of the Android project (Node.js 22.12 or later):

```bash
npm install --save-dev codama@rc github:solanachetis/codama-kotlin#codama-v2
```

Then, in the `build.gradle.kts` of the module:

```kotlin
plugins {
    id("com.android.application")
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

Several programs can be declared, each with its own `packageName`.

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
and in an app on a Solana Seeker. Not tried on macOS or Linux yet.

## Tests

```bash
npm ci
./gradlew test
```

They run real Gradle builds with the real generator. `-PtestGradleVersion=8.14.3` tries another version of Gradle.

## License

MIT
