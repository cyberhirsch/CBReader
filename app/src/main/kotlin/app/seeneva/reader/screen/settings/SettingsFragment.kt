/*
 *  This file is part of Seeneva Android Reader
 *
 *  This program is free software: you can redistribute it and/or modify
 *  it under the terms of the GNU General Public License as published by
 *  the Free Software Foundation, either version 3 of the License, or
 *  (at your option) any later version.
 *
 *  This program is distributed in the hope that it will be useful,
 *  but WITHOUT ANY WARRANTY; without even the implied warranty of
 *  MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 *  GNU General Public License for more details.
 *
 *  You should have received a copy of the GNU General Public License
 *  along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package app.seeneva.reader.screen.settings

import android.os.Bundle
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.commit
import androidx.lifecycle.lifecycleScope
import app.seeneva.reader.R
import app.seeneva.reader.binding.getValue
import app.seeneva.reader.binding.viewBinding
import app.seeneva.reader.databinding.FragmentSettingsBinding
import app.seeneva.reader.logic.ComicsSettings
import app.seeneva.reader.logic.LibraryGroup
import app.seeneva.reader.logic.entity.configuration.FitMode
import app.seeneva.reader.logic.entity.configuration.ViewerConfig
import app.seeneva.reader.logic.usecase.ViewerConfigUseCase
import app.seeneva.reader.screen.MainActivity
import app.seeneva.reader.screen.about.AboutAppFragment
import app.seeneva.reader.update.UpdateChecker
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

/**
 * App settings: how pages are shown in the viewer and how the library is grouped.
 * It also opens the About screen.
 */
class SettingsFragment : Fragment(R.layout.fragment_settings) {
    private val viewBinding by viewBinding(FragmentSettingsBinding::bind)

    private val configUseCase by inject<ViewerConfigUseCase>()
    private val settings by inject<ComicsSettings>()

    /**
     * Last saved viewer config. null while it is not loaded yet
     */
    private var config: ViewerConfig? = null

    /**
     * Close the About screen by the back button
     */
    private val aboutBackCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            childFragmentManager.popBackStack()
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, aboutBackCallback)

        childFragmentManager.addOnBackStackChangedListener(::onAboutVisibilityChanged)
        onAboutVisibilityChanged()

        viewBinding.aboutButton.setOnClickListener {
            childFragmentManager.commit {
                setReorderingAllowed(true)
                replace(R.id.aboutContainer, AboutAppFragment::class.java, null)
                addToBackStack(null)
            }
        }

        UpdateChecker(requireContext()).also { updateChecker ->
            viewBinding.updateSwitch.isChecked = updateChecker.enabled

            viewBinding.updateSwitch.setOnCheckedChangeListener { _, checked ->
                updateChecker.enabled = checked
            }
        }

        viewBinding.updateButton.setOnClickListener {
            (requireActivity() as MainActivity).checkForUpdateNow()
        }

        viewBinding.groupGroup.check(
            when (settings.getLibraryGroup()) {
                LibraryGroup.NONE -> R.id.groupNone
                LibraryGroup.SERIES -> R.id.groupSeries
                LibraryGroup.YEAR -> R.id.groupYear
            }
        )

        viewBinding.groupGroup.setOnCheckedChangeListener { _, checkedId ->
            settings.saveLibraryGroup(
                when (checkedId) {
                    R.id.groupSeries -> LibraryGroup.SERIES
                    R.id.groupYear -> LibraryGroup.YEAR
                    else -> LibraryGroup.NONE
                }
            )
        }

        viewLifecycleOwner.lifecycleScope.launch {
            val loadedConfig = configUseCase.getConfig()

            config = loadedConfig

            showConfig(loadedConfig)

            // Listen to changes only after the saved config was shown
            viewBinding.fitModeGroup.setOnCheckedChangeListener { _, checkedId ->
                saveConfig {
                    it.copy(
                        fitMode = when (checkedId) {
                            R.id.fitWidth -> FitMode.WIDTH
                            R.id.fitHeight -> FitMode.HEIGHT
                            else -> FitMode.PAGE
                        }
                    )
                }
            }

            viewBinding.doublePageSwitch.setOnCheckedChangeListener { _, checked ->
                saveConfig { it.copy(doublePage = checked) }
            }

            viewBinding.keepScreenOnSwitch.setOnCheckedChangeListener { _, checked ->
                saveConfig { it.copy(keepScreenOn = checked) }
            }

            viewBinding.ttsSwitch.setOnCheckedChangeListener { _, checked ->
                saveConfig { it.copy(tts = checked) }
            }
        }
    }

    override fun onDestroyView() {
        childFragmentManager.removeOnBackStackChangedListener(::onAboutVisibilityChanged)
        super.onDestroyView()
    }

    private fun showConfig(config: ViewerConfig) {
        viewBinding.fitModeGroup.check(
            when (config.fitMode) {
                FitMode.PAGE -> R.id.fitPage
                FitMode.WIDTH -> R.id.fitWidth
                FitMode.HEIGHT -> R.id.fitHeight
            }
        )

        viewBinding.doublePageSwitch.isChecked = config.doublePage
        viewBinding.keepScreenOnSwitch.isChecked = config.keepScreenOn
        viewBinding.ttsSwitch.isChecked = config.tts
    }

    private fun saveConfig(change: (ViewerConfig) -> ViewerConfig) {
        val newConfig = change(config ?: return)

        if (newConfig == config) {
            return
        }

        config = newConfig

        viewLifecycleOwner.lifecycleScope.launch { configUseCase.saveConfig(newConfig) }
    }

    private fun onAboutVisibilityChanged() {
        val aboutShown = childFragmentManager.backStackEntryCount > 0

        aboutBackCallback.isEnabled = aboutShown

        view?.findViewById<View>(R.id.settingsScrollView)?.isVisible = !aboutShown
    }
}
