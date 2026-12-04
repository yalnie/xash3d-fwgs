package su.xash.engine.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import su.xash.engine.platform.GameInfo
import su.xash.engine.shared.resources.Res
import su.xash.engine.shared.resources.ic_baseline_play_arrow_24
import su.xash.engine.shared.resources.ic_baseline_settings_24
import su.xash.engine.ui.theme.HlGrey
import su.xash.engine.ui.theme.HlOrange

@Composable
fun GameCard(
	game: GameInfo,
	showButtons: Boolean = true,
	onLaunchClick: (() -> Unit)? = null,
	onSettingsClick: (() -> Unit)? = null,
	modifier: Modifier = Modifier,
) {
	Card(
		modifier = modifier
			.fillMaxWidth()
			.then(if (onLaunchClick != null) Modifier.clickable(onClick = onLaunchClick) else Modifier),
		colors = CardDefaults.cardColors(containerColor = HlGrey),
	) {
		Box(
			modifier = Modifier
				.fillMaxWidth()
				.height(128.dp)
		) {
			if (game.cover != null) {
				Image(
					bitmap = game.cover,
					contentDescription = null,
					contentScale = ContentScale.Crop,
					modifier = Modifier.fillMaxSize(),
				)
			}

			// Title badge (bottom-start)
			Card(
				modifier = Modifier
					.align(Alignment.BottomStart)
					.padding(8.dp)
					.height(48.dp)
					.then(if (showButtons) Modifier.padding(end = 88.dp) else Modifier),
				colors = CardDefaults.cardColors(containerColor = HlGrey),
			) {
				Row(
					modifier = Modifier
						.fillMaxHeight()
						.padding(10.dp),
					verticalAlignment = Alignment.CenterVertically,
				) {
					if (game.icon != null) {
						Image(
							bitmap = game.icon,
							contentDescription = null,
							contentScale = ContentScale.Fit,
							modifier = Modifier.size(28.dp),
						)
						Spacer(Modifier.width(8.dp))
					}
					Text(
						text = game.title,
						style = MaterialTheme.typography.titleMedium,
						maxLines = 1,
						overflow = TextOverflow.Ellipsis,
						modifier = Modifier.widthIn(min = 0.dp),
					)
				}
			}

			// Action buttons (bottom-end)
			if (showButtons) {
				Card(
					modifier = Modifier
						.align(Alignment.BottomEnd)
						.padding(end = 8.dp, bottom = 8.dp),
					colors = CardDefaults.cardColors(containerColor = HlGrey),
				) {
					Row(verticalAlignment = Alignment.CenterVertically) {
						IconButton(
							onClick = { onLaunchClick?.invoke() },
							modifier = Modifier.size(40.dp),
						) {
							Icon(
								painter = painterResource(Res.drawable.ic_baseline_play_arrow_24),
								contentDescription = null,
								tint = HlOrange,
								modifier = Modifier.size(24.dp),
							)
						}
						IconButton(
							onClick = { onSettingsClick?.invoke() },
							modifier = Modifier.size(40.dp),
						) {
							Icon(
								painter = painterResource(Res.drawable.ic_baseline_settings_24),
								contentDescription = null,
								tint = HlOrange,
								modifier = Modifier.size(24.dp),
							)
						}
					}
				}
			}
		}
	}
}
