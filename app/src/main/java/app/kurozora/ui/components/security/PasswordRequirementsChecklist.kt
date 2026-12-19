package app.kurozora.ui.components.security

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurozora.core.util.PasswordPolicyValidator
import app.kurozora.ui.R
import app.kurozora.ui.theme.LocalKurozoraColors

/**
 * Live password policy checklist matching `kurozora-web`'s `ValidatePassword` rules
 * (5-255 characters, uppercase letter, digit, and special character).
 */
@Composable
fun PasswordRequirementsChecklist(
    password: String,
    modifier: Modifier = Modifier,
) {
    val result = PasswordPolicyValidator.evaluate(password)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PasswordRuleRow(
            satisfied = result.hasValidLength,
            label = stringResource(R.string.auth_password_rule_length),
        )
        PasswordRuleRow(
            satisfied = result.hasUppercase,
            label = stringResource(R.string.auth_password_rule_uppercase),
        )
        PasswordRuleRow(
            satisfied = result.hasDigit,
            label = stringResource(R.string.auth_password_rule_number),
        )
        PasswordRuleRow(
            satisfied = result.hasSpecialChar,
            label = stringResource(R.string.auth_password_rule_special),
        )
    }
}

@Composable
private fun PasswordRuleRow(
    satisfied: Boolean,
    label: String,
) {
    val colors = LocalKurozoraColors.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            imageVector = if (satisfied) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (satisfied) colors.successGreen else colors.textSecondary,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = label,
            color = if (satisfied) colors.textPrimary else colors.textSecondary,
            fontSize = 12.sp,
            lineHeight = 16.sp,
        )
    }
}
