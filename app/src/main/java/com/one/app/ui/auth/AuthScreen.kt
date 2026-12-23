package com.one.app.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.one.app.R
import com.one.app.domain.CharacterRepository
import com.one.app.domain.auth.AuthRepository
import com.one.app.sync.SyncOrchestrator
import com.one.app.tracking.ActivityWorkScheduler
import com.one.app.ui.privacy.PrivacyPolicyDialog

object AuthTestTags {
    const val EMAIL_INPUT = "auth_email_input"
    const val PASSWORD_INPUT = "auth_password_input"
    const val SUBMIT_BUTTON = "auth_submit_button"
    const val ERROR_TEXT = "auth_error_text"
    const val INFO_TEXT = "auth_info_text"
    const val SIGN_IN_CHIP = "auth_mode_sign_in"
    const val SIGN_UP_CHIP = "auth_mode_sign_up"
    const val PRIVACY_POLICY_BUTTON = "auth_privacy_policy_button"
}

@Composable
fun AuthRoute(
    authRepository: AuthRepository,
    characterRepository: CharacterRepository,
    syncOrchestrator: SyncOrchestrator,
    workScheduler: ActivityWorkScheduler,
    onNavigateHome: () -> Unit,
    onNavigateCharacterCreation: () -> Unit,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    viewModel: AuthViewModel = viewModel(
        factory = AuthViewModel.factory(
            authRepository = authRepository,
            characterRepository = characterRepository,
            syncOrchestrator = syncOrchestrator,
            workScheduler = workScheduler,
        ),
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                AuthNavigationEvent.NavigateHome -> onNavigateHome()
                AuthNavigationEvent.NavigateCharacterCreation -> onNavigateCharacterCreation()
            }
        }
    }

    AuthScreen(
        uiState = uiState,
        onModeSelected = viewModel::onModeSelected,
        onEmailChange = viewModel::onEmailChange,
        onPasswordChange = viewModel::onPasswordChange,
        onSubmitClick = viewModel::onSubmitClick,
        onBackClick = onBack,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthScreen(
    uiState: AuthUiState,
    onModeSelected: (AuthMode) -> Unit,
    onEmailChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onSubmitClick: () -> Unit,
    onBackClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var showPrivacyDialog by rememberSaveable { mutableStateOf(false) }

    if (showPrivacyDialog) {
        PrivacyPolicyDialog(onDismiss = { showPrivacyDialog = false })
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(R.string.auth_screen_title)) },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.auth_welcome_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilterChip(
                    selected = uiState.mode == AuthMode.SIGN_IN,
                    onClick = { onModeSelected(AuthMode.SIGN_IN) },
                    label = { Text(text = stringResource(R.string.auth_mode_sign_in)) },
                    modifier = Modifier.testTag(AuthTestTags.SIGN_IN_CHIP),
                )
                FilterChip(
                    selected = uiState.mode == AuthMode.SIGN_UP,
                    onClick = { onModeSelected(AuthMode.SIGN_UP) },
                    label = { Text(text = stringResource(R.string.auth_mode_sign_up)) },
                    modifier = Modifier.testTag(AuthTestTags.SIGN_UP_CHIP),
                )
            }

            OutlinedTextField(
                value = uiState.email,
                onValueChange = onEmailChange,
                enabled = !uiState.isLoading,
                singleLine = true,
                label = { Text(text = stringResource(R.string.auth_email_label)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(AuthTestTags.EMAIL_INPUT),
            )

            OutlinedTextField(
                value = uiState.password,
                onValueChange = onPasswordChange,
                enabled = !uiState.isLoading,
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                label = { Text(text = stringResource(R.string.auth_password_label)) },
                supportingText = { Text(text = stringResource(R.string.auth_password_hint)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(AuthTestTags.PASSWORD_INPUT),
            )

            uiState.errorMessage?.let { error ->
                Text(
                    text = error,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.testTag(AuthTestTags.ERROR_TEXT),
                )
            }

            uiState.infoMessage?.let { info ->
                Text(
                    text = info,
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.testTag(AuthTestTags.INFO_TEXT),
                )
            }

            Button(
                onClick = onSubmitClick,
                enabled = !uiState.isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(AuthTestTags.SUBMIT_BUTTON),
            ) {
                if (uiState.isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .size(18.dp)
                            .padding(end = 8.dp),
                        strokeWidth = 2.dp,
                    )
                    Text(text = stringResource(R.string.auth_loading_button))
                } else {
                    Text(
                        text = stringResource(
                            if (uiState.mode == AuthMode.SIGN_IN) {
                                R.string.auth_submit_sign_in
                            } else {
                                R.string.auth_submit_sign_up
                            },
                        ),
                    )
                }
            }

            if (onBackClick != null) {
                OutlinedButton(
                    onClick = onBackClick,
                    enabled = !uiState.isLoading,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = stringResource(R.string.auth_back_button))
                }
            }

            TextButton(
                onClick = { showPrivacyDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(AuthTestTags.PRIVACY_POLICY_BUTTON),
            ) {
                Text(text = stringResource(R.string.privacy_policy_button))
            }
        }
    }
}
