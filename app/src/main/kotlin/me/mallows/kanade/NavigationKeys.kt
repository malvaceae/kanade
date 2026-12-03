package me.mallows.kanade

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable data object Library : NavKey

/** [kind] は `GroupKind` の名前 */
@Serializable data class GroupDetail(val kind: String, val key: String?, val title: String) : NavKey

/** [name] が `null` なら不明なアーティスト */
@Serializable data class ArtistDetail(val name: String?, val title: String) : NavKey

@Serializable data class PlaylistDetail(val id: Long) : NavKey

/** [name] は `LibraryTab` の名前 */
@Serializable data class Category(val name: String) : NavKey

@Serializable data object About : NavKey

@Serializable data object PrivacyPolicy : NavKey

@Serializable data object Licenses : NavKey

/** [license] は `License` の名前 */
@Serializable data class LicenseText(val license: String) : NavKey

@Serializable data object ScanFolders : NavKey

@Serializable data object Search : NavKey

@Serializable data object Equalizer : NavKey

@Serializable data object Queue : NavKey

@Serializable data object Player : NavKey
