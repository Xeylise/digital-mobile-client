package com.example.homework2.ui.fragments.main

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.fragment.app.Fragment

class PlaceholderFragment : Fragment() {

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val textView = TextView(requireContext())
        textView.text = arguments?.getString("name") ?: "Placeholder"
        textView.setTextColor(resources.getColor(android.R.color.white, null))
        textView.gravity = android.view.Gravity.CENTER
        return textView
    }

    companion object {
        fun newInstance(name: String) = PlaceholderFragment().apply {
            arguments = Bundle().apply {
                putString("name", name)
            }
        }
    }
}