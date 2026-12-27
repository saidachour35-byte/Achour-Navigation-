package com.achour.navigation.ui

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.os.LocaleListCompat
import net.osmand.plus.OsmandApplication
import net.osmand.plus.R
import net.osmand.plus.activities.MapActivity
import net.osmand.plus.helpers.SupportedLocale
import java.util.Locale

class AchourLanguagePickerActivity : AppCompatActivity() {

    companion object {
        private const val PREFS_NAME = "achour_onboarding"
        private const val KEY_LANGUAGE_SELECTED = "language_selected"
        private const val KEY_SELECTED_LOCALE = "selected_locale"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        if (prefs.getBoolean(KEY_LANGUAGE_SELECTED, false)) {
            openMapActivity(false)
            return
        }

        setContent {
            AchourLanguagePickerScreen(
                onSelectLanguage = { localeCode -> applyLanguageAndContinue(localeCode) }
            )
        }
    }

    private fun applyLanguageAndContinue(localeCode: String) {
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        prefs.edit()
            .putBoolean(KEY_LANGUAGE_SELECTED, true)
            .putString(KEY_SELECTED_LOCALE, localeCode)
            .commit()

        val app = application as OsmandApplication
        app.settings.PREFERRED_LOCALE.set(localeCode)

        val locale = SupportedLocale.parseLocale(localeCode)
        if (locale != null) {
            Locale.setDefault(locale)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.create(locale))
            }
        }

        app.localeHelper.checkPreferredLocale()
        openMapActivity(true)
    }

    private fun openMapActivity(resetTask: Boolean) {
        val target = Intent(this, MapActivity::class.java)
        intent?.extras?.let { target.putExtras(it) }
        if (resetTask) {
            target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        startActivity(target)
        overridePendingTransition(0, 0)
        finish()
    }
}

@Composable
private fun AchourLanguagePickerScreen(
    onSelectLanguage: (String) -> Unit
) {
    val languages = listOf(
        Triple("de", "Deutsch", "DE"),
        Triple("en", "English", "EN"),
        Triple("ar", "العربية", "AR"),
        Triple("tr", "Türkçe", "TR")
    )

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF061B44))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_achour_brand_logo),
                    contentDescription = "Achour Navigation Logo",
                    modifier = Modifier.size(160.dp)
                )

                Spacer(Modifier.height(16.dp))

                Text(
                    text = "Sprache wählen  •  Choose your language\nاختر لغتك  •  Dil seçin",
                    color = Color(0xFFBAE6FD),
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(24.dp))

                Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    languages.forEach { (code, title, badge) ->
                        Surface(
                            onClick = { onSelectLanguage(code) },
                            color = Color(0xFF0B2554),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, Color(0xFF1E3A8A)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(60.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 20.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = title,
                                    color = Color(0xFFF8FAFC),
                                    fontSize = if (code == "ar") 19.sp else 18.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = badge,
                                    color = if (code == "ar") Color(0xFF10B981) else Color(0xFF38BDF8),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(24.dp))

                Text(
                    text = "Jederzeit in den Einstellungen änderbar  •  Change anytime in Settings",
                    color = Color(0xFF64748B),
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
