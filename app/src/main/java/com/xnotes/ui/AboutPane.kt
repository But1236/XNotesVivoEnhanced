package com.xnotes.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xnotes.R
import com.xnotes.ui.icons.XnotesIcons
import com.xnotes.ui.theme.LocalPalette
import com.xnotes.ui.theme.toComposeColor

private const val REPO_URL = "https://github.com/But1236/XNotesVivoEnhanced"
private const val UPSTREAM_REPO_URL = "https://github.com/shardulvs/xnotes-android"
private const val LICENSE_URL = "https://github.com/But1236/XNotesVivoEnhanced/blob/master/LICENSE"

/** Crisp vector GitHub Octocat mark. */
private val GithubIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "GithubMark",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = SolidColor(Color.Black),
            pathFillType = PathFillType.EvenOdd,
        ) {
            moveTo(12f, 2f)
            curveTo(6.477f, 2f, 2f, 6.484f, 2f, 12.017f)
            curveTo(2f, 16.442f, 4.865f, 20.197f, 8.839f, 21.522f)
            curveTo(9.339f, 21.612f, 9.521f, 21.304f, 9.521f, 21.038f)
            curveTo(9.521f, 20.8f, 9.512f, 20.169f, 9.507f, 19.334f)
            curveTo(6.726f, 19.939f, 6.139f, 17.992f, 6.139f, 17.992f)
            curveTo(5.685f, 16.836f, 5.029f, 16.529f, 5.029f, 16.529f)
            curveTo(4.121f, 15.908f, 5.098f, 15.921f, 5.098f, 15.921f)
            curveTo(6.101f, 15.992f, 6.629f, 16.952f, 6.629f, 16.952f)
            curveTo(7.521f, 18.481f, 8.97f, 18.039f, 9.541f, 17.783f)
            curveTo(9.631f, 17.137f, 9.889f, 16.695f, 10.175f, 16.445f)
            curveTo(7.954f, 16.192f, 5.62f, 15.334f, 5.62f, 11.498f)
            curveTo(5.62f, 10.405f, 6.01f, 9.512f, 6.649f, 8.812f)
            curveTo(6.546f, 8.559f, 6.203f, 7.54f, 6.747f, 6.161f)
            curveTo(6.747f, 6.161f, 7.586f, 5.892f, 9.497f, 7.187f)
            curveTo(10.295f, 6.965f, 11.15f, 6.854f, 12f, 6.85f)
            curveTo(12.85f, 6.854f, 13.705f, 6.965f, 14.505f, 7.187f)
            curveTo(16.414f, 5.892f, 17.251f, 6.161f, 17.251f, 6.161f)
            curveTo(17.797f, 7.54f, 17.454f, 8.559f, 17.351f, 8.812f)
            curveTo(17.992f, 9.512f, 18.379f, 10.405f, 18.379f, 11.498f)
            curveTo(18.379f, 15.344f, 16.042f, 16.19f, 13.813f, 16.437f)
            curveTo(14.172f, 16.747f, 14.491f, 17.356f, 14.491f, 18.29f)
            curveTo(14.491f, 19.627f, 14.479f, 20.706f, 14.479f, 21.038f)
            curveTo(14.479f, 21.307f, 14.659f, 21.618f, 15.167f, 21.521f)
            curveTo(19.137f, 20.194f, 22f, 16.44f, 22f, 12.017f)
            curveTo(22f, 6.484f, 17.522f, 2f, 12f, 2f)
            close()
        }
    }.build()
}

/**
 * Minimal About / Feedback page matching the user's sketch:
 * - New flat Gemini-gradient X logo on pure white rounded card
 * - "xnotes - enh"
 * - "version: ..." (tap to copy)
 * - "为 xnotes enh 提议或点赞："
 * - GitHub mark + underlined "Github - XNotesVivoEnhanced"
 * - "开源软件声明" link opening a dialog with the upstream repo link and MIT license statement.
 */
@Composable
fun AboutPane() {
    val palette = LocalPalette.current
    val ctx = LocalContext.current
    var showOpenSourceDialog by remember { mutableStateOf(false) }

    val version = remember {
        runCatching {
            val pi = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
            val code = androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(pi)
            "${pi.versionName} ($code)"
        }.getOrDefault("")
    }

    fun open(url: String) {
        runCatching {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // New Gemini-style 4-color gradient X logo on pure white rounded card
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color.White)
                    .border(1.dp, palette.border.toComposeColor().copy(alpha = 0.7f), RoundedCornerShape(22.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_launcher_foreground),
                    contentDescription = "xnotes - enh",
                    modifier = Modifier.size(104.dp),
                )
            }

            Spacer(Modifier.height(18.dp))
            Text(
                text = "xnotes - enh",
                color = palette.text.toComposeColor(),
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
            )

            if (version.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Tooltip(stringResource(R.string.copy_version)) {
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { copyVersion(ctx, version) }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "version: $version",
                            color = palette.textDim.toComposeColor(),
                            fontSize = 13.sp,
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            XnotesIcons.copy,
                            stringResource(R.string.copy_version),
                            tint = palette.textDim.toComposeColor(),
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(32.dp))
            Text(
                text = "为 xnotes enh 提议或点赞：",
                color = palette.text.toComposeColor(),
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { open(REPO_URL) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = GithubIcon,
                    contentDescription = "GitHub",
                    tint = palette.text.toComposeColor(),
                    modifier = Modifier.size(26.dp),
                )
                Text(
                    text = "Github - XNotesVivoEnhanced",
                    color = palette.text.toComposeColor(),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                    textDecoration = TextDecoration.Underline,
                )
            }

            Spacer(Modifier.height(22.dp))
            Text(
                text = "开源软件声明",
                color = palette.textDim.toComposeColor(),
                fontSize = 13.sp,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { showOpenSourceDialog = true }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }

    if (showOpenSourceDialog) {
        SheetDialog(
            title = "开源软件声明",
            onDismiss = { showOpenSourceDialog = false },
            foot = {
                OutlineButton(null, stringResource(R.string.done)) { showOpenSourceDialog = false }
            },
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "本软件基于开源项目 xnotes-android 修改增强，遵循 MIT 开源许可证分发。",
                    color = palette.text.toComposeColor(),
                    fontSize = 14.sp,
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "原作者仓库：",
                        color = palette.textDim.toComposeColor(),
                        fontSize = 12.sp,
                    )
                    Text(
                        text = UPSTREAM_REPO_URL,
                        color = palette.text.toComposeColor(),
                        fontSize = 13.sp,
                        textDecoration = TextDecoration.Underline,
                        modifier = Modifier.clickable { open(UPSTREAM_REPO_URL) },
                    )
                }
                Text(
                    text = "MIT License\n\nCopyright (c) shardulvs and contributors\n\nPermission is hereby granted, free of charge, to any person obtaining a copy of this software and associated documentation files (the \"Software\"), to deal in the Software without restriction, including without limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, subject to the following conditions:\n\nThe above copyright notice and this permission notice shall be included in all copies or substantial portions of the Software.",
                    color = palette.textDim.toComposeColor(),
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(palette.desk.toComposeColor().copy(alpha = 0.55f))
                        .padding(12.dp)
                        .clickable { open(LICENSE_URL) },
                )
            }
        }
    }
}

private fun copyVersion(ctx: Context, version: String) {
    runCatching {
        val clip = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clip.setPrimaryClip(ClipData.newPlainText("xnotes version", "xnotes - enh $version"))
        Toast.makeText(ctx, ctx.getString(R.string.version_copied), Toast.LENGTH_SHORT).show()
    }
}
