package me.weishu.kernelsu.ui.screen.about

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.dropUnlessResumed
import me.weishu.kernelsu.BuildConfig
import me.weishu.kernelsu.R
import me.weishu.kernelsu.ui.LocalUiMode
import me.weishu.kernelsu.ui.UiMode
import me.weishu.kernelsu.ui.navigation3.LocalNavigator
import me.weishu.kernelsu.ui.util.AppInfo

@Composable
fun AboutScreen() {
    val navigator = LocalNavigator.current
    val uriHandler = LocalUriHandler.current
    val htmlString = stringResource(
        id = R.string.about_source_code,
        "<b><a href=\"https://github.com/createdbyjod-code/KernelSU\">GitHub</a></b>",
        "<b><a href=\"https://github.com/createdbyjod-code/KernelSU#readme\">Target: ${BuildConfig.TARGET_APP_NAME} (${BuildConfig.TARGET_PACKAGE})</a></b>"
    )
    val state = AboutUiState(
        title = stringResource(R.string.about),
        appName = BuildConfig.MANAGER_DISPLAY_NAME,
        appIconRes = R.drawable.ic_manager_fg,
        versionName = "Manager Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
        links = extractLinks(htmlString),
    )
    val actions = AboutScreenActions(
        onBack = dropUnlessResumed { navigator.pop() },
        onOpenLink = uriHandler::openUri,
    )

    when (LocalUiMode.current) {
        UiMode.Miuix -> AboutScreenMiuix(state, actions)
        UiMode.Material -> AboutScreenMaterial(state, actions)
    }
}
