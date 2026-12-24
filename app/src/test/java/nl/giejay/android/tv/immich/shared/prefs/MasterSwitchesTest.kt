package nl.giejay.android.tv.immich.shared.prefs

import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import nl.giejay.mediaslider.model.MetaDataType
import nl.giejay.mediaslider.overlay.OverlayField
import nl.giejay.mediaslider.overlay.OverlayLayout
import nl.giejay.mediaslider.overlay.OverlayZone
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MasterSwitchesTest {

    @Before
    fun setUp() {
        PreferenceManager.init(ApplicationProvider.getApplicationContext())
        val fields = listOf(
            MetaDataType.DATE,
            MetaDataType.TIME,
            MetaDataType.CURRENT_DATE,
            MetaDataType.CITY,
            MetaDataType.COUNTRY,
            MetaDataType.DESCRIPTION,
        )
        val layout = OverlayLayout(zones = mapOf(OverlayZone.BOTTOM_LEFT to fields.map { OverlayField(it) }))
        PreferenceManager.save(SLIDER_OVERLAY_LAYOUT, layout)
        PreferenceManager.save(SCREENSAVER_OVERLAY_LAYOUT, layout)
        PreferenceManager.save(SCREENSAVER_USES_SLIDER_OVERLAY, false)
        PreferenceManager.save(SHOW_DATES, true)
        PreferenceManager.save(SHOW_LOCATION, true)
    }

    private fun shownFields(screen: MetaDataScreen): List<MetaDataType> =
        PreferenceManager.resolveOverlayLayout(screen).fieldsIn(OverlayZone.BOTTOM_LEFT).map { it.type }

    @Test
    fun hidesEveryDateFieldInViewerAndScreensaver() {
        PreferenceManager.save(SHOW_DATES, false)
        MetaDataScreen.entries.forEach { screen ->
            assertThat(shownFields(screen))
                .containsExactly(MetaDataType.CITY, MetaDataType.COUNTRY, MetaDataType.DESCRIPTION)
        }
    }

    @Test
    fun hidesCityAndCountryInViewerAndScreensaver() {
        PreferenceManager.save(SHOW_LOCATION, false)
        MetaDataScreen.entries.forEach { screen ->
            assertThat(shownFields(screen)).containsNoneOf(MetaDataType.CITY, MetaDataType.COUNTRY)
            assertThat(shownFields(screen)).contains(MetaDataType.DATE)
        }
    }

    @Test
    fun keepsTheConfiguredLayoutWhenBothAreOn() {
        assertThat(shownFields(MetaDataScreen.VIEWER)).hasSize(6)
    }
}
