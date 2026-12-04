/*
 * Cape list source and thumbnail crop adapted from ZalithLauncher2Plus
 * (https://github.com/Star1xr/ZalithLauncher2Plus), GPL-3.0
 */

package com.movtery.zalithlauncher.ui.screens.content.elements

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.CircularProgressIndicator
import com.movtery.zalithlauncher.ui.components.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.path.IMAGE_LOADER_CLIENT
import com.movtery.zalithlauncher.path.GLOBAL_JSON
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.ui.components.AppDialog
import com.movtery.zalithlauncher.ui.theme.cardColor
import com.movtery.zalithlauncher.ui.theme.onCardColor
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.File
import java.security.MessageDigest

private const val OFFICIAL_CAPES_URL = "https://api.minecraftcapes.net/api/gallery/officialcapes"

@Serializable
private data class GalleryCape(
    val name: String = "",
    val alias: String = "",
    val texture: String? = null
)

@Serializable
private data class GalleryCapes(val data: List<GalleryCape> = emptyList())

/** 下载披风贴图（仅 HTTPS），按链接缓存 */
private suspend fun cachedCape(url: String): File = withContext(Dispatchers.IO) {
    require(url.startsWith("https://")) { "Insecure cape url: $url" }
    val name = MessageDigest.getInstance("SHA-256").digest(url.toByteArray())
        .joinToString("") { "%02x".format(it) }
    val file = File(PathManager.DIR_IMAGE_CACHE, "cape_$name.png")
    //只缓存有效的披风贴图，错误页面不落盘；已缓存的坏文件重新下载
    if (!file.exists() || capeScale(file.readBytes()) == null) {
        val response = IMAGE_LOADER_CLIENT.get(url)
        require(response.status.isSuccess()) { "Cape download failed: ${response.status}" }
        val bytes: ByteArray = response.body()
        require(capeScale(bytes) != null) { "Not a cape texture: $url" }
        file.parentFile?.mkdirs()
        file.writeBytes(bytes)
    }
    file
}

/** 官方披风列表，点击即选中；也可以改为选择本地文件 */
@Composable
fun CapeGalleryDialog(
    onSelected: (File, name: String) -> Unit,
    onPickFile: () -> Unit,
    onDismissRequest: () -> Unit
) {
    val capes by produceState<Result<List<GalleryCape>>?>(null) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val text = IMAGE_LOADER_CLIENT.get(OFFICIAL_CAPES_URL).bodyAsText()
                GLOBAL_JSON.decodeFromString<GalleryCapes>(text).data
                    .map { it.copy(texture = it.texture?.replaceFirst("http://", "https://")) }
                    .filter { it.texture?.startsWith("https://") == true }
            }
        }
    }
    val scope = rememberCoroutineScope()
    var failed by remember { mutableStateOf(false) }

    AppDialog(onDismissRequest = onDismissRequest) {
        Surface(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth()
                .fillMaxHeight(0.9f),
            shape = MaterialTheme.shapes.extraLarge,
            color = cardColor(false),
            contentColor = onCardColor()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.account_change_cape_select_cape),
                    style = MaterialTheme.typography.titleLarge
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    val result = capes
                    val list = result?.getOrNull()
                    when {
                        result == null -> CircularProgressIndicator()
                        list.isNullOrEmpty() -> Text(stringResource(R.string.account_change_cape_fetch_all_failed))
                        else -> LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 96.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(list) { cape ->
                                CapeCell(cape) {
                                    scope.launch {
                                        runCatching { cachedCape(cape.texture!!) }
                                            .onSuccess { onSelected(it, cape.alias.ifBlank { cape.name }) }
                                            .onFailure { failed = true }
                                    }
                                }
                            }
                        }
                    }
                }

                if (failed) {
                    Text(
                        text = stringResource(R.string.account_change_cape_fetch_all_failed),
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FilledTonalButton(modifier = Modifier.weight(1f), onClick = onPickFile) {
                        Text(stringResource(R.string.account_change_cape_from_file))
                    }
                    FilledTonalButton(modifier = Modifier.weight(1f), onClick = onDismissRequest) {
                        Text(stringResource(R.string.generic_cancel))
                    }
                }
            }
        }
    }
}

@Composable
private fun CapeCell(cape: GalleryCape, onClick: () -> Unit) {
    //裁出披风背面 (10x16)
    val preview by produceState<Bitmap?>(null, cape.texture) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val bytes = cachedCape(cape.texture!!).readBytes()
                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                val scale = capeScale(bytes)!!
                Bitmap.createBitmap(bitmap, scale, scale, 10 * scale, 16 * scale)
            }.getOrNull()
        }
    }
    val name = cape.alias.ifBlank { cape.name }

    Column(
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(modifier = Modifier.height(96.dp), contentAlignment = Alignment.Center) {
            preview?.let {
                Image(
                    //只给高度时宽度会停在贴图原始的几个像素
                    modifier = Modifier.fillMaxHeight().aspectRatio(10f / 16f),
                    bitmap = it.asImageBitmap(),
                    contentDescription = name,
                    filterQuality = FilterQuality.None
                )
            } ?: CircularProgressIndicator()
        }
        Text(text = name, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
    }
}
