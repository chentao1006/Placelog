import java.io.File
import java.security.MessageDigest
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.devtools.ksp")
    id("org.jetbrains.kotlin.plugin.compose")
}

val requiredNdkVersion = "27.1.12297006"
android {
    namespace = "com.ct106.placelog"
    compileSdk = 36
    ndkVersion = requiredNdkVersion

    // 从源码 AppConfig.kt 中动态读取配置的函数 (保留用于其它配置如果需要)
    fun readConfigValue(key: String): String {
        val configFile = file("src/main/java/com/ct106/placelog/AppConfig.kt")
        if (!configFile.exists()) return ""
        val content = configFile.readText()
        val match = Regex("const val $key\\s*=\\s*\"([^\"]*)\"").find(content)
        return match?.groupValues?.get(1) ?: ""
    }

    val localProperties = Properties()
    val localPropertiesFile = rootProject.file("local.properties")
    if (localPropertiesFile.exists()) {
        localProperties.load(localPropertiesFile.inputStream())
    }

    val versionProperties = Properties()
    val versionPropertiesFile = rootProject.file("version.properties")
    if (versionPropertiesFile.exists()) {
        versionProperties.load(versionPropertiesFile.inputStream())
    }

    defaultConfig {
        applicationId = "com.ct106.placelog"
        minSdk = 26
        targetSdk = 36
        versionCode = versionProperties.getProperty("VERSION_CODE")?.toInt() 
            ?: throw GradleException("VERSION_CODE missing in version.properties")
        versionName = versionProperties.getProperty("VERSION_NAME") 
            ?: throw GradleException("VERSION_NAME missing in version.properties")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        ndk {
            abiFilters.add("arm64-v8a")
        }

        manifestPlaceholders["TENCENT_MAP_KEY"] =
            localProperties.getProperty("TENCENT_MAP_KEY") ?: ""
        buildConfigField(
            "String",
            "TENCENT_MAP_KEY",
            "\"${localProperties.getProperty("TENCENT_MAP_KEY") ?: ""}\""
        )
        buildConfigField(
            "String",
            "TENCENT_MAP_SECRET",
            "\"${localProperties.getProperty("TENCENT_MAP_SECRET") ?: ""}\""
        )

        buildConfigField("String", "PHOTON_URL", "\"${localProperties.getProperty("PHOTON_URL") ?: "https://photon.komoot.io"}\"")
        buildConfigField("String", "SERVICE_SECRET", "\"${localProperties.getProperty("SERVICE_SECRET") ?: ""}\"")
        buildConfigField("String", "PUBLIC_SERVICE_URL", "\"${localProperties.getProperty("PUBLIC_SERVICE_URL") ?: ""}\"")
        buildConfigField("String", "APTABASE_APP_KEY", "\"${localProperties.getProperty("APTABASE_APP_KEY") ?: ""}\"")
        buildConfigField("String", "APTABASE_HOST", "\"https://appstats.ct106.cc\"")
    }

    flavorDimensions += "distribution"
    productFlavors {
        create("direct") {
            dimension = "distribution"
            buildConfigField("boolean", "IS_PLAY_DISTRIBUTION", "false")
        }
        create("play") {
            dimension = "distribution"
            buildConfigField("boolean", "IS_PLAY_DISTRIBUTION", "true")
        }
    }

    signingConfigs {
        create("release") {
            storeFile = file("../" + (localProperties.getProperty("KEY_FILE") ?: "key.jks"))
            storePassword = localProperties.getProperty("STORE_PASSWORD") ?: ""
            keyAlias = localProperties.getProperty("KEY_ALIAS") ?: ""
            keyPassword = localProperties.getProperty("KEY_PASSWORD") ?: ""
            isV1SigningEnabled = true
            isV2SigningEnabled = true
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            ndk {
                debugSymbolLevel = "FULL"
            }
        }
        debug {
            isDebuggable = true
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

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        jniLibs {
            excludes += listOf(
                "**/armeabi-v7a/*.so",
                "**/x86/*.so",
                "**/x86_64/*.so"
            )
        }
    }

    sourceSets {
        getByName("main") {
            // Tencent Map supplies native binaries through Maven AARs.
            jniLibs.setSrcDirs(emptyList<String>())
            assets.srcDirs("src/main/assets", "../../config")
        }
    }
}

// ── 多语言 ────────────────────────────────────────────────────────
// iOS 的 Localizable.strings 以中文原文为键，是双端共用的唯一文案来源；
// src/main/l10n/<lang>.strings 只补充 Android 独有或需覆盖的条目。
// 构建时生成 Android 原生字符串资源（资源名为原文的哈希），运行时由 tr() 读取，
// 不在主线程解析文案文件，并自动跟随系统 / 应用语言设置。
abstract class GenerateL10nResources : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val iosDir: DirectoryProperty

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val overlayDir: DirectoryProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    private val languages = linkedMapOf(
        "zh-Hans" to listOf("values"),
        "zh-Hant" to listOf("values-zh-rTW", "values-zh-rHK", "values-zh-rMO", "values-b+zh+Hant"),
        "en" to listOf("values-en"),
        "ja" to listOf("values-ja"),
        "ko" to listOf("values-ko"),
        "fr" to listOf("values-fr"),
        "de" to listOf("values-de"),
        "es" to listOf("values-es"),
        "pt" to listOf("values-pt"),
    )

    private fun unescape(raw: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            if (c == '\\' && i + 1 < raw.length) {
                when (val n = raw[i + 1]) {
                    'n' -> out.append('\n')
                    't' -> out.append('\t')
                    'r' -> out.append('\r')
                    'U', 'u' -> {
                        out.append(raw.substring(i + 2, i + 6).toInt(16).toChar()); i += 4
                    }
                    else -> out.append(n)
                }
                i += 2
            } else {
                out.append(c); i++
            }
        }
        return out.toString()
    }

    private fun parse(file: File): Map<String, String> {
        if (!file.isFile) return emptyMap()
        val text = file.readText()
            .replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), "")
            .replace(Regex("(?m)^\\s*//.*$"), "")
        val entry = Regex("\"((?:[^\"\\\\]|\\\\.)*)\"\\s*=\\s*\"((?:[^\"\\\\]|\\\\.)*)\"\\s*;")
        val result = LinkedHashMap<String, String>()
        entry.findAll(text).forEach { result[unescape(it.groupValues[1])] = unescape(it.groupValues[2]) }
        return result
    }

    /** iOS 格式说明符转为 Java 格式；整数一律按 %s 输出，避免参数类型不一致时崩溃。 */
    private fun toJavaFormat(value: String): String =
        Regex("%(\\d+\\$)?(@|ll[du]|l[du]|[du]|(\\.\\d+)?l?f)").replace(value) { m ->
            val position = m.groupValues[1]
            val spec = m.groupValues[2]
            if (spec.endsWith("f")) "%$position${m.groupValues[3]}f" else "%${position}s"
        }

    private fun escapeXml(value: String): String {
        val sb = StringBuilder()
        value.forEach { c ->
            when (c) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\'' -> sb.append("\\'")
                '\n' -> sb.append("\\n")
                '\t' -> sb.append("\\t")
                else -> sb.append(c)
            }
        }
        if (sb.startsWith("@") || sb.startsWith("?")) sb.insert(0, '\\')
        return sb.toString()
    }

    private fun resourceName(key: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(key.toByteArray(Charsets.UTF_8))
        return "l10n_" + digest.joinToString("") { "%02x".format(it) }.take(16)
    }

    @TaskAction
    fun generate() {
        val out = outputDir.get().asFile
        out.deleteRecursively()
        val tables = languages.keys.associateWith { lang ->
            parse(iosDir.file("$lang.lproj/Localizable.strings").get().asFile) +
                parse(overlayDir.file("$lang.strings").get().asFile)
        }
        val displayNames = languages.keys.associateWith { lang ->
            parse(iosDir.file("$lang.lproj/InfoPlist.strings").get().asFile)["CFBundleDisplayName"]
        }
        val allKeys = tables.values.flatMap { it.keys }.toSortedSet()
        val names = HashMap<String, String>()
        allKeys.forEach { key ->
            val name = resourceName(key)
            names.put(name, key)?.let { other ->
                if (other != key) throw GradleException("l10n 资源名冲突：「$key」与「$other」")
            }
        }
        languages.forEach { (lang, folders) ->
            val table = tables.getValue(lang)
            val xml = StringBuilder("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<!-- 由 generateL10nResources 生成，请勿手工修改。 -->\n<resources xmlns:tools=\"http://schemas.android.com/tools\" tools:ignore=\"MissingTranslation,UnusedResources\">\n")
            displayNames[lang]?.let { xml.append("    <string name=\"app_name\">${escapeXml(it)}</string>\n") }
            allKeys.forEach { key ->
                // 默认语言（开发语言 zh-Hans）缺失时用原文本身；其他语言缺失时回落到默认语言。
                val value = table[key] ?: if (lang == "zh-Hans") key else null
                if (value != null) {
                    xml.append("    <string name=\"${resourceName(key)}\" formatted=\"false\">${escapeXml(toJavaFormat(value))}</string>\n")
                }
            }
            xml.append("</resources>\n")
            folders.forEach { folder ->
                File(out, folder).apply { mkdirs() }.resolve("strings_l10n.xml").writeText(xml.toString())
            }
        }
    }
}

