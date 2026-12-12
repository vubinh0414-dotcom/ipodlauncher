package com.ipodlauncher

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

fun webSearch(ctx: Context, q: String) {
    val i = Intent(Intent.ACTION_WEB_SEARCH)
        .putExtra(SearchManager.QUERY, q)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        ctx.startActivity(i)
    } catch (e: Exception) {
        try {
            ctx.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(q)))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: Exception) {
        }
    }
}

@Composable
fun SearchOverlay(
    apps: List<AppInfo>,
    theme: Color,
    onLaunch: (AppInfo, Rect) -> Unit,
    onClose: () -> Unit
) {
    val ctx = LocalContext.current
    var q by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val bg = lerp(theme, Color.White, 0.75f)
    val fg = Color(0xFF1A1A1A)
    val results = remember(q, apps) {
        if (q.isBlank()) emptyList() else apps.filter { it.label.contains(q, ignoreCase = true) }
    }

    BackHandler { onClose() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    Column(
        Modifier
            .fillMaxSize()
            .background(bg)
            .systemBarsPadding()
            .imePadding()
            .padding(16.dp)
    ) {
        TextField(
            value = q,
            onValueChange = { q = it },
            singleLine = true,
            placeholder = { Text("Tìm app hoặc Google…") },
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focus),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                if (q.isNotBlank()) {
                    webSearch(ctx, q)
                    onClose()
                }
            })
        )
        if (q.isNotBlank()) {
            Text(
                "Tìm \"" + q + "\" trên Google",
                color = fg,
                fontSize = 16.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        webSearch(ctx, q)
                        onClose()
                    }
                    .padding(vertical = 14.dp, horizontal = 4.dp)
            )
        }
        AppList(
            apps = results,
            selected = -1,
            state = rememberLazyListState(),
            textColor = fg,
            highlight = Color(0xFF1B58C8),
            onLaunch = { app, r ->
                onLaunch(app, r)
                onClose()
            }
        )
    }
}
