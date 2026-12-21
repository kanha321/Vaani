import org.gradle.process.ExecOperations
import javax.inject.Inject

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.kanhaji.vaani.dialer"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.kanhaji.vaani.dialer"
        minSdk = 31
        targetSdk = 37
        val conversationalCalls = providers.gradleProperty("vaani.conversationalCalls").orNull?.toBooleanStrict() ?: true
        buildConfigField("boolean", "CONVERSATIONAL_CALLS", conversationalCalls.toString())
        val silenceMs = providers.gradleProperty("vaani.callSilenceMs").orNull?.toInt() ?: 600
        require(silenceMs in 100..2000)
        buildConfigField("int", "CALL_SILENCE_MS", silenceMs.toString())
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                file("proguard-rules.pro")
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        buildConfig = true
        compose = true
    }
    testOptions {
        unitTests {
            isReturnDefaultValues = true
        }
    }
}

android.sourceSets.getByName("androidTest").assets.srcDir("schemas")

ksp { arg("room.schemaLocation", file("schemas").absolutePath) }

abstract class CompileCellularBridge @Inject constructor(private val exec: ExecOperations) : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection

    @get:Input
    abstract val ndkVersion: Property<String>

    @get:Internal
    abstract val sdkDirectory: DirectoryProperty

    @get:OutputDirectory
    abstract val assetsDirectory: DirectoryProperty

    @TaskAction
    fun compile() {
        val prebuilt = sdkDirectory.get().asFile.resolve("ndk/${ndkVersion.get()}/toolchains/llvm/prebuilt")
        val compiler = prebuilt.listFiles().orEmpty().asSequence()
            .flatMap { sequenceOf(it.resolve("bin/clang"), it.resolve("bin/clang.exe")) }
            .firstOrNull { it.isFile }
            ?: throw GradleException("Install Android NDK ${ndkVersion.get()} using SDK Manager.")
        val binary = assetsDirectory.file("cellular-bridge/arm64-v8a/vaani_audio_bridge").get().asFile
        binary.parentFile.mkdirs()
        exec.exec {
            commandLine(compiler, "--target=aarch64-linux-android31", "-O2", "-Wall", "-Wextra",
                "-fPIE", "-pie", "-Wl,-z,max-page-size=16384", "-s", *sources.filter { it.extension == "c" }.files.toTypedArray(),
                "-ldl", "-pthread", "-o", binary)
        }
    }
}

val compileCellularBridge by tasks.registering(CompileCellularBridge::class) {
    sources.from(rootProject.layout.projectDirectory.dir("../uplink-cli").asFileTree.matching {
        include("vaani_audio_bridge.c", "realme_xt_audio.c", "realme_xt_audio.h")
    })
    ndkVersion.set("27.2.12479018")
    sdkDirectory.set(androidComponents.sdkComponents.sdkDirectory)
    assetsDirectory.set(layout.buildDirectory.dir("generated/cellularBridgeAssets"))
}

androidComponents.onVariants { variant ->
    variant.sources.assets?.addGeneratedSourceDirectory(compileCellularBridge, CompileCellularBridge::assetsDirectory)
}

dependencies {
    implementation(libs.room.runtime)
    ksp(libs.room.compiler)
    implementation(project(":suite-ui"))
    implementation(project(":suite-routes"))
    implementation(libs.core.framework)
    implementation(libs.feature.settings)
    implementation(libs.koin.android)
    implementation(libs.koin.androidx.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    testImplementation(libs.junit)
    testImplementation(libs.truth)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.koin.test)
    testImplementation(libs.koin.test.junit4)
    testImplementation(libs.mockwebserver)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
