package com.movtery.zalithlauncher.crashlogs

import com.movtery.zalithlauncher.R

enum class CrashCause(val textRes: Int) {
    OUT_OF_MEMORY(R.string.crash_cause_out_of_memory),
    STORAGE_FULL(R.string.crash_cause_storage_full),
    WRONG_JAVA(R.string.crash_cause_wrong_java),
    BAD_JVM_ARGS(R.string.crash_cause_bad_jvm_args),
    DUPLICATE_MODS(R.string.crash_cause_duplicate_mods),
    MOD_DEPENDENCY(R.string.crash_cause_mod_dependency),
    MIXIN(R.string.crash_cause_mixin),
    RENDERER(R.string.crash_cause_renderer),
    NATIVE_LIBRARY(R.string.crash_cause_native_library),
    CORRUPT_FILE(R.string.crash_cause_corrupt_file),
    MISSING_CLASS(R.string.crash_cause_missing_class),
    KILLED(R.string.crash_cause_killed),
    NATIVE_CRASH(R.string.crash_cause_native_crash)
}

/**
 * @param evidence 命中的日志行；仅凭退出信号判断时为 null
 */
data class CrashFinding(val cause: CrashCause, val evidence: String?)

private val RULES = listOf(
    CrashCause.OUT_OF_MEMORY to Regex("""OutOfMemoryError|Could not reserve enough space|insufficient memory"""),
    CrashCause.STORAGE_FULL to Regex("""No space left on device"""),
    CrashCause.WRONG_JAVA to Regex("""UnsupportedClassVersionError|compiled by a more recent version|Unsupported major\.minor"""),
    CrashCause.BAD_JVM_ARGS to Regex("""Unrecognized (VM )?option|Could not create the Java Virtual Machine"""),
    CrashCause.DUPLICATE_MODS to Regex("""DuplicateModsFoundException|[Dd]uplicate mods"""),
    CrashCause.MOD_DEPENDENCY to Regex("""Incompatible mods? (set )?found|ModResolutionException|Mod resolution failed|mandatory dependencies|MissingModsException"""),
    CrashCause.MIXIN to Regex("""MixinApplyError|InvalidMixinException|MixinTransformerError|Mixin apply .*failed"""),
    CrashCause.RENDERER to Regex("""GLFW error|Failed to create (the )?(GLFW )?window|Pixel format not accelerated|VK_ERROR_|No OpenGL context"""),
    CrashCause.NATIVE_LIBRARY to Regex("""UnsatisfiedLinkError"""),
    CrashCause.CORRUPT_FILE to Regex("""ZipException|zip END header not found|invalid LOC header""")
)

//缺类日志在正常运行时也常见，仅在没有其他结论时使用
private val MISSING_CLASS = Regex("""NoClassDefFoundError|ClassNotFoundException|NoSuchMethodError|NoSuchFieldError""")

/**
 * 按日志内容推测游戏崩溃原因
 * @param code 退出码，[isSignal] 为 true 时是信号编号
 */
fun analyzeCrash(lines: List<String>, code: Int, isSignal: Boolean): List<CrashFinding> {
    fun find(cause: CrashCause, regex: Regex) =
        lines.lastOrNull { regex.containsMatchIn(it) }?.let { CrashFinding(cause, it.trim()) }

    val found = RULES.mapNotNull { (cause, regex) -> find(cause, regex) }
    if (found.isNotEmpty()) return found
    if (isSignal) {
        return listOf(CrashFinding(if (code == 9) CrashCause.KILLED else CrashCause.NATIVE_CRASH, null))
    }
    return listOfNotNull(find(CrashCause.MISSING_CLASS, MISSING_CLASS))
}
