package su.xash.engine.util

import android.content.Context
import android.text.format.Formatter
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.textview.MaterialTextView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import su.xash.engine.R

fun createDownloadProgressView(ctx: Context, initialStatus: String): Triple<LinearLayout, TextView, LinearProgressIndicator> {
	val dp = ctx.resources.displayMetrics.density
	val padH = (24 * dp).toInt()
	val padB = (8 * dp).toInt()
	val topMargin = (16 * dp).toInt()

	val container = LinearLayout(ctx).apply {
		orientation = LinearLayout.VERTICAL
		setPadding(padH, 0, padH, padB)
	}
	val statusText = MaterialTextView(ctx).apply {
		text = initialStatus
	}
	val progressBar = LinearProgressIndicator(ctx).apply {
		isIndeterminate = true
		layoutParams = LinearLayout.LayoutParams(
			ViewGroup.LayoutParams.MATCH_PARENT,
			ViewGroup.LayoutParams.WRAP_CONTENT,
		).apply {
			this.topMargin = topMargin
		}
	}
	container.addView(statusText, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
	container.addView(progressBar)
	return Triple(container, statusText, progressBar)
}

fun showDownloadProgressDialog(
	ctx: Context,
	titleRes: Int,
	cancelable: Boolean,
	scope: CoroutineScope,
	download: suspend ((Long, Long) -> Unit) -> Result<Unit>,
	onSuccess: (() -> Unit)? = null,
) {
	val (view, statusText, progressBar) = createDownloadProgressView(ctx, ctx.getString(R.string.downloading))

	val dialog = MaterialAlertDialogBuilder(ctx)
		.setTitle(titleRes)
		.setView(view)
		.setCancelable(cancelable)
		.apply {
			if (cancelable)
				setNegativeButton(android.R.string.cancel) { d, _ -> d.dismiss() }
		}
		.create()

	dialog.show()

	val job = scope.launch {
		val result = download { downloaded, total ->
			val downloadedStr = Formatter.formatShortFileSize(ctx, downloaded)
			if (total > 0) {
				progressBar.isIndeterminate = false
				progressBar.progress = (downloaded * 100 / total).toInt()
				val totalStr = Formatter.formatShortFileSize(ctx, total)
				statusText.text = ctx.getString(R.string.download_progress, downloadedStr, totalStr)
			} else {
				statusText.text = ctx.getString(R.string.download_progress_unknown, downloadedStr)
			}
		}

		if (!dialog.isShowing)
			return@launch

		dialog.dismiss()

		if (result.isSuccess) {
			onSuccess?.invoke()
		} else {
			MaterialAlertDialogBuilder(ctx)
				.setTitle(R.string.download_failed)
				.setMessage(result.exceptionOrNull()?.message
					?: ctx.getString(R.string.download_error))
				.setPositiveButton(android.R.string.ok, null)
				.show()
		}
	}

	if (cancelable)
		dialog.setOnDismissListener { job.cancel() }
}
