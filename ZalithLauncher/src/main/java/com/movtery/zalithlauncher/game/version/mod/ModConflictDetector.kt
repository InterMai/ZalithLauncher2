package com.movtery.zalithlauncher.game.version.mod

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.movtery.zalithlauncher.game.addons.modloader.ModLoader
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.util.zip.ZipFile

private const val TAG = "ModConflictDetector"

/** One detected problem; [mod] is the mod that would be the cause (or victim) of the failed launch */
sealed interface ModIssue {
    val mod: LocalMod

    /** a required mod is not installed */
    data class MissingDependency(override val mod: LocalMod, val dependency: String) : ModIssue
    /** a required mod is installed, but in a version outside the accepted range */
    data class WrongDependencyVersion(
        override val mod: LocalMod, val dependency: String, val required: String, val installed: String
    ) : ModIssue
    /** the mod declares itself incompatible with another installed mod */
    data class Breaks(override val mod: LocalMod, val other: String) : ModIssue
    /** two enabled files provide the same mod id */
    data class Duplicate(override val mod: LocalMod, val id: String) : ModIssue
    /** built for another Minecraft version */
    data class WrongMinecraft(override val mod: LocalMod, val required: String) : ModIssue
    /** built for another mod loader */
    data class WrongLoader(override val mod: LocalMod, val modLoader: String, val gameLoader: String) : ModIssue
}

/**
 * Static compatibility check of the enabled mods: reads only the metadata inside the jars,
 * never loads the game. Version ranges that cannot be understood are treated as satisfied, so a
 * reported problem is one the metadata clearly states (shortcut: no full semver / Maven range grammar).
 */
object ModConflictDetector {
    private class Dep(val id: String, val ranges: List<String>)

    private class Info(
        val mod: LocalMod,
        val ids: MutableSet<String>,
        val version: String?,
        val depends: List<Dep>,
        val breaks: List<Dep>
    )

    //ids that the game or loader itself provides
    private val BUILTIN = setOf(
        "minecraft", "java", "fabricloader", "fabric-loader", "fabric_loader", "quilt_loader", "quilt_base",
        "forge", "neoforge", "fml", "javafml", "lowcodefml", "mclanguage", "fmlcore"
    )

    suspend fun detect(mods: List<LocalMod>, minecraft: String, gameLoader: ModLoader): List<ModIssue> =
        withContext(Dispatchers.IO) {
            val enabled = mods.filter { !it.notMod && !it.file.isDisabled() && it.file.isFile }
            val infos = enabled.map { read(it) }
            val issues = mutableListOf<ModIssue>()

            //id -> installed version
            val versions = HashMap<String, String?>()
            infos.forEach { info -> info.ids.forEach { id -> versions.putIfAbsent(id, info.version) } }
            versions["minecraft"] = minecraft

            //duplicates: the same own id in two files
            enabled.groupBy { it.id }.filter { (id, list) -> id.isNotBlank() && list.size > 1 }
                .forEach { (id, list) -> list.forEach { issues += ModIssue.Duplicate(it, id) } }

            infos.forEach { info ->
                val mod = info.mod
                val modLoader = mod.loader
                val wrongLoader = when (gameLoader) {
                    ModLoader.FABRIC, ModLoader.LEGACY_FABRIC, ModLoader.BABRIC, ModLoader.QUILT ->
                        modLoader == ModLoader.FORGE || modLoader == ModLoader.NEOFORGE
                    ModLoader.FORGE, ModLoader.NEOFORGE ->
                        modLoader == ModLoader.FABRIC || modLoader == ModLoader.QUILT
                    else -> false
                }
                if (wrongLoader) {
                    issues += ModIssue.WrongLoader(mod, modLoader.displayName, gameLoader.displayName)
                    return@forEach //its dependencies are meaningless on this loader
                }

                info.depends.forEach { dep ->
                    if (dep.id in BUILTIN && dep.id != "minecraft") return@forEach
                    if (!versions.containsKey(dep.id)) {
                        issues += ModIssue.MissingDependency(mod, dep.id)
                        return@forEach
                    }
                    val installed = versions[dep.id] ?: return@forEach
                    if (dep.ranges.isEmpty()) return@forEach
                    val ok = dep.ranges.any { satisfies(installed, it) != false }
                    if (!ok) {
                        if (dep.id == "minecraft") issues += ModIssue.WrongMinecraft(mod, dep.ranges.joinToString(" | "))
                        else issues += ModIssue.WrongDependencyVersion(mod, dep.id, dep.ranges.joinToString(" | "), installed)
                    }
                }

                info.breaks.forEach { b ->
                    if (!versions.containsKey(b.id)) return@forEach
                    val installed = versions[b.id]
                    val hit = b.ranges.isEmpty() || (installed != null && b.ranges.any { satisfies(installed, it) == true })
                    if (hit) issues += ModIssue.Breaks(mod, b.id)
                }
            }
            issues
        }

