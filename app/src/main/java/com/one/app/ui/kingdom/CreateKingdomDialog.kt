package com.one.app.ui.kingdom

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.one.app.R
import com.one.app.domain.activity.ActivitySession
import com.one.app.ui.activity.ActivityFormatters

object CreateKingdomDialogTags {
    const val NAME_INPUT = "create_kingdom_name_input"
    const val DESCRIPTION_INPUT = "create_kingdom_description_input"
    const val CONFIRM_BUTTON = "create_kingdom_confirm_button"
    const val ERROR_TEXT = "create_kingdom_error_text"
}

/**
 * Diálogo para fundar um novo Reino a partir de uma atividade sincronizada elegível.
 */
@Composable
fun CreateKingdomDialog(
    eligibleActivities: List<ActivitySession>,
    lockedActivity: ActivitySession? = null,
    isSubmitting: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onConfirm: (sourceActivityClientId: String, name: String, description: String) -> Unit,
) {
    val initialClientId = lockedActivity?.clientId ?: eligibleActivities.firstOrNull()?.clientId.orEmpty()
    var selectedClientId by rememberSaveable(initialClientId) { mutableStateOf(initialClientId) }
    var name by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var localError by rememberSaveable { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = { Text(text = stringResource(R.string.kingdom_create_dialog_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedCard(
                    colors = CardDefaults.outlinedCardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                    ),
                ) {
                    Text(
                        text = stringResource(R.string.kingdom_create_privacy_notice),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp),
                    )
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it.take(40)
                        localError = null
                    },
                    enabled = !isSubmitting,
                    singleLine = true,
                    label = { Text(text = stringResource(R.string.kingdom_name_label)) },
                    placeholder = { Text(text = stringResource(R.string.kingdom_name_placeholder)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(CreateKingdomDialogTags.NAME_INPUT),
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it.take(160) },
                    enabled = !isSubmitting,
                    maxLines = 3,
                    label = { Text(text = stringResource(R.string.kingdom_description_label)) },
                    placeholder = { Text(text = stringResource(R.string.kingdom_description_placeholder)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(CreateKingdomDialogTags.DESCRIPTION_INPUT),
                )

                if (lockedActivity == null) {
                    Text(
                        text = stringResource(R.string.kingdom_select_activity_label),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (eligibleActivities.isEmpty()) {
                        Text(
                            text = stringResource(R.string.kingdom_no_eligible_activities),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    } else {
                        eligibleActivities.forEach { session ->
                            val selected = session.clientId == selectedClientId
                            OutlinedCard(
                                border = BorderStroke(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = !isSubmitting) { selectedClientId = session.clientId },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    RadioButton(selected = selected, onClick = null, enabled = !isSubmitting)
                                    Column {
                                        Text(
                                            text = session.type.displayName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = "${ActivityFormatters.formatDistanceKm(session.totalDistanceMeters)} • ${ActivityFormatters.formatDuration(session.activeDurationMillis)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Text(
                        text = stringResource(
                            R.string.kingdom_locked_activity_summary,
                            lockedActivity.type.displayName,
                            ActivityFormatters.formatDistanceKm(lockedActivity.totalDistanceMeters),
                            ActivityFormatters.formatDuration(lockedActivity.activeDurationMillis),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                (localError ?: errorMessage)?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag(CreateKingdomDialogTags.ERROR_TEXT),
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    when {
                        trimmed.length < 3 -> localError = "Informe um nome com pelo menos 3 caracteres."
                        selectedClientId.isBlank() -> localError = "Selecione uma atividade sincronizada."
                        else -> onConfirm(selectedClientId, trimmed, description.trim())
                    }
                },
                enabled = !isSubmitting && selectedClientId.isNotBlank(),
                modifier = Modifier.testTag(CreateKingdomDialogTags.CONFIRM_BUTTON),
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .size(16.dp)
                            .padding(end = 6.dp),
                        strokeWidth = 2.dp,
                    )
                }
                Text(text = stringResource(R.string.kingdom_create_confirm_button))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) {
                Text(text = stringResource(R.string.activity_finish_dialog_cancel))
            }
        },
    )
}
