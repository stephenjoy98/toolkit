package io.github.stephenjoy98.toolkit.ui.widgets

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.stephenjoy98.common.haptics.tapped
import io.github.stephenjoy98.toolkit.ui.ToolkitTheme

/**
 * Why Toolkit asks Health Connect for data. Health Connect opens this from its permission screens (its "privacy
 * policy" link, action `androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE`; Android 14 reaches it through the
 * `ViewPermissionUsageActivity` alias). Health Connect refuses to show the permission dialog to apps without it.
 */
class HealthRationaleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            ToolkitTheme {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp)) {
                        Text("Why Toolkit reads Health Connect", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            "Toolkit's step counter widget shows today's totals on your home screen: steps, and whichever of distance, " +
                                "calories burned, floors climbed and active minutes you pick.\n\n" +
                                "• It reads only today's totals, and only for what the widget shows.\n" +
                                "• It never writes anything to Health Connect.\n" +
                                "• The numbers stay on your phone: Toolkit sends them nowhere.\n" +
                                "• \"Access data in the background\" lets the widget refresh every 15 minutes while Toolkit is closed; " +
                                "without it the widget updates when you open Toolkit.\n\n" +
                                "You can take any permission back in Health Connect at any time; the widget then says it needs setting up.",
                            style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 16.dp),
                        )
                        Spacer(Modifier.height(24.dp))
                        Button(onClick = tapped { finish() }) { Text("Close") }
                    }
                }
            }
        }
    }
}
