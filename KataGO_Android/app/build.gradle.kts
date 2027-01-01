import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.chuishui.katago"
    compileSdk = 35
    // Only used for stripping debug symbols from the prebuilt native libraries.
    // Pinned so packaging is reproducible and does not fall back to an uninstalled NDK.
    ndkVersion = "27.0.12077973"

    val isBuiltin = providers.gradleProperty("KATA_BUILTIN_CLVK").getOrElse("false") == "true"

    defaultConfig {
        applicationId = "com.chuishui.katago"
        minSdk = 29
        targetSdk = 35
        versionCode = 20270102
        versionName = "1.0.6"
        ndk {
            abiFilters += "arm64-v8a"
        }
        buildConfigField("boolean", "BUILTIN_CLVK", isBuiltin.toString())
    }

    if (isBuiltin) {
        val stub = file("src/main/jniLibs/arm64-v8a/libOpenCL.so")
        val builtin = file("builtinLibs/arm64-v8a/libOpenCL.so")
        val backup = file("build/builtin-backup/libOpenCL.so.stub")
        fun prepareBuiltin() {
            if (builtin.exists()) {
                backup.parentFile.mkdirs()
                if (stub.exists() && !backup.exists()) stub.copyTo(backup, overwrite = false)
                builtin.copyTo(stub, overwrite = true)
            }
        }
        fun restoreBuiltin() {
            if (backup.exists()) {
                backup.copyTo(stub, overwrite = true)
                backup.delete()
            }
        }
        tasks.register("prepareBuiltinClvk") { doLast { prepareBuiltin() } }
        tasks.register("restoreBuiltinClvk") { doLast { restoreBuiltin() } }
        // Hook into jniLibs merge for both debug and release
        tasks.matching { it.name == "mergeDebugJniLibFolders" || it.name == "mergeReleaseJniLibFolders" }.configureEach {
            dependsOn("prepareBuiltinClvk")
            finalizedBy("restoreBuiltinClvk")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
        }
    }

    signingConfigs {
        getByName("debug") {
            // Keep debug APKs on the same v2 + v3 + v4 signing schemes as release.
            enableV1Signing = false
            enableV2Signing = true
            enableV3Signing = true
            enableV4Signing = true
        }
        create("release") {
            // Use APK Signature Scheme v2 + v3 + v4 only (JAR v1 signing disabled).
            enableV1Signing = false
            enableV2Signing = true
            enableV3Signing = true
            enableV4Signing = true
            val ksPass = providers.gradleProperty("KATA_ANDROID_KEYSTORE_PASSWORD").getOrElse("")
            val kPass = providers.gradleProperty("KATA_ANDROID_KEY_PASSWORD").getOrElse("")
            storeFile = rootProject.file(providers.gradleProperty("KATA_ANDROID_KEYSTORE").getOrElse("").ifEmpty { return@create })
            storePassword = providers.environmentVariable("KATA_ANDROID_KEYSTORE_PASSWORD").getOrElse(ksPass)
            keyAlias = providers.gradleProperty("KATA_ANDROID_KEY_ALIAS").getOrElse("")
            keyPassword = providers.environmentVariable("KATA_ANDROID_KEY_PASSWORD").getOrElse(kPass)
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
    }

    lint {
        disable += "NullSafeMutableLiveData"
        checkReleaseBuilds = true
        abortOnError = true
    }

}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_11)
    }
}

fun readLe(bytes: ByteArray, offset: Int, count: Int): Long {
    var value = 0L
    for (i in 0 until count) value = value or ((bytes[offset + i].toLong() and 0xffL) shl (8 * i))
    return value
}

fun elf16kProblem(bytes: ByteArray): String? {
    if (bytes.size < 64 || bytes[0] != 0x7f.toByte() || bytes[1] != 'E'.code.toByte() ||
        bytes[2] != 'L'.code.toByte() || bytes[3] != 'F'.code.toByte() || bytes[4] != 2.toByte()
    ) return "not a little-endian ELF64 file"
    val machine = readLe(bytes, 18, 2)
    if (machine != 183L) return "machine $machine is not AArch64"
    val phoff = readLe(bytes, 32, 8)
    val phentsize = readLe(bytes, 54, 2).toInt()
    val phnum = readLe(bytes, 56, 2).toInt()
    if (phentsize < 56 || phnum == 0 || phoff + phentsize.toLong() * phnum > bytes.size) {
        return "invalid program header table"
    }
    var loads = 0
    for (i in 0 until phnum) {
        val base = (phoff + i.toLong() * phentsize).toInt()
        if (readLe(bytes, base, 4) != 1L) continue
        loads++
        val offset = readLe(bytes, base + 8, 8)
        val vaddr = readLe(bytes, base + 16, 8)
        val filesz = readLe(bytes, base + 32, 8)
        val memsz = readLe(bytes, base + 40, 8)
        val align = readLe(bytes, base + 48, 8)
        val aligned = align >= 0x4000L && (align and (align - 1)) == 0L &&
            (offset and 0x3fffL) == (vaddr and 0x3fffL)
        if (!aligned || offset < 0 || offset + filesz > bytes.size || filesz > memsz) {
            return "LOAD offset=0x${offset.toString(16)} vaddr=0x${vaddr.toString(16)} align=0x${align.toString(16)}"
        }
    }
    return if (loads == 0) "no PT_LOAD segments" else null
}

val verifyNative16k = tasks.register("verifyNative16k") {
    group = "verification"
    description = "Fails if any bundled ARM64 ELF PT_LOAD is not aligned/congruent for 16 KB page-size devices."
    doLast {
        val roots = listOf(file("src/main/jniLibs"), file("builtinLibs"))
        var checked = 0
        val problems = mutableListOf<String>()
        for (root in roots) {
            if (!root.exists()) continue
            for (file in root.walkTopDown()) {
                if (!file.isFile || file.extension != "so") continue
                checked++
                val label = file.relativeTo(projectDir).path
                elf16kProblem(file.readBytes())?.let { problems += "$label: $it" }
            }
        }
        if (checked == 0) throw GradleException("verifyNative16k: no native libraries found")
        if (problems.isNotEmpty()) {
            throw GradleException(
                "verifyNative16k: these libraries cannot load on 16 KB page-size devices:\n  " +
                    problems.joinToString("\n  "),
            )
        }
        logger.lifecycle("verifyNative16k: $checked native libraries use 16 KB compatible PT_LOAD alignment")
    }
}

tasks.named("preBuild") {
    dependsOn(verifyNative16k)
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation("androidx.compose.foundation:foundation")
    implementation(libs.kotlinx.coroutines)
    implementation(libs.fluent.ui)
    implementation(libs.fluent.icons.extended)
    implementation(libs.cropify)
    implementation(libs.androidx.work.runtime.ktx)

    testImplementation(libs.junit)
    testImplementation(libs.org.json)
}
