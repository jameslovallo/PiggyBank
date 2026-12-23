package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.data.CurrencyFormatter
import com.example.data.local.CurrencyEntity

/**
 * Displays the total balance with each digit place value shifting up or down
 * from right to left in a staggered fashion whenever the balance changes.
 */
@Composable
fun StaggeredBalanceText(
    balanceUsd: Double,
    currency: CurrencyEntity,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
) {
    val convertedValue = CurrencyFormatter.convertFromUsd(balanceUsd, currency)
    val formatted = CurrencyFormatter.formatRaw(convertedValue, currency.symbol)

    // Keep track of previous balance value to determine shift direction (up vs down)
    var previousValue by remember { mutableDoubleStateOf(balanceUsd) }
    val movingUp = balanceUsd >= previousValue
    SideEffect {
        previousValue = balanceUsd
    }

    val absLen = formatted.length
    val baseStyle: TextStyle = when {
        absLen >= 13 -> MaterialTheme.typography.headlineMedium.copy(
            fontSize = 24.sp,
            fontWeight = FontWeight.SemiBold,
            fontFeatureSettings = "tnum",
        )
        absLen >= 10 -> MaterialTheme.typography.headlineMedium.copy(
            fontSize = 28.sp,
            fontWeight = FontWeight.SemiBold,
            fontFeatureSettings = "tnum",
        )
        else -> MaterialTheme.typography.displayMedium.copy(
            fontSize = 34.sp,
            fontWeight = FontWeight.SemiBold,
            fontFeatureSettings = "tnum",
        )
    }

    Row(
        modifier = modifier.semantics {
            contentDescription = "Total balance $formatted"
        },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        formatted.forEachIndexed { index, ch ->
            // Place index counted from the rightmost digit so place values align across length changes
            val placeFromRight = formatted.lastIndex - index
            val staggerDelayMs = (placeFromRight.coerceAtMost(10)) * 42

            key(placeFromRight) {
                AnimatedContent(
                    targetState = ch,
                    transitionSpec = {
                        val enterOffset: (Int) -> Int = { height ->
                            if (movingUp) height else -height
                        }
                        val exitOffset: (Int) -> Int = { height ->
                            if (movingUp) -height else height
                        }
                        (slideInVertically(
                            animationSpec = tween(
                                durationMillis = 280,
                                delayMillis = staggerDelayMs,
                                easing = FastOutSlowInEasing,
                            ),
                            initialOffsetY = enterOffset,
                        ) + fadeIn(
                            animationSpec = tween(
                                durationMillis = 220,
                                delayMillis = staggerDelayMs,
                            ),
                        )) togetherWith (slideOutVertically(
                            animationSpec = tween(
                                durationMillis = 260,
                                delayMillis = staggerDelayMs,
                                easing = FastOutSlowInEasing,
                            ),
                            targetOffsetY = exitOffset,
                        ) + fadeOut(
                            animationSpec = tween(
                                durationMillis = 200,
                                delayMillis = staggerDelayMs,
                            ),
                        ))
                    },
                    label = "balance_digit_$placeFromRight",
                    modifier = Modifier.clipToBounds(),
                ) { targetChar ->
                    Text(
                        text = targetChar.toString(),
                        style = baseStyle,
                        color = color,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
