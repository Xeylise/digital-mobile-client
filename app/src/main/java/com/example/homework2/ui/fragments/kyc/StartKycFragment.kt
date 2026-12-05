package com.example.homework2.ui.fragments.kyc

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.example.homework2.R
import com.example.homework2.databinding.FragmentStartKycBinding

class StartKycFragment : Fragment() {

    private var _binding: FragmentStartKycBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentStartKycBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnBack.setOnClickListener {
            findNavController().popBackStack()
        }

        binding.reqIdFront.tvBoxTitle.text = "Government ID (Front)"
        binding.reqIdFront.tvBoxSubtitle.text = "Required"
        binding.reqIdFront.ivIcon.setImageResource(android.R.drawable.ic_menu_agenda)

        binding.reqIdBack.tvBoxTitle.text = "Government ID (Back)"
        binding.reqIdBack.tvBoxSubtitle.text = "Required"
        binding.reqIdBack.ivIcon.setImageResource(android.R.drawable.ic_menu_agenda)

        binding.reqAddress.tvBoxTitle.text = "Proof of address"
        binding.reqAddress.tvBoxSubtitle.text = "Required"
        binding.reqAddress.ivIcon.setImageResource(android.R.drawable.ic_menu_agenda)

        binding.btnContinue.setOnClickListener {
            findNavController().navigate(R.id.action_startKycFragment_to_uploadIdFragment)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}