package com.example.poketeambuilder.ui.home

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.doOnPreDraw
import androidx.core.view.setMargins
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.gridlayout.widget.GridLayout
import androidx.lifecycle.lifecycleScope
import coil.load
import com.example.poketeambuilder.R
import com.example.poketeambuilder.data.repository.PokemonUiModel
import com.example.poketeambuilder.data.teams.TeamManager
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.ceil

class HomeFragment : Fragment() {

    private val viewModel: HomeViewModel by viewModels()

    private val REQUEST_PERMISSIONS = 1001

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = inflater.inflate(R.layout.fragment_home, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val btnSelect = view.findViewById<MaterialButton>(R.id.btn_select_team)
        val btnDownload = view.findViewById<MaterialButton>(R.id.btn_download_team)
        val btnSearch = view.findViewById<MaterialButton>(R.id.btn_advanced_search)
        val btnSettings = view.findViewById<ImageButton>(R.id.btn_settings)

        val cardSelected = view.findViewById<MaterialCardView>(R.id.card_selected_team)
        val homeGrid = view.findViewById<GridLayout>(R.id.home_team_grid)
        val tvSelectedTitle = view.findViewById<TextView>(R.id.tv_selected_team_title)

        btnSelect.setOnClickListener {
            TeamsListDialog().show(parentFragmentManager, "teams_list")
        }

        btnDownload.setOnClickListener {
            showPermissionPreDialog()
        }

        btnSearch.setOnClickListener {
            parentFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, com.example.poketeambuilder.ui.pokedex.PokedexFragment())
                .addToBackStack(null)
                .commit()
        }

        btnSettings.setOnClickListener {
            val options = arrayOf("Gestionar equipos", "Eliminar equipo actual")
            androidx.appcompat.app.AlertDialog.Builder(requireContext())
                .setTitle("Gestión de equipos")
                .setItems(options) { _, which ->
                    when (which) {
                        0 -> TeamsListDialog().show(parentFragmentManager, "teams_list")
                        1 -> deleteSelectedTeam(homeGrid, tvSelectedTitle)
                    }
                }
                .show()
        }

        viewModel.loadFeaturedPokemon(25)

        view.doOnPreDraw { startPostponedEnterTransition() }

        refreshSelectedTeam(homeGrid, tvSelectedTitle)

        parentFragmentManager.setFragmentResultListener(
            "team_selected",
            viewLifecycleOwner
        ) { _, _ ->
            refreshSelectedTeam(homeGrid, tvSelectedTitle)
        }
    }

    private fun deleteSelectedTeam(homeGrid: GridLayout, tv: TextView) {
        val sel = TeamManager.getSelectedTeam(requireContext())
        if (sel == null) {
            Toast.makeText(requireContext(), "No hay equipo seleccionado", Toast.LENGTH_SHORT).show()
            return
        }

        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setTitle("Eliminar equipo")
            .setMessage("¿Eliminar \"${sel.name}\"? Esta acción no se puede deshacer.")
            .setPositiveButton("Eliminar") { _, _ ->
                lifecycleScope.launch {
                    if (TeamManager.deleteTeam(requireContext(), sel.id)) {
                        Toast.makeText(requireContext(), "Equipo eliminado", Toast.LENGTH_SHORT).show()
                        refreshSelectedTeam(homeGrid, tv)
                    } else {
                        Toast.makeText(requireContext(), "Error al eliminar", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun refreshSelectedTeam(homeGrid: GridLayout, tv: TextView) {
        val sel = TeamManager.getSelectedTeam(requireContext())
        homeGrid.removeAllViews()

        if (sel == null) {
            tv.text = "Ningún equipo seleccionado"
            return
        }

        tv.text = sel.name

        val pokemons = sel.pokemons.take(6)
        if (pokemons.isEmpty()) return

        val count = pokemons.size
        val columns = when (count) {
            1 -> 1
            2 -> 2
            3 -> 3
            4 -> 2
            else -> 3
        }

        homeGrid.columnCount = columns
        homeGrid.rowCount = ceil(count / columns.toDouble()).toInt()

        val size = (80 * resources.displayMetrics.density).toInt()
        val margin = (8 * resources.displayMetrics.density).toInt()

        pokemons.forEach { p: PokemonUiModel ->
            val iv = ImageView(requireContext()).apply {
                layoutParams = GridLayout.LayoutParams().apply {
                    width = size
                    height = size
                    setMargins(margin)
                }
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                contentDescription = p.name
                if (p.imageUrl.isNotEmpty()) load(p.imageUrl)
                else setImageResource(R.drawable.ic_launcher_foreground)
            }
            homeGrid.addView(iv)
        }
    }

    private fun showPermissionPreDialog() {
        androidx.appcompat.app.AlertDialog.Builder(requireContext())
            .setMessage("La app necesita permisos para guardar imágenes.")
            .setPositiveButton("Permitir") { _, _ ->
                requestPermissions(
                    arrayOf(
                        Manifest.permission.READ_EXTERNAL_STORAGE,
                        Manifest.permission.WRITE_EXTERNAL_STORAGE,
                        Manifest.permission.READ_MEDIA_IMAGES
                    ),
                    REQUEST_PERMISSIONS
                )
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_PERMISSIONS &&
            grantResults.isNotEmpty() &&
            grantResults.all { it == PackageManager.PERMISSION_GRANTED }
        ) {
            Toast.makeText(requireContext(), "Permisos concedidos", Toast.LENGTH_SHORT).show()
        }
    }

    private fun captureViewBitmap(view: View): android.graphics.Bitmap {
        val bitmap = android.graphics.Bitmap.createBitmap(
            view.width.coerceAtLeast(1),
            view.height.coerceAtLeast(1),
            android.graphics.Bitmap.Config.ARGB_8888
        )
        view.draw(android.graphics.Canvas(bitmap))
        return bitmap
    }

    private suspend fun saveBitmapToGallery(
        bitmap: android.graphics.Bitmap,
        name: String
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val resolver = requireContext().contentResolver
            val values = android.content.ContentValues().apply {
                put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "image/png")
                put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, "Pictures/PokeTeam")
            }
            val uri: Uri =
                resolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext false

            resolver.openOutputStream(uri)?.use {
                bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
            }
            true
        } catch (e: Exception) {
            Log.e("HomeFragment", "Error guardando imagen", e)
            false
        }
    }
}
