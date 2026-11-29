package jr.brian.jarnfe.shell

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import jr.brian.core.ui.components.JarnSurface
import jr.brian.core.ui.components.JarnText
import jr.brian.core.ui.theme.JarnTheme
import kotlinx.coroutines.delay

private const val NOTICE_DURATION_MS = 5_000L

/** [quantity] is set when [messageRes] is a plurals resource, [arg] (and [arg2]) when it takes strings. */
internal data class JarnNotice(
    val messageRes: Int,
    val sequence: Long,
    val quantity: Int? = null,
    val arg: String? = null,
    val arg2: String? = null,
)

/** Short messages that never take focus or block input. */
internal object JarnNotices {
    var current by mutableStateOf<JarnNotice?>(null)
        private set

    private var sequence = 0L

    fun show(@StringRes messageRes: Int) {
        sequence += 1
        current = JarnNotice(messageRes, sequence)
    }

    fun show(@StringRes messageRes: Int, arg: String) {
        sequence += 1
        current = JarnNotice(messageRes, sequence, arg = arg)
    }

    fun show(@StringRes messageRes: Int, arg: String, arg2: String) {
        sequence += 1
        current = JarnNotice(messageRes, sequence, arg = arg, arg2 = arg2)
    }

    fun showCount(@PluralsRes messageRes: Int, quantity: Int) {
        sequence += 1
        current = JarnNotice(messageRes, sequence, quantity)
    }

    fun dismiss(notice: JarnNotice) {
        if (current == notice) current = null
    }
}

@Composable
internal fun BoxScope.JarnNoticeHost() {
    val notice = JarnNotices.current ?: return
    LaunchedEffect(notice) {
        delay(NOTICE_DURATION_MS)
        JarnNotices.dismiss(notice)
    }
    JarnSurface(
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(JarnTheme.space.xl),
    ) {
        Box(Modifier.padding(horizontal = JarnTheme.space.lg, vertical = JarnTheme.space.md)) {
            JarnText(
                text = noticeText(notice),
                style = JarnTheme.type.body,
                color = JarnTheme.colors.textHigh,
                maxLines = 2,
            )
        }
    }
}

@Composable
private fun noticeText(notice: JarnNotice): String = when {
    notice.quantity != null -> pluralStringResource(notice.messageRes, notice.quantity, notice.quantity)
    notice.arg != null && notice.arg2 != null -> stringResource(notice.messageRes, notice.arg, notice.arg2)
    notice.arg != null -> stringResource(notice.messageRes, notice.arg)
    else -> stringResource(notice.messageRes)
}
