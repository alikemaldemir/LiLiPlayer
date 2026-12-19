package com.liliplayer.tv.ui.components

import com.liliplayer.tv.ui.i18n.I18n

import android.app.AlertDialog
import android.content.Context
import android.text.InputType
import android.view.WindowManager
import android.widget.EditText
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import com.liliplayer.tv.ui.i18n.Text
import com.liliplayer.tv.ui.theme.LiLiColors

@Composable
fun TextButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    /** Uzun adlar (ör. kategori) kutuya sığması için alta kayabilir. */
    maxLines: Int = 1,
) {
    FocusableSurface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        containerColor = if (selected) LiLiColors.Purple.copy(alpha = 0.5f) else LiLiColors.Surface,
        focusedScale = 1.05f,
    ) {
        Text(label, Modifier.padding(horizontal = 20.dp, vertical = 11.dp),
            style = MaterialTheme.typography.labelLarge, maxLines = maxLines,
            overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun Message(text: String, modifier: Modifier = Modifier, actions: @Composable () -> Unit = {}) {
    Column(
        modifier.fillMaxSize().padding(48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Text(text, style = MaterialTheme.typography.titleMedium)
        actions()
    }
}

/** Öğe ekrana yerleştikten sonra odağı ister. */
@Composable
fun RequestFocus(requester: FocusRequester, key: Any? = Unit) {
    LaunchedEffect(key) {
        withFrameNanos { }
        withFrameNanos { }
        runCatching { requester.requestFocus() }
    }
}

/** TV klavyesiyle sorunsuz çalışması için sistem giriş penceresi kullanılır. */
fun showInput(context: Context, title: String, initial: String, secret: Boolean = false,
    number: Boolean = false, onChange: ((String) -> Unit)? = null, onDone: (String) -> Unit) {
    val input = EditText(context).apply {
        setSingleLine()
        inputType = if (number) {
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        } else {
            InputType.TYPE_CLASS_TEXT or
                if (secret) InputType.TYPE_TEXT_VARIATION_PASSWORD else InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        }
        setText(initial)
        setSelection(initial.length)
        // Yazarken sonuçlar arkada anında güncellenir.
        if (onChange != null) addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: android.text.Editable?) = onChange(s?.toString().orEmpty().trim())
        })
    }
    val dialog = AlertDialog.Builder(context, android.R.style.Theme_Material_Dialog_Alert)
        .setTitle(I18n.tr(title))
        .setView(input)
        .setPositiveButton(I18n.tr("Tamam")) { _, _ -> onDone(input.text.toString().trim()) }
        .setNegativeButton(I18n.tr("Vazgeç")) { _, _ -> onChange?.invoke(initial) }
        .create()
    dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
    if (onChange != null) {
        // Sonuçlar altta görünsün: pencere üstte, arka plan az karartılır.
        dialog.window?.setGravity(android.view.Gravity.TOP)
        dialog.window?.setDimAmount(0.25f)
    }
    dialog.show()
    input.requestFocus()
}

fun showConfirm(context: Context, title: String, confirm: String, onConfirm: () -> Unit) {
    AlertDialog.Builder(context, android.R.style.Theme_Material_Dialog_Alert)
        .setTitle(I18n.tr(title))
        .setPositiveButton(I18n.tr(confirm)) { _, _ -> onConfirm() }
        .setNegativeButton(I18n.tr("Vazgeç"), null)
        .show()
}

fun showChoices(context: Context, title: String, choices: List<Pair<String, () -> Unit>>) {
    AlertDialog.Builder(context, android.R.style.Theme_Material_Dialog_Alert)
        .setTitle(I18n.tr(title))
        .setItems(choices.map { I18n.tr(it.first) }.toTypedArray()) { _, which -> choices[which].second() }
        .show()
}
