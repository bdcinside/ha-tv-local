package presentation.core.ui.source.kit.organism.server

import android.app.Activity
import android.content.Context
import android.content.DialogInterface
import android.text.InputFilter
import android.text.InputType
import android.view.KeyEvent
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import androidx.activity.compose.LocalActivity
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.AppCompatEditText
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.widget.doAfterTextChanged
import domain.core.source.model.DashboardOriginPolicy
import kotlinx.coroutines.delay
import presentation.core.styling.core.Theme
import java.net.URI

/**
 * D-pad first: the rows are buttons, not editable Compose text fields. A native editor is
 * opened only on deliberate OK. Recomposition cannot replace the EditText or reset its cursor.
 * Both the keyboard checkmark and BACK leave the editor while keeping what was entered.
 */
@Composable
public fun LocalServerEditor(
    savedUrl: String?,
    submitLabel: String,
    onSubmit: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    initialFocus: Boolean = false,
) {
    var host by rememberSaveable { mutableStateOf("") }
    var port by rememberSaveable { mutableStateOf("8123") }
    var https by rememberSaveable { mutableStateOf(false) }
    var edited by rememberSaveable { mutableStateOf(false) }
    val activity = LocalActivity.current
    var nativeDialog by remember { mutableStateOf<AlertDialog?>(null) }
    val hostFocus = remember { FocusRequester() }
    val portFocus = remember { FocusRequester() }
    val submitFocus = remember { FocusRequester() }
    var returnFocus by remember { mutableIntStateOf(0) }

    LaunchedEffect(savedUrl) {
        // A delayed DataStore read must never overwrite text the user has already entered.
        if (!edited) {
            val uri = runCatching { URI(savedUrl.orEmpty()) }.getOrNull()
            if (uri?.host != null) {
                host = uri.host
                https = uri.scheme == "https"
                port = (if (uri.port > 0) uri.port else if (https) 443 else 80).toString()
            }
        }
    }

    val candidate = DashboardOriginPolicy.serverCandidate(host, port, https)
    val hostValid = DashboardOriginPolicy.serverCandidate(host, "8123", https) != null
    val portValid = port.toIntOrNull()?.let { it in 1..65535 } == true
    val canSubmit = enabled && candidate != null && nativeDialog == null

    LaunchedEffect(initialFocus) {
        if (initialFocus) runCatching { hostFocus.requestFocus() }
    }
    LaunchedEffect(returnFocus) {
        if (returnFocus > 0) {
            // Let the native dialog and IME release their window focus first.
            delay(180)
            runCatching {
                when {
                    canSubmit -> submitFocus.requestFocus()
                    hostValid && !portValid -> portFocus.requestFocus()
                    else -> hostFocus.requestFocus()
                }
            }
        }
    }
    DisposableEffect(activity) {
        onDispose {
            nativeDialog?.setOnDismissListener(null)
            nativeDialog?.dismiss()
        }
    }

    fun edit(isPort: Boolean) {
        val windowActivity = activity ?: return
        if (!enabled || nativeDialog != null || windowActivity.isFinishing || windowActivity.isDestroyed) return
        edited = true
        nativeDialog = openNativeServerInput(
            activity = windowActivity,
            label = if (isPort) "Port" else "IP-Adresse / lokaler Hostname",
            initialValue = if (isPort) port else host,
            isPort = isPort,
            onValueChanged = { value -> if (isPort) port = value else host = value },
            onDismiss = {
                nativeDialog = null
                returnFocus++
            },
        )
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ServerOption(
            label = "IP-Adresse / lokaler Hostname",
            value = host.ifBlank { "Eingeben" },
            enabled = enabled,
            modifier = Modifier.focusRequester(hostFocus),
            onClick = { edit(false) },
        )
        ServerOption(
            label = "Port",
            value = port.ifBlank { "Eingeben" },
            enabled = enabled,
            modifier = Modifier.focusRequester(portFocus),
            onClick = { edit(true) },
        )
        ServerOption(
            label = "HTTPS (gültiges Zertifikat)",
            value = if (https) "Ein" else "Aus",
            enabled = enabled,
            onClick = { edited = true; https = !https },
        )
        if (host.isNotBlank() && !hostValid) {
            Text("Bitte nur eine lokale IP-Adresse oder einen lokalen Hostnamen eingeben.", color = Theme.color.error)
        } else if (!portValid) {
            Text("Bitte einen Port zwischen 1 und 65535 eingeben.", color = Theme.color.error)
        }
        var submitFocused by remember { mutableStateOf(false) }
        Button(
            modifier = Modifier.fillMaxWidth().focusRequester(submitFocus)
                .onFocusChanged { submitFocused = it.isFocused }
                .border(
                    if (submitFocused) 4.dp else 1.dp,
                    if (submitFocused) Theme.color.inkMain else Theme.color.brand,
                    RoundedCornerShape(12.dp),
                ),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Theme.color.brand, contentColor = Theme.color.inkMain),
            enabled = canSubmit,
            onClick = { candidate?.let(onSubmit) },
        ) {
            Text(submitLabel, style = Theme.typography.action, modifier = Modifier.padding(vertical = 5.dp))
        }
    }
}

