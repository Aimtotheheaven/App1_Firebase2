package cl.inacap.app1_firebase

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.addCallback
import androidx.appcompat.app.AppCompatActivity
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ManipularESP32 : AppCompatActivity() {

    private lateinit var tvusumanipular: TextView
    private lateinit var btnon: Button
    private lateinit var btnoff: Button
    private lateinit var btnvolman: Button
    private var usu: Usuario? = null

    private val database = FirebaseDatabase.getInstance()
    private val dbRefBasurero = database.getReference("BasureroInteligente")
    private val connectedRef = database.getReference(".info/connected")

    private var isConnected = false
    private val PREFS_NAME = "IoTCachePrefs"
    private val KEY_PENDING_CMD = "pending_command"
    private val KEY_LAST_STATE = "last_known_state"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_manipular_esp32)

        tvusumanipular = findViewById(R.id.tvusumanipular)
        btnon = findViewById(R.id.btnon)     // Abrir Tapa
        btnoff = findViewById(R.id.btnoff)   // Cerrar Tapa
        btnvolman = findViewById(R.id.btnvolman)

        usu = intent.getSerializableExtra("usu") as? Usuario

        // Cargar último estado guardado localmente mientras conecta (Offline-First)
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val ultimoEstadoLocal = prefs.getString(KEY_LAST_STATE, "CERRADA")
        tvusumanipular.text = "Usuario: ${usu?.nombre ?: "Operador"} | Tapa (Caché): $ultimoEstadoLocal"

        // 1. Mecanismo de Reconexión Automática y Sincronización
        monitorearConexionYSincronizar()

        // 2. Escucha bidireccional en tiempo real (Sensores + Actuadores)
        dbRefBasurero.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val dist = snapshot.child("distancia").value?.toString() ?: "0"
                val estado = snapshot.child("estado_tapa").value?.toString() ?: "CERRADA"

                // Persistir estado actualizado localmente
                prefs.edit().putString(KEY_LAST_STATE, estado).apply()

                val alertaLlenado = if ((dist.toFloatOrNull() ?: 100f) in 1f..10f) " [¡LLENO!]" else ""
                val estadoRed = if (isConnected) "ONLINE" else "OFFLINE"

                tvusumanipular.text = "[$estadoRed] ${usu?.nombre ?: "Op"} | Dist: ${dist}cm$alertaLlenado | Tapa: $estado"
            }

            override fun onCancelled(error: DatabaseError) {
                Toast.makeText(this@ManipularESP32, "Error de lectura: ${error.message}", Toast.LENGTH_SHORT).show()
            }
        })

        // 3. Control de Actuadores con Seguridad ISO 27000
        btnon.setOnClickListener {
            enviarComandoSeguro("ABIERTA")
        }

        btnoff.setOnClickListener {
            enviarComandoSeguro("CERRADA")
        }

        volver()
        desactivarFlecha()
    }

    private fun monitorearConexionYSincronizar() {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        connectedRef.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                isConnected = snapshot.getValue(Boolean::class.java) ?: false
                if (isConnected) {
                    // Verificar si hay comandos guardados en almacenamiento temporal offline
                    val comandoPendiente = prefs.getString(KEY_PENDING_CMD, null)
                    if (comandoPendiente != null) {
                        enviarComandoSeguro(comandoPendiente)
                        prefs.edit().remove(KEY_PENDING_CMD).apply()
                        Toast.makeText(this@ManipularESP32, "Conexión recuperada: Comando '$comandoPendiente' sincronizado", Toast.LENGTH_LONG).show()
                    }
                }
            }

            override fun onCancelled(error: DatabaseError) {}
        })
    }

    private fun enviarComandoSeguro(nuevoEstado: String) {
        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        val operador = usu?.nombre ?: "ADMIN"

        // Generar firma de integridad SHA-256 (Cumplimiento estándar ISO 27000)
        val tramaRaw = "$nuevoEstado|$operador|$timestamp|INACAP_IOT_SECRET"
        val firmaSha256 = generarSHA256(tramaRaw)

        if (!isConnected) {
            // Almacenamiento temporal local (Contingencia operativa)
            prefs.edit()
                .putString(KEY_PENDING_CMD, nuevoEstado)
                .putString(KEY_LAST_STATE, nuevoEstado)
                .apply()
            tvusumanipular.text = "[OFFLINE - EN COLA] ${usu?.nombre ?: "Op"} | Tapa pendiente: $nuevoEstado"
            Toast.makeText(this, "Sin red: Orden '$nuevoEstado' guardada en caché local para sincronizar", Toast.LENGTH_LONG).show()
            return
        }

        val payloadSeguro = mapOf(
            "estado_tapa" to nuevoEstado,
            "ultimo_operador" to operador,
            "timestamp" to timestamp,
            "hash_integridad" to firmaSha256
        )

        dbRefBasurero.updateChildren(payloadSeguro).addOnSuccessListener {
            prefs.edit().putString(KEY_LAST_STATE, nuevoEstado).apply()
            Toast.makeText(this, "Comando seguro enviado: Tapa $nuevoEstado", Toast.LENGTH_SHORT).show()
        }
    }

    private fun generarSHA256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun volver() {
        btnvolman.setOnClickListener {
            val intent = Intent(this@ManipularESP32, Menu::class.java)
            intent.putExtra("usu", usu)
            startActivity(intent)
        }
    }

    private fun desactivarFlecha() {
        onBackPressedDispatcher.addCallback(this) {}
    }
}