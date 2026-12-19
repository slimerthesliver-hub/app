package com.one.app.ui.privacy

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.one.app.R

/**
 * Resumo transparente de privacidade e tratamento de localização acessível diretamente no app.
 */
@Composable
fun PrivacyPolicyDialog(
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = stringResource(R.string.privacy_dialog_title))
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PrivacySection(
                    title = stringResource(R.string.privacy_section_collected_title),
                    body = stringResource(R.string.privacy_section_collected_body),
                )
                PrivacySection(
                    title = stringResource(R.string.privacy_section_location_title),
                    body = stringResource(R.string.privacy_section_location_body),
                )
                PrivacySection(
                    title = stringResource(R.string.privacy_section_security_title),
                    body = stringResource(R.string.privacy_section_security_body),
                )
                PrivacySection(
                    title = stringResource(R.string.privacy_section_deletion_title),
                    body = stringResource(R.string.privacy_section_deletion_body),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.privacy_dialog_close))
            }
        },
    )
}

@Composable
private fun PrivacySection(
    title: String,
    body: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
