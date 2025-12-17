package com.example.poketeambuilder

import android.graphics.Bitmap
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.FirebaseApp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

// Imports unificados
import com.example.poketeambuilder.ui.home.HomeFragment
import com.example.poketeambuilder.data.teams.TeamManager
import com.example.poketeambuilder.data.repository.PokemonUiModel
import com.example.poketeambuilder.data.teams.Team

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.google.zxing.BarcodeFormat
import com.journeyapps.barcodescanner.BarcodeEncoder
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import com.google.firebase.auth.AuthResult

import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.android.gms.tasks.Task

class MainActivity : AppCompatActivity() {

    private lateinit var auth: FirebaseAuth

    private val googleSignInLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
        try {
            val account = task.getResult(ApiException::class.java)
            firebaseAuthWithGoogle(account.idToken!!)
        } catch (e: ApiException) {
            Toast.makeText(this, "Error Google: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private val barcodeLauncher = registerForActivityResult(ScanContract()) { result ->
        if (result.contents != null) guardarEquipoDesdeQR(result.contents)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FirebaseApp.initializeApp(this)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)

        auth = FirebaseAuth.getInstance()

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.fragment_container, HomeFragment(), "HOME_FRAGMENT")
                .commit()
        }

        configurarBotones()
        verificarUsuario()
    }

    private fun configurarBotones() {
        val layout = findViewById<android.view.ViewGroup>(android.R.id.content)
        val contenedor = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        // 1. LOGIN GOOGLE
        val btnGoogle = Button(this).apply {
            text = "INGRESAR CON GOOGLE"
            backgroundTintList = getColorStateList(android.R.color.holo_red_light)
            setOnClickListener { iniciarLoginGoogle() }
        }

        // 2. GENERAR QR (Del equipo seleccionado en TeamManager)
        val btnQR = Button(this).apply {
            text = "COMPARTIR EQUIPO SELECCIONADO (QR)"
            backgroundTintList = getColorStateList(android.R.color.holo_blue_light)
            setOnClickListener {
                val selectedTeam = TeamManager.getSelectedTeam(this@MainActivity)
                if (selectedTeam != null) {
                    generarYMostrarQR(selectedTeam)
                } else {
                    Toast.makeText(this@MainActivity, "Selecciona un equipo primero en Home", Toast.LENGTH_SHORT).show()
                }
            }
        }

        // 3. ESCANEAR
        val btnScan = Button(this).apply {
            text = "IMPORTAR EQUIPO (CÁMARA)"
            backgroundTintList = getColorStateList(android.R.color.holo_green_light)
            setOnClickListener {
                val options = ScanOptions().apply { setOrientationLocked(false) }
                barcodeLauncher.launch(options)
            }
        }

        // 4. VER LISTA (Ahora usando TeamManager)
        val btnVerLista = Button(this).apply {
            text = "VER MIS EQUIPOS (DEBUG)"
            backgroundTintList = getColorStateList(android.R.color.holo_purple)
            setOnClickListener {
                mostrarListaEquipos()
            }
        }

        // AGREGAMOS TODOS AL CONTENEDOR
        contenedor.addView(btnGoogle)
        contenedor.addView(btnQR)
        contenedor.addView(btnScan)
        contenedor.addView(btnVerLista)

        val params = FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            bottomMargin = 150
        }
        layout.addView(contenedor, params)
    }

    // --- LOGIN ---
    private fun iniciarLoginGoogle() {
        // Asegúrate de tener google-services.json
        try {
            val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestIdToken(getString(R.string.default_web_client_id))
                .requestEmail()
                .build()

            val googleSignInClient = GoogleSignIn.getClient(this, gso)
            googleSignInLauncher.launch(googleSignInClient.signInIntent)
        } catch (e: Exception) {
            Toast.makeText(this, "Error config Google: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun firebaseAuthWithGoogle(idToken: String) {
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        auth.signInWithCredential(credential)
            .addOnCompleteListener(this) { task : Task<AuthResult> ->
                if (task.isSuccessful) verificarUsuario()
                else Toast.makeText(this, "Fallo Auth", Toast.LENGTH_SHORT).show()
            }
    }

    private fun verificarUsuario() {
        val user = auth.currentUser
        if (user != null) Toast.makeText(this, "Bienvenido: ${user.displayName}", Toast.LENGTH_LONG).show()
    }

    // --- QR ---
    private fun generarYMostrarQR(equipo: Team) {
        try {
            // Serializamos el equipo completo (incluyendo pokemons)
            val json = Gson().toJson(equipo)
            val bitmap = BarcodeEncoder().encodeBitmap(json, BarcodeFormat.QR_CODE, 600, 600)
            val img = ImageView(this).apply { setImageBitmap(bitmap) }
            AlertDialog.Builder(this).setTitle("Compartir ${equipo.name}").setView(img).setPositiveButton("Cerrar", null).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Error generando QR: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun guardarEquipoDesdeQR(json: String) {
        try {
            // Intentamos parsear el JSON al modelo Team
            val equipoImportado = Gson().fromJson(json, Team::class.java)
            
            if (equipoImportado == null || equipoImportado.name.isEmpty()) {
                Toast.makeText(this, "QR inválido o vacío", Toast.LENGTH_SHORT).show()
                return
            }

            lifecycleScope.launch {
                // 1. Creamos un nuevo equipo en TeamManager con el nombre importado + "(Importado)"
                val nuevoEquipo = TeamManager.createTeam(this@MainActivity, "${equipoImportado.name} (Imp)")
                
                // 2. Agregamos los pokemones uno por uno
                equipoImportado.pokemons.forEach { poke : PokemonUiModel ->
                    TeamManager.addPokemonToTeam(this@MainActivity, nuevoEquipo.id, poke)
                }
                
                Toast.makeText(this@MainActivity, "Equipo '${nuevoEquipo.name}' guardado!", Toast.LENGTH_SHORT).show()
                // Opcional: Seleccionar el nuevo equipo
                TeamManager.setSelectedTeamId(this@MainActivity, nuevoEquipo.id)
            }
        } catch (e: Exception) {
             Toast.makeText(this, "Error leyendo QR: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    // --- CRUD LISTA (Usando TeamManager) ---
    private fun mostrarListaEquipos() {
        val lista = TeamManager.getTeams(this)
        if (lista.isEmpty()) {
            Toast.makeText(this@MainActivity, "Sin equipos guardados", Toast.LENGTH_SHORT).show()
        } else {
            val nombres = lista.map { "${it.id} - ${it.name} (${it.pokemons.size} pokes)" }.toTypedArray()
            AlertDialog.Builder(this@MainActivity)
                .setTitle("Tus Equipos (TeamManager)")
                .setItems(nombres) { _, which -> confirmarBorrado(lista[which]) }
                .setNegativeButton("Cerrar", null)
                .show()
        }
    }

    private fun confirmarBorrado(equipo: Team) {
        AlertDialog.Builder(this)
            .setTitle("Borrar Equipo")
            .setMessage("¿Eliminar ${equipo.name}?")
            .setPositiveButton("SÍ") { _, _ ->
                lifecycleScope.launch {
                    TeamManager.deleteTeam(this@MainActivity, equipo.id)
                    Toast.makeText(this@MainActivity, "Eliminado", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("No", null)
            .show()
    }
}