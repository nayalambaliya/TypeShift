package com.nayal.aikeyboard.design

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import com.nayal.aikeyboard.generated.Tokens

/** Example rewrites. Triggers are real commands from shared/commands.json. */
private data class Rewrite(val before: String, val trigger: String, val after: String)

private val rewrites = listOf(
    Rewrite("i think we shud meet tmrw", "?fix", "I think we should meet tomorrow."),
    Rewrite("cant make it, something came up", "?formal", "Unfortunately I can't attend — something has come up."),
    Rewrite("just checking if u maybe had a chance to look at it yet or not", "?shorter", "Have you had a chance to look at it?"),
)

/**
 * The app's signature moment: a messy line with a trigger is struck through, and the clean line
 * types itself in under a blinking caret. With "Remove animations" on it shows the finished state.
 */
@Composable
fun RewriteDemo(modifier: Modifier = Modifier, color: Color = Lens.colors.onHero, mark: Color = Lens.colors.mark) {
    val reduce = Lens.reduceMotion
    var index by remember { mutableIntStateOf(0) }
    var struck by remember { mutableStateOf(reduce) }
    var typed by remember { mutableIntStateOf(if (reduce) Int.MAX_VALUE else 0) }

    LaunchedEffect(reduce) {
        if (reduce) return@LaunchedEffect
        while (true) {
            struck = false
            typed = 0
            kotlinx.coroutines.delay(1500)
            struck = true
            kotlinx.coroutines.delay(320)
            val length = rewrites[index].after.length
            for (i in 1..length) {
                typed = i
                kotlinx.coroutines.delay(26)
            }
            kotlinx.coroutines.delay(2800)
            index = (index + 1) % rewrites.size
        }
    }

    val r = rewrites[index]
    val fade by animateFloatAsState(if (struck) 0.5f else 0.9f, tween(Tokens.Motion.baseMillis), label = "before")
    val caretAlpha = if (reduce) 0f else {
        val t = rememberInfiniteTransition(label = "caret")
        t.animateFloat(1f, 0f, infiniteRepeatable(tween(530), RepeatMode.Reverse), label = "caret").value
    }

    Column(
        modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "Example: ${r.before} ${r.trigger} becomes ${r.after}" },
        verticalArrangement = Arrangement.spacedBy(Tokens.Space.s),
    ) {
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(textDecoration = if (struck) TextDecoration.LineThrough else TextDecoration.None)) { append(r.before) }
                append("  ")
                withStyle(SpanStyle(color = mark, fontWeight = FontWeight.SemiBold)) { append(r.trigger) }
            },
            style = Tokens.Typography.body.toTextStyle(),
            color = color.copy(alpha = fade),
            minLines = 2,
            maxLines = 2,
        )
        Text(
            buildAnnotatedString {
                append(r.after.take(typed))
                withStyle(SpanStyle(color = mark.copy(alpha = caretAlpha))) { append("|") }
            },
            style = Tokens.Typography.title.toTextStyle(),
            color = color,
            minLines = 2,
            maxLines = 3,
        )
    }
}
