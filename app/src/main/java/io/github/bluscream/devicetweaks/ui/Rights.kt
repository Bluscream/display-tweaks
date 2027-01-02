package io.github.bluscream.devicetweaks.ui

import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.res.stringResource
import io.github.bluscream.devicetweaks.R
import io.github.bluscream.devicetweaks.privilege.BackendState

/** What a setting needs beyond what every app may do. */
enum class Right { SHELL, ROOT, OWNER }

data class AccessState(
    val shizuku: BackendState = BackendState.MISSING,
    val shizukuIsRoot: Boolean = false,
    val root: BackendState = BackendState.MISSING,
    val dhizuku: BackendState = BackendState.MISSING,
    val secureSettings: Boolean = false,
    /** Also while it isn't running, such as after a restart. */
    val hasShizukuApp: Boolean = false,
) {
    val hasRoot get() = shizukuIsRoot || root == BackendState.READY
    val canFreeze get() = canRunCommands || dhizuku == BackendState.READY

    /** Its own accessibility services, that is. */
    val canStartServices get() = canRunCommands || secureSettings
    val canRunCommands get() = shizuku == BackendState.READY || root == BackendState.READY

    fun has(right: Right) = when (right) {
        Right.SHELL -> canRunCommands
        Right.ROOT -> hasRoot
        Right.OWNER -> dhizuku == BackendState.READY
    }

    /** False when this device can't give it, so that a setting would only be in the way. */
    fun couldHave(right: Right) = has(right) || when (right) {
        Right.SHELL -> hasShizukuApp || shizuku != BackendState.MISSING || root != BackendState.MISSING
        Right.ROOT -> root != BackendState.MISSING
        Right.OWNER -> dhizuku != BackendState.MISSING
    }
}

/** False inside of settings that can only be looked at. */
val LocalMayChange = compositionLocalOf { true }

/** Shows [content] only on a device that could give the [right], and for reading only while the app doesn't have it. */
@Composable
fun Needs(right: Right, access: AccessState, content: @Composable () -> Unit) {
    if (!access.couldHave(right)) return
    CompositionLocalProvider(LocalMayChange provides (access.has(right) && LocalMayChange.current), content)
}

/** At the top of pages that are grey or nearly empty without a shell, or partly grey without root where a page [usesRoot]. */
@Composable
fun AccessHint(access: AccessState, usesRoot: Boolean = false, onOpenAccess: () -> Unit) {
    val text = when {
        !access.canRunCommands -> if (access.couldHave(Right.SHELL)) R.string.access_not_allowed else R.string.access_missing
        usesRoot && access.couldHave(Right.ROOT) && !access.hasRoot -> R.string.root_not_allowed
        else -> return
    }
    Section(stringResource(R.string.access_needed)) {
        Text(stringResource(text))
        Button(onClick = onOpenAccess) { Text(stringResource(R.string.open_access)) }
    }
}

/** A heading inside of a card. */
@Composable
fun Part(title: String) {
    HorizontalDivider()
    Text(title, style = MaterialTheme.typography.titleSmall)
}
