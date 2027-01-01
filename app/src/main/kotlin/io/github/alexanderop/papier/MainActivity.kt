package io.github.alexanderop.papier

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import io.github.alexanderop.papier.app.elm.CaptureFor
import io.github.alexanderop.papier.app.elm.Feel
import io.github.alexanderop.papier.app.elm.Lenses
import io.github.alexanderop.papier.app.elm.Model
import io.github.alexanderop.papier.app.elm.Msg
import io.github.alexanderop.papier.app.elm.Nav
import io.github.alexanderop.papier.app.elm.Page
import io.github.alexanderop.papier.app.elm.ScanFailure
import io.github.alexanderop.papier.app.elm.Tab
import io.github.alexanderop.papier.app.elm.UiEvent
import io.github.alexanderop.papier.app.elm.handlesBack
import io.github.alexanderop.papier.app.runtime.Papier
import io.github.alexanderop.papier.app.runtime.ReadProblem
import io.github.alexanderop.papier.app.runtime.StorageStatus
import io.github.alexanderop.papier.app.state.StateJson
import io.github.alexanderop.papier.core.ui.Haptic
import io.github.alexanderop.papier.core.ui.Icons
import io.github.alexanderop.papier.core.ui.LocalCovers
import io.github.alexanderop.papier.core.ui.LocalHapticsEnabled
import io.github.alexanderop.papier.core.ui.PapierColors
import io.github.alexanderop.papier.core.ui.PapierTheme
import io.github.alexanderop.papier.core.ui.rememberHaptics
import io.github.alexanderop.papier.feature.find.platform.BarcodeScanner
import io.github.alexanderop.papier.feature.find.platform.PhotoReader
import io.github.alexanderop.papier.feature.reading.platform.SessionNotification
import io.github.alexanderop.papier.feature.shell.ui.PageContent
import io.github.alexanderop.papier.feature.shell.ui.QuickActions
import io.github.alexanderop.papier.feature.shell.ui.SheetHost
import io.github.alexanderop.papier.feature.shell.ui.TabContent
import io.github.alexanderop.papier.feature.stats.ui.recapPicture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val SAVED_NAV = "nav"
private const val SAVED_LENSES = "lenses"

