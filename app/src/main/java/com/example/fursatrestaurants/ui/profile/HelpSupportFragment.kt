package com.example.fursatrestaurants.ui.profile

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.transition.AutoTransition
import android.transition.TransitionManager
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.example.fursatrestaurants.R
import com.example.fursatrestaurants.databinding.FragmentHelpSupportBinding
import com.example.fursatrestaurants.ui.common.back
import com.google.android.material.card.MaterialCardView

private data class HelpFaq(val question: String, val answer: String)

class HelpSupportFragment : Fragment(R.layout.fragment_help_support) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val binding = FragmentHelpSupportBinding.bind(view)
        binding.toolbar.back(getString(R.string.help_support_title))
        binding.ordersButton.setOnClickListener { findNavController().navigate(R.id.ordersFragment) }
        binding.addressBookButton.setOnClickListener { findNavController().navigate(R.id.addressBookFragment) }

        val faqs = listOf(
            HelpFaq(getString(R.string.help_faq_order_q), getString(R.string.help_faq_order_a)),
            HelpFaq(getString(R.string.help_faq_rejected_q), getString(R.string.help_faq_rejected_a)),
            HelpFaq(getString(R.string.help_faq_address_q), getString(R.string.help_faq_address_a)),
            HelpFaq(getString(R.string.help_faq_delivery_q), getString(R.string.help_faq_delivery_a)),
            HelpFaq(getString(R.string.help_faq_payment_q), getString(R.string.help_faq_payment_a)),
            HelpFaq(getString(R.string.help_faq_cancel_q), getString(R.string.help_faq_cancel_a)),
        )

        fun renderFaqs(query: String = "") {
            val filtered = faqs.filter {
                query.isBlank() || it.question.contains(query, ignoreCase = true) || it.answer.contains(query, ignoreCase = true)
            }
            binding.faqContainer.removeAllViews()
            binding.noResults.isVisible = filtered.isEmpty()
            filtered.forEach { faq ->
                val card = MaterialCardView(requireContext()).apply {
                    radius = resources.getDimension(R.dimen.radius_card)
                    cardElevation = 0f
                    strokeWidth = resources.getDimensionPixelSize(R.dimen.address_card_stroke)
                    setStrokeColor(requireContext().getColor(R.color.line))
                    setCardBackgroundColor(requireContext().getColor(R.color.white))
                    isClickable = true
                    isFocusable = true
                }
                val content = LinearLayout(requireContext()).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(18, 16, 18, 16)
                }
                val questionRow = LinearLayout(requireContext()).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val question = TextView(requireContext()).apply {
                    text = faq.question
                    setTextColor(requireContext().getColor(R.color.ink))
                    textSize = 16f
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                val indicator = TextView(requireContext()).apply {
                    text = "+"
                    setTextColor(requireContext().getColor(R.color.orange_dark))
                    textSize = 24f
                    gravity = Gravity.CENTER
                    contentDescription = getString(R.string.expand_answer)
                    layoutParams = LinearLayout.LayoutParams(32, LinearLayout.LayoutParams.WRAP_CONTENT)
                }
                val answer = TextView(requireContext()).apply {
                    text = faq.answer
                    setTextColor(requireContext().getColor(R.color.muted))
                    textSize = 14f
                    visibility = View.GONE
                    setPadding(0, 12, 28, 0)
                }
                questionRow.addView(question)
                questionRow.addView(indicator)
                content.addView(questionRow)
                content.addView(answer)
                card.addView(content)
                card.setOnClickListener {
                    val expand = !answer.isVisible
                    TransitionManager.beginDelayedTransition(binding.faqContainer, AutoTransition())
                    answer.isVisible = expand
                    indicator.text = if (expand) "−" else "+"
                    indicator.contentDescription = getString(if (expand) R.string.collapse_answer else R.string.expand_answer)
                }
                binding.faqContainer.addView(card, LinearLayout.LayoutParams(-1, -2).apply {
                    bottomMargin = resources.getDimensionPixelSize(R.dimen.space_sm)
                })
            }
        }

        renderFaqs()
        binding.searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = renderFaqs(s?.toString().orEmpty())
            override fun afterTextChanged(s: Editable?) = Unit
        })
    }
}