val generateL10nResources = tasks.register<GenerateL10nResources>("generateL10nResources") {
    iosDir.set(rootProject.layout.projectDirectory.dir("../ios/Placelog"))
    overlayDir.set(layout.projectDirectory.dir("src/main/l10n"))
    outputDir.set(layout.buildDirectory.dir("generated/l10n/res"))
}

androidComponents {
    onVariants { variant ->
        variant.sources.res?.addGeneratedSourceDirectory(generateL10nResources, GenerateL10nResources::outputDir)
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        freeCompilerArgs.add("-opt-in=androidx.compose.foundation.ExperimentalFoundationApi")
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.06.00")
    implementation(composeBom)

    // Compose Core
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.9.0")

    // Navigation
    implementation("androidx.navigation:navigation-compose:2.7.7")

    // Lifecycle & ViewModel
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.1")
    implementation("androidx.lifecycle:lifecycle-service:2.8.1")

    // Room 数据库
    implementation("androidx.room:room-runtime:2.8.4")
    ksp("androidx.room:room-compiler:2.8.4")

    // DataStore
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    // Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // Retrofit + OkHttp + Gson
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")

    // WorkManager
    implementation("androidx.work:work-runtime-ktx:2.9.0")

    // Jetpack Glance 主屏小组件（今日足迹）
    implementation("androidx.glance:glance-appwidget:1.1.1")

    // Splash Screen API
    implementation("androidx.core:core-splashscreen:1.0.1")

    // Core
    implementation("androidx.core:core-ktx:1.13.1")

    // EXIF metadata (date/GPS) reading from user-picked photos
    implementation("androidx.exifinterface:exifinterface:1.3.7")

    // Gson
    implementation("com.google.code.gson:gson:2.11.0")

    // 腾讯地图与定位 SDK
    // OpenGL ES avoids excluding devices without the optional Vulkan GPU feature.
    implementation("org.maplibre.gl:android-sdk-opengl:13.8.0")
    implementation("com.tencent.map:tencent-map-vector-sdk:5.10.0")
    implementation("com.tencent.map.geolocation:TencentLocationSdk-openplatform:7.6.1.12")

    // Debug tools
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    // Aptabase Analytics
    implementation("com.github.aptabase:aptabase-kotlin:0.0.8")

    // Testing
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
}
