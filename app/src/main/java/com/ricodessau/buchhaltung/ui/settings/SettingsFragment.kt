package com.ricodessau.buchhaltung.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.ricodessau.buchhaltung.data.CompanyPreferences
import com.ricodessau.buchhaltung.databinding.FragmentSettingsBinding

class SettingsFragment : Fragment() {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) _binding?.btnNotifications?.visibility = View.GONE
        else context?.let {
            Toast.makeText(it, "Nicht erlaubt. Du kannst es in den Android-Einstellungen der App ändern.", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val prefs = CompanyPreferences(requireContext())

        binding.inputCompanyName.setText(prefs.name)
        binding.inputStreet.setText(prefs.street)

        // Older versions stored postal code and city together in one field.
        val legacyCity = prefs.city.trim()
        val legacyAddress = Regex("^([0-9]{4,10})\\s+(.+)$").matchEntire(legacyCity)
        binding.inputPostalCode.setText(
            prefs.postalCode.ifBlank { legacyAddress?.groupValues?.get(1).orEmpty() }
        )
        binding.inputCity.setText(
            if (prefs.postalCode.isBlank() && legacyAddress != null) {
                legacyAddress.groupValues[2]
            } else {
                legacyCity
            }
        )

        binding.inputContactPerson.setText(prefs.contactPerson)
        binding.inputPhone.setText(prefs.phone)
        binding.inputCompanyEmail.setText(prefs.email)
        binding.inputTaxId.setText(prefs.taxId)
        binding.inputBusinessType.setText(prefs.businessType)
        binding.checkboxFreelancer.isChecked = prefs.isFreelancer
        binding.inputIban.setText(prefs.iban)
        binding.inputBank.setText(prefs.bank)

        // Erst ab Android 13 müssen Benachrichtigungen erlaubt werden.
        val needsPermission = Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(
            requireContext(), Manifest.permission.POST_NOTIFICATIONS
        ) != PackageManager.PERMISSION_GRANTED
        binding.btnNotifications.visibility = if (needsPermission) View.VISIBLE else View.GONE
        binding.btnNotifications.setOnClickListener {
            if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        binding.switchMwst.isChecked = prefs.showMwst
        updateMwstStatusText(prefs.showMwst)

        binding.switchMwst.setOnCheckedChangeListener { _, isChecked ->
            prefs.showMwst = isChecked
            updateMwstStatusText(isChecked)
        }

        binding.btnSaveSettings.setOnClickListener {
            prefs.name = binding.inputCompanyName.text.toString().trim()
            prefs.street = binding.inputStreet.text.toString().trim()
            prefs.postalCode = binding.inputPostalCode.text.toString().trim()
            prefs.city = binding.inputCity.text.toString().trim()
            prefs.contactPerson = binding.inputContactPerson.text.toString().trim()
            prefs.phone = binding.inputPhone.text.toString().trim()
            prefs.email = binding.inputCompanyEmail.text.toString().trim()
            prefs.taxId = binding.inputTaxId.text.toString().trim()
            prefs.businessType = binding.inputBusinessType.text.toString().trim()
            prefs.isFreelancer = binding.checkboxFreelancer.isChecked
            prefs.iban = binding.inputIban.text.toString().trim()
            prefs.bank = binding.inputBank.text.toString().trim()
            Toast.makeText(requireContext(), "Firmendaten gespeichert ✓", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateMwstStatusText(isChecked: Boolean) {
        binding.textMwstStatus.text = if (isChecked) {
            "Aktiv – MwSt wird auf Rechnungen ausgewiesen"
        } else {
            "Inaktiv – Kleinunternehmerregelung (§ 19 UStG)"
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
