plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.library)
}
kotlin {
    jvm()
    androidTarget { compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11) }
    listOf(iosX64(), iosArm64(), iosSimulatorArm64()).forEach {
        it.binaries.framework {
            baseName = "MediCatalog"
            isStatic = true
        }
    }
    sourceSets.jvmTest.dependencies { implementation(kotlin("test-junit")) }
    sourceSets.commonMain.dependencies {
        implementation("androidx.sqlite:sqlite-bundled:2.5.2")
        implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    }
}
android {
    namespace = "it.mediquiz.catalog"
    compileSdk = 36
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    defaultConfig { minSdk = 24 }
    sourceSets["main"].assets.srcDir("bundle")
}

tasks.named("jvmTest") {
    inputs.file(layout.projectDirectory.file("bundle/catalog-v1.sqlite"))
}
