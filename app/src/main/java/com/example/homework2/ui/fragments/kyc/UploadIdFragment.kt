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
import androidx.navigation.fragment.findNavController
import com.example.homework2.R
import com.example.homework2.databinding.FragmentUploadIdBinding
import com.example.homework2.ui.viewmodel.UserViewModel

class UploadIdFragment : Fragment() {

    private var _binding: FragmentUploadIdBinding? = null
    private val binding get() = _binding!!
    private val viewModel: UserViewModel by activityViewModels()

    private val pickFrontLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val name = resolveFileName(uri)
            viewModel.frontIdUri = uri
            viewModel.frontIdName = name
            binding.boxIdFront.tvBoxSubtitle.text = "Selected: $name"
        }
    }

    private val pickBackLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val name = resolveFileName(uri)
            viewModel.backIdUri = uri
            viewModel.backIdName = name
            binding.boxIdBack.tvBoxSubtitle.text = "Selected: $name"
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentUploadIdBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnBack.setOnClickListener {
            findNavController().popBackStack()
        }

        binding.boxIdFront.tvBoxTitle.text = "Front of your ID"
        binding.boxIdBack.tvBoxTitle.text = "Back of your ID"

        if (viewModel.frontIdName.isNotBlank()) {
            binding.boxIdFront.tvBoxSubtitle.text = "Selected: ${viewModel.frontIdName}"
        }
        if (viewModel.backIdName.isNotBlank()) {
            binding.boxIdBack.tvBoxSubtitle.text = "Selected: ${viewModel.backIdName}"
        }

        binding.boxIdFront.root.setOnClickListener {
            pickFrontLauncher.launch(arrayOf("image/*", "application/pdf"))
        }

        binding.boxIdBack.root.setOnClickListener {
            pickBackLauncher.launch(arrayOf("image/*", "application/pdf"))
        }

        binding.btnContinue.setOnClickListener {
            if (viewModel.frontIdUri == null || viewModel.backIdUri == null) {
                Toast.makeText(
                    requireContext(),
                    "Selecciona frente y reverso de tu documento",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }
            findNavController().navigate(R.id.action_uploadIdFragment_to_proofOfAddressFragment)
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
        return uri.lastPathSegment?.substringAfterLast('/') ?: "document.jpg"
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
