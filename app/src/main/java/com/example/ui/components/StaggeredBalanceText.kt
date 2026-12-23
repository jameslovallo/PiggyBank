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
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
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
import kotlin.math.abs

private const val PLACE_STEP_DURATION_MS = 180

private class BalanceAnimationState(
    var lastBalanceUsd: Double,
    var lastCurrencyCode: String,
    var lastRatePerUsd: Double,
    var lastFormatted: String,
    var movingUp: Boolean = true,
    var stepDelaysByRightIndex: Map<Int, Int> = emptyMap(),
)

/**
 * Displays the total balance with changed place values animating strictly one at a time
 * from right to left (ones, then tens, then hundreds, etc.).
 * Switching currencies or refreshing exchange rates updates immediately with no animation.
 */
@Composable
fun StaggeredBalanceText(
    balanceUsd: Double,
    currency: CurrencyEntity,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
) {
    val convertedValue = CurrencyFormatter.convertFromUsd(balanceUsd, currency)
    val formatted = CurrencyFormatter.formatWholeNumber(convertedValue)
    val fullAccessible = CurrencyFormatter.formatRaw(convertedValue, currency.symbol)

    val state = remember {
        BalanceAnimationState(
            lastBalanceUsd = balanceUsd,
            lastCurrencyCode = currency.code,
            lastRatePerUsd = currency.ratePerUsd,
            lastFormatted = formatted,
        )
    }

    val currencyChanged = currency.code != state.lastCurrencyCode
    val rateChanged = abs(currency.ratePerUsd - state.lastRatePerUsd) > 1e-9
    val valueChanged = abs(balanceUsd - state.lastBalanceUsd) > 1e-6

    if (currencyChanged || rateChanged) {
        state.lastCurrencyCode = currency.code
        state.lastRatePerUsd = currency.ratePerUsd
        state.lastBalanceUsd = balanceUsd
        state.lastFormatted = formatted
        state.stepDelaysByRightIndex = emptyMap()
    } else if (valueChanged) {
        state.movingUp = balanceUsd > state.lastBalanceUsd
        state.stepDelaysByRightIndex = computeSequentialStepDelays(
            previous = state.lastFormatted,
            current = formatted,
        )
        state.lastBalanceUsd = balanceUsd
        state.lastFormatted = formatted
    }

    val movingUp = state.movingUp
    val stepDelays = state.stepDelaysByRightIndex

    val absLen = formatted.length
    val baseStyle: TextStyle = when {
        absLen >= 12 -> MaterialTheme.typography.headlineMedium.copy(
            fontSize = 26.sp,
            fontWeight = FontWeight.SemiBold,
            fontFeatureSettings = "tnum",
        )
        absLen >= 9 -> MaterialTheme.typography.headlineMedium.copy(
            fontSize = 30.sp,
            fontWeight = FontWeight.SemiBold,
            fontFeatureSettings = "tnum",
        )
        else -> MaterialTheme.typography.displayMedium.copy(
            fontSize = 36.sp,
            fontWeight = FontWeight.SemiBold,
            fontFeatureSettings = "tnum",
        )
    }

    // Keying the row by currency code and rate skips AnimatedContent transitions
    // on currency switches and background exchange-rate refreshes.
    key(currency.code, currency.ratePerUsd) {
        Row(
            modifier = modifier.semantics {
                contentDescription = "Total balance $fullAccessible"
            },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            formatted.forEachIndexed { index, ch ->
                val placeFromRight = formatted.lastIndex - index
                val delayMs = stepDelays[placeFromRight] ?: 0

                key(placeFromRight) {
                    AnimatedContent(
                        targetState = ch,
                        transitionSpec = {
                            // Increasing: old digit exits upward (-h), new digit enters from bottom (+h).
                            // Decreasing: old digit exits downward (+h), new digit enters from top (-h).
                            val enterOffset: (Int) -> Int = { height ->
                                if (movingUp) height else -height
                            }
                            val exitOffset: (Int) -> Int = { height ->
                                if (movingUp) -height else height
                            }
                            (slideInVertically(
                                animationSpec = tween(
                                    durationMillis = PLACE_STEP_DURATION_MS,
                                    delayMillis = delayMs,
                                    easing = FastOutSlowInEasing,
                                ),
                                initialOffsetY = enterOffset,
                            ) + fadeIn(
                                animationSpec = tween(
                                    durationMillis = PLACE_STEP_DURATION_MS,
                                    delayMillis = delayMs,
                                ),
                            )) togetherWith (slideOutVertically(
                                animationSpec = tween(
                                    durationMillis = PLACE_STEP_DURATION_MS,
                                    delayMillis = delayMs,
                                    easing = FastOutSlowInEasing,
                                ),
                                targetOffsetY = exitOffset,
                            ) + fadeOut(
                                animationSpec = tween(
                                    durationMillis = PLACE_STEP_DURATION_MS,
                                    delayMillis = delayMs,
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
}

/**
 * Computes sequential non-overlapping delays from right to left so only changed
 * digits animate — ones first, then tens, then hundreds, etc.
 */
private fun computeSequentialStepDelays(previous: String, current: String): Map<Int, Int> {
    val delays = mutableMapOf<Int, Int>()
    var step = 0
    val maxLen = maxOf(previous.length, current.length)

    for (placeFromRight in 0 until maxLen) {
        val prevChar = previous.getOrNull(previous.lastIndex - placeFromRight)
        val currChar = current.getOrNull(current.lastIndex - placeFromRight)
        if (prevChar != currChar) {
            val isSeparator = currChar == ',' || prevChar == ','
            if (isSeparator) {
                // Keep separators synced with the preceding digit step so there is no awkward pause.
                delays[placeFromRight] = (step - 1).coerceAtLeast(0) * PLACE_STEP_DURATION_MS
            } else {
                delays[placeFromRight] = step * PLACE_STEP_DURATION_MS
                step++
            }
        }
    }
    return delays
}