    // ---- reading -------------------------------------------------------------------------------

    private fun read(mod: LocalMod): Info {
        val ids = linkedSetOf<String>()
        if (mod.id.isNotBlank()) ids += mod.id
        var version: String? = mod.version
        val depends = mutableListOf<Dep>()
        val breaks = mutableListOf<Dep>()
        runCatching {
            ZipFile(mod.file).use { zip ->
                //Fabric
                zip.getEntry("fabric.mod.json")?.let { entry ->
                    val json = zip.getInputStream(entry).use { parseJson(it) } ?: return@let
                    json.str("id")?.let { ids += it }
                    json.str("version")?.let { version = it }
                    json.arr("provides")?.forEach { it.asStringOrNull()?.let { id -> ids += id } }
                    json.obj("depends")?.let { depends += it.fabricDeps() }
                    json.obj("breaks")?.let { breaks += it.fabricDeps() }
                }
                //Quilt
                zip.getEntry("quilt.mod.json")?.let { entry ->
                    val json = zip.getInputStream(entry).use { parseJson(it) }?.obj("quilt_loader") ?: return@let
                    json.str("id")?.let { ids += it }
                    json.str("version")?.let { version = it }
                    json.arr("provides")?.forEach { el ->
                        (el.asStringOrNull() ?: (el as? JsonObject)?.str("id"))?.let { ids += it }
                    }
                    json.arr("depends")?.forEach { el -> quiltDep(el, requireNotOptional = true)?.let { depends += it } }
                    json.arr("breaks")?.forEach { el -> quiltDep(el, requireNotOptional = false)?.let { breaks += it } }
                }
                //Forge / NeoForge
                listOf("META-INF/mods.toml", "META-INF/neoforge.mods.toml").forEach { path ->
                    zip.getEntry(path)?.let { entry ->
                        val text = zip.getInputStream(entry).use { it.readBytes().toString(Charsets.UTF_8) }
                        parseToml(text, ids, depends, defaultMandatory = path.contains("neoforge"))
                    }
                }
                //bundled (jar-in-jar) mods also provide ids
                zip.entries().asSequence()
                    .filter { !it.isDirectory && it.name.endsWith(".jar") &&
                            (it.name.startsWith("META-INF/jars/") || it.name.startsWith("META-INF/jarjar/")) }
                    .forEach { nested ->
                        runCatching { readNestedIds(zip.getInputStream(nested), ids) }
                    }
            }
        }.onFailure { Logger.warning(TAG, "Failed to read metadata of ${mod.file.name}", it) }
        return Info(mod, ids, version, depends, breaks)
    }

    private fun readNestedIds(stream: InputStream, ids: MutableSet<String>) {
        java.util.zip.ZipInputStream(stream).use { zin ->
            while (true) {
                val e = zin.nextEntry ?: break
                when (e.name) {
                    "fabric.mod.json" -> parseJson(zin.readBytes().inputStream())?.let { json ->
                        json.str("id")?.let { ids += it }
                        json.arr("provides")?.forEach { it.asStringOrNull()?.let { id -> ids += id } }
                    }
                    "quilt.mod.json" -> parseJson(zin.readBytes().inputStream())?.obj("quilt_loader")?.let { json ->
                        json.str("id")?.let { ids += it }
                    }
                    "META-INF/mods.toml", "META-INF/neoforge.mods.toml" ->
                        parseToml(zin.readBytes().toString(Charsets.UTF_8), ids, mutableListOf(), false)
                }
            }
        }
    }

    private fun parseJson(stream: InputStream): JsonObject? =
        runCatching { JsonParser.parseReader(stream.reader()).asJsonObject }.getOrNull()

    private fun JsonObject.str(key: String): String? = get(key)?.asStringOrNull()
    private fun JsonObject.obj(key: String): JsonObject? = get(key)?.takeIf { it.isJsonObject }?.asJsonObject
    private fun JsonObject.arr(key: String): JsonArray? = get(key)?.takeIf { it.isJsonArray }?.asJsonArray
    private fun JsonElement.asStringOrNull(): String? =
        takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString

    private fun JsonObject.fabricDeps(): List<Dep> = entrySet().map { (id, value) ->
        Dep(id, value.ranges())
    }

    private fun JsonElement.ranges(): List<String> = when {
        isJsonArray -> asJsonArray.mapNotNull { it.asStringOrNull() }
        else -> listOfNotNull(asStringOrNull())
    }.filter { it != "*" && it.isNotBlank() }

    private fun quiltDep(el: JsonElement, requireNotOptional: Boolean): Dep? {
        el.asStringOrNull()?.let { return Dep(it, emptyList()) }
        val obj = el as? JsonObject ?: return null
        if (requireNotOptional && obj.get("optional")?.takeIf { it.isJsonPrimitive }?.asBoolean == true) return null
        val id = obj.str("id") ?: return null
        return Dep(id, obj.get("versions")?.ranges() ?: emptyList())
    }

