package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import java.util.Locale

const val MAX_VND_AMOUNT = 99_999_999_999L

val COMMON_VND_PRESETS: List<Long> = listOf(
    20_000L,
    50_000L,
    100_000L,
    200_000L,
    500_000L,
    1_000_000L
)

enum class RoundingLabelKey {
    STEP_1K, STEP_10K, STEP_50K, STEP_100K
}

data class VndRoundingSuggestion(
    val targetAmount: Long,
    val labelKey: RoundingLabelKey
)

/**
 * Formats raw digit strings with spaces every 3 digits while keeping cursor
 * positioning strictly accurate during typing, deleting, or pasting.
 */
class VndGroupingVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        if (raw.isEmpty()) {
            return TransformedText(text, OffsetMapping.Identity)
        }
        val formatted = buildString(raw.length + raw.length / 3) {
            raw.forEachIndexed { idx, ch ->
                if (idx > 0 && (raw.length - idx) % 3 == 0) {
                    append(' ')
                }
                append(ch)
            }
        }
        val offsetMapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val safe = offset.coerceIn(0, raw.length)
                if (safe == 0) return 0
                var spacesBefore = 0
                for (i in 1 until safe) {
                    if ((raw.length - i) % 3 == 0) {
                        spacesBefore++
                    }
                }
                return (safe + spacesBefore).coerceIn(0, formatted.length)
            }

            override fun transformedToOriginal(offset: Int): Int {
                val safe = offset.coerceIn(0, formatted.length)
                var digits = 0
                for (i in 0 until safe) {
                    if (formatted[i] != ' ') digits++
                }
                return digits.coerceIn(0, raw.length)
            }
        }
        return TransformedText(AnnotatedString(formatted), offsetMapping)
    }
}

/**
 * Generates realistic VND completions from the user's partial digits
 * (e.g. "45" -> [45 000, 450 000, 4 500 000]).
 */
fun buildSmartVndScaleSuggestions(typedDigits: String): List<Long> {
    val clean = typedDigits.filter { it.isDigit() }.trimStart('0')
    if (clean.isEmpty()) return emptyList()
    val value = clean.toLongOrNull() ?: return emptyList()
    if (value <= 0L) return emptyList()

    val multipliers = when {
        value < 10L -> listOf(1_000L, 10_000L, 100_000L, 1_000_000L)
        value < 1_000L -> listOf(1_000L, 10_000L, 100_000L)
        value < 10_000L -> listOf(10L, 100L, 1_000L)
        value < 100_000L -> listOf(10L, 100L)
        value < 1_000_000L -> listOf(10L)
        else -> emptyList()
    }

    return multipliers
        .mapNotNull { mult ->
            if (value > MAX_VND_AMOUNT / mult) null else value * mult
        }
        .filter { it > value && it <= MAX_VND_AMOUNT }
        .distinct()
}

/**
 * Returns deduplicated concrete rounding choices with the actual resulting VND amount.
 */
fun buildVndRoundingSuggestions(amount: Long): List<VndRoundingSuggestion> {
    if (amount <= 0L) return emptyList()
    val candidates = mutableListOf<VndRoundingSuggestion>()
    if (amount > 1_000L && amount % 1_000L != 0L) {
        candidates.add(VndRoundingSuggestion(roundVnd(amount.toDouble(), 1_000L), RoundingLabelKey.STEP_1K))
    }
    if (amount >= 5_000L && amount % 10_000L != 0L) {
        candidates.add(VndRoundingSuggestion(roundVnd(amount.toDouble(), 10_000L), RoundingLabelKey.STEP_10K))
    }
    if (amount >= 25_000L && amount % 50_000L != 0L) {
        candidates.add(VndRoundingSuggestion(roundVnd(amount.toDouble(), 50_000L), RoundingLabelKey.STEP_50K))
    }
    if (amount >= 50_000L && amount % 100_000L != 0L) {
        candidates.add(VndRoundingSuggestion(roundVnd(amount.toDouble(), 100_000L), RoundingLabelKey.STEP_100K))
    }
    return candidates
        .filter { it.targetAmount > 0L && it.targetAmount != amount && it.targetAmount <= MAX_VND_AMOUNT }
        .distinctBy { it.targetAmount }
}

