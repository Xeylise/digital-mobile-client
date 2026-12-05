package com.example.homework2.ui.fragments.kyc

import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.homework2.R
import com.example.homework2.databinding.FragmentProofOfAddressBinding
import com.example.homework2.ui.viewmodel.UserViewModel
import kotlinx.coroutines.launch

class ProofOfAddressFragment : Fragment() {

    private var _binding: FragmentProofOfAddressBinding? = null
    private val binding get() = _binding!!
    private val viewModel: UserViewModel by activityViewModels()

    private val pickAddressLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val name = resolveFileName(uri)
            viewModel.proofAddressUri = uri
            viewModel.proofAddressName = name
            binding.tvUploadAddressHint.text = "Selected: $name"
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentProofOfAddressBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnBack.setOnClickListener {
            findNavController().popBackStack()
        }

        if (viewModel.proofAddressName.isNotBlank()) {
            binding.tvUploadAddressHint.text = "Selected: ${viewModel.proofAddressName}"
        }

        binding.cardUploadAddress.setOnClickListener {
            pickAddressLauncher.launch(arrayOf("image/*", "application/pdf"))
        }

        binding.btnSend.setOnClickListener {
            if (viewModel.proofAddressUri == null) {
                Toast.makeText(
                    requireContext(),
                    "Selecciona tu comprobante de domicilio",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            viewLifecycleOwner.lifecycleScope.launch {
                val (ok, errMsg) = viewModel.submitAndUploadKyc()
                if (ok) {
                    findNavController().navigate(R.id.action_proofOfAddressFragment_to_documentsSentFragment)
                } else {
                    Toast.makeText(
                        requireContext(),
                        errMsg.ifBlank { "Error al enviar documentos KYC" },
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    private fun resolveFileName(uri: Uri): String {
        if (uri.scheme == "content") {
            requireContext().contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return cursor.getString(idx)
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "proof_of_address.pdf"
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
