package com.kalist.training.ui.food

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kalist.training.R
import com.kalist.training.data.db.Meal
import com.kalist.training.domain.Macros
import com.kalist.training.domain.NutritionGoals
import java.text.DecimalFormat
import kotlin.math.roundToInt

/** Fixed macro colors, readable on light and dark surfaces. */
object MacroColors {
    val protein = Color(0xFFD9485F)
    val carbs = Color(0xFFE59F1A)
    val fat = Color(0xFF3B82C4)
}

@Composable
fun mealLabel(meal: Meal): String = stringResource(
    when (meal) {
        Meal.BREAKFAST -> R.string.meal_breakfast
        Meal.LUNCH -> R.string.meal_lunch
        Meal.DINNER -> R.string.meal_dinner
        Meal.SNACK -> R.string.meal_snack
    },
)

/** The meal that fits the time of day, as a default. */
fun mealForHour(hour: Int): Meal = when (hour) {
    in 4..10 -> Meal.BREAKFAST
    in 11..14 -> Meal.LUNCH
    in 18..22 -> Meal.DINNER
    else -> Meal.SNACK
}

fun formatKcal(kcal: Double): String = kcal.roundToInt().toString()

/** "12", "12.5" (one decimal at most). */
fun formatGrams(g: Double): String = DecimalFormat("0.#").format(g)

@Composable
fun kcalText(kcal: Double): String = stringResource(R.string.food_kcal_value, formatKcal(kcal))

@Composable
fun gramsText(g: Double): String = stringResource(R.string.food_grams_value, formatGrams(g))

/** "P 20 g · C 35 g · F 8 g". */
@Composable
fun macrosLine(m: Macros): String = stringResource(
    R.string.food_macros_line,
    formatGrams(m.protein.round1()), formatGrams(m.carbs.round1()), formatGrams(m.fat.round1()),
)

private fun Double.round1() = Math.round(this * 10) / 10.0

/** A ring filling up with calories eaten; turns to error color past 110 % of the goal. */
@Composable
fun CalorieRing(eaten: Double, goal: Int, modifier: Modifier = Modifier, size: Dp = 116.dp, stroke: Dp = 12.dp) {
    val progress = if (goal > 0) (eaten / goal).toFloat() else 0f
    val over = goal > 0 && eaten > goal * 1.1
    val track = MaterialTheme.colorScheme.surfaceVariant
    val fill = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    // From the rounded total, so "eaten" and "left" always add up to the goal on screen.
    val left = (goal - eaten.roundToInt()).toDouble()
    val description = if (left >= 0) stringResource(R.string.food_kcal_left, formatKcal(left)) else stringResource(R.string.food_kcal_over, formatKcal(-left))
    Box(modifier.size(size).clearAndSetSemantics { contentDescription = description }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val s = Stroke(width = stroke.toPx(), cap = StrokeCap.Round)
            val inset = stroke.toPx() / 2
            val arcSize = androidx.compose.ui.geometry.Size(this.size.width - inset * 2, this.size.height - inset * 2)
            val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
            drawArc(track, -90f, 360f, false, topLeft, arcSize, style = s)
            if (progress > 0f) drawArc(fill, -90f, 360f * progress.coerceAtMost(1f), false, topLeft, arcSize, style = s)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(formatKcal(kotlin.math.abs(left)), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                stringResource(if (left >= 0) R.string.food_kcal_left_short else R.string.food_kcal_over_short),
                style = MaterialTheme.typography.labelSmall,
                color = if (left >= 0) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
fun MacroBar(label: String, value: Double, goal: Int, color: Color, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Text(
                stringResource(R.string.food_macro_progress, formatGrams(Math.round(value).toDouble()), goal),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LinearProgressIndicator(
            progress = { if (goal > 0) (value / goal).toFloat().coerceIn(0f, 1f) else 0f },
            color = color,
            trackColor = color.copy(alpha = 0.18f),
            strokeCap = StrokeCap.Round,
            drawStopIndicator = {},
            modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
        )
    }
}

/** Ring + the three macro bars. */
@Composable
fun DaySummaryCard(total: Macros, goals: NutritionGoals, modifier: Modifier = Modifier, footer: @Composable () -> Unit = {}) {
    Card(modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            CalorieRing(total.kcal, goals.kcal)
            Column(Modifier.weight(1f).padding(start = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    stringResource(R.string.food_kcal_progress, formatKcal(total.kcal), goals.kcal),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                MacroBar(stringResource(R.string.food_protein), total.protein, goals.protein, MacroColors.protein)
                MacroBar(stringResource(R.string.food_carbs), total.carbs, goals.carbs, MacroColors.carbs)
                MacroBar(stringResource(R.string.food_fat), total.fat, goals.fat, MacroColors.fat)
            }
        }
        footer()
    }
}
