package com.example.m3etvlauncher.ui.phone

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue

import android.Manifest
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Settings
import com.example.m3etvlauncher.ui.components.Icon
import androidx.compose.material3.MaterialTheme
import com.example.m3etvlauncher.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.m3etvlauncher.LauncherViewModel
import com.example.m3etvlauncher.core.Calc
import com.example.m3etvlauncher.ui.settings.SETTINGS_INDEX
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class Contact(val id: Long, val lookup: String, val name: String)

fun searchContacts(ctx: Context, q: String, limit: Int = 4): List<Contact> = runCatching {
    if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return emptyList()
    val out = mutableListOf<Contact>()
    ctx.contentResolver.query(
        ContactsContract.Contacts.CONTENT_URI,
        arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.LOOKUP_KEY, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY),
        "${ContactsContract.Contacts.DISPLAY_NAME_PRIMARY} LIKE ?", arrayOf("%$q%"), ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
    )?.use { c -> while (c.moveToNext() && out.size < limit) out += Contact(c.getLong(0), c.getString(1) ?: "", c.getString(2) ?: "") }
    out
}.getOrDefault(emptyList())

data class FoundFile(val uri: Uri, val name: String, val mime: String, val folder: String)

private val MEDIA_PERMS = if (android.os.Build.VERSION.SDK_INT >= 33)
    arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_AUDIO)
else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)

fun canSearchFiles(ctx: Context) = MEDIA_PERMS.any { ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED }

/** Photos, videos, music and downloads whose file name contains [q], newest first. */
fun searchFiles(ctx: Context, q: String, limit: Int = 5): List<FoundFile> = runCatching {
    if (q.length < 2 || !canSearchFiles(ctx)) return emptyList()
    val base = android.provider.MediaStore.Files.getContentUri("external")
    val out = mutableListOf<FoundFile>()
    ctx.contentResolver.query(base, arrayOf("_id", "_display_name", "mime_type", "relative_path"),
        "_display_name LIKE ?", arrayOf("%$q%"), "date_modified DESC")?.use { c ->
        while (c.moveToNext() && out.size < limit) out += FoundFile(android.content.ContentUris.withAppendedId(base, c.getLong(0)),
            c.getString(1) ?: "", c.getString(2) ?: "*/*", c.getString(3)?.trimEnd('/') ?: "")
    }
    out
}.getOrDefault(emptyList())

/** Everything the drawer can find besides apps: a calculation, settings, contacts and a web search. */
@Composable
fun UniversalResults(vm: LauncherViewModel, query: String) {
    val q = query.trim()
    if (q.isEmpty()) return
    val ctx = LocalContext.current
    var granted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    val calc = remember(q) { Calc.eval(q) }
    val conv = remember(q) { com.example.m3etvlauncher.core.Units.convert(q) }
    val settings = remember(q) { SETTINGS_INDEX.filter { com.example.m3etvlauncher.ui.settings.forDevice(true, it) && q.lowercase() in it.first.lowercase() }.distinctBy { it.first }.take(3) }
    var filesOk by remember { mutableStateOf(canSearchFiles(ctx)) }
    val askFiles = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { filesOk = canSearchFiles(ctx) }
    val files by produceState(emptyList<FoundFile>(), q, filesOk) { value = withContext(Dispatchers.IO) { searchFiles(ctx, q) } }
    val contacts by produceState(emptyList<Contact>(), q, granted) { value = withContext(Dispatchers.IO) { searchContacts(ctx, q) } }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).testTag("universal_results")) {
        conv?.let { r -> ResultRow(Icons.Rounded.Calculate, r, "単位の変換", Modifier.testTag("unit_result")) {
            (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager)?.setPrimaryClip(android.content.ClipData.newPlainText("unit", r))
        } }
        calc?.let { r -> ResultRow(Icons.Rounded.Calculate, "= $r", q, Modifier.testTag("calc_result")) {
            (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager)?.setPrimaryClip(android.content.ClipData.newPlainText("calc", r))
            android.widget.Toast.makeText(ctx, com.example.m3etvlauncher.core.tr("$r をコピーしました"), android.widget.Toast.LENGTH_SHORT).show()
        } }
        settings.forEach { (name, where, route) -> ResultRow(Icons.Rounded.Settings, name, where) { vm.go(route) } }
        contacts.forEach { c -> ResultRow(Icons.Rounded.Person, c.name, "連絡先") {
            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.getLookupUri(c.id, c.lookup)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        } }
        files.forEach { f -> ResultRow(Icons.Rounded.Language, f.name, "ファイル・" + f.folder.ifBlank { "端末" }, Modifier.testTag("file_result")) {
            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(f.uri, f.mime).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
                .onFailure { android.widget.Toast.makeText(ctx, com.example.m3etvlauncher.core.tr("開けるアプリがありません"), android.widget.Toast.LENGTH_SHORT).show() }
        } }
        // Titles on the watchlist, then the title search.
        val ui by vm.ui.collectAsStateWithLifecycle()
        ui.prefs.watchlist.filter { q.lowercase() in it.title.lowercase() }.take(3).forEach { w ->
            ResultRow(Icons.Rounded.Language, w.title, "ウォッチリスト") { vm.go(com.example.m3etvlauncher.core.Route.Detail(w.type, w.id)) }
        }
        ResultRow(Icons.Rounded.Language, "「$q」の作品を探す", "映画・ドラマ", Modifier.testTag("title_search")) { vm.go(com.example.m3etvlauncher.core.Route.Search) }
        if (!filesOk) ResultRow(Icons.Rounded.Language, "ファイルも検索する", "写真・動画・音楽の許可が必要です") { askFiles.launch(MEDIA_PERMS) }
        if (!granted) ResultRow(Icons.Rounded.Person, "連絡先も検索する", "許可が必要です") { ask.launch(Manifest.permission.READ_CONTACTS) }
        ResultRow(Icons.Rounded.Language, "「$q」をWebで検索", null, Modifier.testTag("web_search")) {
            val web = Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, q).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { ctx.startActivity(web) }.onFailure {
                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(q))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
        }
    }
}

@Composable
private fun ResultRow(icon: ImageVector, title: String, sub: String?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary); Spacer(Modifier.width(16.dp))
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}
