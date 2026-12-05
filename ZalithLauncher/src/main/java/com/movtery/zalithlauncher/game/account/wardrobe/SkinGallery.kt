/*
 * Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.game.account.wardrobe

import com.movtery.zalithlauncher.game.account.Account
import com.movtery.zalithlauncher.game.account.AccountsManager
import com.movtery.zalithlauncher.path.PathManager
import com.movtery.zalithlauncher.utils.GSON
import com.movtery.zalithlauncher.utils.network.fetchStringFromUrl
import com.google.gson.JsonObject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

class GallerySkin(val file: File, val bytes: ByteArray, val model: SkinModelType)

/** Skins that can be swiped through on the home screen, stored as "<id>_<wide|slim>.png" */
object SkinGallery {
    //public Java accounts whose skins serve as templates
    private val TEMPLATE_PLAYERS = listOf(
        "Notch", "jeb_", "Dinnerbone", "Grumm", "Searge", "Marc_IRL", "EvilSeph", "Mollstam",
        "Krisjelbring", "TheMogMiner", "MansOlson", "slicedlime", "kingbdogz", "Technoblade",
        "Dream", "Grian", "MumboJumbo", "CaptainSparklez"
    )

    private val dir get() = File(PathManager.DIR_GAME, "skin_gallery")

    fun list(): List<GallerySkin> = dir.listFiles { f -> f.extension == "png" }.orEmpty()
        .sortedBy { it.name }
        .map { file ->
            val model = if (file.nameWithoutExtension.endsWith("_slim")) SkinModelType.ALEX else SkinModelType.STEVE
            GallerySkin(file, file.readBytes(), model)
        }
        .distinctBy { it.bytes.contentHashCode() to it.model }

    private fun fileOf(id: String, model: SkinModelType) =
        File(dir, "${id}_${if (model == SkinModelType.ALEX) "slim" else "wide"}.png")

    private fun has(id: String) =
        fileOf(id, SkinModelType.STEVE).exists() || fileOf(id, SkinModelType.ALEX).exists()

    fun add(bytes: ByteArray, model: SkinModelType) {
        val id = MessageDigest.getInstance("MD5").digest(bytes).joinToString("") { "%02x".format(it) }
        dir.mkdirs()
        fileOf(id, model).takeIf { !it.exists() }?.writeBytes(bytes)
    }

    /** Keeps a copy of the account's own skin, so picking another one never loses it */
    suspend fun backup(account: Account) {
        val file = account.getSkinFile().takeIf { it.exists() } ?: return
        val model = account.skinModelType.takeIf { it != SkinModelType.NONE }
            ?: if (file.isSlimModel()) SkinModelType.ALEX else SkinModelType.STEVE
        add(file.readBytes(), model)
    }

    suspend fun apply(account: Account, skin: GallerySkin) = withContext(NonCancellable + Dispatchers.IO) {
        backup(account)
        account.skinModelType = skin.model
        account.profileId = getLocalUUIDWithSkinModel(account.username, skin.model)
        skin.file.copyTo(account.getSkinFile(), overwrite = true)
        AccountsManager.suspendSaveAccount(account)
        AccountsManager.refreshWardrobe()
    }

    //once per app session, so being offline does not retry on every visit
    private var templatesRequested = false

    /** Downloads the missing template skins from Mojang, [onAdded] runs after each new one */
    suspend fun fetchTemplates(onAdded: () -> Unit) = withContext(Dispatchers.IO) {
        if (templatesRequested) return@withContext
        templatesRequested = true
        try {
            for (name in TEMPLATE_PLAYERS) {
                val id = "tpl_$name"
                if (has(id)) continue
                val temp = File(PathManager.DIR_CACHE, "$id.tmp.png")
                try {
                    val profile = fetchStringFromUrl("https://api.minecraftservices.com/minecraft/profile/lookup/name/$name")
                    val uuid = GSON.fromJson(profile, JsonObject::class.java).get("id").asString
                    var model = SkinModelType.STEVE
                    SkinFileDownloader().download("https://sessionserver.mojang.com", temp, uuid) { model = it }
                    if (validateSkinFile(temp).isValid()) {
                        dir.mkdirs()
                        temp.copyTo(fileOf(id, model), overwrite = true)
                        onAdded()
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    //missing player, no skin or no network: this template is just skipped
                } finally {
                    temp.delete()
                }
            }
        } catch (e: CancellationException) {
            templatesRequested = false //left the screen midway, resume next time
            throw e
        }
    }
}