/**
 * Filters recently saved prices from SQLite, floating prefix matches while typing.
 */
fun filterMatchingRecentPrices(recentPrices: List<Long>, typedDigits: String): List<Long> {
    val clean = typedDigits.filter { it.isDigit() }.trimStart('0')
    val typedAmount = clean.toLongOrNull() ?: 0L
    val unique = recentPrices.filter { it > 0L && it != typedAmount }.distinct()
    if (clean.isEmpty()) return unique.take(6)

    val prefixMatches = unique.filter { it.toString().startsWith(clean) }
    val containsMatches = if (clean.length >= 2) {
        unique.filter { !it.toString().startsWith(clean) && it.toString().contains(clean) }
    } else {
        emptyList()
    }
    return (prefixMatches + containsMatches).take(6)
}

fun formatVndWords(amount: Long, isVietnamese: Boolean): String {
    if (amount <= 0L) return ""
    return when {
        amount >= 1_000_000_000L -> {
            val valStr = formatCompactDecimal(amount / 1_000_000_000.0, isVietnamese)
            if (isVietnamese) "$valStr tỷ đồng" else "$valStr B VND"
        }
        amount >= 1_000_000L -> {
            val valStr = formatCompactDecimal(amount / 1_000_000.0, isVietnamese)
            if (isVietnamese) "$valStr triệu đồng" else "$valStr M VND"
        }
        amount >= 1_000L -> {
            val valStr = formatCompactDecimal(amount / 1_000.0, isVietnamese)
            if (isVietnamese) "$valStr nghìn đồng" else "$valStr k VND"
        }
        else -> formatPrice(amount.toDouble())
    }
}

