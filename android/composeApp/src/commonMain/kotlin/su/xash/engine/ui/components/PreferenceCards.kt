package su.xash.engine.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import su.xash.engine.shared.resources.Res
import su.xash.engine.shared.resources.ic_baseline_restart_alt_24
import su.xash.engine.ui.theme.HlGrey
import su.xash.engine.ui.theme.HlOrange

@Composable
fun TextPreferenceCard(
	title: String,
	summary: String? = null,
	enabled: Boolean = true,
	onClick: (() -> Unit)? = null,
	modifier: Modifier = Modifier,
) {
	Card(
		modifier = modifier
			.fillMaxWidth()
			.padding(horizontal = 8.dp)
			.then(if (enabled && onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
		colors = CardDefaults.cardColors(containerColor = HlGrey),
	) {
		Column(
			modifier = Modifier
				.fillMaxWidth()
				.padding(10.dp)
		) {
			Text(
				text = title,
				style = MaterialTheme.typography.titleMedium,
			)
			if (!summary.isNullOrEmpty()) {
				Text(
					text = summary,
					style = MaterialTheme.typography.bodyMedium,
					color = MaterialTheme.colorScheme.onSurfaceVariant,
				)
			}
		}
	}
}

@Composable
fun SwitchPreferenceCard(
	title: String,
	checked: Boolean,
	onCheckedChange: (Boolean) -> Unit,
	modifier: Modifier = Modifier,
) {
	Card(
		modifier = modifier
			.fillMaxWidth()
			.padding(horizontal = 8.dp)
			.clickable { onCheckedChange(!checked) },
		colors = CardDefaults.cardColors(containerColor = HlGrey),
	) {
		Row(
			modifier = Modifier
				.fillMaxWidth()
				.padding(10.dp),
			verticalAlignment = Alignment.CenterVertically,
		) {
			Text(
				text = title,
				style = MaterialTheme.typography.titleMedium,
				modifier = Modifier.weight(1f),
			)
			Spacer(Modifier.width(8.dp))
			Switch(
				checked = checked,
				onCheckedChange = onCheckedChange,
			)
		}
	}
}

@Composable
fun GamePathPreferenceCard(
	title: String,
	summary: String,
	isResetEnabled: Boolean,
	onClick: () -> Unit,
	onResetClick: () -> Unit,
	modifier: Modifier = Modifier,
) {
	Card(
		modifier = modifier
			.fillMaxWidth()
			.padding(horizontal = 8.dp)
			.clickable(onClick = onClick),
		colors = CardDefaults.cardColors(containerColor = HlGrey),
	) {
		Row(
			modifier = Modifier
				.fillMaxWidth()
				.padding(10.dp),
			verticalAlignment = Alignment.CenterVertically,
		) {
			Column(modifier = Modifier.weight(1f)) {
				Text(
					text = title,
					style = MaterialTheme.typography.titleMedium,
				)
				Text(
					text = summary,
					style = MaterialTheme.typography.bodyMedium,
					color = MaterialTheme.colorScheme.onSurfaceVariant,
				)
			}
			if (isResetEnabled) {
				Spacer(Modifier.width(8.dp))
				IconButton(onClick = onResetClick) {
					Icon(
						painter = painterResource(Res.drawable.ic_baseline_restart_alt_24),
						contentDescription = null,
						tint = HlOrange,
					)
				}
			}
		}
	}
}

@Composable
fun PlainPreferenceRow(
	title: String,
	summary: String? = null,
	enabled: Boolean = true,
	onClick: (() -> Unit)? = null,
	modifier: Modifier = Modifier,
) {
	Column(
		modifier = modifier
			.fillMaxWidth()
			.then(if (enabled && onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
			.padding(horizontal = 16.dp, vertical = 14.dp)
	) {
		Text(
			text = title,
			style = MaterialTheme.typography.titleMedium,
		)
		if (!summary.isNullOrEmpty()) {
			Text(
				text = summary,
				style = MaterialTheme.typography.bodyMedium,
				color = MaterialTheme.colorScheme.onSurfaceVariant,
			)
		}
	}
}
