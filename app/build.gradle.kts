import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import java.io.StringReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.Properties
import java.util.TimeZone

/**
 * 在 Execution 阶段动态生成实时构建时间戳资源，避免 Configuration Cache 冻结旧 Build 时间。
 */
@DisableCachingByDefault(because = "Build timestamp must reflect execution-time build invocation")
abstract class GenerateBuildTimeResourceTask : DefaultTask() {
    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    init {
        outputs.upToDateWhen { false }
    }

    @TaskAction
    fun generate() {
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("GMT+8")
        val buildTime = sdf.format(Date())

        val valuesDir = outputDir.get().dir("values").asFile
        valuesDir.mkdirs()
        valuesDir.resolve("generated_build_time.xml").writeText(
            """
            <?xml version="1.0" encoding="utf-8"?>
            <resources>
                <string name="app_build_time" translatable="false">$buildTime</string>
            </resources>
            """.trimIndent() + "\n",
            Charsets.UTF_8
        )
    }
}

fun getGitCommitHash(): String {
    return try {
        providers.exec {
            commandLine("git", "rev-parse", "HEAD")
        }.standardOutput.asText.get().trim().ifEmpty { "0000000000000000000000000000000000000000" }
    } catch (_: Exception) {
        "0000000000000000000000000000000000000000"
    }
}

fun getGitCommitShortHash(): String {
    return try {
        providers.exec {
            commandLine("git", "rev-parse", "--short", "HEAD")
        }.standardOutput.asText.get().trim().ifEmpty { "0000000" }
    } catch (_: Exception) {
        "0000000"
    }
}

fun isGitWorkspaceDirty(): Boolean {
    return try {
        providers.exec {
            commandLine("git", "status", "--porcelain")
        }.standardOutput.asText.get().trim().isNotEmpty()
    } catch (_: Exception) {
        false
    }
}

fun loadRootProperties(fileName: String): Properties {
    val props = Properties()
    val content = providers.fileContents(
        rootProject.layout.projectDirectory.file(fileName)
    ).asText.orNull
    if (!content.isNullOrBlank()) {
        StringReader(content).use { props.load(it) }
    }
    return props
}

fun computeAppVersion(): Pair<Int, String> {
    val localProps = loadRootProperties("local.properties")
    val versionProps = loadRootProperties("version.properties")

    val baseVersionName = versionProps.getProperty("baseVersionName") ?: "0.1.0"
    val baseVersionCode = versionProps.getProperty("baseVersionCode")?.toIntOrNull() ?: 1
    val baseCommit = versionProps.getProperty("baseCommit")?.trim().orEmpty()

    var commitOffset = 0
    try {
        val revRange = if (baseCommit.isBlank() || baseCommit.equals("auto", ignoreCase = true)) {
            "HEAD"
        } else {
            "$baseCommit..HEAD"
        }
        val countOutput = providers.exec {
            commandLine("git", "rev-list", "--count", revRange)
        }.standardOutput.asText.get().trim()
        val rawCount = countOutput.toIntOrNull() ?: 0
        commitOffset = if (revRange == "HEAD") (rawCount - 1).coerceAtLeast(0) else rawCount
    } catch (_: Exception) {}

    val isDirty = isGitWorkspaceDirty()
    val dirtyOffset = if (isDirty) 1 else 0
    val totalOffset = commitOffset + dirtyOffset

    val parts = baseVersionName.split(".").map { it.toIntOrNull() ?: 0 }
    val major = parts.getOrElse(0) { 0 }
    val minor = parts.getOrElse(1) { 1 }
    val patch = parts.getOrElse(2) { 0 } + totalOffset

    val computedVersionName = "$major.$minor.$patch"
    val computedVersionCode = baseVersionCode + totalOffset

    val manualVersionName = providers.gradleProperty("versionName").orNull
        ?: providers.environmentVariable("APP_VERSION_NAME").orNull
        ?: versionProps.getProperty("overrideVersionName")
        ?: localProps.getProperty("APP_VERSION_NAME")

    val manualVersionCode = providers.gradleProperty("versionCode").orNull?.toIntOrNull()
        ?: providers.environmentVariable("APP_VERSION_CODE").orNull?.toIntOrNull()
        ?: versionProps.getProperty("overrideVersionCode")?.toIntOrNull()
        ?: localProps.getProperty("APP_VERSION_CODE")?.toIntOrNull()

    if (!manualVersionName.isNullOrBlank()) {
        val code = manualVersionCode ?: computedVersionCode
        return Pair(code, manualVersionName.trim())
    }

    return Pair(computedVersionCode, computedVersionName)
}

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt.android)
}

val localPropsGlobal = loadRootProperties("local.properties")
val releaseStorePath = providers.environmentVariable("RELEASE_STORE_FILE").orNull
    ?: localPropsGlobal.getProperty("RELEASE_STORE_FILE")
