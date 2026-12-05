package com.example.homework2.ui.fragments.main

import android.app.AlertDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.homework2.R
import com.example.homework2.databinding.FragmentMoreBinding
import com.example.homework2.ui.viewmodel.KycStatus
import com.example.homework2.ui.viewmodel.UserViewModel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class MoreFragment : Fragment() {

    private var _binding: FragmentMoreBinding? = null
    private val binding get() = _binding!!
    private val viewModel: UserViewModel by activityViewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentMoreBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupMenuItems()
        viewModel.refreshNotifications()

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.kycStatus.collectLatest { status ->
                updateKycMenuItem(status)
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.unreadCount.collectLatest { count ->
                if (count > 0) {
                    binding.itemNotifications.tvBadge.visibility = View.VISIBLE
                    binding.itemNotifications.tvBadge.text = count.toString()
                } else {
                    binding.itemNotifications.tvBadge.visibility = View.GONE
                }
            }
        }

        binding.itemNotifications.root.setOnClickListener {
            showNotificationsDialog()
        }

        binding.itemLogout.root.setOnClickListener {
            findNavController().navigate(R.id.action_moreFragment_to_logoutFragment)
        }
    }

    private fun setupMenuItems() {
        binding.itemNotifications.tvTitle.text = "Notifications"
        binding.itemNotifications.ivIcon.setImageResource(android.R.drawable.ic_popup_reminder)

        binding.itemSettings.tvTitle.text = "Settings"
        binding.itemSettings.ivIcon.setImageResource(android.R.drawable.ic_menu_preferences)

        binding.itemBetHistory.tvTitle.text = "Bet History"
        binding.itemBetHistory.ivIcon.setImageResource(android.R.drawable.ic_menu_recent_history)

        binding.itemLogout.tvTitle.text = "Logout"
        binding.itemLogout.tvTitle.setTextColor(resources.getColor(android.R.color.holo_red_dark, null))
        binding.itemLogout.ivIcon.setImageResource(android.R.drawable.ic_lock_power_off)
        binding.itemLogout.ivIcon.imageTintList = android.content.res.ColorStateList.valueOf(
            resources.getColor(android.R.color.holo_red_dark, null)
        )
    }

    private fun showNotificationsDialog() {
        val list = viewModel.notifications.value
        val msg = if (list.isEmpty()) {
            "No tienes notificaciones en este momento."
        } else {
            list.joinToString("\n\n") { n ->
                val stateTag = if (n.isRead) "" else "[NEW] "
                "$stateTag${n.title}\n${n.message}"
            }
        }
        AlertDialog.Builder(requireContext())
            .setTitle("Notifications")
            .setMessage(msg)
            .setPositiveButton("Mark all read") { _, _ ->
                viewModel.markAllNotificationsRead()
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun updateKycMenuItem(status: KycStatus) {
        if (status != KycStatus.NOT_STARTED) {
            binding.itemKyc.tvTitle.text = "Verification status"
            binding.itemKyc.ivIcon.setImageResource(android.R.drawable.ic_menu_view)
            binding.itemKyc.root.setOnClickListener {
                findNavController().navigate(R.id.action_moreFragment_to_verificationStatusFragment)
            }
        } else {
            binding.itemKyc.tvTitle.text = "Start KYC"
            binding.itemKyc.ivIcon.setImageResource(android.R.drawable.ic_menu_edit)
            binding.itemKyc.root.setOnClickListener {
                findNavController().navigate(R.id.action_moreFragment_to_startKycFragment)
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