/**
 * The one activity. It turns what Android tells it (intents, start and stop, saved state) into Msgs and draws the
 * model: a tab, or the page over it. Screens get the model and [Papier.dispatch] from [App].
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Papier.begin(applicationContext)
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        // After the process ended the model starts over; what was open comes back from here.
        savedInstanceState?.let { saved ->
            runCatching {
                Msg.Nav.Restore(
                    StateJson.decodeFromString(Nav.serializer(), saved.getString(SAVED_NAV).orEmpty()),
                    StateJson.decodeFromString(Lenses.serializer(), saved.getString(SAVED_LENSES).orEmpty()),
                )
            }.onSuccess(Papier.dispatch)
        }
        if (savedInstanceState == null) opened(intent)
        setContent {
            PapierTheme(Papier.model.state.settings.accent) {
                CompositionLocalProvider(LocalHapticsEnabled provides Papier.model.state.settings.haptics, LocalCovers provides Papier.model.covers) {
                    val status = Papier.storageStatus
                    if (status != StorageStatus.LOADING && status !is StorageStatus.ReadFailed) App(Papier.model, Papier.dispatch)
                    StorageProblem(status)
                }
            }
        }
    }

    private fun opened(intent: Intent) {
        when (intent.action) {
            OPEN_SESSION -> Papier.dispatch(Msg.Nav.Open(Page.SessionPage))
            OPEN_BOOK -> intent.getStringExtra(BOOK)?.let { Papier.dispatch(Msg.Nav.Open(Page.BookPage(it))) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        opened(intent)
    }

    override fun onStart() {
        super.onStart()
        // Notifications may have been allowed or taken away in the system settings meanwhile.
        Papier.dispatch(Msg.App.Foreground(SessionNotification.allowed(this)))
    }

    override fun onStop() {
        Papier.dispatch(Msg.App.Background)
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(SAVED_NAV, StateJson.encodeToString(Nav.serializer(), Papier.model.nav))
        outState.putString(SAVED_LENSES, StateJson.encodeToString(Lenses.serializer(), Papier.model.lenses))
    }

    companion object {
        const val OPEN_SESSION = "io.github.alexanderop.papier.OPEN_SESSION"
        const val OPEN_BOOK = "io.github.alexanderop.papier.OPEN_BOOK"
        const val BOOK = "book"
    }
}

@Composable
private fun StorageProblem(status: StorageStatus) {
    if (status != StorageStatus.WRITE_FAILED && status !is StorageStatus.ReadFailed) return
    val problem = (status as? StorageStatus.ReadFailed)?.reason
    AlertDialog(
        onDismissRequest = {},
        title = { Text(if (problem == null) "Changes not saved" else "Cannot open your library") },
        text = {
            Text(when (problem) {
                null -> "Keep Papier open. Free up storage and retry to save your changes."
                ReadProblem.NEWER_VERSION -> "Update Papier to open this newer library. Your file is untouched."
                ReadProblem.DAMAGED -> "Your library file looks damaged. Papier left the original untouched."
                ReadProblem.STORAGE -> "Your files are still in place. Check your storage and try again."
            })
        },
        confirmButton = { TextButton(onClick = Papier::retryStorage) { Text("Retry") } },
    )
}

private val Tab.icon: ImageVector
    get() = when (this) {
        Tab.TODAY -> Icons.Home
        Tab.LIBRARY -> Icons.Shelves
        Tab.JOURNAL -> Icons.Journal
        Tab.STATS -> Icons.Stats
    }

@Composable
private fun App(model: Model, dispatch: (Msg) -> Unit) {
    UiEvents(dispatch)
    // First of all back handlers, so a page's own (unsaved changes) comes before it.
    var progress by remember { mutableFloatStateOf(0f) }
    PredictiveBackHandler(enabled = handlesBack(model)) { events ->
        try {
            events.collect { progress = it.progress }
            dispatch(Msg.Nav.Back)
        } finally {
            progress = 0f
        }
    }
    Box(Modifier.fillMaxSize().graphicsLayer {
        scaleX = 1f - 0.06f * progress
        scaleY = scaleX
    }) { Content(model, dispatch) }
    SheetHost(model, dispatch)
}

@Composable
private fun Content(model: Model, dispatch: (Msg) -> Unit) {
    val screens = rememberSaveableStateHolder()
    val page = model.nav.page
    val size = LocalWindowInfo.current.containerDpSize
    val scale = LocalDensity.current.fontScale
    val rail = page == null && size.width >= 840.dp && size.height >= (480 * scale).dp
    val stacked = size.width < (380 * scale).dp
    val density = LocalDensity.current
    var snackbarHeight by remember { mutableStateOf(0) }
    val snackbar = Papier.snackbars.host
    // An Undo from the previous page must not cover an editor's last action.
    // The host can wrap at large font sizes; reserve its actual height, not a fixed snackbar height.
    val editClearance = if (page is Page.Edit && snackbar.currentSnackbarData != null)
        maxOf(72.dp, with(density) { snackbarHeight.toDp() }) else 0.dp
    Row(Modifier.fillMaxSize()) {
        if (rail) NavigationRail(containerColor = PapierColors.Card) {
            QuickActions(model, dispatch)
            for (tab in Tab.entries) NavigationRailItem(model.nav.tab == tab, { dispatch(Msg.Nav.Select(tab)) }, { Icon(tab.icon, null) }, label = { Text(tab.label) })
        }
        Scaffold(
            containerColor = PapierColors.Background,
            snackbarHost = {
                val inset = if (page != null || rail) Modifier.navigationBarsPadding() else Modifier
                SnackbarHost(snackbar, Modifier.onSizeChanged { snackbarHeight = it.height }.then(inset))
            },
            bottomBar = { if (page == null && !rail) DestinationBar(model, stacked, dispatch) },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding).padding(bottom = editClearance)) {
                // Each tab and page keeps its scroll position while another one covers it.
                if (page == null) screens.SaveableStateProvider(model.nav.tab.name) { TabContent(model.nav.tab, model, dispatch) }
                else screens.SaveableStateProvider("${model.nav.pages.size}-$page") { PageContent(page, model, "${BuildConfig.VERSION_NAME} (${BuildConfig.COMMIT})", dispatch) }
            }
        }
    }
}

/** The four destinations around Quick actions; two rows instead of smaller letters where the screen is narrow. */
@Composable
private fun DestinationBar(model: Model, stacked: Boolean, dispatch: (Msg) -> Unit) {
    if (stacked) {
        Surface(color = PapierColors.Card) {
            Row(Modifier.fillMaxWidth().navigationBarsPadding(), verticalAlignment = Alignment.CenterVertically) {
                for (pair in Tab.entries.chunked(2)) {
                    if (pair.first() == Tab.JOURNAL) QuickActions(model, dispatch)
                    Column(Modifier.weight(1f)) {
                        for (tab in pair) {
                            val current = model.nav.tab == tab
                            Row(
                                Modifier.fillMaxWidth().selectable(current, role = Role.Tab) { dispatch(Msg.Nav.Select(tab)) }.heightIn(min = 48.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
                            ) {
                                Text(tab.label, style = MaterialTheme.typography.labelLarge, textDecoration = if (current) TextDecoration.Underline else null, color = if (current) PapierColors.Primary else PapierColors.Foreground)
                            }
                        }
                    }
                }
            }
        }
        return
    }
    NavigationBar(containerColor = PapierColors.Card) {
        for (tab in Tab.entries) {
            if (tab == Tab.JOURNAL) QuickActions(model, dispatch, Modifier.weight(1f))
            NavigationBarItem(
                selected = model.nav.tab == tab, onClick = { dispatch(Msg.Nav.Select(tab)) }, icon = { Icon(tab.icon, null) }, label = { Text(tab.label) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = PapierColors.OnPrimary, selectedTextColor = PapierColors.Primary, indicatorColor = PapierColors.Primary,
                    unselectedIconColor = PapierColors.MutedForeground, unselectedTextColor = PapierColors.MutedForeground,
                ),
            )
        }
    }
}

/** Carries out the one-shot events `update` asks for. The answers go back as Msgs. */
@Composable
private fun UiEvents(dispatch: (Msg) -> Unit) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val haptics by rememberUpdatedState(rememberHaptics())
    val scope = rememberCoroutineScope()
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { dispatch(Msg.App.NotificationsAnswered(it)) }
    val capture = rememberCapture(dispatch)
    LaunchedEffect(Unit) {
        Papier.uiEvents.collect { event ->
            when (event) {
                is UiEvent.Haptic -> haptics.perform(event.feel.haptic())
                UiEvent.AskNotifications -> runCatching { notifications.launch(Manifest.permission.POST_NOTIFICATIONS) }
                UiEvent.ScanBarcode -> activity?.let { BarcodeScanner.scan(it, dispatch) } ?: dispatch(Msg.Find.ScanFailed(ScanFailure.UNAVAILABLE))
                is UiEvent.Capture -> activity?.let { capture(it, event.purpose) }
                is UiEvent.ShareText -> share(context, Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, event.text) }, dispatch)
                is UiEvent.SharePicture -> scope.launch {
                    val accent = Papier.model.state.settings.accent
                    val uri = runCatching { withContext(Dispatchers.IO) { savePicture(context, recapPicture(context, event.stats, accent)) } }.getOrNull()
                    if (uri == null) dispatch(Msg.Data.ShareFailed)
                    else share(context, Intent(Intent.ACTION_SEND).apply {
                        type = "image/png"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        clipData = ClipData.newRawUri("Papier", uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }, dispatch)
                }
                is UiEvent.Snackbar -> Unit
            }
        }
    }
}

