plugins {
    id("com.android.application")
    id("io.github.solanachetis.codama-kotlin")
}

android {
    namespace = "com.example"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.example.codama"
        minSdk = 31
        targetSdk = 36
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

codama {
    // Only because this example shares the node_modules of the repository.
    nodeModules = rootDir.resolve("../node_modules")
    programs {
        create("memo") {
            idl = file("idl/memo.json")
            packageName = "com.example.generated.memo"
        }
    }
}

dependencies {
    implementation("com.solanamobile:web3-solana:0.3.1")
}
