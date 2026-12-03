package com.masud.keyboard.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.masud.keyboard.R

/** FR-60: enable the keyboard, make it the default, then try it in test fields. */
@Composable
fun OnboardingScreen(
    status: SetupStatus,
    onEnable: () -> Unit,
    onChooseDefault: () -> Unit,
    modifier: Modifier = Modifier,
    /** Opens the language list; English is built in, Bangla and the rest are downloads. */
    onAddLanguages: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Image(painterResource(R.drawable.ic_quil_mark), contentDescription = null, modifier = Modifier.size(64.dp))
        Text(stringResource(R.string.onboarding_title), style = MaterialTheme.typography.headlineMedium)
        Text(
            stringResource(R.string.onboarding_privacy),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        StepCard(
            number = 1,
            title = R.string.step_enable_title,
            body = R.string.step_enable_body,
            done = status.enabled,
            available = true,
        ) {
            Button(onClick = onEnable) { Text(stringResource(R.string.step_enable_action)) }
        }

        StepCard(
            number = 2,
            title = R.string.step_default_title,
            body = R.string.step_default_body,
            done = status.isDefault,
            available = status.enabled,
        ) {
            Button(onClick = onChooseDefault, enabled = status.enabled) {
                Text(stringResource(R.string.step_default_action))
            }
        }

        val tryStep = if (onAddLanguages != null) 4 else 3
        if (onAddLanguages != null) {
            StepCard(
                number = 3,
                title = R.string.step_languages_title,
                body = R.string.step_languages_body,
                // Optional and never finished: more languages can always be added from here.
                done = false,
                available = true,
            ) {
                OutlinedButton(onClick = onAddLanguages) { Text(stringResource(R.string.step_languages_action)) }
            }
        }

        StepCard(
            number = tryStep,
            title = R.string.step_try_title,
            body = R.string.step_try_body,
            done = false,
            available = status.isDefault,
        ) {
            TryFields(enabled = status.isDefault)
        }

        if (status.isDefault) {
            Text(stringResource(R.string.all_set), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun StepCard(
    number: Int,
    @StringRes title: Int,
    @StringRes body: Int,
    done: Boolean,
    available: Boolean,
    action: @Composable () -> Unit,
) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StepBadge(number, done, available)
                Text(
                    stringResource(title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 12.dp),
                )
            }
            Text(stringResource(body), style = MaterialTheme.typography.bodyMedium)
            if (done) {
                Text(
                    stringResource(R.string.step_done),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelLarge,
                )
            } else {
                action()
            }
        }
    }
}

@Composable
private fun StepBadge(number: Int, done: Boolean, available: Boolean) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = CircleShape,
        color = when {
            done -> colors.primary
            available -> colors.primaryContainer
            else -> colors.surfaceVariant
        },
        modifier = Modifier.size(28.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = if (done) "✓" else number.toString(),
                color = if (done) colors.onPrimary else colors.onPrimaryContainer,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

/** One field per keyboard type, to check field-type layouts (FR-03) on a real device. */
@Composable
private fun TryFields(enabled: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        TryField(R.string.try_text, KeyboardType.Text, enabled)
        TryField(R.string.try_email, KeyboardType.Email, enabled)
        TryField(R.string.try_url, KeyboardType.Uri, enabled)
        TryField(R.string.try_number, KeyboardType.Number, enabled)
        TryField(R.string.try_phone, KeyboardType.Phone, enabled)
        TryField(R.string.try_password, KeyboardType.Password, enabled)
    }
}

@Composable
private fun TryField(@StringRes label: Int, type: KeyboardType, enabled: Boolean) {
    val state = rememberTextFieldState()
    val options = KeyboardOptions(
        keyboardType = type,
        imeAction = if (type == KeyboardType.Text) ImeAction.Default else ImeAction.Next,
        capitalization = if (type == KeyboardType.Text) KeyboardCapitalization.Sentences else KeyboardCapitalization.None,
    )
    if (type == KeyboardType.Password) {
        OutlinedSecureTextField(
            state = state,
            label = { Text(stringResource(label)) },
            enabled = enabled,
            keyboardOptions = options,
            modifier = Modifier.fillMaxWidth().visibleAboveKeyboard(),
        )
    } else {
        OutlinedTextField(
            state = state,
            label = { Text(stringResource(label)) },
            enabled = enabled,
            lineLimits = if (type == KeyboardType.Text) {
                TextFieldLineLimits.MultiLine(maxHeightInLines = 4)
            } else {
                TextFieldLineLimits.SingleLine
            },
            keyboardOptions = options,
            modifier = Modifier.fillMaxWidth().visibleAboveKeyboard(),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun OnboardingPreview() {
    QuilTheme {
        OnboardingScreen(SetupStatus(enabled = true, isDefault = false), onEnable = {}, onChooseDefault = {})
    }
}
