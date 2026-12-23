package com.ct106.placelog

import android.content.Context
import android.content.res.Resources
import android.text.format.DateFormat
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * 用户可见文案的唯一入口，对应 iOS 以中文原文为键的 `String(localized:)`。
 *
 * 文案来源为 iOS 的 `Localizable.strings`（加上 `src/main/l10n` 中的 Android 补充），
 * 构建时由 `generateL10nResources` 生成原生字符串资源；这里只做资源查找，
 * 因此语言跟随系统 / 应用语言设置，也不在主线程解析文案文件。
 *
 * 带参数的文案使用 iOS 的格式键，例如 `tr("%@ 分钟", minutes)`。
 */
fun tr(key: String, vararg args: Any?): String = L10n.string(key, *args)

object L10n {
    private val ids = ConcurrentHashMap<String, Int>()

    private val resources: Resources get() = PlacelogApp.instance.resources

    fun string(key: String, vararg args: Any?): String = string(resources, key, *args)

    /** 供需要按特定 Context（如小组件、通知所用的配置）取文案的调用方使用。 */
    fun string(context: Context, key: String, vararg args: Any?): String =
        string(context.resources, key, *args)

    private fun string(res: Resources, key: String, vararg args: Any?): String {
        val id = ids.getOrPut(key) {
            res.getIdentifier(resourceName(key), "string", PlacelogApp.instance.packageName)
        }
        val template = if (id != 0) res.getString(id) else fallbackFormat(key)
        if (args.isEmpty()) return template
        return runCatching { String.format(AppLanguage.locale, template, *args) }.getOrDefault(template)
    }

    private val localeResources = ConcurrentHashMap<Locale, Resources>()

    private fun resources(locale: Locale): Resources = localeResources.getOrPut(locale) {
        val config = android.content.res.Configuration(PlacelogApp.instance.resources.configuration)
        config.setLocale(locale)
        PlacelogApp.instance.createConfigurationContext(config).resources
    }

    /** 对应 iOS 读取某个 .lproj：取指定语言文案表中的值；没有该键时返回 null。 */
    fun localized(key: String, locale: Locale): String? {
        val id = ids.getOrPut(key) {
            resources.getIdentifier(resourceName(key), "string", PlacelogApp.instance.packageName)
        }
        if (id == 0) return null
        return resources(locale).getString(id)
    }

    /** 对应 iOS 读取 en.lproj：只在英文文案表中有该键时返回英文值，否则返回 null。 */
    fun english(key: String): String? = localized(key, Locale.ENGLISH)?.takeIf { it != key }

    /** 与构建脚本 `GenerateL10nResources.resourceName` 保持一致。 */
    private fun resourceName(key: String): String {
        val digest = MessageDigest.getInstance("MD5").digest(key.toByteArray(Charsets.UTF_8))
        return "l10n_" + digest.joinToString("") { "%02x".format(it) }.take(16)
    }

    /** 文案表中缺失的键：沿用构建脚本的格式说明符转换，直接显示原文。 */
    private fun fallbackFormat(key: String): String =
        Regex("%(\\d+\\$)?(@|ll[du]|l[du]|[du]|(\\.\\d+)?l?f)").replace(key) { m ->
            val position = m.groupValues[1]
            if (m.groupValues[2].endsWith("f")) "%$position${m.groupValues[3]}f" else "%${position}s"
        }
}

/** 对应 iOS `AppLanguage`：当前 App 语言及与语言相关的展示规则。 */
object AppLanguage {
    private val supported = listOf("zh-Hans", "zh-Hant", "en", "ja", "ko", "fr", "de", "es", "pt")

    /** 当前生效的界面语言，和字符串资源的选择结果一致。 */
    val locale: Locale
        get() = PlacelogApp.instance.resources.configuration.locales[0] ?: Locale.getDefault()

    /** iOS 风格的语言标识：zh-Hans、zh-Hant、en……；不支持的语言回落到开发语言 zh-Hans。 */
    val identifier: String
        get() {
            val current = locale
            if (current.language == "zh") {
                val traditional = current.script == "Hant" ||
                    (current.script.isEmpty() && current.country in setOf("TW", "HK", "MO"))
                return if (traditional) "zh-Hant" else "zh-Hans"
            }
            return supported.firstOrNull { it == current.language } ?: "zh-Hans"
        }

