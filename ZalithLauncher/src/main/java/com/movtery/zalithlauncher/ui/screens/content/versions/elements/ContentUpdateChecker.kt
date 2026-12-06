package com.movtery.zalithlauncher.ui.screens.content.versions.elements

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.game.download.addon.platform.PlatformVersion
import com.movtery.zalithlauncher.game.download.addon.platform.getVersionByLocalFile
import com.movtery.zalithlauncher.game.download.addon.platform.mcim.mapMCIMMirrorUrls
import com.movtery.zalithlauncher.utils.network.downloadFileFromSources
import org.apache.commons.io.FileUtils
import com.movtery.zalithlauncher.game.download.addon.platform.getVersions
import com.movtery.zalithlauncher.ui.components.IconButton
import com.movtery.zalithlauncher.utils.file.calculateFileSha1
import com.movtery.zalithlauncher.utils.logging.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File

private const val TAG = "ContentUpdateChecker"

/**
 * Detects newer versions for plain content files (resource packs, shader packs): match the file by sha1
 * on Modrinth/CurseForge, then look for a version of the same project that is newer and supports [minecraft].
 * Detection only; it does not download anything.
 */
class ContentUpdateChecker {
    private val updates = mutableStateMapOf<String, Boolean>()
    private val candidates = java.util.concurrent.ConcurrentHashMap<String, PlatformVersion>()

    var checking by mutableStateOf(false)
        private set

    var updating by mutableStateOf(false)
        private set

    /** number of files with an update, null until a check has finished */
    var count by mutableStateOf<Int?>(null)
        private set

    fun hasUpdate(file: File): Boolean = updates[file.absolutePath] == true

    fun check(scope: CoroutineScope, files: List<File>, minecraft: String) {
        if (checking) return
        scope.launch {
            checking = true
            try {
                val gate = Semaphore(5)
                files.map { file ->
                    async(Dispatchers.IO) {
                        gate.withPermit {
                            val newer = findNewerVersion(file, minecraft)
                            if (newer != null) candidates[file.absolutePath] = newer else candidates.remove(file.absolutePath)
                            updates[file.absolutePath] = newer != null
                        }
                    }
                }.forEach { it.await() }
                count = files.count { hasUpdate(it) }
            } catch (_: CancellationException) {
            } finally {
                checking = false
            }
        }
    }

    /** Download the newest version of every flagged file, then replace the old file. [onDone] runs afterwards (refresh the list). */
    fun updateAll(scope: CoroutineScope, files: List<File>, onDone: () -> Unit) {
        if (checking || updating) return
        scope.launch {
            updating = true
            try {
                files.filter { hasUpdate(it) }.forEach { file ->
                    val version = candidates[file.absolutePath] ?: return@forEach
                    val ok = runCatching {
                        withContext(Dispatchers.IO) {
                            version.initFile(version.platformProjectId())
                            val dir = file.parentFile ?: return@withContext
                            val tmp = File(dir, "${version.platformFileName()}.zl-update")
                            downloadFileFromSources(
                                urls = version.platformDownloadUrl().mapMCIMMirrorUrls(),
                                outputFile = tmp,
                                sha1 = version.platformSha1()
                            )
                            //the old file goes only after the new one is complete and verified
                            FileUtils.deleteQuietly(file)
                            tmp.copyTo(File(dir, version.platformFileName()), overwrite = true)
                            tmp.delete()
                        }
                    }.onFailure {
                        if (it is CancellationException) throw it
                        Logger.warning(TAG, "Failed to update ${file.name}", it)
                    }.isSuccess
                    if (ok) {
                        updates.remove(file.absolutePath)
                        candidates.remove(file.absolutePath)
                    }
                }
                count = files.count { hasUpdate(it) }
            } catch (_: CancellationException) {
            } finally {
                updating = false
                onDone()
            }
        }
    }
}

private suspend fun findNewerVersion(file: File, minecraft: String): PlatformVersion? = withContext(Dispatchers.IO) {
    runCatching {
        val current = getVersionByLocalFile(file, calculateFileSha1(file)) ?: return@runCatching null
        val versions = getVersions(current.platformProjectId(), current.platform())
        val published = versions.firstOrNull { it.platformId() == current.platformId() }
            ?.platformDatePublished() ?: current.platformDatePublished()
        versions
            .filter { minecraft in it.platformGameVersion() && it.platformDatePublished() > published }
            .maxByOrNull { it.platformDatePublished() }
    }.onFailure {
        if (it is CancellationException) throw it
        Logger.warning(TAG, "Failed to check updates for ${file.name}", it)
    }.getOrNull()
}

/** Toolbar button: runs the check, spins while checking, shows how many updates were found */
@Composable
fun UpdateCheckButton(
    checker: ContentUpdateChecker,
    enabled: Boolean,
    onClick: () -> Unit,
    onUpdateAll: () -> Unit
) {
    val found = checker.count ?: 0
    IconButton(
        onClick = onClick,
        enabled = enabled && !checker.checking && !checker.updating
    ) {
        if (checker.checking) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        } else {
            Icon(
                painter = painterResource(R.drawable.ic_update),
                tint = if (found > 0) MaterialTheme.colorScheme.tertiary else LocalContentColor.current,
                contentDescription = stringResource(R.string.mods_check_updates)
            )
        }
    }
    if (found > 0 && !checker.checking) {
        Text(
            text = "$found",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.tertiary
        )
        //one tap: download every newer version and replace the old files
        IconButton(
            onClick = onUpdateAll,
            enabled = enabled && !checker.updating
        ) {
            if (checker.updating) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_download_2_filled),
                    tint = MaterialTheme.colorScheme.tertiary,
                    contentDescription = stringResource(R.string.content_update_all)
                )
            }
        }
    }
}

/** Small icon placed right next to a content name */
@Composable
fun UpdateAvailableIcon(modifier: Modifier = Modifier) {
    Icon(
        modifier = modifier
            .padding(start = 6.dp)
            .size(18.dp),
        painter = painterResource(R.drawable.ic_update),
        tint = MaterialTheme.colorScheme.tertiary,
        contentDescription = stringResource(R.string.mods_update_available)
    )
}
