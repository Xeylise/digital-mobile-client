package com.example.homework2.ui.fragments.main

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.example.homework2.databinding.ItemMatchCardBinding

class MatchAdapter : RecyclerView.Adapter<MatchAdapter.MatchViewHolder>() {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MatchViewHolder {
        val binding = ItemMatchCardBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return MatchViewHolder(binding)
    }

    override fun onBindViewHolder(holder: MatchViewHolder, position: Int) {
        // Static data for now as in the original design
    }

    override fun getItemCount(): Int = 2

    class MatchViewHolder(binding: ItemMatchCardBinding) : RecyclerView.ViewHolder(binding.root)
}