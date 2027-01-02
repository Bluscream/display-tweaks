package io.github.bluscream.devicetweaks.apps

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.os.Bundle
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction as Action
import android.widget.Toast
import io.github.bluscream.devicetweaks.R
import io.github.bluscream.devicetweaks.overlay.ServiceAccess
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What to do next on the way to an app on Shizuku-Next's firewall page. */
enum class GuideStep { SEARCH, OPEN_FIREWALL, SCROLL, OPEN_LABS, WAIT }

/** The names of the two places in Shizuku-Next's translations. Its builds don't keep the names of its texts. */
private val LABS = setOf(
    "Labs", "Lab", "Laboratorium", "Laboratórios", "Laboratoře", "Laboratorie", "Laboratoare", "Лабораторії", "Лаборатория",
    "Thử nghiệm", "Kísérleti funkciók", "Funciones experimentales", "Deneysel Özellikler", "Deneysel", "실험실", "實驗室", "实验室",
    "ラボ", "แล็บ", "ميزات تجريبية",
)
private val FIREWALL = setOf(
    "Firewall", "Güvenlik duvarı", "Pare-feu", "Palomuuri", "Cortafuegos", "Brannmur", "Tűzfal", "Tường lửa", "Брандмауэр",
    "Брандмауер", "방화벽", "防火牆", "防火墙", "ファイアウォール", "ไฟร์วอลล์", "ফায়ারওয়াল", "الجدار الناري",
)

private fun isLabs(text: String) = text.trim() in LABS
private fun isFirewall(text: String) = text.trim() in FIREWALL

/** [texts] is everything on the screen. Labs shows its name twice: as the title and in the navigation bar. */
fun nextStep(texts: List<String>, hasSearch: Boolean, canScroll: Boolean): GuideStep = when {
    texts.any(::isFirewall) -> if (hasSearch) GuideStep.SEARCH else GuideStep.OPEN_FIREWALL
    texts.count(::isLabs) > 1 && canScroll -> GuideStep.SCROLL
    texts.any(::isLabs) -> GuideStep.OPEN_LABS
    else -> GuideStep.WAIT
}

/**
 * Opens Shizuku-Next's firewall page and searches it for one app, because no link leads there. It changes nothing on
 * that page, and switches itself off when it is done or after [TIMEOUT_MILLIS].
 */
class FirewallGuide : AccessibilityService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onServiceConnected() {
        val app = target
        target = null
        scope.launch {
            if (app != null && !guide(app)) Toast.makeText(this@FirewallGuide, R.string.firewall_guide_lost, Toast.LENGTH_LONG).show()
            disableSelf()
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) = Unit

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun guide(app: String): Boolean {
        repeat((TIMEOUT_MILLIS / STEP_MILLIS).toInt()) {
            delay(STEP_MILLIS)
            val nodes = rootInActiveWindow?.takeIf { it.packageName == SHIZUKU }?.let(::all).orEmpty()
            val search = nodes.firstOrNull { it.isEditable }
            // The list lies inside of the tabs, which can be swiped sideways.
            val list = nodes.lastOrNull { Action.ACTION_SCROLL_FORWARD in it.actionList && Action.ACTION_SCROLL_RIGHT !in it.actionList }
            when (nextStep(nodes.flatMap(::texts), search != null, list != null)) {
                GuideStep.SEARCH -> if (search != null && type(search, app)) return true
                GuideStep.OPEN_FIREWALL -> click(nodes, ::isFirewall)
                GuideStep.SCROLL -> list?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
                GuideStep.OPEN_LABS -> click(nodes, ::isLabs)
                GuideStep.WAIT -> Unit
            }
        }
        Log.w("FirewallGuide", "Didn't find the page")
        return false
    }

    private fun all(node: AccessibilityNodeInfo): List<AccessibilityNodeInfo> =
        listOf(node) + (0 until node.childCount).mapNotNull(node::getChild).flatMap(::all)

    private fun texts(node: AccessibilityNodeInfo) = listOfNotNull(node.text, node.contentDescription).map { "$it" }.distinct()

    /** The text itself often can't be clicked, only the row or button around it. */
    private fun click(nodes: List<AccessibilityNodeInfo>, isWanted: (String) -> Boolean) = nodes
        .filter { node -> texts(node).any(isWanted) }
        .firstNotNullOfOrNull { node -> generateSequence(node) { it.parent }.take(PARENTS).firstOrNull { it.isClickable } }
        ?.performAction(AccessibilityNodeInfo.ACTION_CLICK)

    private fun type(field: AccessibilityNodeInfo, text: String): Boolean {
        val value = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) }
        return field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, value)
    }

    companion object {
        private const val SHIZUKU = "moe.shizuku.privileged.api"
        private const val TIMEOUT_MILLIS = 12_000L
        private const val STEP_MILLIS = 300L
        private const val PARENTS = 4

        /** The app to look for; without one, the service has nothing to do. */
        @Volatile
        private var target: String? = null

        /** Call it before Shizuku-Next is opened. Returns an error, or null. */
        fun prepare(context: Context, app: String): String? {
            target = app
            return ServiceAccess.enable(context, FirewallGuide::class.java)
        }
    }
}