private fun formatCompactDecimal(value: Double, isVietnamese: Boolean): String {
    val formatted = if (value % 1.0 == 0.0) {
        value.toLong().toString()
    } else {
        String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
    }
    return if (isVietnamese) formatted.replace('.', ',') else formatted
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VndPriceInputSection(
    rawDigits: String,
    recentPrices: List<Long>,
    onRawDigitsChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val configuration = LocalConfiguration.current
    val isVietnamese = configuration.locales.get(0)?.language == "vi"

    val visualTransformation = remember { VndGroupingVisualTransformation() }
    val currentAmount = rawDigits.toLongOrNull() ?: 0L

    val smartScales = remember(rawDigits) { buildSmartVndScaleSuggestions(rawDigits) }
    val matchingRecent = remember(recentPrices, rawDigits) {
        filterMatchingRecentPrices(recentPrices, rawDigits)
    }
    val roundingOptions = remember(currentAmount) {
        buildVndRoundingSuggestions(currentAmount)
    }
    val showPresets = currentAmount == 0L

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = rawDigits,
                onValueChange = { input ->
                    val cleaned = input.filter { it.isDigit() }.trimStart('0').take(11)
                    onRawDigitsChange(cleaned)
                },
                label = { Text(stringResource(R.string.label_price)) },
                placeholder = { Text(stringResource(R.string.hint_price_example)) },
                supportingText = {
                    val helper = if (currentAmount > 0L) {
                        "${formatPrice(currentAmount.toDouble())}  •  ${formatVndWords(currentAmount, isVietnamese)}"
                    } else {
                        stringResource(R.string.hint_price_example)
                    }
                    Text(
                        text = helper,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (currentAmount > 0L) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Payments,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary
                    )
                },
                trailingIcon = {
                    if (rawDigits.isNotEmpty()) {
                        IconButton(
                            onClick = { onRawDigitsChange("") },
                            modifier = Modifier.testTag("editor_price_clear_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.action_clear_price)
                            )
                        }
                    }
                },
                suffix = {
                    Text(
                        text = "₫",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                visualTransformation = visualTransformation,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("editor_price_input")
            )

            // 1. Smart live completions right below input when user is typing
            AnimatedVisibility(visible = smartScales.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SuggestionSectionHeader(
                        icon = Icons.Filled.AutoFixHigh,
                        label = stringResource(R.string.label_price_suggest_smart),
                        tint = MaterialTheme.colorScheme.secondary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        smartScales.forEachIndexed { idx, amount ->
                            PriceSuggestionPill(
                                text = formatPrice(amount.toDouble()),
                                emphasized = idx == 0,
                                onClick = { onRawDigitsChange(amount.toString()) },
                                modifier = Modifier.testTag("price_smart_$amount")
                            )
                        }
                    }
                }
            }

            // 2. Real recently saved prices from SQLite (matching prefix when typing)
            AnimatedVisibility(visible = matchingRecent.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SuggestionSectionHeader(
                        icon = Icons.Filled.History,
                        label = stringResource(R.string.label_price_suggest_recent),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        matchingRecent.forEach { amount ->
                            PriceSuggestionPill(
                                text = formatPrice(amount.toDouble()),
                                emphasized = false,
                                onClick = { onRawDigitsChange(amount.toString()) },
                                modifier = Modifier.testTag("price_recent_$amount")
                            )
                        }
                    }
                }
            }

            // 3. Common VND presets when field is empty
            AnimatedVisibility(visible = showPresets) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SuggestionSectionHeader(
                        icon = Icons.Filled.LocalOffer,
                        label = stringResource(R.string.label_price_suggest_popular),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        COMMON_VND_PRESETS.forEach { amount ->
                            PriceSuggestionPill(
                                text = formatPrice(amount.toDouble()),
                                emphasized = false,
                                onClick = { onRawDigitsChange(amount.toString()) },
                                modifier = Modifier.testTag("price_preset_$amount")
                            )
                        }
                    }
                }
            }

            // 4. Concrete rounding previews (shows actual resulting VND amount + step)
            AnimatedVisibility(visible = roundingOptions.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    SuggestionSectionHeader(
                        icon = Icons.Filled.AutoFixHigh,
                        label = stringResource(R.string.label_price_suggest_round),
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        roundingOptions.forEach { option ->
                            val stepText = when (option.labelKey) {
                                RoundingLabelKey.STEP_1K -> stringResource(R.string.price_round_step_1k)
                                RoundingLabelKey.STEP_10K -> stringResource(R.string.price_round_step_10k)
                                RoundingLabelKey.STEP_50K -> stringResource(R.string.price_round_step_50k)
                                RoundingLabelKey.STEP_100K -> stringResource(R.string.price_round_step_100k)
                            }
                            Surface(
                                onClick = { onRawDigitsChange(option.targetAmount.toString()) },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.25f)),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("price_round_${option.targetAmount}")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(
                                        text = formatPrice(option.targetAmount.toDouble()),
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                    Text(
                                        text = stepText,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5. Compact quick-adjust bar when an amount is entered
            AnimatedVisibility(visible = currentAmount > 0L) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    SuggestionSectionHeader(
                        icon = Icons.Filled.Tune,
                        label = stringResource(R.string.label_price_adjust),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val adjustments = listOf(
                            R.string.btn_minus_10k to -10_000L,
                            R.string.btn_add_10k to 10_000L,
                            R.string.btn_add_50k to 50_000L,
                            R.string.btn_add_100k to 100_000L
                        )
                        adjustments.forEach { (labelRes, delta) ->
                            val next = (currentAmount + delta).coerceIn(0L, MAX_VND_AMOUNT)
                            Surface(
                                onClick = {
                                    onRawDigitsChange(if (next == 0L) "" else next.toString())
                                },
                                enabled = delta > 0L || currentAmount >= 10_000L,
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(labelRes),
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SuggestionSectionHeader(
    icon: ImageVector,
    label: String,
    tint: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(top = 2.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(14.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun PriceSuggestionPill(
    text: String,
    emphasized: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (emphasized) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f)
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (emphasized) {
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
            }
        ),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (emphasized) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
        }
    }
}
