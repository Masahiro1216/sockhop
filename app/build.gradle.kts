import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.detekt)
}

// Release signing: key.properties (local, gitignored) or KEYSTORE_PATH/KEYSTORE_PASSWORD/KEY_ALIAS/KEY_PASSWORD
// (CI with secrets). With neither, a release build is unsigned and can't be installed.
val keyProps = Properties().apply {
    val f = rootProject.file("key.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun signingValue(env: String, prop: String): String? = System.getenv(env)?.takeIf { it.isNotEmpty() } ?: keyProps.getProperty(prop)

// 曲情報の取得（2.0.0）: AcoustID の API キーと、MusicBrainz の User-Agent に入れる連絡先。
// tagger.properties（ローカル、gitignore 済み）か、環境変数 ACOUSTID_KEY。リポジトリには入れない
val taggerProps = Properties().apply {
    val f = rootProject.file("tagger.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun taggerValue(env: String, prop: String, default: String): String =
    System.getenv(env)?.takeIf { it.isNotEmpty() } ?: taggerProps.getProperty(prop) ?: default

android {
    namespace = "llm.slop.sockhop"
    compileSdk = 36
    ndkVersion = "29.0.14206865"

    signingConfigs {
        create("release") {
            val store = signingValue("KEYSTORE_PATH", "storeFile")
            if (store != null && file(store).exists()) {
                storeFile = file(store)
                storePassword = signingValue("KEYSTORE_PASSWORD", "storePassword")
                keyAlias = signingValue("KEY_ALIAS", "keyAlias")
                keyPassword = signingValue("KEY_PASSWORD", "keyPassword")
            }
        }
    }

    defaultConfig {
        applicationId = "io.github.masahiro1216.wheelplayer"
        // 28: AAudio with usage/content type (Android 9).
        minSdk = 28
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        targetSdk = 36
        // WheelPlayer: 配信で出した最後の版（本番 R2 に 70 = 2.0.0）。次に出すときはここを上げる。試験用に -PwheelVersionCode=N でも上書きできる
        versionCode = (project.findProperty("wheelVersionCode") as String?)?.toInt() ?: 70
        versionName = "3.0.0"
        // 試験用: -PwheelNoReady で「正常」の知らせを送らない版を作り、自動ロールバックを確かめる
        buildConfigField("boolean", "WHEEL_SEND_READY", (!project.hasProperty("wheelNoReady")).toString())
        buildConfigField("String", "ACOUSTID_KEY", "\"" + taggerValue("ACOUSTID_KEY", "acoustidKey", "") + "\"")
        buildConfigField("String", "TAGGER_CONTACT",
            "\"" + taggerValue("TAGGER_CONTACT", "contact", "https://github.com/Masahiro1216/sockhop") + "\"")
        // ./gradlew assembleDebug -PappIdSuffix=.ui installs next to the main
        // build, so two lines of work (or a release check) can share one phone.
        (project.findProperty("appIdSuffix") as String?)?.let { applicationIdSuffix = it }

        ndk {
            // Must match what android-native/build_rockbox.sh built.
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
        externalNativeBuild {
            cmake {
                arguments += listOf("-DANDROID_STL=none")
            }
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.31.6"
        }
    }

    // 端末で動かすテスト（androidTest）は、ふだんは debug。入っている本番の署名の版に対して動かすときは -PwheelTestBuildType=release
    testBuildType = (project.findProperty("wheelTestBuildType") as String?) ?: "debug"
    buildTypes {
        release {
            // findByName: F-Droid strips the signingConfigs block and builds unsigned.
            signingConfig = signingConfigs.findByName("release")?.takeIf { it.storeFile != null }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // F-Droid: no Google-encrypted dependency blob in the APK.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    packaging {
        jniLibs {
            // Codecs are dlopen()ed by name from the APK; keep them as-is.
            keepDebugSymbols += "**/libsb_*.so"
        }
    }
}

// Rockbox's own database menus and its credits list, shipped as assets straight
// from the submodule; and Sockhop's licence, for the About screen.
val rockboxAssets = layout.buildDirectory.dir("generated/rockboxAssets")
val copyRockboxAssets by tasks.registering(Copy::class) {
    from(rootProject.file("third_party/rockbox/apps/tagnavi.config"))
    from(rootProject.file("third_party/rockbox/docs/CREDITS"))
    from(rootProject.file("third_party/rockbox/docs/LICENSES"))
    from(rootProject.file("LICENSE"))
    into(rockboxAssets.map { it.dir("rockbox") })
}
android.sourceSets["main"].assets.srcDir(rockboxAssets)
tasks.named("preBuild") { dependsOn(copyRockboxAssets) }

// Rockbox's codepage tables, made by its own tools/codepages (Default Codepage).
val codepageAssets = layout.buildDirectory.dir("generated/codepageAssets")
val makeCodepages by tasks.registering(Exec::class) {
    val out = codepageAssets.map { it.dir("codepages") }
    inputs.file(rootProject.file("third_party/rockbox/tools/codepages.c"))
    inputs.file(rootProject.file("third_party/rockbox/tools/codepage_tables.c"))
    outputs.dir(out)
    commandLine(rootProject.file("android-native/make_codepages.sh").absolutePath, out.get().asFile.absolutePath)
}
android.sourceSets["main"].assets.srcDir(codepageAssets)
tasks.named("preBuild") { dependsOn(makeCodepages) }

// No ART baseline profile (assets/dexopt): its bytes vary from machine to machine, and F-Droid
// ships our signed APK only if its own build is byte-identical (docs/fdroid/README.md).
tasks.matching { it.name.contains("ArtProfile") }.configureEach { enabled = false }

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.media3.session)
    implementation(libs.media3.common)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    // 本物の org.json（Android の android.jar にあるのは中身のない型だけ）。曲情報の取得のテストで使う
    testImplementation("org.json:json:20240303")
}

// 静的解析（WheelPlayer）。どちらも、すでにある指摘は baseline に入れて、新しく増えたものだけで止める。
//   ./gradlew :app:lintRelease :app:detekt
// Android Lint: Android の決まりごと（権限、API レベル、リソースなど）
android {
    lint {
        baseline = file("lint-baseline.xml")
        abortOnError = true
        checkReleaseBuilds = true
        // 端末の時計のずれで日付が変わるだけの指摘や、依存ライブラリの新版の知らせは止めない
        disable += setOf("GradleDependency", "AndroidGradlePluginVersion", "NewerVersionAvailable", "OldTargetApi")
    }
}
// detekt: Kotlin のコードの癖（複雑すぎる関数、使っていない変数、危ない書き方など）。WheelPlayer で足したコード（wheel）だけを見る
detekt {
    buildUponDefaultConfig = true
    config.setFrom(file("detekt.yml"))
    baseline = file("detekt-baseline.xml")
    source.setFrom("src/main/java/llm/slop/sockhop/wheel", "src/test/java/llm/slop/sockhop/wheel")
    parallel = true
}
