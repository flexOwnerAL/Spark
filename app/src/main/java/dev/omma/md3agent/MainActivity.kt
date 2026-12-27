package dev.omma.md3agent

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.omma.md3agent.ui.avatar.ProvideAgentLook
import dev.omma.md3agent.ui.haptics.ProvideHaptics
import dev.omma.md3agent.ui.keyboard.KeyboardGuard
import dev.omma.md3agent.ui.locale.AppLocale
import dev.omma.md3agent.ui.navigation.AppNavHost
import dev.omma.md3agent.system.share.SharedIntake
import dev.omma.md3agent.ui.navigation.LaunchTarget
import dev.omma.md3agent.ui.theme.AssistantTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val pendingChatId = MutableStateFlow<String?>(null)
    private val pendingTarget = MutableStateFlow<LaunchTarget?>(null)
    private val pendingShare = MutableStateFlow<SharedIntake?>(null)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) consume(intent)
        setContent {
            val chatToOpen by pendingChatId.collectAsStateWithLifecycle()
            val target by pendingTarget.collectAsStateWithLifecycle()
            val shared by pendingShare.collectAsStateWithLifecycle()
            AssistantTheme {
                ProvideAgentLook {
                    ProvideHaptics {
                        KeyboardGuard()
                        var splashVisible by remember { mutableStateOf(savedInstanceState == null) }
                        LaunchedEffect(Unit) { delay(1500); splashVisible = false }
                        Box(Modifier.fillMaxSize()) {
                        AppNavHost(
                            chatToOpen = chatToOpen,
                            onChatOpened = { pendingChatId.value = null },
                            target = target,
                            onTargetHandled = { pendingTarget.value = null },
                            shared = shared,
                            onSharedHandled = { pendingShare.value = null },
                        )
                        AnimatedVisibility(
                            visible = splashVisible,
                            enter = fadeIn(),
                            exit = fadeOut(),
                        ) {
                            Box(
                                Modifier.fillMaxSize().background(Color.Black),
                                contentAlignment = Alignment.Center,
                            ) {
                                var grown by remember { mutableStateOf(false) }
                                LaunchedEffect(Unit) { grown = true }
                                val scale by androidx.compose.animation.core.animateFloatAsState(
                                    targetValue = if (grown) 1f else 0.18f,
                                    animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.72f, stiffness = 260f),
                                    label = "sparkGrow",
                                )
                                val alpha by androidx.compose.animation.core.animateFloatAsState(
                                    targetValue = if (grown) 1f else 0f,
                                    animationSpec = androidx.compose.animation.core.tween(450),
                                    label = "sparkAlpha",
                                )
                                Image(
                                    painter = painterResource(R.drawable.spark_splash),
                                    contentDescription = null,
                                    modifier = Modifier.size(320.dp).scale(scale).alpha(alpha),
                                )
                            }
                        }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        consume(intent)
    }

    private fun consume(intent: Intent?) {
        intent?.getStringExtra(EXTRA_CHAT_ID)?.let { pendingChatId.value = it }
        LaunchTarget.parse(intent?.getStringExtra(EXTRA_TARGET))?.let { pendingTarget.value = it }
        SharedIntake.parse(intent)?.let { pendingShare.value = it }
        val container = (application as App).container
        intent?.data?.takeIf(container.mcpSignIn::isCallback)?.let { callback ->
            container.applicationScope.launch { container.mcpSignIn.complete(callback) }
        }
        intent?.data?.takeIf(container.gmailSignIn::isCallback)?.let { callback ->
            container.applicationScope.launch { container.gmailSignIn.complete(callback) }
        }
    }

    companion object {
        const val EXTRA_CHAT_ID = "dev.omma.md3agent.extra.CHAT_ID"
        const val EXTRA_TARGET = "dev.omma.md3agent.extra.TARGET"

        fun targetIntent(context: Context, target: LaunchTarget): Intent =
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(EXTRA_TARGET, target.name)

        fun chatIntent(context: Context, chatId: String?): Intent =
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .apply { chatId?.let { putExtra(EXTRA_CHAT_ID, it) } }
    }
}