/**
 * A photo of a cover or a page. Google's document scanner finds the edges, crops and straightens, needs no camera
 * permission and offers the gallery as well. A phone without it gets the photo picker.
 */
@Composable
private fun rememberCapture(dispatch: (Msg) -> Unit): (Activity, CaptureFor) -> Unit {
    val context = LocalContext.current.applicationContext
    // Kept through the scanner: Android may end the app while the camera is open.
    var saved by rememberSaveable { mutableStateOf<String?>(null) }
    fun read(uri: Uri?) {
        val purpose = saved?.let { runCatching { StateJson.decodeFromString(CaptureFor.serializer(), it) }.getOrNull() }
        saved = null
        if (uri != null && purpose != null) PhotoReader.read(context, purpose, uri, dispatch)
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia(), ::read)
    val scanner = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        read(if (result.resultCode == Activity.RESULT_OK) GmsDocumentScanningResult.fromActivityResultIntent(result.data)?.pages?.firstOrNull()?.imageUri else null)
    }
    return { activity, purpose ->
        saved = StateJson.encodeToString(CaptureFor.serializer(), purpose)
        val pick = { runCatching { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }.onFailure { dispatch(Msg.Find.CaptureFailed) } }
        runCatching {
            val options = GmsDocumentScannerOptions.Builder().setPageLimit(1).setGalleryImportAllowed(true)
                .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG).setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_BASE).build()
            GmsDocumentScanning.getClient(options).getStartScanIntent(activity)
                .addOnSuccessListener { sender -> runCatching { scanner.launch(IntentSenderRequest.Builder(sender).build()) }.onFailure { pick() } }
                .addOnFailureListener { pick() }
        }.onFailure { pick() }
    }
}

private fun Feel.haptic(): Haptic = when (this) {
    Feel.TAP -> Haptic.TAP
    Feel.WARNING -> Haptic.WARNING
    Feel.SUCCESS -> Haptic.SUCCESS
    Feel.DONE -> Haptic.DONE
}

private fun share(context: Context, send: Intent, dispatch: (Msg) -> Unit) {
    runCatching { context.startActivity(Intent.createChooser(send, null)) }.onFailure { dispatch(Msg.Data.ShareFailed) }
}

private fun savePicture(context: Context, picture: Bitmap): Uri {
    val file = File(File(context.cacheDir, "shares").apply { mkdirs() }, "papier-recap.png")
    file.outputStream().use { check(picture.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    picture.recycle()
    return FileProvider.getUriForFile(context, "${context.packageName}.files", file)
}
