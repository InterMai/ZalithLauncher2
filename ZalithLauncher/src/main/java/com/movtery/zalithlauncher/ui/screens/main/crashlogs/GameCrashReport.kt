package com.movtery.zalithlauncher.ui.screens.main.crashlogs

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.crashlogs.CrashFinding
import com.movtery.zalithlauncher.crashlogs.analyzeCrash
import com.movtery.zalithlauncher.ui.screens.game.elements.log_parser.LogHighlighter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private const val ANALYZED_LINES = 3000
private const val SHOWN_LINES = 300
private const val MAX_LINE_LENGTH = 1000

private class CrashReport(
    val findings: List<CrashFinding>,
    val log: AnnotatedString,
    val shownLines: Int
)

private fun readReport(file: File, code: Int, isSignal: Boolean): CrashReport {
    val tail = ArrayDeque<String>()
    file.useLines { lines ->
        lines.forEach { line ->
            tail.addLast(line.take(MAX_LINE_LENGTH))
            if (tail.size > ANALYZED_LINES) tail.removeFirst()
        }
    }
    val shown = tail.takeLast(SHOWN_LINES)
    val highlighter = LogHighlighter()
    return CrashReport(
        findings = analyzeCrash(tail, code, isSignal),
        log = buildAnnotatedString {
            shown.forEachIndexed { index, line ->
                if (index > 0) append('\n')
                append(highlighter.highlight(line))
            }
        },
        shownLines = shown.size
    )
}

/**
 * 游戏崩溃时展示推测原因与着色后的日志末尾，读取失败时不显示任何内容
 */
@Composable
fun GameCrashReport(logFile: File, code: Int, isSignal: Boolean) {
    val report by produceState<CrashReport?>(initialValue = null, logFile) {
        value = withContext(Dispatchers.IO) {
            runCatching { readReport(logFile, code, isSignal) }.getOrNull()
        }
    }
    val current = report ?: return

    Text(
        text = stringResource(R.string.crash_cause_title),
        style = MaterialTheme.typography.titleMedium,
        color = Color(0xFFF2C55C)
    )
    if (current.findings.isEmpty()) {
        Text(
            text = stringResource(R.string.crash_cause_unknown),
            style = MaterialTheme.typography.bodyMedium
        )
    }
    current.findings.forEach { finding ->
        Text(
            text = stringResource(finding.cause.textRes),
            style = MaterialTheme.typography.bodyMedium
        )
        finding.evidence?.let { line ->
            Text(
                text = line,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = Color(0xFFFF6B6B)
            )
        }
    }

    Text(
        text = stringResource(R.string.crash_log_title, current.shownLines),
        style = MaterialTheme.typography.titleMedium
    )
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = Color(0xFF151515),
        contentColor = Color.White
    ) {
        SelectionContainer {
            Text(
                modifier = Modifier.padding(all = 12.dp),
                text = current.log,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace
            )
        }
    }
}
