package io.github.bluscream.displaytweaks.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuite
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldLayout
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScope
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Room for the longest label. */
private val MIN_ITEM = 80.dp

/** Android's own bar or rail, which scrolls when there are more items than fit. */
@Composable
fun ScrollingNavigation(
    count: Int,
    selected: Int,
    modifier: Modifier = Modifier,
    items: NavigationSuiteScope.() -> Unit,
    content: @Composable () -> Unit,
) {
    val type = NavigationSuiteScaffoldDefaults.calculateFromAdaptiveInfo(currentWindowAdaptiveInfoV2())
    val scroll = rememberScrollState()
    // Shows the neighbours too, so that it is clear that there are more.
    LaunchedEffect(selected, count, scroll.maxValue) {
        if (scroll.maxValue != Int.MAX_VALUE) scroll.animateScrollTo(scroll.maxValue * selected / (count - 1))
    }
    Surface(modifier) {
        NavigationSuiteScaffoldLayout(
            navigationSuite = {
                BoxWithConstraints {
                    val (width, height) = maxWidth to maxHeight
                    if (type == NavigationSuiteType.NavigationBar) {
                        Box(Modifier.horizontalScroll(scroll)) {
                            NavigationSuite(Modifier.width(maxOf(width, MIN_ITEM * count)), type, content = items)
                        }
                    } else {
                        Box(Modifier.verticalScroll(scroll)) {
                            NavigationSuite(Modifier.heightIn(min = height), type, content = items)
                        }
                    }
                }
            },
            layoutType = type,
            content = content,
        )
    }
}