val releaseStorePassword = providers.environmentVariable("RELEASE_STORE_PASSWORD").orNull
    ?: localPropsGlobal.getProperty("RELEASE_STORE_PASSWORD")
val releaseKeyAlias = providers.environmentVariable("RELEASE_KEY_ALIAS").orNull
    ?: localPropsGlobal.getProperty("RELEASE_KEY_ALIAS")
val releaseKeyPassword = providers.environmentVariable("RELEASE_KEY_PASSWORD").orNull
    ?: localPropsGlobal.getProperty("RELEASE_KEY_PASSWORD")
val releaseStoreFile = releaseStorePath?.takeIf { it.isNotBlank() }?.let { rootProject.file(it) }
val hasReleaseSigning = releaseStoreFile != null &&
    !releaseStorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrBlank() &&
    releaseStoreFile.exists()

android {
    namespace = "io.github.frank94chan.bastionterm"
    compileSdk = libs.versions.compileSdk.get().toInt()
    compileSdkMinor = libs.versions.compileSdkMinor.get().toInt()
    buildToolsVersion = libs.versions.buildTools.get()

    defaultConfig {
        applicationId = "io.github.frank94chan.bastionterm"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()

        val (appVersionCode, appVersionName) = computeAppVersion()
        versionCode = appVersionCode
        versionName = appVersionName

        val commitHash = getGitCommitHash()
        val commitShort = getGitCommitShortHash()
        val isDirty = isGitWorkspaceDirty()

        buildConfigField("String", "GIT_COMMIT", "\"$commitHash\"")
        buildConfigField("String", "GIT_COMMIT_SHORT", "\"$commitShort\"")
        buildConfigField("boolean", "GIT_DIRTY", "$isDirty")

        testInstrumentationRunner = "io.github.frank94chan.bastionterm.HiltTestRunner"
    }

    val splitAbiProvider = providers.gradleProperty("splitAbi")
        .map { it.toBoolean() }
        .orElse(false)

    if (splitAbiProvider.get()) {
        splits {
            abi {
                isEnable = true
                reset()
                include("arm64-v8a", "armeabi-v7a", "x86_64")
                isUniversalApk = true
            }
        }
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                null
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.toVersion(libs.versions.jvmTarget.get())
        targetCompatibility = JavaVersion.toVersion(libs.versions.jvmTarget.get())
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/INDEX.LIST",
                "META-INF/versions/**",
                "META-INF/OSGI-INF/**",
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE",
                "META-INF/LICENSE.txt",
                "META-INF/license.txt",
                "META-INF/LICENSE.md",
                "META-INF/NOTICE",
                "META-INF/NOTICE.txt",
                "META-INF/notice.txt",
                "META-INF/NOTICE.md",
                "META-INF/ASL2.0",
                "META-INF/*.kotlin_module",
                "META-INF/proguard/*",
                "org/bouncycastle/pkix/CertPathReviewerMessages*.properties",
                "org/bouncycastle/x509/CertPathReviewerMessages*.properties"
            )
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

androidComponents {
    onVariants { variant ->
        val capName = variant.name.replaceFirstChar { it.uppercaseChar() }
        val taskProvider = tasks.register<GenerateBuildTimeResourceTask>("generate${capName}BuildTimeResource") {
            outputDir.set(layout.buildDirectory.dir("generated/res/buildTime/${variant.name}"))
        }
        variant.sources.res?.addGeneratedSourceDirectory(
            taskProvider,
            GenerateBuildTimeResourceTask::outputDir
        )
    }
}

val allowUnsignedReleaseProvider = providers.gradleProperty("allowUnsignedRelease")
    .map { it.toBoolean() }
    .orElse(false)

tasks.matching { it.name == "assembleRelease" || it.name == "bundleRelease" || it.name == "packageRelease" }.configureEach {
    val isSigned = hasReleaseSigning
    val allowUnsigned = allowUnsignedReleaseProvider.get()
    doFirst {
        if (!isSigned && !allowUnsigned) {
            throw GradleException(
                "Release packaging requires signing configuration (RELEASE_STORE_FILE/RELEASE_STORE_PASSWORD/RELEASE_KEY_ALIAS/RELEASE_KEY_PASSWORD). " +
                    "Pass -PallowUnsignedRelease=true only for local verification."
            )
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.fromTarget(libs.versions.jvmTarget.get()))
    }
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:model"))
    implementation(project(":core:domain"))
    implementation(project(":core:data"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:security"))
    implementation(project(":core:database"))
    implementation(project(":core:network"))
    implementation(project(":core:terminal-emulator"))
    implementation(project(":feature:sync-share"))
    implementation(project(":feature:terminal"))
    implementation(project(":feature:hosts"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.hilt.android)
    implementation(libs.hilt.lifecycle.viewmodel.compose)
    ksp(libs.hilt.compiler)

    // Compose
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.hilt.android.testing)
    kspAndroidTest(libs.hilt.compiler)
    debugImplementation(libs.compose.ui.tooling)
}
