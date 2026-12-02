package ru.mesh.expressive.ui.screens

import ru.mesh.expressive.ui.components.ExpressiveIconButton

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.net.http.SslError
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import ru.mesh.expressive.data.dnevnik.DnevnikAuthApi
import ru.mesh.expressive.data.dnevnik.DnevnikAuthParser
import ru.mesh.expressive.data.dnevnik.DnevnikAuthResult
import ru.mesh.expressive.data.dnevnik.DnevnikConstants
import ru.mesh.expressive.data.dnevnik.DnevnikCookieJar
import ru.mesh.expressive.data.local.SessionManager
import ru.mesh.expressive.ui.components.M3CircularWavyLoader
import ru.mesh.expressive.ui.components.M3ConnectedButtonGroup
import ru.mesh.expressive.ui.theme.*
import ru.mesh.expressive.ui.viewmodel.MeshMainViewModel

enum class AuthScreenState {
    DNEVNIK_LOGIN, DNEVNIK_ESIA
}

private enum class DnevnikLoginMode(val label: String) {
    PASSWORD("Логин и пароль"),
    ESIA("ЕСИА")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthScreen(
    viewModel: MeshMainViewModel,
    onAuthSuccess: () -> Unit
) {
    var screenState by rememberSaveable { mutableStateOf(AuthScreenState.DNEVNIK_LOGIN) }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = when (screenState) {
                            AuthScreenState.DNEVNIK_LOGIN -> "Дневник.ру"
                            AuthScreenState.DNEVNIK_ESIA -> "Дневник.ру: ЕСИА"
                        },
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    ExpressiveIconButton(tooltipText = "Назад", onClick = {
                        if (screenState == AuthScreenState.DNEVNIK_ESIA) {
                            screenState = AuthScreenState.DNEVNIK_LOGIN
                        } else {
                            onAuthSuccess()
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                    }
                }
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(MaterialTheme.colorScheme.surface)
        ) {
            AnimatedContent(
                targetState = screenState,
                transitionSpec = {
                    (fadeIn(animationSpec = spring(dampingRatio = 1f, stiffness = 1600f)) +
                        slideInHorizontally(animationSpec = spring(dampingRatio = 0.9f, stiffness = 700f)) { it / 12 }) togetherWith
                        fadeOut(animationSpec = spring(dampingRatio = 1f, stiffness = 1600f))
                },
                label = "AuthScreenStateAnimation"
            ) { targetState ->
                when (targetState) {
                    AuthScreenState.DNEVNIK_LOGIN -> {
                        DnevnikLoginPanel(
                            sessionManager = viewModel.sessionManager,
                            onOpenEsia = { screenState = AuthScreenState.DNEVNIK_ESIA },
                            onSuccess = {
                                viewModel.onDnevnikAuthenticated()
                                onAuthSuccess()
                            }
                        )
                    }

                    AuthScreenState.DNEVNIK_ESIA -> {
                        DnevnikEsiaLoginView(
                            sessionManager = viewModel.sessionManager,
                            onTokenCaptured = {
                                screenState = AuthScreenState.DNEVNIK_LOGIN
                                viewModel.onDnevnikAuthenticated()
                                onAuthSuccess()
                            },
                            onCancel = { screenState = AuthScreenState.DNEVNIK_LOGIN }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DnevnikLoginPanel(
    sessionManager: SessionManager,
    onOpenEsia: () -> Unit,
    onSuccess: () -> Unit
) {
    var mode by rememberSaveable { mutableStateOf(DnevnikLoginMode.PASSWORD) }
    var login by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val api = remember(sessionManager) { DnevnikAuthApi(sessionManager) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        M3ConnectedButtonGroup(
            items = DnevnikLoginMode.entries,
            selectedItem = mode,
            onItemSelected = {
                mode = it
                errorMessage = null
            },
            label = { it.label },
            showCheckmark = true,
            scrollable = false,
            modifier = Modifier.fillMaxWidth()
        )

        when (mode) {
            DnevnikLoginMode.PASSWORD -> {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = ExpressiveCardShape,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Вход в Дневник.ру",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Логин и пароль от личного кабинета Дневник.ру.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedTextField(
                            value = login,
                            onValueChange = {
                                login = it
                                errorMessage = null
                            },
                            label = { Text("Логин") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = password,
                            onValueChange = {
                                password = it
                                errorMessage = null
                            },
                            label = { Text("Пароль") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            visualTransformation = if (passwordVisible) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            trailingIcon = {
                                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                    Icon(
                                        imageVector = if (passwordVisible) {
                                            Icons.Rounded.VisibilityOff
                                        } else {
                                            Icons.Rounded.Visibility
                                        },
                                        contentDescription = if (passwordVisible) {
                                            "Скрыть пароль"
                                        } else {
                                            "Показать пароль"
                                        }
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (errorMessage != null) {
                            Text(
                                text = errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        Button(
                            onClick = {
                                if (!isLoading && login.isNotBlank() && password.isNotBlank()) {
                                    scope.launch {
                                        isLoading = true
                                        errorMessage = null
                                        when (val result = api.login(login.trim(), password)) {
                                            is DnevnikAuthResult.Success -> {
                                                password = ""
                                                withTimeoutOrNull(8_000L) {
                                                    api.fetchCurrentUser(result.token)
                                                }
                                                onSuccess()
                                            }

                                            is DnevnikAuthResult.Error -> {
                                                errorMessage = result.message
                                            }
                                        }
                                        isLoading = false
                                    }
                                }
                            },
                            enabled = !isLoading && login.isNotBlank() && password.isNotBlank(),
                            shape = PillShape,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text(if (isLoading) "Вход…" else "Войти")
                        }
                    }
                }
            }

            DnevnikLoginMode.ESIA -> {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = ExpressiveCardShape,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Public,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "Вход через ЕСИА",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Text(
                            text = "Откроется защищённая страница Дневник.ру. По умолчанию используется ЕСИА для Волгограда; регион можно сменить на самой странице.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Button(
                            onClick = onOpenEsia,
                            shape = PillShape,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.OpenInBrowser,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Открыть страницу ЕСИА")
                        }
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun DnevnikEsiaLoginView(
    sessionManager: SessionManager,
    onTokenCaptured: (String) -> Unit,
    onCancel: () -> Unit
) {
    val cookieJar = remember(sessionManager) { DnevnikCookieJar(sessionManager) }
    var handled by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(true) }
    var pageProgress by remember { mutableIntStateOf(0) }
    var webViewError by remember { mutableStateOf<String?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    fun captureToken(rawUrl: String?): Boolean {
        if (handled || rawUrl.isNullOrBlank()) return false
        val token = DnevnikAuthParser.extractAccessToken(rawUrl) ?: return false

        handled = true
        val expiresIn = DnevnikAuthParser.extractExpiresIn(rawUrl)
        val cookieManager = CookieManager.getInstance()
        DnevnikConstants.COOKIE_URLS.forEach { cookieUrl ->
            runCatching {
                cookieJar.importCookieHeader(cookieUrl, cookieManager.getCookie(cookieUrl))
            }
        }

        sessionManager.dnevnikAccessToken = token
        sessionManager.dnevnikTokenExpiresAt = if (expiresIn != null && expiresIn > 0) {
            System.currentTimeMillis() + expiresIn * 1000L
        } else {
            0L
        }
        cookieJar.persist()
        onTokenCaptured(token)
        return true
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                destroy()
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        databaseEnabled = true
                        useWideViewPort = true
                        loadWithOverviewMode = true
                        javaScriptCanOpenWindowsAutomatically = true
                        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        userAgentString = userAgentString.replace("; wv", "")
                    }

                    val cookieManager = CookieManager.getInstance()
                    cookieManager.setAcceptCookie(true)
                    cookieManager.setAcceptThirdPartyCookies(this, true)

                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): Boolean {
                            val url = request?.url?.toString()
                            if (captureToken(url)) {
                                view?.stopLoading()
                                return true
                            }
                            return false
                        }

                        override fun onPageStarted(
                            view: WebView?,
                            url: String?,
                            favicon: Bitmap?
                        ) {
                            isLoading = true
                            if (captureToken(url)) {
                                view?.stopLoading()
                                view?.loadUrl("about:blank")
                            }
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            isLoading = false
                        }

                        override fun onReceivedError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            error: WebResourceError?
                        ) {
                            if (request?.isForMainFrame == true) {
                                isLoading = false
                                webViewError = "Ошибка загрузки страницы ЕСИА (${error?.errorCode})"
                            }
                        }
                    }

                    webChromeClient = object : WebChromeClient() {
                        override fun onProgressChanged(view: WebView?, newProgress: Int) {
                            pageProgress = newProgress
                            if (newProgress >= 100) isLoading = false
                        }
                    }

                    webViewRef = this
                    loadUrl(DnevnikConstants.ESIA_LOGIN_URL)
                }
            }
        )

        if (isLoading) {
            LinearProgressIndicator(
                progress = { pageProgress / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
            )
        }

        if (webViewError != null) {
            Card(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
                shape = ExpressiveCardShape,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                )
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Не удалось открыть ЕСИА",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = webViewError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onCancel,
                            shape = PillShape,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Назад")
                        }
                        Button(
                            onClick = {
                                webViewError = null
                                isLoading = true
                                webViewRef?.reload()
                            },
                            shape = PillShape,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Повторить")
                        }
                    }
                }
            }
        }
    }
}

