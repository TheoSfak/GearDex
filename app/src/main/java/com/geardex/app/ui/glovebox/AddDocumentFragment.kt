package com.geardex.app.ui.glovebox

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.geardex.app.R
import com.geardex.app.data.local.entity.DocumentType
import com.geardex.app.databinding.FragmentAddDocumentBinding
import com.google.android.material.datepicker.MaterialDatePicker
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@AndroidEntryPoint
class AddDocumentFragment : Fragment() {

    private var _binding: FragmentAddDocumentBinding? = null
    private val binding get() = _binding!!
    private val viewModel: GloveboxViewModel by viewModels()
    private var pickedFileUri: Uri? = null
    private var pickedFileName: String = ""
    private var selectedExpiryDate: Long? = null
    private var cameraImageUri: Uri? = null
    private val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
    private var selectedVehicleIndex = 0
    private var selectedDocTypeIndex = 0

    private val documentTypes = listOf(
        DocumentType.KTEO, DocumentType.INSURANCE,
        DocumentType.ROAD_TAX, DocumentType.RECEIPT, DocumentType.OTHER
    )

    private val pickFileLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let {
            pickedFileUri = it
            pickedFileName = getFileName(it)
            binding.tvPickedFile.text = pickedFileName
        }
    }

    private val takePictureLauncher = registerForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        if (success) {
            cameraImageUri?.let { uri ->
                pickedFileUri = uri
                pickedFileName = "photo_${System.currentTimeMillis()}.jpg"
                binding.tvPickedFile.text = pickedFileName
            }
        }
    }

    private val requestCameraPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) launchCamera()
        else Toast.makeText(requireContext(), getString(R.string.camera_permission_denied), Toast.LENGTH_SHORT).show()
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentAddDocumentBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Document type dropdown
        val typeLabels = listOf(
            getString(R.string.doc_type_kteo), getString(R.string.doc_type_insurance),
            getString(R.string.doc_type_road_tax), getString(R.string.doc_type_receipt),
            getString(R.string.doc_type_other)
        )
        val typeAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, typeLabels)
        binding.spinnerDocType.setAdapter(typeAdapter)
        binding.spinnerDocType.setText(typeLabels[0], false)
        binding.spinnerDocType.setOnItemClickListener { _, _, pos, _ -> selectedDocTypeIndex = pos }

        binding.btnPickFile.setOnClickListener {
            pickFileLauncher.launch("*/*")
        }

        binding.btnTakePhoto.setOnClickListener {
            if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED
            ) {
                launchCamera()
            } else {
                requestCameraPermission.launch(Manifest.permission.CAMERA)
            }
        }

        binding.btnPickExpiry.setOnClickListener {
            val picker = MaterialDatePicker.Builder.datePicker()
                .setTitleText(getString(R.string.doc_expiry_date))
                .build()
            picker.addOnPositiveButtonClickListener { ms ->
                selectedExpiryDate = ms
                binding.tvExpiryDate.text = dateFormat.format(Date(ms))
            }
            picker.show(parentFragmentManager, "expiry_picker")
        }

        val navVehicleId = arguments?.getLong("vehicleId", -1L) ?: -1L

        binding.btnSaveDocument.setOnClickListener {
            val uri = pickedFileUri
            if (uri == null) {
                binding.tvPickedFile.error = getString(R.string.error_required_field)
                Toast.makeText(requireContext(), getString(R.string.doc_no_file_selected), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val vehicles = viewModel.vehicles.value
            if (vehicles.isEmpty() || selectedVehicleIndex !in vehicles.indices) {
                Toast.makeText(requireContext(), getString(R.string.logs_no_vehicle), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val vehicleId = vehicles[selectedVehicleIndex].id
            val docType = documentTypes[selectedDocTypeIndex]

            val stream = try {
                requireContext().contentResolver.openInputStream(uri)
            } catch (e: Exception) {
                null
            }
            if (stream == null) {
                Toast.makeText(requireContext(), getString(R.string.doc_open_failed), Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            binding.btnSaveDocument.isEnabled = false
            viewModel.saveDocument(vehicleId, stream, pickedFileName, docType, selectedExpiryDate) {
                if (_binding != null && isAdded) {
                    findNavController().popBackStack()
                }
            }
        }

        // Vehicle dropdown — observe reactively so it populates after Room loads
        binding.spinnerVehicle.setOnItemClickListener { _, _, pos, _ -> selectedVehicleIndex = pos }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.vehicles.collect { vehicles ->
                    if (vehicles.isEmpty()) {
                        binding.spinnerVehicle.setText("", false)
                        return@collect
                    }
                    val names = vehicles.map { "${it.make} ${it.model}" }
                    val vehicleAdapter = ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, names)
                    binding.spinnerVehicle.setAdapter(vehicleAdapter)

                    val targetVehicle = if (navVehicleId > 0) vehicles.find { it.id == navVehicleId } else null
                    val index = if (targetVehicle != null) vehicles.indexOf(targetVehicle) else selectedVehicleIndex.coerceIn(0, vehicles.lastIndex)
                    selectedVehicleIndex = index
                    binding.spinnerVehicle.setText(names[index], false)
                }
            }
        }
    }

    private fun launchCamera() {
        val photoFile = File(requireContext().cacheDir, "IMG_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(
            requireContext(),
            "${requireContext().packageName}.provider",
            photoFile
        )
        cameraImageUri = uri
        takePictureLauncher.launch(uri)
    }

    private fun getFileName(uri: Uri): String {
        var name = "document_${System.currentTimeMillis()}"
        requireContext().contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) {
                name = cursor.getString(idx)
            }
        }
        return name
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}

