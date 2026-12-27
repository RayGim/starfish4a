package mobi.pocketcad.starfish4a.ui.fragments

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.fragment.app.Fragment
import androidx.lifecycle.asLiveData
import mobi.pocketcad.starfish4a.R
import mobi.pocketcad.starfish4a.repository.ExtensionsRepository
import mobi.pocketcad.starfish4a.repository.OctoPrintHandlerRepository
import mobi.pocketcad.starfish4a.ui.views.ExtensionView
import org.koin.android.ext.android.inject

class ExtensionsFragment : Fragment() {
    val octoPrintHandlerRepository: OctoPrintHandlerRepository by inject()
    val extensionsRepository: ExtensionsRepository by inject()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?): View? {
        return inflater.inflate(R.layout.fragment_extensions, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val extensionsList = view.findViewById<LinearLayout>(R.id.extensionsList)
        val extensionsCard = view.findViewById<View>(R.id.extensionsCard)

        extensionsRepository.getValidExtensions()
        extensionsRepository.extensionsState.asLiveData().observe(viewLifecycleOwner) {
            extensionsList.removeAllViews()
            it.forEach {
                val extensionView = ExtensionView(requireContext(), extensionsRepository)
                extensionsList.addView(extensionView)
                extensionView.setExtensionDescription(it)
            }
        }

        extensionsCard.setOnClickListener {
            val i = Intent(Intent.ACTION_VIEW)
            i.data = Uri.parse("https://github.com/feelfreelinux/octo4a/wiki/Extensions-system")
            startActivity(i)
        }
    }
}