package app.flyrecorder.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/** 10-level corner radius scale (mirrors Figma radius variables). */
object Radius {
    val None = 0.dp
    val Xs = 4.dp
    val S = 8.dp
    val M = 12.dp
    val L = 16.dp
    val Li = 20.dp
    val Xl = 28.dp
    val Xli = 32.dp
    val Xxl = 48.dp
    val Full = 999.dp
}

/** Spacing scale (mirrors Figma space variables). */
object Space {
    val S2 = 2.dp
    val S4 = 4.dp
    val S8 = 8.dp
    val S12 = 12.dp
    val S16 = 16.dp
    val S20 = 20.dp
    val S24 = 24.dp
    val S32 = 32.dp
}

/** Semantic shape pairings from the design system. */
object Shapes {
    val Card = RoundedCornerShape(Radius.Xl)
    val Hero = RoundedCornerShape(Radius.Xli)
    val Tile = RoundedCornerShape(Radius.L)
    val ChipResting = RoundedCornerShape(18.dp)
    val ChipActive = RoundedCornerShape(22.dp)
    val Pill = RoundedCornerShape(Radius.Full)

    /** Segmented list: outer corners 20, inner corners 4. */
    fun segmented(index: Int, count: Int): RoundedCornerShape {
        val top = if (index == 0) Radius.Li else Radius.Xs
        val bottom = if (index == count - 1) Radius.Li else Radius.Xs
        return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
    }
}
