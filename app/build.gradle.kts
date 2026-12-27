import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import javax.inject.Inject

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val blocklistCompiler: Configuration by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
    attributes {
        attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
        attribute(Category.CATEGORY_ATTRIBUTE, objects.named(Category.LIBRARY))
        attribute(LibraryElements.LIBRARY_ELEMENTS_ATTRIBUTE, objects.named(LibraryElements.JAR))
        attribute(Bundling.BUNDLING_ATTRIBUTE, objects.named(Bundling.EXTERNAL))
        attribute(TargetJvmEnvironment.TARGET_JVM_ENVIRONMENT_ATTRIBUTE, objects.named(TargetJvmEnvironment.STANDARD_JVM))
    }
}

@CacheableTask
abstract class CompileBlocklistsTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sourcesFile: RegularFileProperty

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val curatedDirectory: DirectoryProperty

    @get:Classpath
    abstract val compilerClasspath: ConfigurableFileCollection

    @get:Internal
    abstract val cacheDirectory: DirectoryProperty

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @get:Inject
    abstract val execOperations: ExecOperations

    @TaskAction
    fun compile() {
        val output = outputDirectory.get().asFile
        output.deleteRecursively()
        execOperations.javaexec {
            classpath = compilerClasspath
            mainClass.set("app.sabr.blocklist.MainKt")
            maxHeapSize = "2g"
            args(
                "--sources", sourcesFile.get().asFile.absolutePath,
                "--curated", curatedDirectory.get().asFile.absolutePath,
                "--cache", cacheDirectory.get().asFile.absolutePath,
                "--output", output.absolutePath,
            )
        }
    }
}

val releaseSigning: Map<String, String?> = listOf(
    "SABR_KEYSTORE_FILE",
    "SABR_KEYSTORE_PASSWORD",
    "SABR_KEY_ALIAS",
    "SABR_KEY_PASSWORD",
).associateWith { System.getenv(it) }

android {
    namespace = "app.sabr"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.sabr"
        minSdk = 26
        targetSdk = 36
        versionCode = 13
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        testInstrumentationRunnerArguments["clearPackageData"] = "true"
        testInstrumentationRunnerArguments["useTestStorageService"] = "true"
    }

    signingConfigs {
        create("release") {
            if (releaseSigning.values.all { !it.isNullOrBlank() }) {
                storeFile = file(releaseSigning.getValue("SABR_KEYSTORE_FILE")!!)
                storePassword = releaseSigning.getValue("SABR_KEYSTORE_PASSWORD")
                keyAlias = releaseSigning.getValue("SABR_KEY_ALIAS")
                keyPassword = releaseSigning.getValue("SABR_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release").takeIf { it.storeFile != null }
        }
        // The release build, shrunk the same way, that can be tried without the owner's signing key.
        create("preview") {
            initWith(getByName("release"))
            applicationIdSuffix = ".preview"
            versionNameSuffix = "-preview"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    androidResources {
        noCompress += listOf("gcs", "tflite")
        // Lets Android list Sabr's languages, so each app can speak a different one.
        generateLocaleConfig = true
        localeFilters += listOf("en", "ar", "ur")
    }

    packaging {
        resources {
            excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/*.kotlin_module", "DebugProbesKt.bin")
        }
    }

    lint {
        abortOnError = true
        warningsAsErrors = true
        checkDependencies = false
        disable += setOf(
            "GradleDependency",
            "NewerVersionAvailable",
            "AndroidGradlePluginVersion",
            "OldTargetApi",
            "BatteryLife",
        )
    }

    bundle {
        // The language is chosen inside Sabr, so every phone needs all of them, not only its own.
        language { enableSplit = false }
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.systemProperty("robolectric.graphicsMode", "NATIVE")
                it.maxParallelForks = (Runtime.getRuntime().availableProcessors() * 3 / 4).coerceAtLeast(1)
            }
        }
        animationsDisabled = true
        execution = "ANDROIDX_TEST_ORCHESTRATOR"
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        allWarningsAsErrors.set(true)
    }
}

androidComponents {
    onVariants { variant ->
        val compileTask = tasks.register<CompileBlocklistsTask>("compile${variant.name.replaceFirstChar(Char::uppercase)}Blocklists") {
            sourcesFile.set(rootProject.layout.projectDirectory.file("blocklists/sources.txt"))
            curatedDirectory.set(rootProject.layout.projectDirectory.dir("blocklists/curated"))
            compilerClasspath.from(blocklistCompiler)
            cacheDirectory.set(rootProject.layout.projectDirectory.dir(".gradle/blocklist-sources"))
        }
        variant.sources.assets?.addGeneratedSourceDirectory(compileTask, CompileBlocklistsTask::outputDirectory)
    }
}

dependencies {
    blocklistCompiler(project(":blocklist-compiler"))
    implementation(project(":core"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.core)
    implementation(libs.litert)

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.storage)
    androidTestUtil(libs.androidx.test.orchestrator)
    androidTestUtil(libs.androidx.test.services)
    debugImplementation(libs.compose.ui.test.manifest)
}
