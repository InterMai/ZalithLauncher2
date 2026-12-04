package com.movtery.zalithlauncher.crashlogs

import org.junit.Assert.assertEquals
import org.junit.Test

class CrashAnalyzerTest {
    private fun causes(vararg lines: String, code: Int = 1, isSignal: Boolean = false) =
        analyzeCrash(lines.toList(), code, isSignal).map { it.cause }

    @Test
    fun recognisesCauses() {
        assertEquals(listOf(CrashCause.OUT_OF_MEMORY), causes("java.lang.OutOfMemoryError: Java heap space"))
        assertEquals(listOf(CrashCause.WRONG_JAVA), causes("java.lang.UnsupportedClassVersionError: a/B"))
        assertEquals(listOf(CrashCause.MOD_DEPENDENCY), causes("Incompatible mods found!"))
    }

    @Test
    fun missingClassIsOnlyAFallback() {
        val noise = "java.lang.ClassNotFoundException: x.Y"
        assertEquals(listOf(CrashCause.MISSING_CLASS), causes(noise))
        assertEquals(listOf(CrashCause.OUT_OF_MEMORY), causes(noise, "java.lang.OutOfMemoryError"))
    }

    @Test
    fun signalsAndUnknown() {
        assertEquals(listOf(CrashCause.KILLED), causes(code = 9, isSignal = true))
        assertEquals(listOf(CrashCause.NATIVE_CRASH), causes(code = 11, isSignal = true))
        assertEquals(emptyList<CrashCause>(), causes("[main/INFO]: hello"))
    }
}
