package app.romevi

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp

interface ProfileActions {
    fun select(id: String)
    fun add(name: String)
    fun rename(id: String, name: String)
    fun delete(id: String)
}

@Composable
fun ProfileRow(profiles: List<Profile>, active: String, actions: ProfileActions) {
    // null: kein Dialog, "": neues Profil, sonst Kennung des bearbeiteten Profils
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    val defaultName = stringResource(R.string.profile_default)

    Column {
        Text(stringResource(R.string.profiles_title), style = MaterialTheme.typography.headlineSmall)
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            profiles.forEach { profile ->
                FilterChip(
                    selected = profile.id == active,
                    onClick = { actions.select(profile.id) },
                    label = { Text(profile.name ?: defaultName) },
                    modifier = Modifier.testTag("profile_${profile.name.orEmpty()}"),
                )
            }
            AssistChip(
                onClick = { editing = "" },
                label = { Text(stringResource(R.string.profile_add)) },
                modifier = Modifier.testTag("profile_add"),
            )
        }
        Text(stringResource(R.string.profiles_hint), style = MaterialTheme.typography.bodySmall)
        TextButton({ editing = active }) { Text(stringResource(R.string.profile_edit)) }
    }

    val id = editing ?: return
    val profile = profiles.find { it.id == id }
    var name by rememberSaveable(id) { mutableStateOf(profile?.name.orEmpty()) }
    AlertDialog(
        onDismissRequest = { editing = null },
        modifier = Modifier.semantics { testTagsAsResourceId = true },
        title = { Text(stringResource(if (profile == null) R.string.profile_new else R.string.profile_edit)) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(MAX_NAME) },
                    label = { Text(stringResource(R.string.profile_name)) },
                    singleLine = true,
                    modifier = Modifier.testTag("profile_name"),
                )
                if (profile != null && profiles.size > 1) {
                    TextButton({
                        editing = null
                        actions.delete(id)
                    }) { Text(stringResource(R.string.profile_delete), color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    editing = null
                    if (profile == null) actions.add(name.trim()) else actions.rename(id, name.trim())
                },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("profile_save"),
            ) { Text(stringResource(R.string.profile_save)) }
        },
        dismissButton = {
            TextButton({ editing = null }) { Text(stringResource(R.string.dialog_cancel)) }
        },
    )
}

private const val MAX_NAME = 20
