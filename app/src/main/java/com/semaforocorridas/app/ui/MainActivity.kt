package com.semaforocorridas.app.ui

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.semaforocorridas.app.BuildConfig
import com.semaforocorridas.app.R
import com.semaforocorridas.app.audio.VerdictAudioPlayer
import com.semaforocorridas.app.data.ConfigRepository
import com.semaforocorridas.app.data.DiagnosticLog
import com.semaforocorridas.app.data.RideHistoryRepository
import com.semaforocorridas.app.databinding.ActivityMainBinding
import com.semaforocorridas.app.engine.MetricsSuggester
import com.semaforocorridas.app.engine.RideEvaluator
import com.semaforocorridas.app.engine.RideOfferParser
import com.semaforocorridas.app.model.FuelType
import com.semaforocorridas.app.model.MetricsConfig
import com.semaforocorridas.app.model.PlatformSelection
import com.semaforocorridas.app.model.RidePlatform
import com.semaforocorridas.app.model.VehicleCatalog
import com.semaforocorridas.app.model.Verdict
import com.semaforocorridas.app.overlay.AndroidAutoNotifier
import com.semaforocorridas.app.overlay.OverlayManager
import com.semaforocorridas.app.service.RideAccessibilityService
import com.semaforocorridas.app.update.GithubAutoUpdater
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var configRepository: ConfigRepository
    private lateinit var historyRepository: RideHistoryRepository
    private lateinit var overlayManager: OverlayManager
    private lateinit var androidAutoNotifier: AndroidAutoNotifier
    private lateinit var audioPlayer: VerdictAudioPlayer

    private var pickingForVerdict: Verdict? = null
    private var customGreenUri: String = ""
    private var customYellowUri: String = ""
    private var customRedUri: String = ""

    private val audioPickerLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val verdict = pickingForVerdict ?: return@registerForActivityResult
        if (uri != null) {
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {
            }
            when (verdict) {
                Verdict.ACCEPT -> customGreenUri = uri.toString()
                Verdict.CAUTION -> customYellowUri = uri.toString()
                Verdict.REJECT -> customRedUri = uri.toString()
            }
            val updated = readConfigFromForm()
            configRepository.save(updated)
            updateAudioButtonLabels(updated)
            Toast.makeText(this, "Áudio personalizado salvo!", Toast.LENGTH_SHORT).show()
        }
    }

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        configRepository = ConfigRepository(this)
        historyRepository = RideHistoryRepository(this)
        overlayManager = OverlayManager(this)
        androidAutoNotifier = AndroidAutoNotifier(this)
        audioPlayer = VerdictAudioPlayer(this)

        requestNotificationPermissionIfNeeded()
        setupDropdowns()
        populateForm(configRepository.load())
        setupListeners()
        showWhatsNewIfUpdated()
        checkUpdateBannerSilently()
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionStatus()
    }

    override fun onDestroy() {
        audioPlayer.release()
        super.onDestroy()
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun setupDropdowns() {
        val brandAdapter = ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, VehicleCatalog.brands)
        binding.actCarBrand.setAdapter(brandAdapter)

        val fuelNames = FuelType.entries.map { it.displayName }
        val fuelAdapter = ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, fuelNames)
        binding.actFuelType.setAdapter(fuelAdapter)

        binding.actCarBrand.setOnItemClickListener { _, _, _, _ ->
            val selectedBrand = binding.actCarBrand.text?.toString().orEmpty()
            updateModelDropdown(selectedBrand, resetText = true)
        }

        binding.actFuelType.setOnItemClickListener { _, _, _, _ ->
            val fuel = FuelType.fromDisplayName(binding.actFuelType.text?.toString())
            updateFuelLabels(fuel)
        }

        binding.actCarBrand.setOnClickListener { binding.actCarBrand.showDropDown() }
        binding.actCarModel.setOnClickListener { binding.actCarModel.showDropDown() }
    }

    private fun updateModelDropdown(brand: String, resetText: Boolean) {
        val models = VehicleCatalog.modelsFor(brand)
        val modelAdapter = ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, models)
        binding.actCarModel.setAdapter(modelAdapter)
        if (resetText && models.isNotEmpty()) {
            binding.actCarModel.setText(models.first(), false)
        }
    }

    private fun updateFuelLabels(fuel: FuelType) {
        binding.tilKmPerLiter.hint = fuel.consumptionLabel
        binding.tilFuelPrice.hint = fuel.priceLabel
    }

    private fun populateForm(config: MetricsConfig) {
        val toggleId = when (config.platformSelection) {
            PlatformSelection.UBER -> R.id.btnSelectUber
            PlatformSelection.NINETY_NINE -> R.id.btnSelect99
            PlatformSelection.BOTH -> R.id.btnSelectBoth
        }
        binding.togglePlatformGroup.check(toggleId)

        binding.actCarBrand.setText(config.carBrand, false)
        updateModelDropdown(config.carBrand, resetText = false)
        binding.actCarModel.setText(config.carModel, false)

        binding.actFuelType.setText(config.fuelType.displayName, false)
        updateFuelLabels(config.fuelType)

        binding.etKmPerLiter.setText(formatInput(config.kmPerLiter))
        binding.etFuelPrice.setText(formatInput(config.fuelPricePerLiter))

        binding.etMinReaisPerKm.setText(formatInput(config.minReaisPerKm))
        binding.etMinReaisPerHour.setText(formatInput(config.minReaisPerHour))
        binding.etMinFare.setText(formatInput(config.minFare))
        binding.etMinNetProfit.setText(formatInput(config.minNetProfit))
        binding.etMinRating.setText(formatInput(config.minPassengerRating))
        binding.etMaxPickupMeters.setText(config.maxPickupMeters.toString())
        binding.etOverlaySeconds.setText(config.overlayDurationSeconds.toString())
        binding.swIncludePickup.isChecked = config.includePickupInMetrics
        binding.swEnableAudio.isChecked = config.enableAudioAlerts
        binding.swEnableAndroidAutoNotif.isChecked = config.enableAndroidAutoNotifications

        customGreenUri = config.customGreenAudioUri
        customYellowUri = config.customYellowAudioUri
        customRedUri = config.customRedAudioUri
        updateAudioButtonLabels(config)
    }

    private fun updateAudioButtonLabels(config: MetricsConfig) {
        binding.btnPickGreenAudio.text = if (config.customGreenAudioUri.isNotBlank()) "MP3 Verde ✓" else "MP3 Verde"
        binding.btnPickYellowAudio.text = if (config.customYellowAudioUri.isNotBlank()) "MP3 Amar. ✓" else "MP3 Amarelo"
        binding.btnPickRedAudio.text = if (config.customRedAudioUri.isNotBlank()) "MP3 Verm. ✓" else "MP3 Verm."
    }

    private fun setupListeners() {
        binding.btnOpenHistory.setOnClickListener {
            startActivity(Intent(this, HistoryActivity::class.java))
        }

        binding.tvHowItWorksToggle.setOnClickListener {
            val isVisible = binding.tvHowItWorksBody.visibility == View.VISIBLE
            binding.tvHowItWorksBody.visibility = if (isVisible) View.GONE else View.VISIBLE
            binding.tvHowItWorksToggle.text = if (isVisible) {
                "ℹ Como funciona o Semáforo e o Índice de Aceitação  ▾"
            } else {
                "ℹ Como funciona o Semáforo e o Índice de Aceitação  ▴"
            }
        }

        if (BuildConfig.ENABLE_GITHUB_UPDATER) {
            binding.btnCheckGithubUpdate.visibility = View.VISIBLE
            binding.btnCheckGithubUpdate.setOnClickListener { startAutomaticUpdate() }
            binding.btnBannerUpdateNow.setOnClickListener { startAutomaticUpdate() }
        }

        binding.btnPickGreenAudio.setOnClickListener {
            pickingForVerdict = Verdict.ACCEPT
            audioPickerLauncher.launch(arrayOf("audio/*"))
        }
        binding.btnPickYellowAudio.setOnClickListener {
            pickingForVerdict = Verdict.CAUTION
            audioPickerLauncher.launch(arrayOf("audio/*"))
        }
        binding.btnPickRedAudio.setOnClickListener {
            pickingForVerdict = Verdict.REJECT
            audioPickerLauncher.launch(arrayOf("audio/*"))
        }

        binding.btnCalculateSuggestion.setOnClickListener {
            calculateAndApplySuggestion()
        }

        binding.btnSaveConfig.setOnClickListener {
            val saved = readConfigFromForm()
            configRepository.save(saved)
            Toast.makeText(this, "Configurações salvas!", Toast.LENGTH_SHORT).show()
        }

        binding.btnGrantOverlay.setOnClickListener {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        }

        binding.btnGrantAccessibility.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        binding.btnTestGoodRide.setOnClickListener {
            runSimulation(
                platform = RidePlatform.UBER,
                sampleLines = listOf(
                    "UberX", "R$ 16,50", "★ 4,94",
                    "2 min (350 m) de distância", "14 min (6,8 km) de viagem", "Aceitar"
                )
            )
        }

        binding.btnTestYellowRide.setOnClickListener {
            runSimulation(
                platform = RidePlatform.UBER,
                sampleLines = listOf(
                    "UberX", "R$ 14,65", "Est. de R$2,36/km", "4,82 (2112)",
                    "8 min (2.6 km)", "11 minutos (3.6 km)", "Tenho interesse"
                )
            )
        }

        binding.btnTestBadRide.setOnClickListener {
            runSimulation(
                platform = RidePlatform.NINETY_NINE,
                sampleLines = listOf(
                    "99Pop", "R$ 11,00", "4,72 ★",
                    "4 min (950 m) até embarque", "21 min (6,5 km) de viagem", "Aceitar"
                )
            )
        }
    }

    private fun calculateAndApplySuggestion() {
        val brand = binding.actCarBrand.text?.toString()?.trim().orEmpty().ifEmpty { "Seu carro" }
        val model = binding.actCarModel.text?.toString()?.trim().orEmpty()
        val vehicleName = "$brand $model".trim()
        val fuel = FuelType.fromDisplayName(binding.actFuelType.text?.toString())
        val kmL = parseDouble(binding.etKmPerLiter.text?.toString(), 5.0)
        val price = parseDouble(binding.etFuelPrice.text?.toString(), 4.60)

        val suggestion = MetricsSuggester.suggest(fuel, kmL, price)

        binding.etMinReaisPerKm.setText(formatInput(suggestion.suggestedReaisPerKm))
        binding.etMinReaisPerHour.setText(formatInput(suggestion.suggestedReaisPerHour))

        val ptBr = Locale("pt", "BR")
        binding.tvSuggestionTitle.text = "Sugestão aplicada para $vehicleName (${fuel.displayName}):"
        binding.tvSuggestionDetails.text = String.format(
            ptBr,
            "• Combustível: R$ %.2f/km | Manutenção est.: R$ %.2f/km\n" +
                "• Sugestão R$/km: R$ %.2f/km\n" +
                "• Sugestão R$/hora: R$ %.2f/h (líquido est. ~R$ %.2f/h)\n" +
                "Você pode ajustar os valores abaixo e tocar em Salvar.",
            suggestion.fuelCostPerKm,
            suggestion.maintenanceReservePerKm,
            suggestion.suggestedReaisPerKm,
            suggestion.suggestedReaisPerHour,
            suggestion.estimatedNetPerHour
        )
        binding.boxSuggestionResult.visibility = View.VISIBLE

        configRepository.save(readConfigFromForm())
        Toast.makeText(this, "Sugestão calculada e aplicada!", Toast.LENGTH_SHORT).show()
    }

    private fun runSimulation(platform: RidePlatform, sampleLines: List<String>) {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Ative primeiro a permissão de janela flutuante.", Toast.LENGTH_LONG).show()
            return
        }
        val startNanos = System.nanoTime()
        val config = readConfigFromForm()
        configRepository.save(config)

        val offer = RideOfferParser.parse(sampleLines, platform)
        if (offer == null) {
            Toast.makeText(this, "Não foi possível interpretar a corrida de teste.", Toast.LENGTH_SHORT).show()
            return
        }
        val eval = RideEvaluator.evaluate(offer, config, startNanos)
        historyRepository.recordEvaluation(eval)
        overlayManager.show(eval, config.overlayDurationSeconds)
        if (config.enableAndroidAutoNotifications) {
            androidAutoNotifier.notifyOffer(eval)
        }
        audioPlayer.play(eval.verdict, config)
    }

    private fun readConfigFromForm(): MetricsConfig {
        val selectedPlatform = when (binding.togglePlatformGroup.checkedButtonId) {
            R.id.btnSelectUber -> PlatformSelection.UBER
            R.id.btnSelect99 -> PlatformSelection.NINETY_NINE
            else -> PlatformSelection.BOTH
        }

        return MetricsConfig(
            platformSelection = selectedPlatform,
            carBrand = binding.actCarBrand.text?.toString()?.trim().orEmpty().ifEmpty { "Hyundai" },
            carModel = binding.actCarModel.text?.toString()?.trim().orEmpty().ifEmpty { "Creta" },
            fuelType = FuelType.fromDisplayName(binding.actFuelType.text?.toString()),
            kmPerLiter = parseDouble(binding.etKmPerLiter.text?.toString(), 5.0).coerceAtLeast(0.5),
            fuelPricePerLiter = parseDouble(binding.etFuelPrice.text?.toString(), 4.60).coerceAtLeast(0.0),
            minReaisPerKm = parseDouble(binding.etMinReaisPerKm.text?.toString(), 1.82),
            minReaisPerHour = parseDouble(binding.etMinReaisPerHour.text?.toString(), 40.00),
            minFare = parseDouble(binding.etMinFare.text?.toString(), 0.0),
            minNetProfit = parseDouble(binding.etMinNetProfit.text?.toString(), 0.0),
            minPassengerRating = parseDouble(binding.etMinRating.text?.toString(), 4.86),
            maxPickupMeters = binding.etMaxPickupMeters.text?.toString()?.trim()?.toIntOrNull() ?: 500,
            includePickupInMetrics = binding.swIncludePickup.isChecked,
            overlayDurationSeconds = (binding.etOverlaySeconds.text?.toString()?.trim()?.toIntOrNull() ?: 8).coerceIn(2, 30),
            enableAudioAlerts = binding.swEnableAudio.isChecked,
            enableAndroidAutoNotifications = binding.swEnableAndroidAutoNotif.isChecked,
            customGreenAudioUri = customGreenUri,
            customYellowAudioUri = customYellowUri,
            customRedAudioUri = customRedUri
        )
    }

    private fun refreshPermissionStatus() {
        val overlayGranted = Settings.canDrawOverlays(this)
        binding.tvOverlayStatus.text = if (overlayGranted) {
            "Janela flutuante: Ativa ✓"
        } else {
            "Janela flutuante: Pendente"
        }

        val accGranted = isAccessibilityServiceEnabled()
        val running = DiagnosticLog.serviceConnected
        binding.tvAccessibilityStatus.text = when {
            accGranted && running -> "Leitura de tela: Ativa e conectada ✓"
            accGranted -> "Leitura de tela: Ativa (aguardando sistema)"
            else -> "Leitura de tela: Pendente"
        }
        binding.tvDiagnosticLog.text = DiagnosticLog.lastEventSummary
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        val expected = ComponentName(this, RideAccessibilityService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
    }

    private fun startAutomaticUpdate() {
        binding.btnCheckGithubUpdate.isEnabled = false
        binding.btnBannerUpdateNow.isEnabled = false
        GithubAutoUpdater.checkAndUpdate(
            context = this,
            onStatus = { status ->
                binding.btnCheckGithubUpdate.text = status
                binding.btnBannerUpdateNow.text = status
            },
            onFinished = { message ->
                binding.btnCheckGithubUpdate.isEnabled = true
                binding.btnBannerUpdateNow.isEnabled = true
                binding.btnCheckGithubUpdate.text = "Verificar atualizações"
                binding.btnBannerUpdateNow.text = "Atualizar agora"
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
            }
        )
    }

    private fun checkUpdateBannerSilently() {
        if (!BuildConfig.ENABLE_GITHUB_UPDATER) return
        GithubAutoUpdater.checkSilently(this) { release ->
            binding.tvUpdateBannerTitle.text = "🔔 Nova atualização disponível (${release.tagName})"
            binding.tvUpdateBannerNotes.text = release.releaseNotes.ifBlank {
                "Toque em Atualizar agora para baixar e instalar automaticamente."
            }
            binding.cardUpdateBanner.visibility = View.VISIBLE
        }
    }

    private fun showWhatsNewIfUpdated() {
        val currentVersion = BuildConfig.VERSION_NAME
        val lastSeen = configRepository.loadLastSeenVersion()
        if (lastSeen == currentVersion) return

        val notes = configRepository.loadPendingReleaseNotes(currentVersion)
            ?: DEFAULT_WHATS_NEW

        MaterialAlertDialogBuilder(this)
            .setTitle("🎉 Novidades da versão v$currentVersion")
            .setMessage(notes)
            .setPositiveButton("Entendi") { dialog, _ -> dialog.dismiss() }
            .setCancelable(true)
            .show()

        configRepository.saveLastSeenVersion(currentVersion)
    }

    private fun parseDouble(raw: String?, fallback: Double): Double {
        if (raw.isNullOrBlank()) return fallback
        return raw.trim().replace(",", ".").toDoubleOrNull() ?: fallback
    }

    private fun formatInput(value: Double): String = String.format(Locale.US, "%.2f", value)

    companion object {
        private const val DEFAULT_WHATS_NEW =
            "• Leitura exclusiva de ofertas: não exibe mais popups falsos após aceitar a corrida.\n" +
            "• Nova tela de Histórico de Corridas separado por dia, com classificação Aceitei/Não aceitei e compilado geral do dia.\n" +
            "• Alertas de áudio (Verde: Ô louco meu / Amarelo: Se vira nos 30 / Vermelho: Tá pegando fogo bicho) com botão para desativar e suporte a MP3 próprios.\n" +
            "• Notificações de alerta compatíveis com Android Auto."
    }
}
