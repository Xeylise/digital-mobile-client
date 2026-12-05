package com.example.homework2.ui.fragments.main

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.homework2.R
import com.example.homework2.databinding.FragmentHomeBinding
import com.example.homework2.ui.viewmodel.KycStatus
import com.example.homework2.ui.viewmodel.UserViewModel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!
    private val viewModel: UserViewModel by activityViewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.rvMatches.layoutManager = LinearLayoutManager(requireContext(), LinearLayoutManager.HORIZONTAL, false)
        binding.rvMatches.adapter = MatchAdapter()

        viewModel.refreshKycStatus()

        binding.btnStartKyc.setOnClickListener {
            val st = viewModel.kycStatus.value
            if (st == KycStatus.PENDING || st == KycStatus.IN_REVIEW) {
                findNavController().navigate(R.id.verificationStatusFragment)
            } else {
                findNavController().navigate(R.id.action_homeFragment_to_startKycFragment)
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.kycStatus.collectLatest { status ->
                updateKycBanner(status)
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.username.collectLatest { username ->
                binding.tvGreeting.text = "Hi, $username \uD83D\uDC4B"
            }
        }
    }

    private fun updateKycBanner(status: KycStatus) {
        when (status) {
            KycStatus.COMPLETED -> {
                binding.tvKycTitle.text = "KYC verified"
                binding.tvKycTitle.setTextColor(resources.getColor(R.color.win_arena_green, null))
                binding.tvKycSubtitle.text = "Your account is fully verified."
                binding.btnStartKyc.visibility = View.GONE
                binding.cvKycBanner.setCardBackgroundColor(resources.getColor(R.color.win_arena_green_translucent, null))
                binding.ivKycIcon.setImageResource(android.R.drawable.checkbox_on_background)
                binding.ivKycIcon.imageTintList = android.content.res.ColorStateList.valueOf(resources.getColor(R.color.win_arena_green, null))
            }
            KycStatus.PENDING, KycStatus.IN_REVIEW -> {
                binding.tvKycTitle.text = if (status == KycStatus.IN_REVIEW) "KYC In Review" else "KYC Pending"
                binding.tvKycTitle.setTextColor(resources.getColor(R.color.white, null))
                binding.tvKycSubtitle.text = "Your verification is currently being processed."
                binding.btnStartKyc.text = "View Status"
                binding.btnStartKyc.visibility = View.VISIBLE
                binding.cvKycBanner.setCardBackgroundColor(resources.getColor(R.color.win_arena_surface, null))
                binding.ivKycIcon.setImageResource(android.R.drawable.ic_menu_recent_history)
                binding.ivKycIcon.imageTintList = android.content.res.ColorStateList.valueOf(resources.getColor(R.color.win_arena_purple, null))
            }
            KycStatus.ACTION_REQUIRED, KycStatus.REJECTED -> {
                binding.tvKycTitle.text = if (status == KycStatus.REJECTED) "KYC Rejected" else "Action Required"
                binding.tvKycTitle.setTextColor(resources.getColor(android.R.color.holo_red_light, null))
                binding.tvKycSubtitle.text = "Please submit new documents to complete verification."
                binding.btnStartKyc.text = "Resubmit KYC"
                binding.btnStartKyc.visibility = View.VISIBLE
                binding.cvKycBanner.setCardBackgroundColor(resources.getColor(R.color.win_arena_surface, null))
                binding.ivKycIcon.setImageResource(android.R.drawable.ic_dialog_alert)
                binding.ivKycIcon.imageTintList = android.content.res.ColorStateList.valueOf(resources.getColor(android.R.color.holo_red_light, null))
            }
            KycStatus.NOT_STARTED -> {
                binding.tvKycTitle.text = "Complete your KYC"
                binding.tvKycTitle.setTextColor(resources.getColor(R.color.white, null))
                binding.tvKycSubtitle.text = "Verify your identity to unlock all features."
                binding.btnStartKyc.text = "Start KYC"
                binding.btnStartKyc.visibility = View.VISIBLE
                binding.cvKycBanner.setCardBackgroundColor(resources.getColor(R.color.win_arena_surface, null))
                binding.ivKycIcon.setImageResource(android.R.drawable.ic_menu_myplaces)
                binding.ivKycIcon.imageTintList = android.content.res.ColorStateList.valueOf(resources.getColor(R.color.win_arena_purple, null))
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
