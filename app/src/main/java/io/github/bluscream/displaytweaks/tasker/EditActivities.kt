package io.github.bluscream.displaytweaks.tasker

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.bluscream.displaytweaks.R
import io.github.bluscream.displaytweaks.automation.AutomationStore
import io.github.bluscream.displaytweaks.automation.Command
import io.github.bluscream.displaytweaks.automation.Param
import io.github.bluscream.displaytweaks.automation.textBundle
import io.github.bluscream.displaytweaks.ui.DisplayTweaksTheme
import io.github.bluscream.displaytweaks.ui.Section

private const val TIMEOUT_MILLIS = 20_000

private fun ComponentActivity.show(title: Int, content: @Composable ColumnScope.() -> Unit) {
    enableEdgeToEdge()
    setContent {
        DisplayTweaksTheme {
            Scaffold { insets ->
                Column(
                    Modifier.fillMaxWidth().padding(insets).verticalScroll(rememberScrollState()).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(stringResource(title), style = MaterialTheme.typography.headlineMedium)
                    content()
                }
            }
        }
    }
}

/** "NIGHT_MODE" becomes "Night mode". */
private fun Enum<*>.readable() = name.replace('_', ' ').lowercase().replaceFirstChar(Char::uppercase)

@Composable
private fun <T : Enum<T>> Choice(entries: List<T>, selected: T, onSelect: (T) -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        entries.forEach { FilterChip(it == selected, onClick = { onSelect(it) }, label = { Text(it.readable()) }) }
    }

/** Tasker opens this to set up an action. */
class ActionActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val saved = intent.textBundle(Plugin.EXTRA_BUNDLE)
        val automation = AutomationStore.of(this)
        show(R.string.plugin_action) {
            var command by remember {
                mutableStateOf(Command.entries.firstOrNull { it.name == saved?.get(Plugin.COMMAND) } ?: Command.NIGHT_MODE)
            }
            var values by remember {
                mutableStateOf(command.params.mapNotNull { p -> saved?.get(p.name)?.let { p.name to it } }.toMap())
            }
            val settings by automation.settings.collectAsStateWithLifecycle()
            Section(stringResource(R.string.plugin_what)) {
                Choice(Command.entries, command) {
                    command = it
                    values = emptyMap()
                }
            }
            if (command.params.isNotEmpty()) {
                Section(stringResource(R.string.plugin_values)) {
                    command.params.forEach { param ->
                        Value(param, values[param.name].orEmpty()) {
                            values = if (it.isEmpty()) values - param.name else values + (param.name to it)
                        }
                    }
                    Text(stringResource(R.string.plugin_variables), style = MaterialTheme.typography.bodySmall)
                }
            }
            if (command.needsAuth && !settings.enabled) {
                Section(stringResource(R.string.automation)) {
                    Text(stringResource(R.string.plugin_automation_off))
                    Button(onClick = { automation.update { copy(enabled = true) } }) {
                        Text(stringResource(R.string.automation_allow))
                    }
                }
            }
            Button(onClick = { save(command, values) }, enabled = command.accepts(values, ::isVariable)) {
                Text(stringResource(R.string.save))
            }
        }
    }

    private fun save(command: Command, values: Map<String, String>) {
        val blurb = (listOf(command.readable()) + values.map { "${it.key}: ${it.value}" }).joinToString(", ")
        val token = AutomationStore.of(this).settings.value.token
        setResult(
            RESULT_OK,
            Intent().putExtra(Plugin.EXTRA_BUNDLE, Plugin.action(command, values, token))
                .putExtra(Plugin.EXTRA_BLURB, blurb).putExtra(Plugin.EXTRA_TIMEOUT, TIMEOUT_MILLIS),
        )
        finish()
    }
}

@Composable
private fun Value(param: Param, text: String, onChange: (String) -> Unit) = when (param) {
    is Param.Percent -> OutlinedTextField(
        text, onChange, Modifier.fillMaxWidth(), singleLine = true,
        label = { Text("${param.name} (${param.range.first}–${param.range.last})") },
    )
    is Param.OneOf -> {
        OutlinedTextField(text, onChange, Modifier.fillMaxWidth(), singleLine = true, label = { Text(param.name) })
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            param.options.forEach { FilterChip(it == text, onClick = { onChange(it) }, label = { Text(it) }) }
        }
    }
}

/** Tasker opens this to set up a condition. */
class ConditionActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val saved = intent.textBundle(Plugin.EXTRA_BUNDLE)?.get(Plugin.CONDITION)
        show(R.string.plugin_condition) {
            var condition by remember {
                mutableStateOf(Condition.entries.firstOrNull { it.name == saved } ?: Condition.NIGHT_MODE)
            }
            Section(stringResource(R.string.plugin_what)) { Choice(Condition.entries, condition) { condition = it } }
            Button(onClick = { save(condition) }) { Text(stringResource(R.string.save)) }
        }
    }

    private fun save(condition: Condition) {
        setResult(
            RESULT_OK,
            Intent().putExtra(Plugin.EXTRA_BUNDLE, Bundle().apply { putString(Plugin.CONDITION, condition.name) })
                .putExtra(Plugin.EXTRA_BLURB, condition.readable()),
        )
        finish()
    }
}
