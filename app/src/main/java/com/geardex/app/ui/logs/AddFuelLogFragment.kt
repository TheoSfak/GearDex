package com.geardex.app.ui.logs

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.google.android.material.snackbar.Snackbar
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.geardex.app.R
import com.geardex.app.data.local.entity.Vehicle
import com.geardex.app.databinding.FragmentAddFuelLogBinding
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale

@AndroidEntryPoint
class AddFuelLogFragment : Fragment() {

    private var _binding: FragmentAddFuelLogBinding? = null
    private val binding get() = _binding!!
    private val viewModel: LogsViewModel by viewModels()

    private var cameraImageUri: Uri? = null
    private var scannedReceiptDate: Long? = null
    private var vehiclesList = emptyList<Vehicle>()

    private val requestCameraPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) launchCamera()
        else Snackbar.make(binding.root, getString(R.string.camera_permission_denied), Snackbar.LENGTH_SHORT).show()
    }

    private val takePicture = registerForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) {
            cameraImageUri?.let { runOcr(it) }
        }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentAddFuelLogBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val navVehicleId = arguments?.getLong("vehicleId", -1L) ?: -1L

        binding.spinnerFuelVehicle.setOnItemClickListener { _, _, pos, _ ->
            if (pos in vehiclesList.indices) {
                viewModel.selectVehicle(vehiclesList[pos].id)
            }
        }

        binding.btnScanReceipt.setOnClickListener {
            if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED
            ) {
                launchCamera()
            } else {
                requestCameraPermission.launch(Manifest.permission.CAMERA)
            }
        }

        // Observe vehicles and sync dropdown
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.vehicles.collect { list ->
                    vehiclesList = list
                    if (list.isEmpty()) {
                        binding.spinnerFuelVehicle.setText("", false)
                        return@collect
                    }
                    val names = list.map { "${it.make} ${it.model}" }
                    val adapter = ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, names)
                    binding.spinnerFuelVehicle.setAdapter(adapter)

                    val currentId = viewModel.selectedVehicleId.value
                    val targetVehicle = when {
                        currentId > 0 -> list.find { it.id == currentId }
                        navVehicleId > 0 -> list.find { it.id == navVehicleId }
                        else -> null
                    } ?: list.first()

                    val targetIndex = list.indexOf(targetVehicle).coerceAtLeast(0)
                    binding.spinnerFuelVehicle.setText(names[targetIndex], false)
                    viewModel.selectVehicle(targetVehicle.id)
                }
            }
        }

        binding.btnSaveFuel.setOnClickListener {
            val vehicleId = viewModel.selectedVehicleId.value
            if (vehicleId < 0) {
                Snackbar.make(binding.root, getString(R.string.logs_no_vehicle), Snackbar.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val odometer = binding.etOdometer.text?.toString()?.toIntOrNull()
            val liters = binding.etLiters.text?.toString()?.toDoubleOrNull()
            val cost = binding.etCost.text?.toString()?.toDoubleOrNull()
            val notes = binding.etNotes.text?.toString() ?: ""

            var hasError = false
            if (odometer == null) {
                binding.tilOdometer.error = getString(R.string.error_invalid_number)
                hasError = true
            } else {
                binding.tilOdometer.error = null
            }
            if (liters == null) {
                binding.tilLiters.error = getString(R.string.error_invalid_number)
                hasError = true
            } else {
                binding.tilLiters.error = null
            }
            if (cost == null) {
                binding.tilCost.error = getString(R.string.error_invalid_number)
                hasError = true
            } else {
                binding.tilCost.error = null
            }
            if (hasError) return@setOnClickListener

            viewModel.addFuelLog(
                vehicleId,
                odometer!!,
                liters!!,
                cost!!,
                scannedReceiptDate ?: System.currentTimeMillis(),
                notes
            )
            findNavController().popBackStack()
        }
    }

    private fun launchCamera() {
        val tmpFile = File(requireContext().cacheDir, "receipt_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(
            requireContext(),
            "${requireContext().packageName}.provider",
            tmpFile
        )
        cameraImageUri = uri
        takePicture.launch(uri)
    }

    private fun runOcr(uri: Uri) {
        binding.progressOcr.visibility = View.VISIBLE
        binding.btnScanReceipt.isEnabled = false

        lifecycleScope.launch {
            try {
                val rawText = withContext(Dispatchers.IO) {
                    val bitmap = decodeSampledBitmap(uri, 1600, 1600)
                        ?: throw IllegalStateException("Cannot decode image")
                    val image = InputImage.fromBitmap(bitmap, 0)
                    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                    recognizer.process(image).await().text
                }
                val result = OcrReceiptParser.parse(rawText)
                val filled = applyOcrResult(result)
                val msg = if (filled) getString(R.string.log_ocr_success) else getString(R.string.log_ocr_no_data)
                Snackbar.make(binding.root, msg, Snackbar.LENGTH_SHORT).show()
            } catch (_: Exception) {
                Snackbar.make(binding.root, getString(R.string.log_ocr_no_data), Snackbar.LENGTH_SHORT).show()
            } finally {
                binding.progressOcr.visibility = View.GONE
                binding.btnScanReceipt.isEnabled = true
            }
        }
    }

    private fun decodeSampledBitmap(uri: Uri, reqWidth: Int, reqHeight: Int): android.graphics.Bitmap? {
        val resolver = requireContext().contentResolver
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        options.inSampleSize = calculateInSampleSize(options, reqWidth, reqHeight)
        options.inJustDecodeBounds = false
        return resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    }

    private fun calculateInSampleSize(options: BitmapFactory.Options, reqW: Int, reqH: Int): Int {
        val (w, h) = options.outWidth to options.outHeight
        var size = 1
        if (h > reqH || w > reqW) {
            val halfH = h / 2; val halfW = w / 2
            while (halfH / size >= reqH && halfW / size >= reqW) size *= 2
        }
        return size
    }

    private fun applyOcrResult(result: OcrResult): Boolean {
        var any = false
        result.odometer?.let { binding.etOdometer.setText(it.toString()); any = true }
        result.liters?.let { binding.etLiters.setText(String.format(Locale.US, "%.2f", it)); any = true }
        result.cost?.let { binding.etCost.setText(String.format(Locale.US, "%.2f", it)); any = true }
        result.date?.let { scannedReceiptDate = it; any = true }
        val noteParts = buildList {
            result.merchantName?.let { add(it) }
            result.unitPrice?.let { add(String.format(Locale.US, "€/L %.3f", it)) }
        }
        if (noteParts.isNotEmpty() && binding.etNotes.text.isNullOrBlank()) {
            binding.etNotes.setText(noteParts.joinToString(" · "))
            any = true
        }
        showScanSummary(result)
        return any
    }

    private fun showScanSummary(result: OcrResult) {
        val parts = buildList {
            result.date?.let { add(getString(R.string.log_ocr_summary_date, formatDate(it))) }
            result.merchantName?.let { add(getString(R.string.log_ocr_summary_shop, it)) }
            result.unitPrice?.let { add(String.format(Locale.US, "€/L %.3f", it)) }
        }
        binding.tvReceiptScanSummary.text = parts.joinToString(" · ")
        binding.tvReceiptScanSummary.visibility = if (parts.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun formatDate(timestamp: Long): String {
        return SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(timestamp)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}