@Composable
private fun ServerOption(
    label: String,
    value: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    OutlinedButton(
        modifier = modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            if (focused) 3.dp else 1.dp,
            if (focused) Theme.color.brand else Theme.color.inkMain.copy(alpha = 0.35f),
        ),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Theme.color.inkMain),
        enabled = enabled,
        onClick = onClick,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = Theme.typography.caption, modifier = Modifier.weight(1f))
            Text(value, style = Theme.typography.body, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        }
    }
}

/** On Android TV BACK can be delivered before the IME consumes the key. Treat it as Done. */
private class ServerEditText(context: Context) : AppCompatEditText(context) {
    var onBack: (() -> Unit)? = null

    override fun onKeyPreIme(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK && onBack != null) {
            if (event.action == KeyEvent.ACTION_UP) onBack?.invoke()
            return true
        }
        return super.onKeyPreIme(keyCode, event)
    }
}

private fun openNativeServerInput(
    activity: Activity,
    label: String,
    initialValue: String,
    isPort: Boolean,
    onValueChanged: (String) -> Unit,
    onDismiss: () -> Unit,
): AlertDialog {
    val input = ServerEditText(activity).apply {
        setSingleLine(true)
        inputType = if (isPort) InputType.TYPE_CLASS_NUMBER else
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        filters = arrayOf(InputFilter.LengthFilter(if (isPort) 5 else 253))
        setText(initialValue)
        setSelection(text?.length ?: 0)
        // The draft is retained immediately; even system BACK or focus changes cannot erase it.
        doAfterTextChanged { onValueChanged(it?.toString().orEmpty()) }
    }
    val density = activity.resources.displayMetrics.density
    val padding = (24 * density).toInt()
    val container = FrameLayout(activity).apply {
        setPadding(padding, padding / 2, padding, 0)
        addView(input, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }
    val keyboard = activity.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
    val dialog = AlertDialog.Builder(activity)
        .setTitle(label)
        .setView(container)
        .setPositiveButton("Fertig", null)
        .create()

    fun finish() {
        onValueChanged(input.text?.toString().orEmpty())
        keyboard.hideSoftInputFromWindow(input.windowToken, 0)
        dialog.dismiss()
    }

    input.onBack = ::finish
    input.setOnEditorActionListener { _, actionId, event ->
        val enter = event?.keyCode == KeyEvent.KEYCODE_ENTER || event?.keyCode == KeyEvent.KEYCODE_NUMPAD_ENTER
        when {
            actionId == EditorInfo.IME_ACTION_DONE -> { finish(); true }
            enter -> {
                if (event?.action == KeyEvent.ACTION_UP) finish()
                true
            }
            else -> false
        }
    }
    // Covers BACK when focus is on one of the dialog buttons, rather than in the IME.
    dialog.setOnKeyListener { _, code, event ->
        if (code == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP) finish()
            true
        } else false
    }
    dialog.setOnDismissListener {
        onValueChanged(input.text?.toString().orEmpty())
        onDismiss()
    }
    dialog.setCanceledOnTouchOutside(false)
    dialog.setOnShowListener {
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener { finish() }
        dialog.window?.setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE,
        )
        input.requestFocus()
        input.post {
            if (dialog.isShowing) keyboard.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT)
        }
    }
    dialog.show()
    return dialog
}
