package app.exitplan.mobile.ui.components

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.view.MotionEvent
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import app.exitplan.mobile.ui.theme.ExitPlanColors

private val BrowserActionWidth = 48.dp

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun InAppBrowser(url: String, onDismiss: () -> Unit) {
    val initialUrl = remember(url) { Uri.parse(url) }
    if (!initialUrl.isWebPage()) return

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var currentUrl by remember(url) { mutableStateOf(initialUrl) }
    var webView by remember(url) { mutableStateOf<WebView?>(null) }
    var loadingProgress by remember(url) { mutableIntStateOf(0) }
    var loadFailed by remember(url) { mutableStateOf(false) }
    var rendererGone by remember(url) { mutableStateOf(false) }
    var canGoBack by remember(url) { mutableStateOf(false) }
    val pageColor = ExitPlanColors.Background.toArgb()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ExitPlanColors.Surface,
        contentColor = ExitPlanColors.TextPrimary,
        dragHandle = {
            Box(
                Modifier.padding(top = 7.dp, bottom = 3.dp)
                    .size(width = 28.dp, height = 3.dp)
                    .background(ExitPlanColors.TextMuted, CircleShape),
            )
        },
    ) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(0.92f).navigationBarsPadding()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val showBackAction = canGoBack && !rendererGone
                BrowserAction(LineIcon.Close, "Close browser", onDismiss)
                if (showBackAction) {
                    Spacer(Modifier.width(BrowserActionWidth))
                }
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Glyph(LineIcon.Shield, ExitPlanColors.TextSecondary, Modifier.size(14.dp))
                    Text(
                        text = currentUrl.host.orEmpty(),
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (showBackAction) {
                    BrowserAction(LineIcon.ArrowLeft, "Go back") { webView?.goBack() }
                }
                BrowserMenu(currentUrl)
            }

            if (loadingProgress < 100 && !loadFailed) {
                LinearProgressIndicator(
                    progress = { loadingProgress / 100f },
                    modifier = Modifier.fillMaxWidth().height(1.dp),
                    color = ExitPlanColors.Primary,
                    trackColor = ExitPlanColors.Divider,
                )
            } else {
                HorizontalDivider(color = ExitPlanColors.Divider)
            }

            Box(Modifier.weight(1f).fillMaxWidth().background(ExitPlanColors.Background)) {
                if (!rendererGone) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { viewContext ->
                            WebView(viewContext).apply {
                                setBackgroundColor(pageColor)
                                setOnTouchListener { view, event ->
                                    // Reserve gestures that start on the page for the WebView.
                                    if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                                        view.parent?.requestDisallowInterceptTouchEvent(true)
                                    }
                                    false
                                }
                                settings.apply {
                                    javaScriptEnabled = true
                                    domStorageEnabled = true
                                    allowFileAccess = false
                                    allowContentAccess = false
                                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                    safeBrowsingEnabled = true
                                }
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                                        !request.url.isWebPage()

                                    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                                        val page = Uri.parse(url)
                                        if (page.isWebPage()) {
                                            currentUrl = page
                                            loadingProgress = 0
                                            loadFailed = false
                                        }
                                    }

                                    override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                                        canGoBack = view.canGoBack()
                                        val page = Uri.parse(url)
                                        if (page.isWebPage()) currentUrl = page
                                    }

                                    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                                        if (request.isForMainFrame) loadFailed = true
                                    }

                                    override fun onReceivedHttpError(
                                        view: WebView,
                                        request: WebResourceRequest,
                                        errorResponse: WebResourceResponse,
                                    ) {
                                        if (request.isForMainFrame) loadFailed = true
                                    }

                                    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                                        rendererGone = true
                                        loadFailed = true
                                        return true
                                    }
                                }
                                webChromeClient = object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView, newProgress: Int) {
                                        loadingProgress = newProgress
                                        canGoBack = view.canGoBack()
                                    }
                                }
                                webView = this
                                loadUrl(currentUrl.toString())
                            }
                        },
                        onRelease = { view ->
                            if (!rendererGone) view.stopLoading()
                            view.destroy()
                        },
                    )
                }
                if (loadFailed) {
                    Column(
                        modifier = Modifier.fillMaxSize().background(ExitPlanColors.Background).padding(horizontal = 20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("Page couldn’t load", color = ExitPlanColors.TextPrimary, textAlign = TextAlign.Center)
                        ExitPlanButton(
                            label = "Try again",
                            onClick = {
                                loadFailed = false
                                loadingProgress = 0
                                if (rendererGone) rendererGone = false else webView?.reload()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BrowserMenu(url: Uri) {
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }

    Box {
        BrowserAction(LineIcon.More, "More browser options") { expanded = true }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            shape = RoundedCornerShape(16.dp),
            containerColor = ExitPlanColors.SurfaceElevated,
        ) {
            DropdownMenuItem(
                text = { Text("Copy link", color = ExitPlanColors.TextPrimary) },
                leadingIcon = { Glyph(LineIcon.Copy, ExitPlanColors.TextSecondary, Modifier.size(18.dp)) },
                onClick = {
                    expanded = false
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    clipboard.setPrimaryClip(ClipData.newPlainText("Link", url.toString()))
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                        Toast.makeText(context, "Link copied", Toast.LENGTH_SHORT).show()
                    }
                },
            )
            DropdownMenuItem(
                text = { Text("Open in external browser", color = ExitPlanColors.TextPrimary) },
                leadingIcon = { Glyph(LineIcon.ExternalLink, ExitPlanColors.TextSecondary, Modifier.size(18.dp)) },
                onClick = {
                    expanded = false
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, url).addCategory(Intent.CATEGORY_BROWSABLE))
                    } catch (_: ActivityNotFoundException) {
                        Toast.makeText(context, "No browser available", Toast.LENGTH_SHORT).show()
                    }
                },
            )
        }
    }
}

@Composable
private fun BrowserAction(icon: LineIcon, label: String, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.width(BrowserActionWidth).semantics { contentDescription = label },
    ) {
        Box(
            modifier = Modifier.size(34.dp).background(ExitPlanColors.SurfaceElevated, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Glyph(icon, ExitPlanColors.TextPrimary, Modifier.size(17.dp))
        }
    }
}

private fun Uri.isWebPage(): Boolean = scheme == "https" && !host.isNullOrBlank() && userInfo == null