    val isChinese: Boolean get() = identifier.startsWith("zh")

    val displayName: String
        get() {
            val language = Locale.forLanguageTag(identifier)
            // 中文界面只显示“简体中文 / 繁體中文”，避免“中文 (简体中文)”这样的重复。
            val name = if (isChinese) language.getDisplayScript(locale) else language.getDisplayName(locale)
            return name.ifBlank { language.getDisplayName(locale) }.replaceFirstChar { it.titlecase(locale) }
        }

    fun flagEmoji(countryCode: String): String =
        countryCode.uppercase(Locale.ROOT).map { String(Character.toChars(127397 + it.code)) }.joinToString("")

    fun countText(count: Int, unit: String): String =
        if (locale.language in setOf("zh", "ja", "ko")) "$count$unit" else "$count $unit"

    val listSeparator: String get() = if (locale.language in setOf("zh", "ja")) "、" else ", "

    /** 按当前语言生成日期格式，替代写死的 "M月d日" 等中文模式。skeleton 如 "MMMd"、"yMMMdEEEE"。 */
    fun dateFormat(skeleton: String): SimpleDateFormat =
        SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, skeleton), locale)

    /**
     * 预置地点名（家、公司、学校）只在显示时翻译，不改写已保存的名称。
     * 与 iOS `placeLabels` 一致：也识别各语言下已保存的预置标签（及旧版的 "Company"），只认完全一致的名称。
     */
    private val placeLabels: Map<String, String> by lazy {
        val keys = listOf("家", "公司", "学校")
        buildMap {
            for (language in supported) {
                val locale = Locale.forLanguageTag(language)
                keys.forEach { key -> L10n.localized(key, locale)?.let { put(it, key) } }
            }
            put("Company", "公司")
            keys.forEach { put(it, it) }
        }
    }

    fun placeLabel(name: String): String = placeLabels[name]?.let { tr(it) } ?: name

    /** 所有语言下表示“家”的地点名，对应 iOS `homePlaceNames`。 */
    val homePlaceNames: Set<String> by lazy { placeLabels.filterValues { it == "家" }.keys }

    /** 目录城市名：中文界面显示原名，其他语言用英文表中的 trip.city.* 名称（与 iOS buildCityCatalog 一致）。 */
    fun tripCityName(cityName: String): String =
        if (isChinese) cityName else L10n.english("trip.city.$cityName") ?: cityName

    /** 国家 / 地区名按当前语言显示；没有代码时沿用已保存的名称。 */
    fun countryName(countryCode: String, fallback: String): String =
        countryCode.takeIf { it.isNotBlank() }
            ?.let { Locale("", it).getDisplayCountry(locale) }
            ?.takeIf { it.isNotBlank() && !it.equals(countryCode, ignoreCase = true) }
            ?: fallback

    /** 城市与国家的组合标签，分隔符随语言变化。 */
    fun cityLabel(cityName: String, countryCode: String, countryName: String): String {
        val country = countryName(countryCode, countryName)
        val city = tripCityName(cityName)
        return if (country.isBlank()) city else city + (if (isChinese) "，" else ", ") + country
    }

    fun destinationList(names: List<String>): String =
        if (isChinese) names.joinToString("") else when (names.size) {
            0 -> ""
            1 -> names[0]
            else -> names.dropLast(1).joinToString(", ") + " & " + names.last()
        }

    /** 带语言后缀的缓存键，避免切换语言后读到另一种语言生成的 AI 内容。 */
    fun cacheKey(key: String): String = "$key.$identifier"

    /** 追加到 AI 请求中的语言指令，与 iOS `messagesForCurrentLanguage` 一致。 */
    val aiLanguageInstruction: String
        get() {
            val language = Locale.forLanguageTag(identifier).getDisplayName(Locale.ENGLISH)
            return "Write all user-facing output in $language ($identifier), including titles, summaries, notes, suggestions and JSON text values. " +
                "Follow this language even when the examples, user input or previous messages use another language. " +
                "When referring to this app, use the name “${tr("Placelog")}”. Keep proper names recognizable. " +
                "Preserve JSON keys, IDs, enum codes, Markdown delimiters and required date/time formats exactly."
        }
}
