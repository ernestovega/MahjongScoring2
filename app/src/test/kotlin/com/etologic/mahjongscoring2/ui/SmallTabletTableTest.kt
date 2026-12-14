package com.etologic.mahjongscoring2.ui

import android.graphics.Rect
import android.view.View
import android.view.ViewGroup
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.matcher.ViewMatchers.isRoot
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.etologic.mahjongscoring2.R
import com.etologic.mahjongscoring2.business.model.enums.SeatsArrangement
import com.etologic.mahjongscoring2.testutil.GameScenarios
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Android 16 ignores the portrait lock on screens with a smallest width of 600dp or more. A 7" tablet in landscape
 * has only 600dp of height, so the by-seat table must still show every seat and every diffs table in full.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@Config(application = HiltTestApplication::class, qualifiers = SmallTabletTableTest.SMALL_TABLET_LANDSCAPE)
class SmallTabletTableTest : UiTestBase() {

    companion object {
        const val SMALL_TABLET_LANDSCAPE = "w960dp-h600dp-large-notlong-notround-land-hdpi-keyshidden-nonav"
        private val SEATS = listOf(
            R.id.iGameTableSeatEast,
            R.id.iGameTableSeatSouth,
            R.id.iGameTableSeatWest,
            R.id.iGameTableSeatNorth,
        )
    }

    @Test
    fun bySeat() = checkTable("small_tablet_land_table", SeatsArrangement.DOWN, showDiffs = false)

    @Test
    fun bySeatWithDiffs() = checkTable("small_tablet_land_table_diffs", SeatsArrangement.DOWN, showDiffs = true)

    @Test
    fun out() = checkTable("small_tablet_land_table_out", SeatsArrangement.OUT, showDiffs = false)

    private fun checkTable(name: String, arrangement: SeatsArrangement, showDiffs: Boolean) {
        setSeatsArrangement(arrangement)
        seed(GameScenarios.penalties)
        launchApp()
        openGame(GameScenarios.penalties.game.gameId)
        if (showDiffs) onView(withId(R.id.btTableSeatsShowDiffs)).pressAndHold()
        screenshot(name)
        val problems = mutableListOf<String>()
        onView(isRoot()).check { root, _ ->
            val table = root.findViewById<View>(R.id.iTableSeatsBySeat).globalRect()
            val bottomBarTop = root.findViewById<View>(R.id.bottomNavigationView).globalRect().top
            val diffsButton = root.findViewById<View>(R.id.btTableSeatsShowDiffs).globalRect()
            SEATS.forEach { seatId ->
                val seat = root.findViewById<ViewGroup>(seatId)
                seat.shownLeaves().forEach { view ->
                    val rect = view.globalRect()
                    val label = "${root.resources.getResourceEntryName(seatId)}/${view.name()}"
                    // The visible rect is clipped by every parent, its padding included
                    val visible = Rect()
                    val isVisible = view.getGlobalVisibleRect(visible)
                    // getGlobalVisibleRect ignores the padding, but a RelativeLayout also clips its children to it
                    val isCutByPadding = generateSequence(view.parent as? ViewGroup) { it.parent as? ViewGroup }
                        .takeWhile { it != seat.parent }
                        .any { it.clipToPadding && !it.globalRect(padded = true).contains(rect) }
                    // A text squeezed into less height than its lines need is cut too
                    val isTextSqueezed = view is android.widget.TextView && view.layout != null &&
                        view.layout.height > view.height - view.totalPaddingTop - view.totalPaddingBottom + 1
                    val isCut = view.width == 0 || view.height == 0 || !isVisible || isCutByPadding || isTextSqueezed || visible.width() * visible.height() < view.width * view.height * 0.98f
                    if (isCut || !table.contains(rect) || rect.bottom > bottomBarTop) problems += "$label is cut: $rect, visible $visible"
                    if (Rect.intersects(rect, diffsButton)) problems += "$label covers the diffs button"
                }
            }
        }
        if (showDiffs) onView(withId(R.id.btTableSeatsShowDiffs)).release()
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    private fun View.globalRect(padded: Boolean = false): Rect {
        // Rotated seats (OUT) report the unrotated size, so map the bounds through every parent and its rotation
        var view: View? = this
        val matrixBounds = if (padded) {
            android.graphics.RectF(paddingLeft.toFloat(), paddingTop.toFloat(), (width - paddingRight).toFloat(), (height - paddingBottom).toFloat())
        } else {
            android.graphics.RectF(0f, 0f, width.toFloat(), height.toFloat())
        }
        val chain = mutableListOf<View>()
        while (view != null) { chain += view; view = view.parent as? View }
        chain.forEach { v ->
            v.matrix.mapRect(matrixBounds)
            matrixBounds.offset(v.left.toFloat() - v.scrollX, v.top.toFloat() - v.scrollY)
        }
        return Rect(matrixBounds.left.toInt(), matrixBounds.top.toInt(), matrixBounds.right.toInt(), matrixBounds.bottom.toInt())
    }

    private fun View.name(): String =
        if (id != View.NO_ID) resources.getResourceEntryName(id) else (parent as View).name() + "/" + javaClass.simpleName

    private fun ViewGroup.shownLeaves(): List<View> =
        (0 until childCount).map { getChildAt(it) }.filter { it.visibility == View.VISIBLE }.flatMap {
            if (it is ViewGroup) it.shownLeaves() else listOf(it)
        }
}
