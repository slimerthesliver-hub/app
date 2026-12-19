package com.one.app.ui.creation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.one.app.R
import com.one.app.domain.CharacterGender
import com.one.app.domain.CharacterNameValidator
import com.one.app.domain.CharacterRepository
import com.one.app.domain.Race
import com.one.app.ui.character.illustrationRes
import com.one.app.ui.theme.OneTheme

object CharacterCreationTestTags {
    const val CREATION_LIST = "character_creation_list"
    const val NAME_INPUT = "character_name_input"
    const val NAME_ERROR = "character_name_error"
    const val RACE_ERROR = "character_race_error"
    const val SAVE_ERROR = "character_save_error"
    const val CONFIRM_BUTTON = "confirm_character_button"

    fun genderChip(gender: CharacterGender): String = "gender_chip_${gender.storageKey}"
    fun raceCard(race: Race): String = "race_card_${race.storageKey}"
}

@Composable
fun CharacterCreationRoute(
    characterRepository: CharacterRepository,
    onCharacterCreated: () -> Unit,
    onOpenAuth: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    viewModel: CharacterCreationViewModel = viewModel(
        factory = CharacterCreationViewModel.factory(characterRepository),
    ),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                CharacterCreationEvent.CharacterCreated -> onCharacterCreated()
            }
        }
    }

    CharacterCreationScreen(
        uiState = uiState,
        onNameChange = viewModel::onNameChange,
        onGenderSelected = viewModel::onGenderSelected,
        onRaceSelected = viewModel::onRaceSelected,
        onConfirmClick = viewModel::onConfirmClick,
        onOpenAuth = onOpenAuth,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CharacterCreationScreen(
    uiState: CharacterCreationUiState,
    onNameChange: (String) -> Unit,
    onRaceSelected: (Race) -> Unit,
    onConfirmClick: () -> Unit,
    onGenderSelected: (CharacterGender) -> Unit = {},
    onOpenAuth: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(text = stringResource(R.string.creation_screen_title))
                },
            )
        },
        bottomBar = {
            Surface(
                tonalElevation = 3.dp,
                shadowElevation = 6.dp,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    if (uiState.saveError) {
                        Text(
                            text = stringResource(R.string.creation_save_error),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier
                                .padding(bottom = 8.dp)
                                .testTag(CharacterCreationTestTags.SAVE_ERROR),
                        )
                    }
                    Button(
                        onClick = onConfirmClick,
                        enabled = !uiState.isSaving,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag(CharacterCreationTestTags.CONFIRM_BUTTON),
                    ) {
                        if (uiState.isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier
                                    .size(18.dp)
                                    .padding(end = 8.dp),
                                strokeWidth = 2.dp,
                            )
                            Text(text = stringResource(R.string.creation_saving_button))
                        } else {
                            Text(text = stringResource(R.string.creation_confirm_button))
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .selectableGroup()
                .testTag(CharacterCreationTestTags.CREATION_LIST),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(
                    text = stringResource(R.string.creation_screen_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (onOpenAuth != null) {
                    androidx.compose.material3.TextButton(
                        onClick = onOpenAuth,
                        modifier = Modifier.padding(top = 4.dp),
                    ) {
                        Text(text = stringResource(R.string.creation_already_have_account))
                    }
                }
            }

            item {
                CharacterNameField(
                    name = uiState.name,
                    nameError = uiState.nameError,
                    enabled = !uiState.isSaving,
                    onNameChange = onNameChange,
                )
            }

            item {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.creation_gender_section_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CharacterGender.entries.forEach { gender ->
                        FilterChip(
                            selected = uiState.selectedGender == gender,
                            onClick = { onGenderSelected(gender) },
                            enabled = !uiState.isSaving,
                            label = { Text(text = gender.displayName) },
                            modifier = Modifier.testTag(CharacterCreationTestTags.genderChip(gender)),
                        )
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.creation_race_section_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                if (uiState.raceError) {
                    Text(
                        text = stringResource(R.string.creation_race_error_required),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .testTag(CharacterCreationTestTags.RACE_ERROR),
                    )
                }
            }

            items(
                items = Race.entries,
                key = { it.storageKey },
            ) { race ->
                RaceOptionCard(
                    race = race,
                    gender = uiState.selectedGender,
                    selected = uiState.selectedRace == race,
                    enabled = !uiState.isSaving,
                    onSelect = { onRaceSelected(race) },
                )
            }
        }
    }
}

@Composable
private fun CharacterNameField(
    name: String,
    nameError: CharacterNameError?,
    enabled: Boolean,
    onNameChange: (String) -> Unit,
) {
    val trimmedLength = name.trim().length
    val errorText = when (nameError) {
        CharacterNameError.EMPTY -> stringResource(R.string.creation_name_error_empty)
        CharacterNameError.TOO_LONG -> stringResource(
            R.string.creation_name_error_too_long,
            CharacterNameValidator.MAX_LENGTH,
        )
        CharacterNameError.LINE_BREAK -> stringResource(R.string.creation_name_error_line_break)
        null -> null
    }

    OutlinedTextField(
        value = name,
        onValueChange = onNameChange,
        enabled = enabled,
        singleLine = true,
        isError = errorText != null,
        label = { Text(text = stringResource(R.string.creation_name_label)) },
        placeholder = { Text(text = stringResource(R.string.creation_name_placeholder)) },
        supportingText = {
            if (errorText != null) {
                Text(
                    text = errorText,
                    modifier = Modifier.testTag(CharacterCreationTestTags.NAME_ERROR),
                )
            } else {
                Text(
                    text = stringResource(
                        R.string.creation_name_counter,
                        trimmedLength,
                        CharacterNameValidator.MAX_LENGTH,
                    ),
                )
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag(CharacterCreationTestTags.NAME_INPUT),
    )
}

@Composable
private fun RaceOptionCard(
    race: Race,
    gender: CharacterGender,
    selected: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit,
) {
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    OutlinedCard(
        border = BorderStroke(
            width = if (selected) 2.5.dp else 1.dp,
            color = borderColor,
        ),
        colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent),
        modifier = Modifier
            .fillMaxWidth()
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onSelect,
            )
            .testTag(CharacterCreationTestTags.raceCard(race)),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(id = race.illustrationRes(gender)),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = if (selected) 0.50f else 0.58f),
                                Color.Black.copy(alpha = if (selected) 0.74f else 0.80f),
                            ),
                        ),
                    ),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = null,
                            enabled = enabled,
                            colors = RadioButtonDefaults.colors(
                                selectedColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedColor = Color.White.copy(alpha = 0.85f),
                            ),
                        )
                        Text(
                            text = race.displayNameFor(gender),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                    }
                    if (selected) {
                        Badge {
                            Text(
                                text = stringResource(R.string.creation_race_selected_badge),
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                    }
                }
                Text(
                    text = race.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.92f),
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun CharacterCreationScreenPreview() {
    OneTheme {
        CharacterCreationScreen(
            uiState = CharacterCreationUiState(
                name = "Thorin",
                selectedRace = Race.ANAO,
            ),
            onNameChange = {},
            onRaceSelected = {},
            onConfirmClick = {},
        )
    }
}
