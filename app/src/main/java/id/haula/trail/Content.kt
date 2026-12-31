package id.haula.trail

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

@Composable
fun Content(d: Destination) {
    when (d.page) {
        Screen.FINDER -> Finder()
        Screen.FIELD_OPTIONS -> FieldOptions()
        Screen.GRAPHICS -> GraphicsPage()
        Screen.ORIENT -> OrientationPage()
        Screen.DRILL -> TrainingPage()
        Screen.SAFETY -> SafetyPage()
        Screen.ALERTS -> AlertSettings()
        Screen.LOADOUT -> Loadout(d.id)
        Screen.REPLAY -> Replay(d.id)
        Screen.VISITED -> Visited()
        Screen.HOME -> Home()
        Screen.MAP -> MapPage(d)
        Screen.TRACK -> TrackPage()
        Screen.GEAR -> Inventory()
        Screen.ME -> Personal()
        Screen.PLANS -> Plans()
        Screen.EDIT_PLAN -> PlanEditor(d)
        Screen.PLAN -> PlanPage(d.id, d.extra == "checks")
        Screen.PACK -> PackPage(d.id, d.extra)
        Screen.KIT -> KitRowEditor(d.id, d.extra)
        Screen.COSTS -> ExpensePage(d.id)
        Screen.FOOD -> FoodPage(d.id)
        Screen.GEAR_FORM -> GearEditor(d)
        Screen.GEAR_ITEM -> GearPage(d.id)
        Screen.ANALYSIS -> GearAnalytics()
        Screen.PEAKS -> PeaksPage()
        Screen.PEAK -> PeakPage(d.id)
        Screen.ROUTES -> RouteLibrary()
        Screen.ROUTE -> RoutePage(d.id)
        Screen.EXPLORE -> RouteExplorer(d)
        Screen.FIELD -> FieldKit(d)
        Screen.PIN -> PinEditor(d)
        Screen.PINS -> PinLibrary()
        Screen.HISTORY -> History()
        Screen.REPORT -> Report(d.id)
        Screen.JOURNAL -> Journal(d.id)
        Screen.STATS -> Statistics()
        Screen.SETTINGS -> Settings()
        Screen.BACKUP -> BackupPage()
        Screen.DEVICE -> Diagnostics()
        Screen.ABOUT -> About()
        Screen.PREP -> Prepare(d)
        Screen.EDIT_ROUTE -> RouteEditor(d)
        Screen.TERRAIN -> TerrainView(d)
        Screen.EARTH_VIEW -> EarthScreen(d)
    }
}