    /** minimal TOML reading: own `modId`s and the mandatory `[[dependencies.*]]` entries */
    private fun parseToml(
        text: String,
        ids: MutableSet<String>,
        depends: MutableList<Dep>,
        defaultMandatory: Boolean
    ) {
        var section = ""
        var depId: String? = null
        var mandatory = false
        var typeSeen = false
        var range: String? = null
        fun flush() {
            val id = depId
            //NeoForge: a dependency without `type` is required
            if (section.startsWith("dependencies") && id != null && (mandatory || (defaultMandatory && !typeSeen))) {
                depends += Dep(id, listOfNotNull(range?.takeIf { it.isNotBlank() && it != "*" }))
            }
            depId = null; mandatory = false; typeSeen = false; range = null
        }
        val kv = Regex("""^\s*([A-Za-z_]+)\s*=\s*(.+?)\s*$""")
        text.lineSequence().forEach { raw ->
            val line = raw.substringBefore('#').trim()
            if (line.startsWith("[")) {
                flush()
                section = line.trim('[', ']', ' ')
                return@forEach
            }
            val m = kv.matchEntire(line) ?: return@forEach
            val key = m.groupValues[1]
            val value = m.groupValues[2].trim().trim('"', '\'')
            when {
                section == "mods" && key == "modId" -> ids += value
                section.startsWith("dependencies") -> when (key) {
                    "modId" -> depId = value
                    "mandatory" -> mandatory = value == "true"
                    "type" -> { typeSeen = true; mandatory = value == "required" }
                    "versionRange" -> range = value
                }
            }
        }
        flush()
    }

    // ---- version predicates --------------------------------------------------------------------

    private fun parseVersion(v: String): List<Int> =
        v.substringBefore('-').substringBefore('+').split('.').map { seg -> seg.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }

    private fun cmp(a: List<Int>, b: List<Int>): Int {
        for (i in 0 until maxOf(a.size, b.size)) {
            val d = a.getOrElse(i) { 0 }.compareTo(b.getOrElse(i) { 0 })
            if (d != 0) return d
        }
        return 0
    }

    /** true / false when the predicate is understood, null when it is not */
    internal fun satisfies(installed: String, predicate: String): Boolean? {
        val p = predicate.trim()
        if (p.isEmpty() || p == "*") return true
        //Maven style: [1.0,2.0) (1.0,) [1.0]
        if (p.startsWith("[") || p.startsWith("(")) {
            val lowInc = p.startsWith("[")
            val highInc = p.endsWith("]")
            val body = p.substring(1, p.length - 1)
            val v = parseVersion(installed)
            if (!body.contains(',')) return cmp(v, parseVersion(body)) == 0
            val (lo, hi) = body.split(',', limit = 2).map { it.trim() }
            if (lo.isNotEmpty()) { val c = cmp(v, parseVersion(lo)); if (c < 0 || (c == 0 && !lowInc)) return false }
            if (hi.isNotEmpty()) { val c = cmp(v, parseVersion(hi)); if (c > 0 || (c == 0 && !highInc)) return false }
            return true
        }
        //space separated parts are ANDed
        val v = parseVersion(installed)
        var result = true
        for (part in p.split(Regex("\\s+"))) {
            val r = singlePart(v, part) ?: return null
            if (!r) result = false
        }
        return result
    }

    private fun singlePart(v: List<Int>, part: String): Boolean? {
        val m = Regex("""^(>=|<=|>|<|=|~|\^)?\s*([0-9][0-9A-Za-z.\-+*]*)$""").matchEntire(part) ?: return null
        val op = m.groupValues[1]
        val raw = m.groupValues[2]
        if (raw.contains('x') || raw.contains('*')) {
            //1.20.x / 1.20.*: compare only the leading numeric segments
            val prefix = raw.split('.').takeWhile { it != "x" && it != "*" }.map { it.toIntOrNull() ?: return null }
            return prefix.indices.all { v.getOrElse(it) { 0 } == prefix[it] }
        }
        val t = parseVersion(raw)
        return when (op) {
            ">=" -> cmp(v, t) >= 0
            "<=" -> cmp(v, t) <= 0
            ">" -> cmp(v, t) > 0
            "<" -> cmp(v, t) < 0
            "~" -> cmp(v, t) >= 0 && cmp(v, upper(t, 1)) < 0
            "^" -> cmp(v, t) >= 0 && cmp(v, upper(t, 0)) < 0
            else -> cmp(v, t) == 0
        }
    }

    /** exclusive upper bound: bump segment [index] (0 = major, 1 = minor) and zero the rest */
    private fun upper(t: List<Int>, index: Int): List<Int> =
        List(index + 1) { i -> if (i == index) t.getOrElse(i) { 0 } + 1 else t.getOrElse(i) { 0 } }
}
