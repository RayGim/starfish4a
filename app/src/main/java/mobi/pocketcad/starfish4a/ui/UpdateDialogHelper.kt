package mobi.pocketcad.starfish4a.ui

import android.content.Intent
import android.net.Uri
import androidx.fragment.app.Fragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import mobi.pocketcad.starfish4a.R
import mobi.pocketcad.starfish4a.viewmodel.UpdateCheckResult

fun Fragment.showAppUpdateDialog(
    update: UpdateCheckResult.UpdateAvailable,
    onLater: (() -> Unit)? = null
) {
    val release = update.release
    val releaseNotes = release.body.trim()
    val message = buildString {
        append(getString(R.string.update_available_message_short, release.tagName))
        if (releaseNotes.isNotEmpty()) {
            append("\n\n")
            append(getString(R.string.update_release_notes_header))
            append("\n")
            append(releaseNotes)
        }
    }

    MaterialAlertDialogBuilder(requireContext())
        .setTitle(R.string.update_available)
        .setMessage(message)
        .setPositiveButton(R.string.action_download_apk) { dialog, _ ->
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(update.apkDownloadUrl)))
            dialog.dismiss()
        }
        .setNeutralButton(R.string.action_release_page) { dialog, _ ->
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.htmlUrl)))
            dialog.dismiss()
        }
        .setNegativeButton(R.string.action_later) { dialog, _ ->
            dialog.dismiss()
            onLater?.invoke()
        }
        .show()
}
