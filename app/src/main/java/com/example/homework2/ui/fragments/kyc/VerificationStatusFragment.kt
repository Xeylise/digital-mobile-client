package com.example.homework2.ui.fragments.kyc

import android.app.AlertDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.homework2.R
import com.example.homework2.databinding.FragmentVerificationStatusBinding
import com.example.homework2.databinding.ViewStatusStepBinding
import com.example.homework2.ui.viewmodel.KycStatus
import com.example.homework2.ui.viewmodel.UserViewModel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class VerificationStatusFragment : Fragment() {

    private var _binding: FragmentVerificationStatusBinding? = null
    private val binding get() = _binding!!
    private val viewModel: UserViewModel by activityViewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentVerificationStatusBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnBack.setOnClickListener {
            findNavController().popBackStack()
        }

        binding.tvBackHome.setOnClickListener {
            findNavController().navigate(R.id.homeFragment)
        }

        binding.btnRefresh.setOnClickListener {
            viewModel.refreshKycStatus()
        }

        viewLifecycleOwner.lifecycleScope.launch {
            combine(viewModel.kycStatus, viewModel.decisionNotes) { status, notes ->
                status to notes
            }.collectLatest { (status, notes) ->
                updateStatus(status, notes)
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewModel.kycError.collectLatest { err ->
                if (!err.isNullOrBlank()) {
                    Toast.makeText(requireContext(), err, Toast.LENGTH_SHORT).show()
                    viewModel.clearKycError()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshKycStatus()
    }

    private fun updateStatus(status: KycStatus, notes: String) {
        val isPending = status != KycStatus.NOT_STARTED
        val isInReview = status == KycStatus.IN_REVIEW ||
            status == KycStatus.ACTION_REQUIRED ||
            status == KycStatus.REJECTED ||
            status == KycStatus.COMPLETED
        val isRejectedOrAction = status == KycStatus.ACTION_REQUIRED || status == KycStatus.REJECTED
        val isCompleted = status == KycStatus.COMPLETED

        updateStep(binding.stepPending, "Pending", isPending, true)
        updateStep(binding.stepInReview, "In review", isInReview, true)

        val finalLabel = when (status) {
            KycStatus.REJECTED -> "Verification rejected"
            KycStatus.ACTION_REQUIRED -> "Action required"
            else -> "Completed"
        }
        updateStep(
            binding.stepCompleted,
            finalLabel,
            isCompleted || isRejectedOrAction,
            false,
            hasInfo = isCompleted || isRejectedOrAction,
            isError = isRejectedOrAction
        )

        if (isCompleted) {
            binding.tvSuccessMsg.visibility = View.VISIBLE
            binding.tvSuccessMsg.text = notes.ifBlank { "Verification approved. Your account is active." }
            binding.tvSuccessMsg.setTextColor(resources.getColor(R.color.win_arena_green, null))
        } else if (isRejectedOrAction) {
            binding.tvSuccessMsg.visibility = View.VISIBLE
            binding.tvSuccessMsg.text = notes.ifBlank { "Additional documents or corrections are required." }
            binding.tvSuccessMsg.setTextColor(resources.getColor(android.R.color.holo_red_light, null))
        } else {
            binding.tvSuccessMsg.visibility = View.GONE
        }

        binding.stepCompleted.flInfo.setOnClickListener {
            val title = if (isRejectedOrAction) finalLabel else "Completed"
            val msg = notes.ifBlank {
                if (isRejectedOrAction) "Please upload new documents to continue." else "Your account is verified."
            }
            AlertDialog.Builder(requireContext())
                .setTitle(title)
                .setMessage(msg)
                .setPositiveButton("OK", null)
                .show()
        }

        binding.stepPending.vDivider.setBackgroundColor(
            resources.getColor(if (isInReview) R.color.win_arena_green else R.color.win_arena_surface, null)
        )
        binding.stepInReview.vDivider.setBackgroundColor(
            resources.getColor(
                when {
                    isCompleted -> R.color.win_arena_green
                    isRejectedOrAction -> android.R.color.holo_red_dark
                    else -> R.color.win_arena_surface
                },
                null
            )
        )
    }

    private fun updateStep(
        stepBinding: ViewStatusStepBinding,
        label: String,
        isDone: Boolean,
        showDivider: Boolean,
        hasInfo: Boolean = false,
        isError: Boolean = false
    ) {
        stepBinding.tvStepLabel.text = label
        stepBinding.tvStepLabel.setTextColor(
            resources.getColor(
                when {
                    isError -> android.R.color.holo_red_light
                    isDone -> R.color.white
                    else -> R.color.win_arena_gray
                },
                null
            )
        )
        stepBinding.flCircle.setBackgroundResource(
            when {
                isError -> R.drawable.rounded_surface_error
                isDone -> R.drawable.circle_green
                else -> R.drawable.circle_dark_gray
            }
        )
        stepBinding.ivCheck.visibility = if (isDone) View.VISIBLE else View.GONE
        stepBinding.vDivider.visibility = if (showDivider) View.VISIBLE else View.GONE
        stepBinding.flInfo.visibility = if (hasInfo && isDone) View.VISIBLE else View.GONE
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
